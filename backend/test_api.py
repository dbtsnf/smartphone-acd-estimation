from io import BytesIO

import numpy as np
import pytest
from fastapi.testclient import TestClient
from PIL import Image

import main
import vision

client = TestClient(main.app)


def photo(seed):
    out = BytesIO()
    pixels = np.random.default_rng(seed).integers(20, 230, (300, 400), dtype=np.uint8)
    Image.fromarray(pixels).save(out, "JPEG", exif=Image.Exif())
    return out.getvalue()


a, b = photo(1), photo(2)


def send(front=a, side=b, eye="left", token="test"):
    return client.post("/v1/estimate", headers={"Authorization": "Bearer " + token},
                       data={"eye": eye}, files={"front": ("a.jpg", front, "image/jpeg"),
                                                "side": ("b.jpg", side, "image/jpeg")})


@pytest.fixture(autouse=True)
def setup(monkeypatch):
    monkeypatch.setenv("ESTIMATE_TOKEN", "test")
    monkeypatch.delenv("ESTIMATE_MODEL", raising=False)


def test_guard(monkeypatch):
    assert send(token="wrong").status_code == 401
    assert send(eye="both").status_code == 422
    assert send(b"x" * (main.FILE_LIMIT + 1)).status_code == 413
    monkeypatch.delenv("ESTIMATE_TOKEN")
    assert send().status_code == 503


def test_validation():
    assert send(b"invalid").json()["front_quality"] == "unsupported"
    assert send().json()["status"] == "unsupported_input"
    assert vision.assess(np.zeros((400, 400, 3), np.uint8))[0] == "poor"


def test_pair(monkeypatch):
    monkeypatch.setattr(vision, "detect", lambda _: [(100, 50, 200, 200)])
    assert send(a, a).json()["status"] == "unsupported_input"
    body = send().json()
    assert body["status"] == "model_unavailable"
    assert body["image_quality"] == "acceptable"
    assert body["message"] == "ACD estimation is not yet available"
    assert send().headers["cache-control"] == "no-store"


def test_exif():
    out = BytesIO()
    exif = Image.Exif()
    exif[274] = 6
    Image.new("RGB", (240, 320)).save(out, "JPEG", exif=exif)
    assert vision.decode(out.getvalue(), "image/jpeg").shape == (240, 320, 3)
    assert vision.decode(out.getvalue(), "image/png") is None


def test_view_swap():
    def crop(x):
        gray = np.full((96, 96), 200, np.uint8)
        gray[35:61, x-11:x+11] = 15
        return gray

    assert vision.reversed_views(crop(22), crop(48))
    assert not vision.reversed_views(crop(48), crop(22))


def test_poor(monkeypatch):
    monkeypatch.setattr(vision, "detect", lambda _: [(100, 50, 200, 200)])
    out = BytesIO()
    Image.new("RGB", (300, 400)).save(out, "JPEG")
    body = send(out.getvalue()).json()
    assert body["status"] == "poor_quality"
    assert body["image_quality"] == "poor"
    assert body["front_reason"] == "exposure"


def test_plugin(monkeypatch):
    monkeypatch.setattr(vision, "detect", lambda _: [(100, 50, 200, 200)])
    monkeypatch.setenv("ESTIMATE_MODEL", "vision")
    output = dict(acd_mm=3.0, model_version="test", private="hidden")
    monkeypatch.setattr(vision, "predict", lambda *args: output, raising=False)
    body = send().json()
    assert body["status"] == "success" and body["acd_mm"] == 3
    assert body["confidence"] is None and "private" not in body
    output.update(confidence=.8)
    assert send().json()["status"] == "inference_failure"
    output.update(calibrated=True)
    assert send().json()["confidence"] == .8
    output.update(acd_mm=float("nan"))
    assert send().json()["acd_mm"] is None
