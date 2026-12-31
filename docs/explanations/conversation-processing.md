---

id: "conversation-processing"
title: "Conversation processing and language boundaries"
revision: 9
trailingNewlines: 0
description: "Explains sorted language model entries, five-second detection resets, transcript language correction, and the two-minute RAM-only audio cache."
quadrant: explanation
---

# Conversation processing and language boundaries

# Conversation processing and language boundaries

## Audio and detection

Android captures mono PCM16 at 16 kHz and converts one-second windows to float audio. Silero VAD filters windows without speech. The Android engine uses the pinned tinyasr/tinylid native library through JNI; speech recognition itself has no network dependency. Model downloads use HTTPS from the pinned upstream revision and are stored under the application private `filesDir/speech-models` directory.

Language-model management is behind the gear-button Settings screen. The main screen offers a download prompt only when no ASR package is installed. Settings has a language text filter and displays one alphabetically sorted entry per supported language. Each entry shows its package alternatives as `A (also B, C)` and has its own download button targeting the package that supports that language. In-flight package downloads replace each corresponding button with a circular progress indicator. The app theme uses blue light/dark palettes and follows the system dark-mode setting.

The installed model catalog supplies language candidates to tinylid. At the start of a speaker-language run, the detector selects one installed language, then tinyasr transcribes subsequent speech windows for that language. Only one ASR model remains resident at a time. Native `Session` instances are finalized for each captured speech window. If detection cannot choose an installed language, that window is skipped.

## Pause boundary and correction

`ConversationProcessor` serializes recognition calls and tracks monotonic elapsed time separately from wall-clock transcript timestamps. A gap strictly greater than 5,000 milliseconds clears the active language; the next speech window starts a new detection pass. A gap of exactly 5,000 milliseconds does not reset detection. The recording UI counts down the remaining silence time while a language is active. Force redetection clears the current language immediately so the next speech window is detected again. Stop and capture failure reset the processor.

For successful transcript segments, the matching audio window is quantized to mono PCM16 and copied into an in-memory cache for 120 seconds. The transcript card shows the remaining retention time and permits re-transcribing that segment in another installed language. A successful correction updates only that segment text and language in SQLite while retaining its original timestamps. Cache entries expire by monotonic time; audio is never persisted and is cleared when the controller closes or history is cleared.

## Local transcript data

Non-empty segments are appended to the app private SQLite database. The UI lists stored segments and exposes Android clipboard and share-sheet actions. Clearing history deletes the stored rows and clears the recent-audio cache. Audio and transcript text are not uploaded; network access is used only to fetch optional language and foundational VAD/LID model files.

## Upstream license and attribution

The pinned tinyasr revision licenses its code and model files under Apache-2.0. Its README attributes model training primarily to YODAS v3 (CC BY 3.0) and the VAD component to Silero VAD (MIT). Verify those notices whenever changing the pinned revision.

Shared tests cover language selection, empty transcript handling, store append behavior, the exact five-second reset edge, model-language labels, alphabetized language entry/filter behavior, and recent-audio expiration.
