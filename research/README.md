# Offline paired ACD baseline

Research code only. No patient data, pretrained weights, validated accuracy or clinical inference. Independent of upload and capture services.

From `research/`, with Python 3.12:

```sh
python3 -m venv .venv
. .venv/bin/activate
pip install torch==2.10.0 --index-url https://download.pytorch.org/whl/cpu
pip install -r requirements.txt
python -m unittest discover -v
```

Tests generate colored rectangles and arbitrary labels in a temporary directory, train twice and verify identical reports. They test plumbing, not feasibility.

For an authorized, quality-reviewed dataset, create `data/pairs.csv`:

```csv
patient_id,front,side,acd_mm,device,patient_group
synthetic01,front01.png,temporal01.png,3.0,phoneA,groupA
```

This illustrative row is not a measurement. Paths are relative to the CSV. Each row must pair frontal and temporal photos of the same eye and visit with a calibrated internal central depth (endothelium to anterior lens) in mm. Verify pairing and deduplicate upstream; filenames cannot establish identity. Use stable pseudonyms across eyes, visits and devices. Keep data and outputs private. At least three patients are required for execution, not statistical validity.

```sh
python pipeline.py data/pairs.csv runs/trial01 --epochs 10 --batch-size 8 --seed 42
```

Use a new output directory. Sorted patient IDs are shuffled once; approximately 15% each go to validation and test (minimum one each), remainder to training. `splits.json` records assignments. Freeze manifest, row order, images, seed and software/hardware environment for replication. CPU execution is single-threaded and deterministic; changing the cohort can change every split.

Optional `device` and `patient_group` labels (default `unknown`) are evaluation-only strata, never model inputs. Use prespecified nonidentifying categories and protect small cells. Test metrics include MAE, RMSE, fractions within ±0.10 and ±0.20 mm, and signed residual distributions overall and separately per category. Histogram bins have left-inclusive edges at −0.5, −0.2, −0.1, 0, 0.1, 0.2, 0.5 mm, with underflow and overflow included.

After EXIF orientation, RGB resizing to 96×96 and scaling to [0,1], a shared CNN encodes both views. Ordered concatenation feeds a scalar regressor trained with Adam and smooth L1 loss. Lowest validation MAE selects `best.pt`. The restored model and a training-median baseline are evaluated on held-out pairs in `metrics.json`. Errors are output minus reference; agreement limits are bias ±1.96 sample SD (undefined for one pair). Threshold fields are fractions, not acceptance criteria. Metrics weight pairs equally and do not correct for correlated eyes. Do not tune on test results. Independent site/device evaluation and patient-cluster uncertainty analysis remain necessary.
