# LiveTrans

Android-first Kotlin Multiplatform conversation transcription app foundation. The shared conversation processor is designed for local tinyasr transcription with tinylid language detection; audio input is mono float PCM at 16 kHz and a silence gap strictly greater than 10 seconds clears the detected language before the next speech window.

## Build and verify

Requirements: JDK 21, Android SDK platform 37, and network access on first wrapper use to fetch the pinned Gradle distribution.

```bash
./gradlew :composeApp:testDebugUnitTest
./gradlew :composeApp:lintDebug
./gradlew detekt
```

`allTests` covers shared session behavior. Android SDK lint treats warnings as errors; detekt fails on any finding.

## Implementation status

The repository currently contains the KMP app shell and tested shared session orchestration. It does **not** yet contain microphone capture, a tinyasr/tinylid Android native bridge, downloadable model management, durable transcript history, or copy/share UI. The current screen states this clearly and never captures audio. The related implementation is tracked in Beads. No online ASR fallback is permitted.

## Documentation

### Tutorials

### How-to guides

- [Build and verify the Android app](docs/how-tos/build-and-verify.md)

### Reference

### Explanations

- [Conversation processing and language boundaries](docs/explanations/conversation-processing.md)
