# ТЕХНАРЬ — Android project

Offline-first personal technical assistant for Android.

## Target

- Device: Nothing Phone 3a (ARM64), Android 16+
- Application ID: `ru.tekhnar.app`
- Kotlin, Jetpack Compose, Room, Android Storage Access Framework
- Stage 1 includes local projects/work log and JSON export. Push-to-talk, ASR/VAD, TTS, OCR and engineering modules are not implemented yet.

## Stage 1 source

`TEKHNAR-stage1-source.zip` is present in the repository root. The Android CI workflow extracts it into the workspace before building.

## Build

The workflow `.github/workflows/android-build.yml` runs unit tests and assembles the debug APK on every push to `main`. After a successful run, open **Actions → Android CI → Artifacts → TEKHNAR-debug-apk**.

A successful APK build is not claimed until the workflow completes successfully.

## CI maintenance

The Android SDK setup uses current command-line tools and installs platform-tools, Android API 36, and Build Tools 36.0.0 explicitly.
