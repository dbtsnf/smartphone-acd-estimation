import math
import os
import re
import secrets
from importlib import import_module

from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse
from starlette.concurrency import run_in_threadpool
from starlette.datastructures import UploadFile
from starlette.formparsers import MultiPartParser

import vision

app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None)
FILE_LIMIT = 8 * 1024**2
BODY_LIMIT = 2 * FILE_LIMIT + 16384
MESSAGES = {
    "unsupported_input": "Provide supported front and side views of one eye",
    "poor_quality": "Retake the poor-quality view before estimating ACD",
    "model_unavailable": "ACD estimation is not yet available",
    "inference_failure": "ACD estimation failed",
    "success": "Research ACD estimate available",
}


class MemoryParser(MultiPartParser):
    spool_max_size = BODY_LIMIT + 1


def reply(body, code=200):
    return JSONResponse(body, code, headers={"Cache-Control": "no-store"})


@app.post("/v1/estimate")
async def estimate(request: Request):
    token = os.getenv("ESTIMATE_TOKEN")
    if not token:
        return reply({"detail": "Access not configured"}, 503)
    if not secrets.compare_digest(request.headers.get("authorization", "").encode(),
                                  f"Bearer {token}".encode()):
        return reply({"detail": "Unauthorized"}, 401)
    if request.headers.get("sec-fetch-site") not in (None, "same-origin", "none"):
        return reply({"detail": "Forbidden"}, 403)
    if request.headers.get("content-type", "").split(";")[0] != "multipart/form-data":
        return reply({"detail": "Expected multipart form"}, 415)

    async def bounded():
        total = 0
        async for chunk in request.stream():
            total += len(chunk)
            if total > BODY_LIMIT:
                raise OverflowError
            yield chunk

    try:
        form = await MemoryParser(request.headers, bounded(), max_files=2,
                                  max_fields=1, max_part_size=128).parse()
    except OverflowError:
        return reply({"detail": "Request too large"}, 413)
    except Exception:
        return reply({"detail": "Invalid multipart form"}, 400)
    try:
        eye = form.get("eye")
        files = [form.get(key) for key in ("front", "side")]
        if (eye not in ("left", "right") or len(form.multi_items()) != 3
                or not all(isinstance(f, UploadFile) for f in files)):
            return reply({"detail": "Expected eye (left/right), front and side"}, 422)
        if any(f.size > FILE_LIMIT for f in files):
            return reply({"detail": "Image too large"}, 413)
        inputs = [(await f.read(), f.content_type) for f in files]
        return await run_in_threadpool(process, eye, inputs)
    finally:
        await form.close()


def process(eye, inputs):
    images = [vision.decode(*item) for item in inputs]
    front, side = map(vision.assess, images)
    if front[0] == side[0] == "acceptable":
        if vision.duplicate(front[2], side[2]):
            side = "unsupported", "duplicate", None
        elif vision.reversed_views(front[2], side[2]):
            side = "unsupported", "wrong_view", None

    def result(status, acd_mm=None, confidence=None, model_version=None):
        quality = {"unsupported_input": "unsupported", "poor_quality": "poor"}
        return reply(dict(status=status, eye=eye, front_quality=front[0], side_quality=side[0],
                          image_quality=quality.get(status, "acceptable"), message=MESSAGES[status],
                          front_reason=front[1], side_reason=side[1], acd_mm=acd_mm,
                          confidence=confidence, model_version=model_version,
                          disclaimer="Research only. Not for clinical use."))

    if "unsupported" in (front[0], side[0]):
        return result("unsupported_input")
    if "poor" in (front[0], side[0]):
        return result("poor_quality")
    try:
        predict = import_module(os.environ["ESTIMATE_MODEL"]).predict
    except Exception:
        return result("model_unavailable")
    try:
        output = predict(eye, *images)
        depth = output["acd_mm"]
        version = output["model_version"]
        confidence = output.get("confidence")
        if (type(depth) not in (float, int) or not math.isfinite(depth) or depth <= 0
                or not re.fullmatch(r"[a-zA-Z0-9._+-]{1,96}", version)):
            return result("inference_failure")
        if confidence is not None and (
                type(confidence) not in (float, int) or not 0 <= confidence <= 1
                or output.get("calibrated") is not True):
            return result("inference_failure")
        return result("success", depth, confidence, version)
    except Exception:
        return result("inference_failure")
