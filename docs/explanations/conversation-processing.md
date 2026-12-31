---

id: "conversation-processing"
title: "Conversation processing and language boundaries"
revision: 1
trailingNewlines: 0
description: "Explains the shared audio-to-transcript session contract, language detection boundary, 10-second pause rule, and current Android runtime gap."
quadrant: explanation
---

# Conversation processing and language boundaries

# Conversation processing and language boundaries

The shared KMP domain receives speech windows as mono float PCM at 16 kHz. ConversationProcessor serializes recognition calls, detects one language from the currently installed language set when a speaker run starts, then sends subsequent speech windows to that language recognizer. Empty results and language codes outside the installed set are ignored.

A gap strictly greater than 10,000 milliseconds clears the active language. The next speech window starts a new detection pass. A gap of exactly 10,000 milliseconds does not reset detection. Explicit recording stop or capture failure must call reset(). Non-empty results are appended through TranscriptStore.

LocalSpeechEngine is an interface only. The upstream tinyasr/tinylid project documents C APIs and model assets, but this repository does not yet package an Android native runtime or audio capture adapter. The Android UI therefore does not record or transcribe yet. Keep audio local; do not replace the missing native integration with network speech recognition.
