# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Single-module Android app (`:app`, package `com.tttt.app`) in Kotlin + Jetpack Compose: voice notes with on-device transcription (product spec: `docs/spec/voice-notes-v1.md`, glossary: `CONTEXT.md`). It is developed in Claude Code cloud sessions with no device or emulator attached, so verification means compiling, running unit tests and lint. Builds and releases happen on GitHub Actions. The owner tests on a Pixel 3 XL running Android 12 (API 31), so `minSdk` must stay ≤ 31.

## Environment setup

`scripts/setup-android-env.sh` installs the Android SDK (default `/opt/android-sdk`, or `$ANDROID_HOME` if set) and writes `local.properties`. It is idempotent, and both CI workflows run it, so **when you change `compileSdk`, update `SDK_PACKAGES` in this script to match**. The cloud environment (`tttt`) runs this script as its setup script. The SDK download needs network access to `dl.google.com`.

Speech recognition uses [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx). Its AAR and the Silero VAD model (`silero_vad.onnx`, packed as an APK asset) are not in git and not on Maven: Gradle tasks in `app/build.gradle.kts` (`downloadSherpaOnnxAar`, `downloadVadModel`) download them from GitHub Releases into `app/build/downloads/` and check a pinned SHA-256. The build therefore needs access to `github.com` (JitPack is unreachable from the cloud container). To upgrade sherpa-onnx, change `sherpaOnnxVersion` and its SHA-256 there.

Maven Central sometimes answers with HTTP 429 from the cloud container. If dependency resolution fails that way, rerun the command; it is not a build-config problem.

## Commands

```bash
./gradlew assembleDebug                 # debug APK -> app/build/outputs/apk/debug/
./gradlew testDebugUnitTest             # JVM unit tests
./gradlew testDebugUnitTest --tests 'com.tttt.app.ui.notes.NotesViewModelTest.downloadClickStartsDownload'
./gradlew lintDebug                     # report in app/build/reports/
./gradlew assembleRelease               # R8-minified; signed only if keystore env vars are set
```

## Build configuration

- Toolchain: AGP 9.x with Gradle 9.x via the wrapper. Kotlin support is built into AGP 9, so do **not** apply `org.jetbrains.kotlin.android`; only the Compose compiler plugin is applied. All versions live in `gradle/libs.versions.toml`.
- Room uses KSP (`com.google.devtools.ksp`), which works with AGP 9's built-in Kotlin. The Room schema is exported to `app/schemas/`; commit it when the database changes.
- Only the `arm64-v8a` (the owner's phone) and `x86_64` (emulator) ABIs are packaged, to keep sherpa-onnx's native libraries out of the APK for other ABIs.
- `app/proguard-rules.pro` keeps all `com.k2fsa.sherpa.onnx` classes: its native code reads and creates them through JNI by name, so R8 must not rename them.
- `compileSdk` uses the AGP 9 minor-API DSL (`release(37) { minorApiLevel = 2 }`) because current AndroidX/Compose versions require API 37.1 or later. `targetSdk` is set separately.
- Versioning and signing come from environment variables in `app/build.gradle.kts`, not from hardcoded values:
  - `VERSION_NAME` (a leading `v` is stripped, so a tag name can be passed directly) and `VERSION_CODE`. Without them the defaults are `0.1.0-dev` and `1`.
  - `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`. Without these, the release build is unsigned.

## Code style and architecture

The owner wants code that a person can read easily and that follows standard Android best practices. Write Kotlin, not Java, including build scripts (`*.gradle.kts`).

The code follows the official Android app architecture guidance: one package per feature under `ui/`.
- `ui/<feature>/<Feature>ViewModel.kt`: an immutable `<Feature>UiState` data class, exposed as a `StateFlow` by a `ViewModel` with `on<Event>()` methods. It has no Android UI types, so it can be unit-tested on the JVM. Tests go in `app/src/test/.../ui/<feature>/`.
- `ui/<feature>/<Feature>Screen.kt` has two composables:
  - `<Feature>Route` gets the ViewModel and collects its state with `collectAsStateWithLifecycle`.
  - `<Feature>Screen` is stateless: it takes `uiState` and event lambdas, and has a `@Preview`.
- `ui/theme/Theme.kt` holds `TtttTheme`, which uses Material 3 with dynamic color on Android 12+.
- User-visible text goes in `res/values/strings.xml`. Counts use `<plurals>`, and Kotlin code never hardcodes UI text.
- Things the screen owns rather than the ViewModel, like the note's `MediaPlayer` (`NotePlayer`), live in a `remember…` composable that releases them with the screen.
- Navigation uses navigation-compose with type-safe `@Serializable` destinations, all in `ui/app/TtttApp.kt`.
- Keep it as simple as the feature allows. Don't add DI frameworks until a feature actually needs them.

Beyond `ui/`:
- `AppContainer` (created by `TtttApplication`) builds the long-lived objects by hand; ViewModel factories take them from there.
- `data/note/`: the `Note` Room entity, `NoteDao`, and `NoteRepository`, the only way to read and write notes and their recordings.
- `data/model/`: the speech recognition model. `AsrModel` holds everything model-specific (link, SHA-256, recognizer config). `ModelManager` exposes `ModelState` and starts `ModelDownloadWorker` (WorkManager), which downloads, verifies and extracts it into `noBackupFilesDir`.
- `data/settings/`: `AppSettings` on DataStore.
- `transcription/`: `Transcriber` (sherpa-onnx `OfflineRecognizer`) and `PhraseDetector` (Silero VAD), which cut audio into phrases and transcribe them. Their sherpa-onnx parts need the native libraries, so they aren't unit-tested; the pure logic around them is. `TranscriptionWorker` is the one shared model (sequential, paused by `DevicePressureGate` when hot or low on memory; a recording's phrases wait for at most one background phrase); `transcribeWholeRecording` runs VAD + model over any `PcmSource` (the raw PCM file, or the m4a via `M4aPcmSource`). `BackgroundTranscription` transcribes whole notes: the ones that waited for the model, once it's ready, and "Retry" from the note screen. Its requests run one after another in `BackgroundTranscriptionWorker` (WorkManager), so they survive the app being closed.
- `recording/`: `Recorder` (app-wide, in `AppContainer`) records a note: `AndroidMicrophone` → `RecordingSession` → raw PCM file + live AAC m4a (`M4aRecordingStorage`) + phrase detector → live transcript. The PCM file is what makes a recording survive the process being killed; `RecordingRecovery` finishes such recordings at app start. `RecordingService` is the microphone foreground service with the ongoing notification. Android-heavy classes are thin; the logic is tested with fakes.
- Tests use hand-written fakes (`app/src/test/.../testing/`), not mocking libraries.

## Workflow

1. Work on a feature branch. Before every push, verify locally: `./gradlew assembleDebug testDebugUnitTest lintDebug`. All of it must pass, and lint must report no issues.
2. Push the feature branch and open a PR into `main`. CI runs on the PR.
3. When CI is green, merge into `main`.
4. To release, run `release.yml` on `main` with a `version` input.

## CI / Release (`.github/workflows/`)

- `ci.yml`: runs on PRs into `main`, on pushes to `main`, and on manual runs. It builds, tests and lints, then uploads the debug APK and the reports as artifacts.
- `release.yml`: pushing a tag `vX.Y.Z`, or running the workflow manually with a `version` input (which creates the tag), creates a GitHub Release with `tttt-vX.Y.Z-debug.apk` attached. It also attaches `tttt-vX.Y.Z.apk` (signed release) when the repository secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD` are set. `VERSION_CODE` is the workflow run number. Cloud sessions can't push tags (the git proxy returns 403), so to release from a session, start this workflow with the GitHub MCP `actions_run_trigger` on `main`.
