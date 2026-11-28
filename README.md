# tttt

An Android app for voice notes with **on-device transcription**. Tap record, speak, and the text appears phrase by phrase while you talk. Audio never leaves the phone.

It is built for mixed-language speech: Ukrainian and Russian switching mid-sentence, with the odd English word. One multilingual model handles all of it, so you don't pick a language up front.

This is a personal project, built for and tested on a Pixel 3 XL (Android 12).

<p align="center">
  <img src="docs/screenshots/recording.png" alt="Recording screen: timer, scrolling waveform with a playhead, and an overview strip of the whole recording" width="280">
</p>

## Features

- **Record** with a live waveform, a timer and the transcribed phrases appearing as you speak. Recording keeps going with the screen off.
- **Transcription on the phone.** Speech is cut into phrases at pauses (at most 20 s each) and each phrase is transcribed right away. Anything still queued when you stop finishes in the background.
- **Notes list** with date, duration and the start of the text.
- **Note screen:** play the recording, read the text, fix it by hand, delete the note.
- **Works without the model.** The speech model (~98 MB) is downloaded once on first launch. Until then you can still record; those notes are transcribed automatically once the model arrives.
- **Recording comes first.** If the app is killed mid-recording, the note is recovered on the next launch. A phone call stops and saves the recording. When the phone is hot or low on memory, transcription pauses but recording continues.

## How it works

| Part | What it uses |
|---|---|
| Speech recognition | [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) with NVIDIA's Multilingual FastConformer (CTC, int8), covering Ukrainian, Russian, English and seven more languages |
| Phrase detection | Silero VAD (bundled in the APK) |
| Audio | `AudioRecord` at 16 kHz mono; raw PCM on disk for crash safety, AAC `.m4a` for storage |
| Storage | Room for notes, app-internal storage for audio and the model |
| Background work | A microphone foreground service while recording, WorkManager for the model download and background transcription |
| UI | Kotlin, Jetpack Compose, Material 3 |

More detail:
- [`docs/spec/voice-notes-v1.md`](docs/spec/voice-notes-v1.md): the v1 product spec.
- [`CONTEXT.md`](CONTEXT.md): the domain glossary (in Russian).
- [`docs/research/`](docs/research/): how the speech engine and model were chosen.

## Install

Download the APK from the [latest release](https://github.com/mishazawa/tttt/releases/latest) and install it. Requires Android 8.0 (API 26) or newer on an arm64 device. On first launch, allow the app to download the speech model, or skip and do it later from the banner in the notes list.

## Build

The build needs JDK 17+, the Android SDK and network access to `github.com`: Gradle downloads the sherpa-onnx AAR and the VAD model from GitHub Releases and checks their SHA-256.

```bash
scripts/setup-android-env.sh            # installs the Android SDK and writes local.properties
./gradlew assembleDebug                 # debug APK -> app/build/outputs/apk/debug/
./gradlew testDebugUnitTest lintDebug   # unit tests and lint
```

CI (`.github/workflows/ci.yml`) builds, tests and lints every PR. Releases are published by `.github/workflows/release.yml`. See [`CLAUDE.md`](CLAUDE.md) for the build setup and code conventions.

## License

The app's code is licensed under [GPL-3.0](LICENSE).

The speech model is not part of this repository. The app downloads it from the sherpa-onnx releases. The model is NVIDIA's [`stt_multilingual_fastconformer_hybrid_large_pc`](https://catalog.ngc.nvidia.com/orgs/nvidia/teams/nemo/models/stt_multilingual_fastconformer_hybrid_large_pc), covered by the NGC Terms of Use. sherpa-onnx is licensed under Apache-2.0.
