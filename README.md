# Smart Rehab, milestone 1 (NOT yet compiled, run or tested)

## Architecture
Android (Kotlin, Compose) -> Firebase Auth + Firestore (offline queue) <- React web dashboard

## Setup
1. Firebase console: create a project, enable Email/Password auth and Firestore. Publish `firebase/firestore.rules`.
2. Add Android app `com.smartrehab`; put `google-services.json` in `android/app/`.
3. Add a web app; copy its config into `web/src/firebaseConfig.json`.
4. In Authentication create one physio and one patient. In Firestore create:
   - `users/{physioUid}`: role="physio"
   - `users/{patientUid}`: role="patient", physioId={physioUid}, patientCode="P001"
5. Web (Node 20+): `cd web && npm install && npm run dev`. Save a prescription for the patient UID.
6. Android: open `android/` in Android Studio (JDK 17, Gradle 8.9; no wrapper included). Run on a real phone.
   Unit tests: right-click `MotionTest` > Run.

Raw CSV: `Android/data/com.smartrehab/files/` (sensor codes: 1 accelerometer, 4 gyroscope, 15 game rotation vector).

## Limitations
- The angle is the change in the phone's long-axis direction from rest. Shoulder or trunk movement adds to it.
- Strap placement, soft tissue movement and sensor drift cause error. Recalibrate every session.
- Thresholds (start 20°, rest 15°, minimum 30°, 0.8 s) are untuned starting values.
- Not validated against a goniometer or motion capture. Not for clinical decisions.
- Obtain ethics, consent and data-protection review before using real patient data.

## Done (untested)
Login, side selection, calibration, three sensors, filtering, live angle graph, rep detection, CSV, prescription, session sync, session table.

## Pending
Registration and patient management, Room, pitch/roll/yaw, other exercises and placements, two-phone mode, illustrations,
games, progress charts, adherence, PDF/CSV reports, live monitoring, Tailwind, backups, device and security testing.

## Get the APK and EXE (no Android Studio needed)
1. Create a GitHub repository and upload everything here, including the `.github` folder.
2. Actions tab > Build apps > Run workflow. Download `SmartRehab-apk` and `SmartRehab-exe`.
3. PC: run the EXE and allow it on private networks. Phone: install the APK, on the same Wi-Fi.
4. Calibrate, type the PC address, tap Control PC games, then pick a game.
Without `android/app/google-services.json` the APK is a controller only (no login or session saving).
The link is unencrypted and unauthenticated: use it only on a trusted home network.
The games take their own max angle; set it to the prescribed limit or lower. Balance game not yet built.
