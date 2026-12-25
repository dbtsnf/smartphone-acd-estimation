# ACD study • Android research prototype

Research prototype only. Not intended to diagnose or exclude glaucoma. Consult an ophthalmologist for clinical evaluation.

This project collects two anterior eye views for one eye at a time and checks image suitability. **No trained model is bundled.** With the stock server, a pair that passes the checks returns `model_unavailable` with null depth, confidence and version. This is the expected successful integration path, not a measurement.

## Offline testing (1.1)

No server or credentials required. In airplane mode start an exam or choose two locally stored photos. Consent, select one eye, and add front and side views. Check the previews yourself. Replace low-light, blurry, undersized or identical images. Tap **Finish offline check** when both views pass. The app releases the images and optionally saves only the eye, offline completion status and timestamp in History. Repeat for the other eye. These checks cannot verify anatomy, laterality or angle and never estimate ACD. Only choose the separate online upload option if an approved study server is available.

## Run locally

1. Use JDK 17, Android Studio with Android SDK Platform 36, Build Tools 35.0.0 and platform tools. Review the SDK licenses in SDK Manager. Open `android/` as the Gradle project or set `ANDROID_HOME` to the SDK directory. Use an Android 8.0+ device with a rear camera.
2. Build and install a debug APK:

   ```sh
   cd android
   ./gradlew :app:testDebugUnitTest :app:assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

3. For server checks, follow the [backend instructions](backend/README.md). Use an institution-controlled test host with HTTPS and a trusted certificate matching its DNS name. Configure the full `https://<approved-host>/v1/estimate` endpoint and corresponding bearer credential in the app. Never enter a participant identifier as a token. A phone's `localhost` is not the developer workstation. Do not disable TLS checks.
4. Choose English or Tamil. Start a camera session or select existing photos. Obtain consent, select one eye and use a separate front and temporal side-angle photo of that eye. Prefer diffuse room light; keep the phone clear of the face, avoid direct glare and stop if uncomfortable. Confirm the view and eye manually. Retake rejected views. Only approve transfer after verifying the intended server. Start a new session for the other eye.

Use [device checks](DEVICE_CHECKS.md) before any pilot. Do not use participant images for routine software verification. Gallery originals remain under the owner's control; delete sensitive originals separately, including cloud backups. Use a locked research device, clear local history between participants and restrict endpoint access to study staff. A bearer secret is not per-participant access control. Clinical collection requires separate ethics, governance and security review.

## Design and limits

- `android/`: native Java and CameraX instead of Flutter to keep frame analysis, camera lifecycle and torch control in Android APIs without a platform bridge. The target is Android only. Local contrast and edge checks are proxies for exposure and focus.
- `backend/`: FastAPI and OpenCV. Image checks are heuristic, not validated. Real side views can be rejected, and a plausible pair may still have the wrong angle, orientation, eye or participant. Do not use an image-quality pass as evidence of anatomy or disease.
- `research/`: [offline baseline and evaluation](research/README.md). Training is deliberately separate from inference. No automatic learning from uploads. See [cohort evidence, approach comparison and collection plan](FEASIBILITY.md).

Before connecting any predictor, freeze the image pipeline and reference definition, validate on unseen patients and devices, and review rejection criteria and calibration. Record model and preprocessing versions together. A training checkpoint alone is not approval to enable measurement.
