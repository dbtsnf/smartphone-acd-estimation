"""Exercise Java serialization -> FastAPI -> Java parsing without an emulator.

Run in the backend test environment with JDK 17 and an org.json jar:
python check_wire.py /path/to/json-20250517.jar
"""
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile

from fastapi.testclient import TestClient
from PIL import Image

ROOT = Path(__file__).resolve().parent
sys.path.insert(0, str(ROOT / "backend"))
from main import app

SOURCE = ROOT / "android/app/src/main/java/org/acd/study"
BRIDGE = """
package org.acd.study;
import java.nio.file.*;
import org.json.JSONObject;
class Bridge {
    public static void main(String[] args) throws Exception {
        if (args.length == 1) {
            byte[] bytes = Files.readAllBytes(Path.of(args[0]));
            Service.multipart(System.out, "wire", "right", bytes, bytes);
        } else {
            Report report = new Report(new JSONObject(new String(System.in.readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8)), "right");
            if (report.status != R.string.poor_quality
                || !"exposure".equals(report.data.optString("front_reason"))
                || !"exposure".equals(report.data.optString("side_reason"))
                || report.data.has("acd_mm")
                || report.data.has("confidence") || report.data.has("model_version"))
                throw new AssertionError("Expected rejection without a measurement");
        }
    }
}
"""


def check(jar):
    os.environ["ESTIMATE_TOKEN"] = "wire-test-only"
    os.environ.pop("ESTIMATE_MODEL", None)
    with tempfile.TemporaryDirectory() as directory:
        tmp = Path(directory)
        # Resource numbers only; real XML is checked separately by check_resources.py.
        report = SOURCE / "Report.java"
        names = sorted(set(re.findall(r"R\.string\.(\w+)", report.read_text())))
        fields = "".join(f"static final int {name}={i};" for i, name in enumerate(names))
        bridge = tmp / "Bridge.java"
        bridge.write_text(BRIDGE + "class R { static class string {" + fields + "}}")
        subprocess.run(["javac", "-cp", jar, "-d", tmp, SOURCE / "Service.java",
                        report, bridge], check=True)
        run = ["java", "-cp", os.pathsep.join([directory, jar]), "org.acd.study.Bridge"]
        image = tmp / "dark.jpg"
        Image.new("RGB", (320, 320)).save(image)
        body = subprocess.check_output([*run, image])
        with TestClient(app) as client:
            response = client.post("/v1/estimate", content=body, headers={
                "Authorization": "Bearer wire-test-only",
                "Content-Type": "multipart/form-data; boundary=wire",
            })
        response.raise_for_status()
        subprocess.run(run, input=response.content, check=True)
        print("Java ↔ FastAPI low-light rejection passed")


if __name__ == "__main__":
    check(sys.argv[1])
