# LiveTrans

<img src="assets/livetrans-logo.png" alt="Blue and teal speech bubbles with audio bars and transcript lines." width="180">

**Live transcription and translation for multilingual conversations, even offline.**

LiveTrans is an Android app for following multilingual conversations and presentations. It detects the spoken language from installed speech models, shows the original transcript, and can translate each segment into a selected target language. Speech recognition and translation run on the device. Download the models you need first; after setup, LiveTrans does not need a network connection or send speech or transcript text to a server.

People can speak naturally without manually switching the app's language or waiting for each transcript. Take turns: overlapping speech is not reliably separated. Transcription and translation appear segment by segment, with translation potentially lagging depending on the device and workload.

## Features

- Automatic language detection among installed speech-recognition models.
- Optional on-device speaker identification adds anonymous speaker labels and distinct transcript colors, with a separate recent-language prior for each speaker.
- Continuous microphone transcription and optional live translation beneath the original text.
- Offline use after the required speech and translation models are downloaded.
- Local transcript history with Android copy and share actions.
- Manual language redetection and re-transcription of a segment for up to two minutes after its audio is captured.
- Blue light and dark themes that follow Android's system setting.

## Installation

There is no public release APK at this time. Users with permission to dispatch this repository's workflows can run the manual [Build debug APK workflow](.github/workflows/build-apk.yml); artifact access requires repository access. The debug APK is retained for seven days after a run and is a development build, not a published release.

To build from source, use the prerequisites and commands below. The APK is created at `composeApp/build/outputs/apk/debug/composeApp-debug.apk`.

## Getting started

1. Open LiveTrans and grant microphone permission when prompted.
2. Tap the gear icon to open **Settings**. Choose **Add more language models**, then download a model for each spoken language. Automatic detection only considers languages in installed models. ASR model downloads also install the language-detection and voice-activity models needed by the app. For speaker labels, optionally download the roughly 28 MB speaker-identification model from the same screen.
3. For translation, choose **Target language** in Settings, then download **Hy-MT2 1.8B**. Translation is optional; its separate download is about 1.83 GB. Wait for the UI to report that the models are ready for offline use.
4. Return to the main screen and tap **Start recording**. Speak one person at a time. LiveTrans saves transcript segments locally and adds each translation beneath its original when translation is enabled and supported.
5. Tap **Stop recording** when finished. Use the conversation-level copy/share actions or **Clear history** as needed. Installed speech models can be removed from Settings.

Initial model downloads require internet. After the needed models are installed, recording, language detection, transcription, and translation run locally.

## Supported languages

The speech model catalogue and the smaller translation source/target set are documented in the [supported languages reference](docs/reference/supported-languages.md). Detection is limited to installed speech-language tags. Translation is available only when both the detected source language and selected target are in the app's supported intersection; same-language segments and unsupported sources remain untranslated.

## How it works

```text
Microphone → speech activity filter → speaker embedding + language detection → transcription
                                                     → optional translation queue
```

Android captures short audio windows. Non-speech windows are filtered; this does not stop recording or end a session. A speech gap longer than five seconds clears the remembered language, so the next speech window is detected again. The **Force redetection** control clears that context immediately for the next speech window. Translation is queued after a transcript segment is produced, so it does not block microphone capture. See the [conversation-processing explanation](docs/explanations/conversation-processing.md) for lifecycle and correction details.

## Limitations

- Speaker identification is optional and works best with clear, non-overlapping speech. Similar voices and very short speech windows can be confused or left unidentified; the app does not separate overlapping voices.
- Language detection is limited to installed models. Noise, pronunciation, recording conditions, and model quality can affect results.
- Translation covers fewer languages than transcription and may lag behind the transcript. It uses a 1.8B model and can use several GB of device memory; GPU support, speed, and memory use vary by device. No minimum hardware benchmark or strict latency guarantee is published.
- Recent audio is kept in memory for two minutes. After it expires, the transcript remains, but that segment can no longer be re-transcribed in another installed language.
- The app has no recording foreground service. Keep LiveTrans open in the foreground during capture; background or locked-screen capture is not a supported workflow.
- Translation produces text; the app does not generate spoken translated audio.

## Privacy and local data

The app requests microphone and internet permissions. Microphone audio is processed on-device by local voice activity detection, language identification, and ASR. When enabled, transcript text is sent only to the on-device Hy-MT2 runtime. The app's network requests download pinned ASR, language-identification, voice-activity, optional speaker-identification, and translation model files; it does not call a remote speech-recognition or translation service. Settings also has a user-activated link to the translation model card, which opens outside the app. The current app dependencies do not include analytics or crash-reporting SDKs.

Transcript text and translations are stored in an app-private SQLite database. Android backup and device transfer are disabled for app data. Successfully transcribed audio windows are held in memory for up to two minutes for language correction and are never persisted as audio files. When the optional speaker model is installed, voice embeddings are also processed locally and kept only in memory for the active recording; only anonymous speaker IDs are persisted with transcript segments. **Clear history** deletes transcript rows and clears the recent-audio cache. Copy and share are user-initiated Android actions; data sent through the clipboard or a selected share target is handled by the receiving system or app.

## Development

The project currently builds an Android app; the Kotlin Multiplatform configuration does not provide an iOS, desktop, or web app target. Device support starts at Android 8.0 (API 26). The debug build packages native libraries for `arm64-v8a` and `x86_64`. Android SDK 37 is the compile/target SDK, not the minimum device version.

### Prerequisites

- JDK 21.
- Android SDK platform 37, build-tools 37.0.0, and NDK 30.0.16248370.
- Cargo and Rust stable with `aarch64-linux-android` and `x86_64-linux-android` targets.
- `ANDROID_HOME` or `ANDROID_SDK_ROOT` pointing to the Android SDK.

The first source build needs network access for the Gradle wrapper, Gradle/Maven dependencies, and Rust dependencies. This is separate from the app's offline runtime behavior.

### Build and quality gates

Run the required checks from the repository root:

```sh
cargo fmt --manifest-path native/tinyasr-jni/Cargo.toml -- --check
cargo clippy --manifest-path native/tinyasr-jni/Cargo.toml --locked --all-targets -- -D warnings
cargo test --manifest-path native/tinyasr-jni/Cargo.toml --locked
./gradlew --no-daemon :composeApp:testDebugUnitTest :composeApp:lintDebug detekt :composeApp:assembleDebug
```

The Gradle command runs Android unit tests, Android lint, Detekt, and packages the debug APK and both native ABIs. The [build guide](docs/how-tos/build-and-verify.md) has the manual factory invocation and verification details.

### CI and debug APKs

Both GitHub Actions workflows are manually dispatched. [`ci.yml`](.github/workflows/ci.yml) runs the Rust and Gradle quality gates. [`build-apk.yml`](.github/workflows/build-apk.yml) runs the versioned Metafac factory in `.metafac/apk-factory/`, verifies the debug APK, and uploads it as a seven-day artifact. Neither workflow publishes a release.

## Model and third-party notices

LiveTrans's source is licensed under [MIT](LICENSE). Third-party model and training-data terms are separate:

- The pinned [tinyasr revision](https://github.com/dkaraush/tinyasr/tree/c2e03f26442ab2e4b9e14c3919a85eede2f86d84#license) licenses its code and model files under Apache-2.0. Its upstream README says training data is primarily YODAS v3 ([CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)); see the [dataset card](https://huggingface.co/datasets/espnet/yodas3) for attribution details. The VAD component is Silero VAD ([MIT](https://github.com/snakers4/silero-vad)).
- The app downloads a pinned [LiteRT-LM conversion of Tencent Hy-MT2 1.8B](https://huggingface.co/litert-community/Hy-MT2-1.8B/tree/f61d275c76d097fa9b3728bd51ff8ade4c3328b6). That artifact's model card declares Apache-2.0; see the card for its base-model and conversion details.
- Optional speaker identification uses the Apache-2.0 [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) Android runtime and its Apache-2.0 [3D-Speaker CAM++ model](https://github.com/modelscope/3D-Speaker). The AAR is pinned to sherpa-onnx 2.0.4 and SHA-256 verified during build; the 28 MB model is separately downloaded and verified before use.

These notices do not change the licenses of the upstream datasets, models, or runtime dependencies.

## Documentation

- **Tutorials:** [Start a conversation](#getting-started).
- **How-to guides:** [Build and verify the Android app](docs/how-tos/build-and-verify.md).
- **Reference:** [Supported speech and translation languages](docs/reference/supported-languages.md).
- **Explanations:** [Conversation processing and language boundaries](docs/explanations/conversation-processing.md).
