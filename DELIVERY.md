# Implementation and verification record

Paths below use `app` for `android/app/src/main/java/org/acd/study`. JVM tests live under `android/app/src/test/java/org/acd/study`. No deployment, patient enrollment or model release was performed.

| Step | Files and outcome | Checks and outstanding evidence |
|---|---|---|
| 1. Discovery | Initial Git tree empty; no languages, dependencies, build, components or tests to preserve | `git ls-files` returned no files |
| 2. Project | `android/settings.gradle`, wrapper, `android/app/build.gradle`, manifest; `backend/` and `research/` Python requirements | Gradle configured; Android SDK Platform 36 and Build Tools 35.0.0 installed |
| 3. Screens | `app/MainActivity.java`, `StudyOptions.java`, `res/values*`: home, consent, eye choice, review, results, optional last 50 reports, erase history, Tamil and English | JVM selection/language logic and resource checks passed. Tamil rendering and touch flow still need device verification |
| 4. Acquisition | `app/CameraActivity.java`, `CameraPermission.java`, `Photo.java`: rear camera, tap focus, stable-frame shutter, optional timed torch, retry and picker | Permission and selection logic tested, not OS dialogs, optics or real capture |
| 5. Quality | `app/Quality.java`, `backend/vision.py`, `res/values*/reasons.xml`: local exposure and sharpness, server validation, per-view retake advice | Synthetic tests only. EXIF correction and view heuristics do not reliably detect arbitrary rotations or two distinct front images |
| 6. Service | `backend/main.py`, `test_api.py`: authenticated in-memory validation and versioned predictor contract | Backend tests passed; no production authentication or clinical model |
| 7. Connection | `app/Service.java`, `Report.java`, `check_wire.py`: explicit HTTPS send, multipart pair, status-specific parsing | Java → in-process FastAPI → Java dark-image rejection passed, including both reason codes and null measurements. Not a device TLS test |
| 8. Tests | `*Test.java`, `check_resources.py`, `backend/test_api.py`, `research/test_pipeline.py` | 10 JVM, 2 localization, 7 backend, 5 research tests passed. JVM compilation used Android API equivalents and generated resource constants; AAPT2 resource compilation passed separately |
| 9. APK | `README.md`, `DEVICE_CHECKS.md` | After SDK setup, `:app:assembleDebug :app:testDebugUnitTest` succeeded. APK v2 signature verified with apksigner. Physical device testing remains pending. |
| 10. Feasibility | `FEASIBILITY.md`, `research/{pipeline,splits}.py` and research README | Synthetic checkpoint, deterministic repeat, metrics and split tests passed. No suitable accessible paired dataset confirmed. No clinical training, accuracy metrics or calibrated uncertainty |

Run `python3 check_resources.py` from the root. For the wire check, use the backend test environment, JDK 17 and `python check_wire.py /path/to/json-20250517.jar` (the org.json test dependency). The remaining build and test instructions are in the root and component READMEs.
