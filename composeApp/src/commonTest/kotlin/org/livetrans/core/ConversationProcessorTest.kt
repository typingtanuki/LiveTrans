package org.livetrans.core

import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ConversationProcessorTest {
    @Test
    fun keepsDetectedLanguageAtPauseBoundaryAndRedetectsAfterFiveSeconds() = runTest {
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
            options = ConversationProcessorOptions(
                nowMillis = { now },
                newId = { "segment-${stored.size}" },
            ),
        )

        processor.processSpeech(floatArrayOf(0.1f))
        now += SPEAKER_PAUSE_MILLIS
        processor.processSpeech(floatArrayOf(0.1f))
        assertEquals(listOf("en", "en"), detections)

        now += SPEAKER_PAUSE_MILLIS + 1
        nextLanguage = "fr"
        val nextSpeaker = processor.processSpeech(floatArrayOf(0.1f))
        assertEquals("fr", nextSpeaker?.languageTag)
        assertEquals(listOf("en", "en", "fr"), detections)
        assertEquals(3, stored.size)
    }

    @Test
    fun detectsEverySegmentAndKeepsLastLanguageWhenDetectionIsUncertain() = runTest {
        var now = 1_000L
        var nextLanguage: String? = "en"
        val detections = mutableListOf<String?>()
        val transcribedLanguages = mutableListOf<String>()
        val engine = object : LocalSpeechEngine {
            override suspend fun detectLanguage(audio: FloatArray, installedLanguageTags: Set<String>): String? {
                detections += nextLanguage
                return nextLanguage
            }

            override suspend fun transcribe(audio: FloatArray, languageTag: String): String {
                transcribedLanguages += languageTag
                return "speech"
            }
        }
        val processor = ConversationProcessor(
            engine = engine,
            store = object : TranscriptStore {
                override suspend fun append(segment: TranscriptSegment) = Unit
            },
            installedLanguageTags = setOf("en", "fr"),
            options = ConversationProcessorOptions(
                nowMillis = { now },
                newId = { "id" },
            ),
        )

        assertEquals("en", processor.processSpeech(floatArrayOf(0.1f))?.languageTag)
        nextLanguage = null
        now += 1_000
        assertEquals("en", processor.processSpeech(floatArrayOf(0.1f))?.languageTag)
        nextLanguage = "fr"
        now += 1_000
        assertEquals("fr", processor.processSpeech(floatArrayOf(0.1f))?.languageTag)
        nextLanguage = "de"
        now += 1_000
        assertEquals("fr", processor.processSpeech(floatArrayOf(0.1f))?.languageTag)

        assertEquals(listOf("en", null, "fr", "de"), detections)
        assertEquals(listOf("en", "en", "fr", "fr"), transcribedLanguages)
    }

    @Test
    fun reportsCountdownAndAllowsForcedRedetection() = runTest {
        var now = 10_000L
        var nextLanguage = "en"
        val detections = mutableListOf<String>()
        val engine = object : LocalSpeechEngine {
            override suspend fun detectLanguage(audio: FloatArray, installedLanguageTags: Set<String>): String {
                detections += nextLanguage
                return nextLanguage
            }

            override suspend fun transcribe(audio: FloatArray, languageTag: String): String = "speech"
        }
        val processor = ConversationProcessor(
            engine = engine,
            store = object : TranscriptStore {
                override suspend fun append(segment: TranscriptSegment) = Unit
            },
            installedLanguageTags = setOf("en", "fr"),
            options = ConversationProcessorOptions(
                nowMillis = { now },
                newId = { "id" },
            ),
        )

        processor.processSpeech(floatArrayOf(0.1f))
        assertEquals(5_000L, processor.status().languageSwitchRemainingMillis)
        now += 1_250L
        assertEquals(3_750L, processor.status().languageSwitchRemainingMillis)
        now += 3_750L
        assertEquals(0L, processor.status().languageSwitchRemainingMillis)

        processor.forceRedetection()
        assertNull(processor.status().languageTag)
        nextLanguage = "fr"
        assertEquals("fr", processor.processSpeech(floatArrayOf(0.1f))?.languageTag)
        assertEquals(listOf("en", "fr"), detections)

        now += SPEAKER_PAUSE_MILLIS + 1
        assertNull(processor.status().languageTag)
        nextLanguage = "en"
        assertEquals("en", processor.processSpeech(floatArrayOf(0.1f))?.languageTag)
        assertEquals(listOf("en", "fr", "en"), detections)
    }

    @Test
    fun keepsSpeakerLanguagePriorAfterThePauseBoundary() = runTest {
        var now = 1_000L
        var detectedLanguage: String? = "en"
        val processor = ConversationProcessor(
            engine = object : LocalSpeechEngine {
                override suspend fun detectLanguage(audio: FloatArray, installedLanguageTags: Set<String>) =
                    detectedLanguage

                override suspend fun transcribe(audio: FloatArray, languageTag: String) = languageTag
            },
            store = object : TranscriptStore {
                override suspend fun append(segment: TranscriptSegment) = Unit
            },
            installedLanguageTags = setOf("en"),
            options = ConversationProcessorOptions(
                nowMillis = { now },
                newId = { "id" },
                speakerIdentifier = object : SpeakerIdentifier {
                    override suspend fun identify(audio: FloatArray) = "session-speaker-1"

                    override fun reset() = Unit
                },
            ),
        )

        assertEquals("en", processor.processSpeech(floatArrayOf(0.1f))?.languageTag)
        now += SPEAKER_PAUSE_MILLIS + 1
        detectedLanguage = null

        assertEquals("en", processor.processSpeech(floatArrayOf(0.1f))?.languageTag)
    }

    @Test
    fun remembersLanguageSeparatelyForEachDetectedSpeaker() = runTest {
        var speakerId: String? = "speaker-1"
        var detectedLanguage: String? = "en"
        val processor = ConversationProcessor(
            engine = object : LocalSpeechEngine {
                override suspend fun detectLanguage(audio: FloatArray, installedLanguageTags: Set<String>) =
                    detectedLanguage

                override suspend fun transcribe(audio: FloatArray, languageTag: String) = languageTag
            },
            store = object : TranscriptStore {
                override suspend fun append(segment: TranscriptSegment) = Unit
            },
            installedLanguageTags = setOf("en", "fr"),
            options = ConversationProcessorOptions(
                nowMillis = { 1_000L },
                newId = { "id" },
                speakerIdentifier = object : SpeakerIdentifier {
                    override suspend fun identify(audio: FloatArray): String? = speakerId

                    override fun reset() = Unit
                },
            ),
        )

        assertEquals("en", processor.processSpeech(floatArrayOf(0.1f))?.languageTag)
        speakerId = "speaker-2"
        detectedLanguage = "fr"
        assertEquals("fr", processor.processSpeech(floatArrayOf(0.1f))?.languageTag)
        speakerId = "speaker-1"
        detectedLanguage = null
        val returningFirstSpeaker = processor.processSpeech(floatArrayOf(0.1f))

        assertEquals("en", returningFirstSpeaker?.languageTag)
        assertEquals("speaker-1", returningFirstSpeaker?.speakerId)
        speakerId = "speaker-2"
        val returningSecondSpeaker = processor.processSpeech(floatArrayOf(0.1f))
        assertEquals("fr", returningSecondSpeaker?.languageTag)
        assertEquals("speaker-2", returningSecondSpeaker?.speakerId)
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
            engine = engine,
            store = object : TranscriptStore {
                override suspend fun append(segment: TranscriptSegment) {
                    saved += 1
                }
            },
            installedLanguageTags = setOf("en"),
            options = ConversationProcessorOptions(
                nowMillis = { 1L },
                newId = { "unused" },
            ),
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
