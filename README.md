# ТЕХНАРЬ — Android project

Offline-first personal technical assistant for Android.

## Target

- Device: Nothing Phone 3a (ARM64), Android 16+
- Application ID: `ru.tekhnar.app`
- Kotlin, Jetpack Compose, Room, Android Storage Access Framework
- Stage 1 includes local projects/work log and JSON export. Push-to-talk, ASR/VAD, TTS, OCR and engineering modules are not implemented yet.

## Add Stage 1 source

Upload the file `TEKHNAR-stage1-source.zip` from the supplied source package to the repository root using **Add file → Upload files**. Keep the filename unchanged and commit it to `main`. The Android CI workflow extracts the archive and builds the project.

## Build

The workflow `.github/workflows/android-build.yml` runs unit tests and assembles the debug APK on every push to `main`. After a successful run, open **Actions → Android CI → Artifacts → TEKHNAR-debug-apk**.

A successful APK build is not claimed until the workflow completes successfully.
