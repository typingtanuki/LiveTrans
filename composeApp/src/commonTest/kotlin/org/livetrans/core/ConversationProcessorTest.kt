package org.livetrans.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

class ConversationProcessorTest {
    @Test
    fun keepsDetectedLanguageAtPauseBoundaryAndRedetectsAfterTenSeconds() = runTest {
        var now = 1_000L
        val detections = mutableListOf<String>()
        val stored = mutableListOf<TranscriptSegment>()
        var nextLanguage = "en"
        val engine = object : LocalSpeechEngine {
            override suspend fun detectLanguage(audio: FloatArray, installedLanguageTags: Set<String>): String {
                detections += nextLanguage
                return nextLanguage
            }

            override suspend fun transcribe(audio: FloatArray, languageTag: String): String = " spoken "
        }
        val processor = ConversationProcessor(
            engine = engine,
            store = object : TranscriptStore {
                override suspend fun append(segment: TranscriptSegment) {
                    stored += segment
                }
            },
            installedLanguageTags = setOf("en", "fr"),
            nowMillis = { now },
            newId = { "segment-${stored.size}" },
        )

        processor.processSpeech(floatArrayOf(0.1f))
        now += SPEAKER_PAUSE_MILLIS
        processor.processSpeech(floatArrayOf(0.1f))
        assertEquals(listOf("en"), detections)

        now += SPEAKER_PAUSE_MILLIS + 1
        nextLanguage = "fr"
        val nextSpeaker = processor.processSpeech(floatArrayOf(0.1f))
        assertEquals("fr", nextSpeaker?.languageTag)
        assertEquals(listOf("en", "fr"), detections)
        assertEquals(3, stored.size)
    }

    @Test
    fun ignoresUnknownLanguageAndEmptyTranscript() = runTest {
        var transcript = "   "
        var language = "de"
        var saved = 0
        val engine = object : LocalSpeechEngine {
            override suspend fun detectLanguage(audio: FloatArray, installedLanguageTags: Set<String>) = language
            override suspend fun transcribe(audio: FloatArray, languageTag: String) = transcript
        }
        val processor = ConversationProcessor(
            engine,
            object : TranscriptStore {
                override suspend fun append(segment: TranscriptSegment) {
                    saved += 1
                }
            },
            setOf("en"),
            { 1L },
            { "unused" },
        )

        assertNull(processor.processSpeech(floatArrayOf(0.1f)))
        assertEquals(0, saved)
        language = "en"
        transcript = "  hello  "
        assertEquals("hello", processor.processSpeech(floatArrayOf(0.1f))?.text)
    }
}

private fun runTest(block: suspend () -> Unit) {
    var outcome: Result<Unit>? = null
    block.startCoroutine(
        object : Continuation<Unit> {
            override val context = EmptyCoroutineContext

            override fun resumeWith(result: Result<Unit>) {
                outcome = result
            }
        },
    )
    checkNotNull(outcome).getOrThrow()
}
