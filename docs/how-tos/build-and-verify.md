---

id: "build-and-verify"
title: "Build and verify the Android app"
revision: 2
trailingNewlines: 0
description: "Lists the verified local toolchain and fixed Gradle commands used by CI to test shared session behavior and enforce Android lint and detekt gates."
quadrant: how_to
---

# Build and verify the Android app

# Build and verify the Android app

## Requirements

Use JDK 21, Android SDK platform 37, and the checked-in Gradle wrapper. The wrapper retrieves its pinned Gradle distribution if it is not cached.

## Run checks

```bash
./gradlew :composeApp:testDebugUnitTest
./gradlew :composeApp:lintDebug
./gradlew detekt
```

The Android unit-test task executes the common conversation processor tests. Android lint treats warnings as errors; detekt analyzes commonMain, androidMain, and commonTest with zero tolerated findings. GitHub Actions installs platform 37 and runs each gate as a required sequential step in a 20-minute job. Missing tools or a failing check fail the workflow.

The current tests do not validate microphone capture, native inference, model downloads, persistent transcript storage, or Android share/copy flows; those capabilities are not implemented yet.
