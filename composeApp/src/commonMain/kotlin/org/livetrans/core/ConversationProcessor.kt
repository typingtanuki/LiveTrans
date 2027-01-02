package org.livetrans.core

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

const val SPEAKER_PAUSE_MILLIS: Long = 5_000

/** A detected language and text produced for one audio window. */
data class TranscriptSegment(
    val id: String,
    val languageTag: String,
    val text: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val translationText: String? = null,
    val translationLanguageTag: String? = null,
    val speakerId: String? = null,
)
data class ConversationStatus(
    val languageTag: String?,
    val languageSwitchRemainingMillis: Long?,
)

/** Platform adapter for the local tinyasr/tinylid native engine. Audio is mono float PCM at 16 kHz. */
interface LocalSpeechEngine {
    suspend fun detectLanguage(audio: FloatArray, installedLanguageTags: Set<String>): String?
    suspend fun transcribe(audio: FloatArray, languageTag: String): String
}

interface TranscriptStore {
    suspend fun append(segment: TranscriptSegment)
}

/** Clock, ID, and optional speaker-engine dependencies for one recording processor. */
data class ConversationProcessorOptions(
    val nowMillis: () -> Long,
    val newId: () -> String,
    val timestampMillis: () -> Long = nowMillis,
    val speakerIdentifier: SpeakerIdentifier? = null,
)

/**
 * Every speech window is checked for language. Uncertain language detection keeps that speaker's
 * most recent language; the unknown-speaker context resets after a pause longer than five seconds.
 * Silence and empty recognition results never create transcript entries.
 */

class ConversationProcessor(
    private val engine: LocalSpeechEngine,
    private val store: TranscriptStore,
    private val installedLanguageTags: Set<String>,
    private val options: ConversationProcessorOptions,
) {
    private val mutex = Mutex()
    private val languageBySpeaker = mutableMapOf<String?, String>()
    private val lastSpeechBySpeaker = mutableMapOf<String?, Long>()
    private var activeSpeakerId: String? = null
    private var currentLanguage: String? = null
    private var lastSpeechAtMillis: Long? = null

    init {
        require(installedLanguageTags.isNotEmpty()) { "At least one language model must be installed" }
    }

    suspend fun processSpeech(audio: FloatArray): TranscriptSegment? = mutex.withLock {
        require(audio.isNotEmpty()) { "Speech audio must not be empty" }
        val speakerId = options.speakerIdentifier?.identify(audio)
        val currentTime = options.nowMillis()
        val lastSpeech = lastSpeechBySpeaker[speakerId]
        if (lastSpeech != null && currentTime - lastSpeech > SPEAKER_PAUSE_MILLIS) {
            if (speakerId == null) languageBySpeaker.remove(null)
            if (activeSpeakerId == speakerId) {
                currentLanguage = null
                lastSpeechAtMillis = null
            }
        }

        val detectedLanguage = engine.detectLanguage(audio, installedLanguageTags)
            ?.takeIf(installedLanguageTags::contains)
        val language = detectedLanguage ?: languageBySpeaker[speakerId] ?: return@withLock null
        languageBySpeaker[speakerId] = language
        lastSpeechBySpeaker[speakerId] = currentTime
        activeSpeakerId = speakerId
        currentLanguage = language
        lastSpeechAtMillis = currentTime

        val text = engine.transcribe(audio, language).trim()
        if (text.isEmpty()) return@withLock null

        val segment = TranscriptSegment(
            id = options.newId(),
            languageTag = language,
            text = text,
            startedAtMillis = options.timestampMillis(),
            endedAtMillis = options.timestampMillis(),
            speakerId = speakerId,
        )
        store.append(segment)
        segment
    }

    suspend fun forceRedetection() = mutex.withLock {
        languageBySpeaker.clear()
        currentLanguage = null
        lastSpeechAtMillis = null
        activeSpeakerId = null
    }

    suspend fun status(): ConversationStatus = mutex.withLock {
        val language = currentLanguage ?: return@withLock ConversationStatus(null, null)
        val lastSpeech = lastSpeechAtMillis ?: return@withLock ConversationStatus(null, null)
        val elapsed = (options.nowMillis() - lastSpeech).coerceAtLeast(0)
        if (elapsed > SPEAKER_PAUSE_MILLIS) {
            if (activeSpeakerId == null) languageBySpeaker.remove(null)
            currentLanguage = null
            lastSpeechAtMillis = null
            activeSpeakerId = null
            return@withLock ConversationStatus(null, null)
        }
        ConversationStatus(language, (SPEAKER_PAUSE_MILLIS - elapsed).coerceAtLeast(0))
    }

    /** Forget language context when a recording is explicitly stopped or fails. */
    suspend fun reset() = mutex.withLock {
        languageBySpeaker.clear()
        lastSpeechBySpeaker.clear()
        currentLanguage = null
        lastSpeechAtMillis = null
        activeSpeakerId = null
        options.speakerIdentifier?.reset()
    }
}
