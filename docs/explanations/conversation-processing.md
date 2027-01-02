---

id: "conversation-processing"
title: "Conversation processing and language boundaries"
revision: 18
trailingNewlines: 0
description: "Documents optional local speaker identification, per-speaker language priors, transcript persistence, and runtime limits."
quadrant: explanation
---

# Conversation processing and language boundaries

# Conversation processing and language boundaries

## Audio and detection

Android captures mono PCM16 at 16 kHz and converts one-second windows to float audio. Silero VAD filters windows without speech. The Android engine uses the pinned tinyasr/tinylid native library through JNI; recognition and language detection run locally. ASR model downloads use HTTPS from the pinned upstream revision and are stored under app-private `filesDir/speech-models`. Interrupted compressed transfers are retained and resumed with HTTP byte ranges when supported; if the upstream ignores a range, the partial is replaced by a fresh transfer. Gzip payloads are inflated to a temporary file and atomically installed only after the transfer finishes.

Language-model management is behind the gear-button Settings screen. Settings initially shows installed per-language entries and an “Add more language models” button that expands the full catalog; the filter searches the currently visible list. Each entry downloads its supporting package and shows a circular progress indicator while downloading. The main screen offers an ASR download prompt only when no language package is installed. ASR installation also supplies the shared tinylid and VAD models. Only installed language tags are offered to tinylid, and only one ASR model remains resident at a time.

## Speaker identification and language context

Speaker identification is optional. Settings downloads the 28,281,165-byte CAM++ ONNX model from the pinned sherpa-onnx speaker-model release. The transfer supports resume, verifies the expected size and SHA-256 `53cab20ba8f2eb2f6e2d89ecc18e88ef3222169b61b4419cbc13666744a4574b`, and atomically installs the model in app-private `filesDir/speaker-models`. Gradle downloads the sherpa-onnx 2.0.4 Android AAR from its versioned GitHub release and verifies SHA-256 `1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc` before compiling. Both embedding extraction and online clustering run on-device. No network request is made during speaker inference.

The extractor uses each accepted speech window to produce a voice embedding. Short windows for which the extractor is not ready stay unassigned. The tracker uses cosine similarity against per-recording centroids, confirms a new participant only after repeated similar embeddings, and leaves ambiguous embeddings unknown. Speaker IDs are anonymous and unique to one recording; the centroid and pending embeddings remain in memory only and are cleared on stop or capture failure. The database stores only the ID alongside each transcript segment, so the UI can retain the speaker color and label in history. Copy/Share exports the visible speaker label with the segment text.

Tinylid still checks every speech window, so language can change between segments. A valid installed-language result updates that speaker's most recent language; a null or unsupported result falls back to that speaker's prior. An unassigned window uses the unknown-speaker context, which is cleared after a gap strictly longer than 5,000 ms. Force redetection clears language priors immediately but leaves the active speaker clusters intact. Stop and capture failure reset both language and speaker context. Speaker matching may confuse similar voices; a one-second mono window can be insufficient, and simultaneous speakers are not separated. Speak one at a time for reliable results.

## Pause boundary and correction

`ConversationProcessor` serializes speaker embedding, language detection, and recognition calls. It tracks monotonic elapsed time separately from wall-clock transcript timestamps. A gap strictly longer than 5,000 milliseconds clears the unknown-speaker language context; exactly 5,000 milliseconds does not. Identified speakers keep their last language as a fallback, while tinylid continues to run on every speech window. The recording UI counts down the remaining silence time for the active language. Force redetection clears language context for the next speech window.

Transcript messages are flat rows separated by a thin divider. Newest segments appear at the bottom. Original text and any translation are left aligned; the recognized language control sits at the top right. Identified speaker labels use stable palette slots derived from their persisted IDs. While a segment's audio is cached, its language control opens a menu of other installed ASR languages. The circular progress ring empties across the 120-second audio-retention window. After expiry, language remains visible but cannot be changed from cached audio. Conversation-level Copy and Share actions export segments chronologically, including speaker labels and available translations.

For successful transcript segments, the matching audio window is quantized to mono PCM16 and copied into an in-memory cache for 120 seconds. A successful correction updates that segment's text and language in SQLite while retaining its speaker ID and original timestamps. Any prior translation is cleared and eligible corrected text is queued for translation again. Cache entries expire by monotonic time; audio is never persisted and is cleared when the controller closes or history is cleared.

## Targeted local translation

Settings persists an optional target language in app-private preferences. The target menu is limited to language codes supported by the pinned Hy-MT2 model and ASR catalog. A segment is translated only when source and target differ and the source code is supported. Unsupported source languages and same-language segments keep their original text without a translation.

Translation is opt-in. After choosing a target, the user explicitly downloads the 1.8B Hy-MT2 `.litertlm` artifact from `litert-community/Hy-MT2-1.8B`, pinned at revision `f61d275c76d097fa9b3728bd51ff8ade4c3328b6`. The app checks the exact 1,827,026,224-byte size and SHA-256 `275ff52bf04c4d577e1bf48733daa77d873d78b0637841574d7a10e1560a011a` before atomically installing it into app-private storage. The installed runtime is preloaded asynchronously at startup and after download so the first translation avoids model initialization latency. Interrupted partials persist across process exits and resume with HTTP byte ranges when supported; servers that ignore ranges trigger a clean restart. Once the verified Hy-MT2 artifact is installed, the obsolete TranslateGemma file and partial are removed.

LiteRT-LM 0.16.1 runs Hy-MT2 through its GPU backend. The manifest requests optional Android GPU libraries; actual acceleration, speed, and memory use depend on device support. Translation prompts use Hy-MT2's instruction format with the full target language name, and each transcript segment uses a fresh one-message conversation. Transcript text is sent only to the local runtime, never a network service. Translation runs serially off the audio-capture path. Original text is saved and shown immediately; after translation succeeds, the translation and target tag are saved in SQLite and shown beneath the original. Copy/share actions include both texts. Changing the target affects new translation requests; existing translations retain their recorded target tag.

The Tencent Hy-MT2 model and the LiteRT-LM conversion are Apache-2.0. The model is smaller than the previous TranslateGemma 4B artifact, but peak memory and inference speed remain device-specific.

## Local transcript data

Non-empty original segments, optional translations, and nullable speaker IDs are stored in the app-private SQLite database. Schema version 3 adds `speaker_id` while preserving earlier rows; older rows have no speaker label. The UI exposes conversation-level Android clipboard and share-sheet actions in chronological order. Clearing history deletes transcript rows and clears the recent-audio cache. Audio and transcript text are not uploaded; network access is used only to fetch optional ASR, VAD/LID, speaker-identification, and the explicitly requested translation models.

## Upstream license and attribution

The pinned tinyasr revision licenses its code and model files under Apache-2.0. Its README attributes model training primarily to YODAS v3 (CC BY 3.0) and the VAD component to Silero VAD (MIT). The sherpa-onnx runtime and ModelScope 3D-Speaker model are Apache-2.0. Tencent Hy-MT2 and the LiteRT-LM conversion are Apache-2.0. Verify those notices whenever changing a pinned revision or artifact.

Shared tests cover language selection, empty transcript handling, per-speaker language priors, uncertain speaker embeddings, the exact five-second reset edge, model-language labels, installed-only settings visibility, interrupted-download Resume labels, alphabetical language entry/filter behavior, translation language matching and prompt formatting, and recent-audio expiration.
