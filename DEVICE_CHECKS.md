# Android acceptance protocol — pending hardware verification

Use a private test endpoint, a test credential and nonparticipant targets first. No personal data in screenshots, logs, issue reports or test fixtures. Do not photograph people without appropriate authorization and consent. Test the camera with an artificial eye target; an image rejected by server heuristics is not evidence of a camera fault.

Record app commit, OS, device/lens, locale, screen size, network, pass/fail and observed behavior for each run. Include a budget Android phone, a recent phone and an emulator without a flash. A JVM test or a successful APK build cannot sign off this list.

| Exercise | Expected observation |
|---|---|
| Switch English → Tamil → English, relaunch, increase font size, use TalkBack | Readable Tamil glyphs and controls; no clipped instructions or inaccessible consent actions |
| Decline consent in both entry paths | No camera, picker, image creation or network request |
| Deny camera once, permanently deny it, then grant in system settings | Clear recovery path, no crash; picker remains usable without broad storage access |
| Select left, acquire front, cancel side, change eyes | No submission with one photo; right starts empty; previous images never carried across |
| Use a dark target, bright white target, then out-of-focus and sharply textured targets | Guidance changes; automatic shutter waits for stable acceptable frames; retake replaces only the requested view |
| Test optional illumination facing a wall only; immediately background app and leave camera | No automatic sustained light; light extinguishes; unsupported control unavailable |
| Choose corrupt data, low resolution, rotated EXIF, exact duplicates and two front views | Unsupported/poor captures rejected or flagged for retake; record missed detections separately. Check upright rendering after EXIF normalization |
| Decline upload, then explicitly send a new pair to the approved HTTPS endpoint | No request on decline; one authenticated multipart request on submission, correct laterality and view ordering; inspect only field names and counts |
| Try offline, invalid token, invalid certificate, redirect and timeout | No fallback to HTTP or other host, no invented values, recoverable message |
| On approved samples, check non-eye, off-center eye, valid oblique and true profile | Record per-view false acceptance/rejection; check quality explanations. Do not assume profile support from frontal eye detection |
| Accepted pair with default server | `model_unavailable`, no depth or confidence; disclaimer visible in results |
| Delete history, abandon session, restart after process death | Verify private cache cleanup and absence of retained images in history, backups, server storage and logs; original gallery sources remain unchanged |

Before a field pilot, investigate every failed item. Separately validate the quality gates against blinded expert annotations across devices, lighting, pigmentation and view angles; quantify both missed unsuitable pairs and rejected usable pairs. Do not tune thresholds on the final clinical test cohort.
