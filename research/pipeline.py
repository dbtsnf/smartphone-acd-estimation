"""Offline paired-image regression experiment."""
import argparse
import csv
import json
import math
from pathlib import Path

import numpy as np
from PIL import Image, ImageOps
import torch
from torch import nn
from torch.utils.data import DataLoader, Dataset

from splits import split_patients


def image_tensor(path):
    with Image.open(path) as source:
        image = ImageOps.exif_transpose(source).convert("RGB").resize((96, 96))
        return torch.from_numpy(np.array(image)).permute(2, 0, 1).float() / 255


class PairModel(nn.Module):
    def __init__(self):
        super().__init__()
        self.encoder = nn.Sequential(
            nn.Conv2d(3, 16, 5, stride=2), nn.ReLU(), nn.MaxPool2d(2),
            nn.Conv2d(16, 32, 3, stride=2), nn.ReLU(),
            nn.AdaptiveAvgPool2d(1), nn.Flatten(),
        )
        self.head = nn.Sequential(nn.Linear(64, 32), nn.ReLU(), nn.Linear(32, 1))

    def forward(self, left, right):
        features = torch.cat((self.encoder(left), self.encoder(right)), dim=1)
        return self.head(features).squeeze(1)


def read_pairs(manifest):
    rows, owners = [], {}
    with manifest.open(newline="", encoding="utf-8-sig") as stream:
        for row in csv.DictReader(stream):
            patient = row["patient_id"].strip()
            views = [(manifest.parent / row[k]).resolve(strict=True)
                     for k in ("front", "side")]
            target = float(row["acd_mm"])
            if not math.isfinite(target) or target <= 0 or views[0] == views[1]:
                raise ValueError("Expected distinct views and a positive finite depth")
            for path in views:
                if not path.is_file() or owners.setdefault(path, patient) != patient:
                    raise ValueError("Invalid image path or shared across patients")
            device = (row.get("device") or "").strip() or "unknown"
            group = (row.get("patient_group") or "").strip() or "unknown"
            rows.append((patient, *views, device, group, target))
    return rows


class Pairs(Dataset):
    def __init__(self, rows, patients):
        selected = set(patients)
        self.rows = [r for r in rows if r[0] in selected]

    def __len__(self):
        return len(self.rows)

    def __getitem__(self, index):
        _, front, side, _, _, target = self.rows[index]
        return image_tensor(front), image_tensor(side), torch.tensor(target)


def metrics(errors):
    e = np.asarray(errors, dtype=float)
    if not np.isfinite(e).all() or not e.size:
        raise ValueError("Missing or nonfinite residuals")
    bias = float(e.mean())
    spread = float(e.std(ddof=1)) if len(e) > 1 else None
    return {
        "n": len(e), "mae_mm": float(abs(e).mean()),
        "rmse_mm": float(np.sqrt(np.mean(e**2))), "bias_mm": bias,
        "loa_mm": None if spread is None else [bias-1.96*spread, bias+1.96*spread],
        "within_0.10": float((abs(e) <= .10).mean()),
        "within_0.20": float((abs(e) <= .20).mean()),
        "residual_p05_p50_p95_mm": np.quantile(e, [.05, .5, .95]).tolist(),
        "residual_histogram": np.histogram(
            e, [-np.inf, -.5, -.2, -.1, 0, .1, .2, .5, np.inf]
        )[0].tolist(),
    }


@torch.inference_mode()
def evaluate(model, loader, stratify=False):
    model.eval()
    errors = torch.cat([model(a, b) - y for a, b, y in loader]).numpy()
    result = metrics(errors)
    if stratify:
        # Validation and test loaders preserve manifest order.
        for key, index in (("by_device", 3), ("by_patient_group", 4)):
            buckets = {}
            for row, error in zip(loader.dataset.rows, errors, strict=True):
                buckets.setdefault(row[index], []).append(error)
            result[key] = {label: metrics(values) for label, values in buckets.items()}
    return result


def load_model(checkpoint):
    model = PairModel()
    model.load_state_dict(torch.load(checkpoint, map_location="cpu", weights_only=True))
    return model.eval()


def run(manifest, output, epochs=10, seed=42, batch_size=8):
    if epochs < 1 or batch_size < 1:
        raise ValueError("Epochs and batch size must be positive")
    torch.manual_seed(seed)
    torch.set_num_threads(1)
    torch.use_deterministic_algorithms(True)
    rows = read_pairs(manifest)
    groups = split_patients([r[0] for r in rows], seed)
    loaders = {name: DataLoader(Pairs(rows, patients), batch_size=batch_size,
                                shuffle=name == "train")
               for name, patients in groups.items()}
    output.mkdir(parents=True, exist_ok=False)
    (output / "splits.json").write_text(json.dumps(groups, indent=2))
    model = PairModel()
    optimizer = torch.optim.Adam(model.parameters(), lr=.001)
    best = math.inf
    checkpoint = output / "best.pt"
    for epoch in range(1, epochs + 1):
        model.train()
        for front, side, target in loaders["train"]:
            optimizer.zero_grad()
            loss = nn.functional.smooth_l1_loss(model(front, side), target)
            loss.backward()
            optimizer.step()
        validation = evaluate(model, loaders["validation"])
        if validation["mae_mm"] < best:
            best = validation["mae_mm"]
            best_epoch = epoch
            torch.save(model.state_dict(), checkpoint)
    model = load_model(checkpoint)
    median = float(np.median([r[-1] for r in loaders["train"].dataset.rows]))
    report = {
        "seed": seed, "epochs": epochs, "batch_size": batch_size,
        "torch": str(torch.__version__), "best_epoch": best_epoch,
        "validation_mae_mm": best, "test": evaluate(model, loaders["test"], stratify=True),
        "median_baseline_test": metrics([median - r[-1] for r in loaders["test"].dataset.rows]),
    }
    (output / "metrics.json").write_text(json.dumps(report, indent=2))
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--epochs", type=int, default=10)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--batch-size", type=int, default=8)
    print(json.dumps(run(**vars(parser.parse_args())), indent=2))
