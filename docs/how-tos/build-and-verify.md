---

id: "build-and-verify"
title: "Build and verify the Android app"
revision: 11
trailingNewlines: 0
description: "Documents Android prerequisites, pinned speaker runtime build inputs, quality gates, and APK workflow."
quadrant: how_to
---

# Build and verify the Android app

# Build and verify the Android app

## Prerequisites

Use JDK 21, Android SDK platform 37, build-tools 37.0.0, NDK 30.0.16248370, Cargo, and the checked-in Gradle wrapper. Install Rust stable targets `aarch64-linux-android` and `x86_64-linux-android`. The wrapper retrieves its pinned Gradle distribution if it is not cached. Android SDK paths must be set with `ANDROID_HOME` or `ANDROID_SDK_ROOT`. The Android build uses AGP 8.11.1, Kotlin 2.2.21, and Compose Multiplatform 1.9.2; its Material3 artifact remains 1.9.0.

The first Android build also downloads the sherpa-onnx 2.0.4 AAR from its versioned GitHub release. Gradle verifies SHA-256 `1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc` before compiling. This runtime is used by optional local speaker identification; its speaker model is a separate user-triggered app download.

## Run required checks

```bash
cargo fmt --manifest-path native/tinyasr-jni/Cargo.toml -- --check
cargo clippy --manifest-path native/tinyasr-jni/Cargo.toml --locked --all-targets -- -D warnings
cargo test --manifest-path native/tinyasr-jni/Cargo.toml --locked
./gradlew --no-daemon :composeApp:testDebugUnitTest :composeApp:lintDebug detekt :composeApp:assembleDebug
```

Android unit tests cover the shared pause-boundary processor, per-speaker language priors and embedding clustering, model-catalog invariants, translation language/prompt/export behavior, and other deterministic common logic. The app pins Kotlin 2.2.21 and LiteRT-LM 0.16.1; the SDK's Kotlin metadata requires Kotlin 2.2 and AGP 8.11.1 for lint analysis. The Gradle lint baseline records explicit dependency-version advisories for the pinned LiteRT-LM, Kotlin, Compose/Material3, and coroutines versions; review these pins together before updating the stack. Detekt uses all configured rules with zero tolerated findings. `assembleDebug` invokes Cargo through Gradle to package the Rust tinyasr/tinylid JNI library for arm64-v8a and x86_64. Native tests, clippy, Android lint, detekt, and APK packaging are required GitHub Actions gates; missing toolchains or failed checks are visible failures.

These checks do not exercise a physical microphone or decode a real utterance with downloaded weights. They also do not validate loading the Hy-MT2 or speaker model or the translation GPU backend; perform that smoke test on a connected Android device.

## Build and retrieve a debug APK

The manual `Build debug APK` workflow in `.github/workflows/build-apk.yml` installs JDK 21, Android platform 37.0, build-tools 37.0.0, NDK 30.0.16248370, and the Rust Android targets. It tests and runs the repo-owned Metafac factory, then uploads `LiveTrans-debug-<commit SHA>` for seven days. A missing or invalid APK fails the job.

Run the factory locally from the repository root after installing those prerequisites:

```bash
cargo test --locked --manifest-path .metafac/apk-factory/Cargo.toml
cargo run --locked --manifest-path .metafac/apk-factory/Cargo.toml
```

The factory accepts no arguments. Its fixed gates run native formatting, Clippy and tests; Android unit tests; Android lint and Detekt; then `assembleDebug` and a non-empty APK ZIP verification. Failures show a bounded log tail and retain the full command log path.

## Metafac status

`metafac prime` reports no trusted plugin entries. The manual GitHub Actions build workflow explicitly invokes the repo-owned, version-controlled Metafac APK factory. The CLI alone does not discover or run this factory.
