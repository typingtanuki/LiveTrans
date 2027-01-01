---

id: "conversation-processing"
title: "Conversation processing and language boundaries"
revision: 17
trailingNewlines: 0
description: "Explains local ASR, conversation export, transcript correction, and on-device Hy-MT2 runtime behavior."
quadrant: explanation
---

# Conversation processing and language boundaries


# Conversation processing and language boundaries

## Audio and detection

Android captures mono PCM16 at 16 kHz and converts one-second windows to float audio. Silero VAD filters windows without speech. The Android engine uses the pinned tinyasr/tinylid native library through JNI; speech recognition itself has no network dependency. ASR model downloads use HTTPS from the pinned upstream revision and are stored under the application private `filesDir/speech-models` directory. Interrupted compressed transfers are retained and resumed with HTTP byte ranges when the pinned upstream accepts ranges; if it does not, the partial is replaced by a fresh transfer. The gzip payload is inflated to a temporary file and atomically installed only after the stream finishes.

Language-model management is behind the gear-button Settings screen. The main screen offers a download prompt only when no ASR package is installed. Settings initially shows installed per-language entries and an “Add more language models” button that expands the full catalog; the language filter searches the currently visible list. If a partial ASR download exists, the button also indicates that interrupted downloads can be resumed. Each entry shows its package alternatives as `A (also B, C)` and has its own download button targeting the package that supports that language. Interrupted entries show a Resume action. In-flight package downloads replace each corresponding button with a circular progress indicator. The app theme uses blue light/dark palettes and follows the system dark-mode setting.

The installed model catalog supplies language candidates to tinylid. tinylid checks every speech window before transcription, so the active language can change between sentence segments. A valid installed-language result is used immediately; a null or unsupported result keeps the last active language. Only one ASR model remains resident at a time. Native `Session` instances are finalized for each captured speech window. If detection cannot choose an installed language and no language is active, the window is skipped.

## Pause boundary and correction

`ConversationProcessor` serializes recognition calls and tracks monotonic elapsed time separately from wall-clock transcript timestamps. A gap strictly greater than 5,000 milliseconds clears the active language; the next speech window starts a new detection pass. A gap of exactly 5,000 milliseconds does not reset detection. The recording UI counts down the remaining silence time while a language is active. Force redetection clears the current language immediately so the next speech window is detected again. Stop and capture failure reset the processor.

Transcript messages are flat rows separated by a thin divider. Newest segments appear at the bottom. Original text and any translation are left aligned; the recognized language control sits at the top right. While that segment's audio is cached, its language control opens a menu of other installed ASR languages. The circular progress ring around the language code starts full and empties across the 120-second audio-retention window. After expiry the language remains visible but can no longer be changed from cached audio. Conversation-level Copy and Share actions export all segments chronologically, including available translations. The visible language marker shows only the two-letter code while its accessibility description retains the full language name.

For successful transcript segments, the matching audio window is quantized to mono PCM16 and copied into an in-memory cache for 120 seconds. A successful correction updates that segment text and language in SQLite while retaining its original timestamps. Any prior translation is cleared and eligible corrected text is queued for translation again. Cache entries expire by monotonic time; audio is never persisted and is cleared when the controller closes or history is cleared.

## Targeted local translation

Settings persists an optional target language in app-private preferences. The target menu is limited to language codes supported by the pinned Hy-MT2 model and the ASR catalog. A segment is translated only when source and target differ and the source code is supported. Unsupported source languages and same-language segments keep their original text without a translation.

Translation is opt-in. After choosing a target, the user explicitly downloads the 1.8B Hy-MT2 `.litertlm` artifact from `litert-community/Hy-MT2-1.8B`, pinned at revision `f61d275c76d097fa9b3728bd51ff8ade4c3328b6`. The app checks the exact 1,827,026,224-byte size and SHA-256 `275ff52bf04c4d577e1bf48733daa77d873d78b0637841574d7a10e1560a011a` before atomically installing it into app-private storage. The installed runtime is preloaded asynchronously at startup and after download so the first translation avoids model initialization latency. Interrupted partials persist across process exits and resume with HTTP byte ranges when supported; servers that ignore ranges trigger a clean restart. Once the verified Hy-MT2 artifact is installed, the obsolete TranslateGemma file and partial are removed.

LiteRT-LM 0.16.1 runs Hy-MT2 through its GPU backend. The manifest requests the optional Android GPU libraries; actual acceleration, speed, and memory use depend on device support. The model card reports a 1.83 GB artifact and device measurements on Galaxy S26, not the app's connected Sony device. Translation prompts use Hy-MT2's instruction format with the full target language name, and each transcript segment uses a fresh one-message conversation. Transcript text is sent only to the local runtime, never a network service. Translation runs serially off the audio-capture path. Original text is saved and shown immediately; after translation succeeds, the translation and target tag are saved in SQLite and shown beneath the original. Copy/share actions include both texts. Changing the target affects new translation requests; existing translations retain their recorded target tag.

The Tencent Hy-MT2 model and the LiteRT-LM conversion are Apache-2.0. The model is smaller than the previous TranslateGemma 4B artifact, but peak memory and inference speed remain device-specific.

## Local transcript data

Non-empty original segments and optional translations are stored in the app-private SQLite database. Schema version 2 adds nullable translation text and target-language columns while preserving prior transcript rows. The UI lists stored segments and exposes conversation-level Android clipboard and share-sheet actions in chronological order. Clearing history deletes transcript rows and clears the recent-audio cache. Audio and transcript text are not uploaded; network access is used only to fetch optional ASR, VAD/LID, and the explicitly requested translation model.

## Upstream license and attribution

The pinned tinyasr revision licenses its code and model files under Apache-2.0. Its README attributes model training primarily to YODAS v3 (CC BY 3.0) and the VAD component to Silero VAD (MIT). Tencent Hy-MT2 and the LiteRT-LM conversion are Apache-2.0. Verify those notices whenever changing a pinned revision or artifact.

Shared tests cover language selection, empty transcript handling, store append behavior, the exact five-second reset edge, model-language labels, installed-only settings visibility, interrupted-download Resume labels, alphabetical language entry/filter behavior, translation language matching and prompt formatting, and recent-audio expiration.
