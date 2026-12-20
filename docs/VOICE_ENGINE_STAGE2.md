# ТЕХНАРЬ 1.1 — Voice Engine

## Implemented in this stage

- Push-to-Talk entry point available from every app page.
- Microphone capture uses Android AudioRecord, mono PCM16 at 16 kHz.
- Recording is bounded to 45 seconds and starts only after microphone permission is granted.
- A lightweight energy-based silence trimmer removes leading and trailing quiet frames.
- Russian offline ASR uses sherpa-onnx OfflineRecognizer and the small Zipformer transducer model.
- The model is downloaded once from the official sherpa-onnx ASR model release and unpacked into app-private storage.
- Android TextToSpeech is used for spoken replies when a Russian system voice is installed.

## First-run requirements

The first model installation requires an internet connection and sufficient free storage. After installation, speech recognition runs locally. The model is not embedded in the APK.

## Limitations in 1.1

- Recording ends when the user releases the Push-to-Talk surface; continuous background listening is not used.
- Silence trimming is an energy-based preprocessor, not the neural Silero VAD model.
- Bluetooth headset button/media-key integration is not included in this initial voice slice.
- TTS voice availability depends on the Russian voice data installed in Android.

## Model

sherpa-onnx-small-zipformer-ru-2024-09-18, documented by the sherpa-onnx project. Model files are stored under the application's private files/models directory.
