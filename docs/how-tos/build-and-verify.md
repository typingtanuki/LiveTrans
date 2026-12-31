---

id: "build-and-verify"
title: "Build and verify the Android app"
revision: 5
trailingNewlines: 0
description: "Documents local and CI checks, the intentional LiteRT-LM compatibility baseline, and current device-test limits."
quadrant: how_to
---

# Build and verify the Android app

# Build and verify the Android app

## Prerequisites

Use JDK 21, Android SDK platform 37, build-tools 37.0.0, NDK 30.0.16248370, Cargo, and the checked-in Gradle wrapper. Install Rust stable targets `aarch64-linux-android` and `x86_64-linux-android`. The wrapper retrieves its pinned Gradle distribution if it is not cached. Android SDK paths must be set with `ANDROID_HOME` or `ANDROID_SDK_ROOT`.

## Run required checks

```bash
cargo fmt --manifest-path native/tinyasr-jni/Cargo.toml -- --check
cargo clippy --manifest-path native/tinyasr-jni/Cargo.toml --locked --all-targets -- -D warnings
cargo test --manifest-path native/tinyasr-jni/Cargo.toml --locked
./gradlew --no-daemon :composeApp:testDebugUnitTest :composeApp:lintDebug detekt :composeApp:assembleDebug
```

Android unit tests cover the shared pause-boundary processor, model-catalog invariants, and translation language/prompt/export behavior. Android lint treats warnings as errors; its baseline contains one intentional `GradleDependency` advisory for LiteRT-LM 0.8.0. The app remains on Kotlin 2.1.20, while newer LiteRT-LM artifacts require newer Kotlin metadata. Detekt uses all configured rules with zero tolerated findings. `assembleDebug` invokes Cargo through Gradle to package the Rust tinyasr/tinylid JNI library for arm64-v8a and x86_64. Native tests, clippy, Android lint, detekt, and APK packaging are required GitHub Actions gates; missing toolchains or failed checks are visible failures.

These checks do not exercise a physical microphone or decode a real utterance with downloaded weights. Perform that smoke test on an Android device or an emulator with working acceleration.

## Metafac status

`metafac prime` reports no trusted plugin entries. This repository has no host-wired Metafac workflow engine. GitHub Actions is the executable CI integration; do not claim the workflow is a Metafac graph or that `metafac prime` executes it.
