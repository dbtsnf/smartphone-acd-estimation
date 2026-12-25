from io import BytesIO

import cv2
import numpy as np
from PIL import Image, ImageOps


def decode(data, mime):
    try:
        with Image.open(BytesIO(data), formats=["JPEG", "PNG"]) as image:
            if (image.get_format_mimetype() != mime or image.width * image.height > 12_000_000
                    or max(image.size) > 6000 or getattr(image, "is_animated", False)):
                return None
            return np.array(ImageOps.exif_transpose(image).convert("RGB"))
    except (ValueError, OSError, SyntaxError, Image.DecompressionBombError):
        return None


def detect(gray):
    cascade = cv2.CascadeClassifier(cv2.data.haarcascades + "haarcascade_eye.xml")
    minimum = max(24, min(gray.shape) // 5)
    return cascade.detectMultiScale(cv2.equalizeHist(gray), 1.08, 5,
                                    minSize=(minimum, minimum))


def assess(rgb):
    if rgb is None:
        return "unsupported", "invalid_image", None
    h, w = rgb.shape[:2]
    gray = cv2.cvtColor(rgb, cv2.COLOR_RGB2GRAY)
    if max(w, h) > 800:
        size = tuple(max(1, round(n * 800 / max(w, h))) for n in (w, h))
        gray = cv2.resize(gray, size, interpolation=cv2.INTER_AREA)
    if min(w, h) < 200:
        return "poor", "low_resolution", None
    if (not 45 <= gray.mean() <= 215 or gray.std() < 18
            or np.mean((gray < 6) | (gray > 249)) > .35):
        return "poor", "exposure", None
    if cv2.Laplacian(gray, cv2.CV_64F).var() < 45:
        return "poor", "blur", None
    eyes = detect(gray)
    if len(eyes) != 1:
        return "unsupported", "multiple_eyes" if len(eyes) else "eye_not_found", None
    x, y, width, height = eyes[0]
    h, w = gray.shape
    if abs(x + width / 2 - w / 2) > .32 * w or abs(y + height / 2 - h / 2) > .32 * h:
        return "poor", "off_center", None
    crop = gray[y:y + height, x:x + width]
    if cv2.Laplacian(crop, cv2.CV_64F).var() < 55:
        return "poor", "blur", None
    return "acceptable", None, cv2.resize(crop, (96, 96))


def duplicate(first, second):
    for candidate in (second, cv2.flip(second, 1)):
        for _ in range(4):
            if cv2.matchTemplate(first, candidate, cv2.TM_CCOEFF_NORMED).item() > .94:
                return True
            candidate = cv2.rotate(candidate, cv2.ROTATE_90_CLOCKWISE)
    return False


def reversed_views(front, side):
    # A distinctly eccentric dark region in only the front crop suggests a swap.
    def offset(crop):
        region = cv2.GaussianBlur(crop[24:72, 8:88], (15, 15), 0)
        if region.std() < 10:
            return None
        mask = (region < np.percentile(region, 15)).astype(np.uint8)
        _, _, stats, centers = cv2.connectedComponentsWithStats(mask)
        best = 1 + np.argmax(stats[1:, 4]) if len(stats) > 1 else None
        if best and stats[best, 4] > 300:
            return abs(centers[best, 0] - 40)
        return None

    a, b = offset(front), offset(side)
    return a is not None and b is not None and a > 21 and b < 8
