import unittest
from pathlib import Path
from tempfile import TemporaryDirectory

from PIL import Image
import torch
from pipeline import PairModel, load_model, metrics, read_pairs, run

from splits import split_patients


class SplitTests(unittest.TestCase):
    def test_patient_isolation(self):
        ids = [str(i // 2) for i in range(40)]
        groups = split_patients(ids, 42)
        self.assertEqual(groups, split_patients(reversed(ids), 42))
        self.assertEqual([len(g) for g in groups.values()], [14, 3, 3])
        self.assertCountEqual(sum(groups.values(), []), set(ids))

    def test_invalid_ids(self):
        for ids in (["a", "b"], ["a", "b", " "]):
            with self.assertRaises(ValueError):
                split_patients(ids, 42)


class ExperimentTests(unittest.TestCase):
    def test_load_checkpoint(self):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "weights.pt"
            model = PairModel().eval()
            torch.save(model.state_dict(), path)
            pair = torch.rand(2, 1, 3, 96, 96)
            restored = load_model(path)
            self.assertFalse(restored.training)
            torch.testing.assert_close(model(*pair), restored(*pair), atol=0, rtol=0)

    def test_residuals(self):
        result = metrics([-.1, .2, .5])
        self.assertAlmostEqual(result["bias_mm"], .2)
        self.assertAlmostEqual(result["mae_mm"], .8 / 3)
        self.assertAlmostEqual(result["rmse_mm"], .1 ** .5)
        self.assertEqual(result["within_0.10"], 1 / 3)
        self.assertEqual(result["within_0.20"], 2 / 3)
        self.assertEqual(result["residual_histogram"], [0, 0, 0, 1, 0, 0, 1, 1])

    def test_synthetic_repeatability(self):
        with TemporaryDirectory() as directory:
            root = Path(directory)
            manifest = root / "pairs.csv"
            lines = ["patient_id,front,side,acd_mm,device,patient_group"]
            for i in range(12):
                for j in (0, 1):
                    Image.new("RGB", (18, 22), (20*i, 50*j, 10)).save(root / f"{i}-{j}.png")
                lines.append(f"p{i//2},{i}-0.png,{i}-1.png,{2+i/10},phone{i%2},sample")
            manifest.write_text("\n".join(lines))
            a = run(manifest, root / "a", epochs=2)
            self.assertEqual(a, run(manifest, root / "b", epochs=2))
            self.assertEqual(a["test"]["n"], 2)
            self.assertEqual(a["test"]["by_device"]["phone0"]["n"], 1)
            self.assertEqual(a["test"]["by_patient_group"]["sample"]["n"], 2)
            manifest.write_text("\n".join(lines + ["other,0-0.png,0-1.png,3"]))
            with self.assertRaises(ValueError):
                read_pairs(manifest)
