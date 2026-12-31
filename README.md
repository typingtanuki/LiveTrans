# LiveTrans

Android-first Kotlin Multiplatform app for local, multilingual conversation transcription. Download language packages in Settings; tinylid detects among installed language tags, then tinyasr transcribes speech on-device. A silence gap greater than 5 seconds starts a fresh language-detection run.

## Features

- Android microphone capture as mono 16 kHz audio, with Silero VAD filtering.
- Alphabetically sorted per-language model entries and filtering in Settings; each language entry downloads its supporting package, and only one ASR model stays loaded at a time.
- Blue light/dark themes follow the system setting.
- Local SQLite transcript history with language-switch countdown, forced redetection, Android copy/share, and two-minute in-memory audio for re-transcribing recent segments.
- No audio or transcript upload. Internet access is used only for model downloads.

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

The Gradle build packages native libraries for arm64-v8a and x86_64. GitHub Actions runs these checks. See the [build guide](docs/how-tos/build-and-verify.md) and [conversation-processing explanation](docs/explanations/conversation-processing.md).

## Pipeline status

CI is integrated through `.github/workflows/ci.yml`. `metafac prime` found no trusted plugins and this repository has no host-wired Metafac workflow engine; do not treat the GitHub Actions workflow as a Metafac graph.
