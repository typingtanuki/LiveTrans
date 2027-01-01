# LiveTrans

LiveTrans is a local, on-device tool for live transcription and live translation in multilingual conversations. It supports many languages through downloadable language models. Download the models you need once; after that, speech recognition and translation run entirely offline. Audio and transcripts are never sent to a server; internet access is only used to download models.

Conversations can stay natural: there is no need to pause between turns or wait for a transcript before continuing. The one requirement is that speakers take turns and do not speak over one another; overlapping speech is not separated reliably. Speech is processed continuously in short windows, with translation queued as each transcript segment arrives. This also makes LiveTrans useful during presentations, where transcript and translation can stay mostly in sync with the slideshow. Actual translation latency depends on the device.

## Silence and language detection

Voice activity detection filters out non-speech audio windows; it does not stop or pause recording. A speech gap longer than five seconds clears the remembered language, so the next speech window starts a fresh language-detection run. Capture continues throughout the gap—the timer resets language context only, not the transcription session.

## Features

- Android microphone capture as mono 16 kHz audio, with Silero VAD filtering.
- Automatic language detection among installed language tags, followed by local tinyasr transcription.
- Optional live translation into a configured target language, shown beneath the original transcript.
- Alphabetically sorted per-language model entries and filtering in Settings; each language entry downloads its supporting package, and only one ASR model stays loaded at a time.
- Blue light/dark themes follow the system setting.
- Local SQLite transcript history, Android copy/share, forced language redetection, and two-minute in-memory audio for re-transcribing recent segments.

## Model notices

The pinned tinyasr code and model files are Apache-2.0. Upstream notes that training data is primarily YODAS v3 (CC BY 3.0) and the VAD component is Silero VAD (MIT). This app downloads model assets from the pinned [tinyasr revision](https://github.com/dkaraush/tinyasr/tree/c2e03f26442ab2e4b9e14c3919a85eede2f86d84); see its [license and attribution](https://github.com/dkaraush/tinyasr/tree/c2e03f26442ab2e4b9e14c3919a85eede2f86d84#license).

## Build and verify

Requirements: JDK 21, Android SDK platform 37, build-tools 37.0.0, NDK 30.0.16248370, Cargo, and Rust stable with `aarch64-linux-android` and `x86_64-linux-android` targets. Set `ANDROID_HOME` or `ANDROID_SDK_ROOT`.

```bash
cargo fmt --manifest-path native/tinyasr-jni/Cargo.toml -- --check
cargo clippy --manifest-path native/tinyasr-jni/Cargo.toml --locked --all-targets -- -D warnings
cargo test --manifest-path native/tinyasr-jni/Cargo.toml --locked
./gradlew --no-daemon :composeApp:testDebugUnitTest :composeApp:lintDebug detekt :composeApp:assembleDebug
```

The Gradle build packages native libraries for arm64-v8a and x86_64. The CI workflow runs the required Rust and Gradle gates. See the [build guide](docs/how-tos/build-and-verify.md) and [conversation-processing explanation](docs/explanations/conversation-processing.md).

## Pipeline status

`.github/workflows/ci.yml` runs the standard quality gates. The manual `.github/workflows/build-apk.yml` workflow invokes the versioned Metafac factory in `.metafac/apk-factory/` and uploads the verified debug APK.
