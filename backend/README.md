# Paired eye research API

Each application outcome includes an English `message` and aggregate `image_quality` (unsupported takes precedence over poor, then acceptable), alongside per-view fields.

From `backend/` with Python 3.12:

```sh
python -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
export ESTIMATE_TOKEN="$(python -c 'import secrets; print(secrets.token_urlsafe(32))')"
uvicorn main:app --host 127.0.0.1 --port 8743 --no-access-log --limit-concurrency 4
```

```sh
curl -H "Authorization: Bearer $ESTIMATE_TOKEN" -F eye=left \
  -F front=@front.jpg -F side=@side.jpg http://127.0.0.1:8743/v1/estimate
pip install pytest httpx2
python -m pytest
```

No model is bundled. Set `ESTIMATE_MODEL` to a trusted importable Python module with synchronous thread-safe `predict(eye, front, side)` taking a string and two full-resolution EXIF-corrected RGB uint8 HWC arrays. Return a dict with positive finite `acd_mm` (Python float), `model_version` (1–96 ASCII letters, digits or `._+-`) and optional `confidence` (0–1) only with `calibrated=True` and independently validated calibration. The service cannot establish calibration itself. Plugins must never log, save or transmit inputs.

`success` returns those three fields (absent confidence becomes null). Other outcomes null them: `model_unavailable` for missing or unimportable plugins, `inference_failure` for prediction exceptions or invalid results, `unsupported_input` or `poor_quality` for failed screening. All report `eye`, `front_quality` and `side_quality` (`acceptable`, `poor`, `unsupported`), `front_reason` and `side_reason` (nullable codes), and a research disclaimer.

Use only consented research data. Missing server token disables access (503); wrong credentials return 401. This shared token is a development control, not individual authorization. Use TLS, short-lived credentials at an authenticated gateway, rate and concurrency limits and disabled body/header logging before network use. Never bake tokens into clients. Disable proxy disk buffering, tracing of sensitive payloads, core dumps and unencrypted swap. The service parses uploads in memory, closes them after processing, sets no-store and does not persist images or identifiers. Memory is not securely erased. Audit any model plugin separately.

Send exactly `eye` (`left` or `right`) and two upright, single-eye close-ups of the same eye as static JPEG or PNG with matching MIME types. Limit 8 MiB each, 12 MP, 6000 px longest edge; allow 16 KiB total form overhead. Malformed requests use HTTP 4xx. Read `status` for application outcomes, not just HTTP 200.

Pillow applies EXIF orientation before OpenCV screening. Checks include minimum size, exposure, contrast, clipped pixels, sharpness, one centered Haar eye detection, mirrored/rotated near-duplicate crop correlation and a dark-region offset heuristic for obvious view swaps. OpenCV 4 is required for the Haar API. These are unvalidated heuristics: especially oblique views, reflections, glasses, unusual illumination and gaze can cause errors. The service cannot establish identity, laterality, exact camera angle, correct pairing or clinical suitability. `acceptable` only means these checks passed. Not for diagnosis or treatment.
