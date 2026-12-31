---

id: "conversation-processing"
title: "Conversation processing and language boundaries"
revision: 13
trailingNewlines: 0
description: "Explains local ASR, resumable model downloads, installed-only settings, transcript correction, and optional on-device TranslateGemma translation."
quadrant: explanation
---

# Conversation processing and language boundaries

# Conversation processing and language boundaries

## Audio and detection

Android captures mono PCM16 at 16 kHz and converts one-second windows to float audio. Silero VAD filters windows without speech. The Android engine uses the pinned tinyasr/tinylid native library through JNI; speech recognition itself has no network dependency. ASR model downloads use HTTPS from the pinned upstream revision and are stored under the application private `filesDir/speech-models` directory. Interrupted compressed transfers are retained and resumed with HTTP byte ranges when the pinned upstream accepts ranges; if it does not, the partial is replaced by a fresh transfer. The gzip payload is inflated to a temporary file and atomically installed only after the stream finishes.

Language-model management is behind the gear-button Settings screen. The main screen offers a download prompt only when no ASR package is installed. Settings initially shows installed per-language entries and an “Add more language models” button that expands the full catalog; the language filter searches the currently visible list. If a partial ASR download exists, the button also indicates that interrupted downloads can be resumed. Each entry shows its package alternatives as `A (also B, C)` and has its own download button targeting the package that supports that language. Interrupted entries show a Resume action. In-flight package downloads replace each corresponding button with a circular progress indicator. The app theme uses blue light/dark palettes and follows the system dark-mode setting.

The installed model catalog supplies language candidates to tinylid. At the start of a speaker-language run, the detector selects one installed language, then tinyasr transcribes subsequent speech windows for that language. Only one ASR model remains resident at a time. Native `Session` instances are finalized for each captured speech window. If detection cannot choose an installed language, that window is skipped.

## Pause boundary and correction

`ConversationProcessor` serializes recognition calls and tracks monotonic elapsed time separately from wall-clock transcript timestamps. A gap strictly greater than 5,000 milliseconds clears the active language; the next speech window starts a new detection pass. A gap of exactly 5,000 milliseconds does not reset detection. The recording UI counts down the remaining silence time while a language is active. Force redetection clears the current language immediately so the next speech window is detected again. Stop and capture failure reset the processor.

For successful transcript segments, the matching audio window is quantized to mono PCM16 and copied into an in-memory cache for 120 seconds. The transcript card shows the remaining retention time and permits re-transcribing that segment in another installed language. A successful correction updates that segment text and language in SQLite while retaining its original timestamps. Any prior translation is cleared and eligible corrected text is queued for translation again. Cache entries expire by monotonic time; audio is never persisted and is cleared when the controller closes or history is cleared.

## Targeted local translation

Settings persists an optional target language in app-private preferences. The target menu is limited to language codes supported by the app's TranslateGemma configuration. A segment is translated only when source and target differ and the source code is supported. Unsupported source languages and same-language segments keep their original text without a translation.

TranslateGemma is opt-in: after choosing a target, the user explicitly downloads a pinned, approximately 2 GB INT4 `.litertlm` conversion. The artifact comes from `barakplasma/translategemma-4b-it-android-task-quantized` at revision `a45b06a66177e5cbc6d95babe2f89c1df75c0219`; installation verifies the expected 2,011,201,536-byte size and SHA-256 `94d2edceddeefe94aeb81fa3446f0b392c91e62f187392e049d4f74b2bb2315b` before an atomic move into app-private storage. Interrupted partial files are retained across process exits and resumed with HTTP byte ranges when the server supports them; a server that ignores ranges causes a clean full restart. The UI shows a Resume action and current partial percentage. The Android runtime uses LiteRT-LM 0.16.1 with its CPU backend and Kotlin 2.2.21; model loading still requires an on-device inference smoke test. Transcript text is passed only to the local runtime, never to a network service.

The downloaded file is a third-party Android conversion of Google's TranslateGemma 4B model. Its weights are subject to Google's Gemma Terms of Use; the conversion scripts are Apache-2.0. The model card reports about 6 GB free RAM and 2 GB storage for INT4, so running it alongside ASR can exceed a device's available memory. Translation runs serially off the capture path. Original text is saved and displayed immediately; once translation succeeds, the translation and target tag are saved in SQLite and shown beneath the original. Copy/share actions include both texts. Changing the target affects new translation requests; existing translations retain their recorded target tag.

## Local transcript data

Non-empty original segments and optional translations are stored in the app-private SQLite database. Schema version 2 adds nullable translation text and target-language columns while preserving prior transcript rows. The UI lists stored segments and exposes Android clipboard and share-sheet actions. Clearing history deletes transcript rows and clears the recent-audio cache. Audio and transcript text are not uploaded; network access is used only to fetch optional ASR, VAD/LID, and the explicitly requested translation model.

## Upstream license and attribution

The pinned tinyasr revision licenses its code and model files under Apache-2.0. Its README attributes model training primarily to YODAS v3 (CC BY 3.0) and the VAD component to Silero VAD (MIT). TranslateGemma model weights are governed by Google's Gemma Terms of Use; the Android conversion scripts are Apache-2.0. Verify those notices whenever changing a pinned revision or artifact.

Shared tests cover language selection, empty transcript handling, store append behavior, the exact five-second reset edge, model-language labels, installed-only settings visibility, interrupted-download Resume labels, alphabetical language entry/filter behavior, translation language matching and prompt formatting, and recent-audio expiration.
