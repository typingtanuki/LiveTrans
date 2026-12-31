---

id: "conversation-processing"
title: "Conversation processing and language boundaries"
revision: 3
trailingNewlines: 0
description: "Explains on-device model downloads, tinylid detection, tinyasr transcription, ten-second speaker-language boundaries, and local transcript storage."
quadrant: explanation
---

# Conversation processing and language boundaries

# Conversation processing and language boundaries

## Audio and detection

Android captures mono PCM16 at 16 kHz and converts one-second windows to float audio. Silero VAD filters windows without speech. The Android engine uses the pinned tinyasr/tinylid native library through JNI; speech recognition itself has no network dependency. Model downloads use HTTPS from the pinned upstream revision and are stored under the application private `filesDir/speech-models` directory.

The installed model catalog supplies the language candidates to tinylid. At the start of a speaker-language run, the detector selects one installed language, then tinyasr transcribes subsequent speech windows for that language. The ASR package is loaded lazily and only one ASR model remains resident at a time to limit memory use. Native `Session` instances are finalized for each captured speech window. If detection cannot choose an installed language, that window is skipped.

## Pause boundary

`ConversationProcessor` serializes recognition calls and tracks monotonic elapsed time separately from wall-clock transcript timestamps. A gap strictly greater than 10,000 milliseconds clears the active language; the next speech window starts a new detection pass. A gap of exactly 10,000 milliseconds does not reset detection. Explicit stop and capture failure reset the processor.

## Local transcript data

Non-empty segments are appended to the app private SQLite database. The UI lists stored segments and exposes Android clipboard and share-sheet actions. Clearing history deletes the stored rows. Audio and transcript text are not uploaded; network access is used only to fetch optional language and foundational VAD/LID model files.

## Upstream license and attribution

The pinned tinyasr revision licenses its code and model files under Apache-2.0. Its README attributes model training primarily to YODAS v3 (CC BY 3.0) and the VAD component to Silero VAD (MIT). Verify those notices whenever changing the pinned revision.

Shared tests cover language selection, empty transcript handling, store append behavior, and the exact ten-second reset edge.
