# LiveTrans

Android-first Kotlin Multiplatform app for local, multilingual conversation transcription. Select and download ASR language packages; tinylid detects among installed language tags, then tinyasr transcribes speech on-device. A silence gap greater than 10 seconds starts a fresh language-detection run.

## Features

- Android microphone capture as mono 16 kHz audio, with Silero VAD filtering.
- Pinned, optional language-model downloads; only one ASR model stays loaded at a time.
- Local SQLite transcript history with Android copy and share actions.
- No audio or transcript upload. Internet access is used only for model downloads.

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
