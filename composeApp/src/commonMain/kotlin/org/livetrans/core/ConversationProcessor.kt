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

/**
 * Every speech window is checked for language. An uncertain or unsupported result keeps the
 * current language; a pause strictly longer than five seconds clears that context for redetection.
 * Silence and empty recognition results never create transcript entries.
 */
class ConversationProcessor(
    private val engine: LocalSpeechEngine,
    private val store: TranscriptStore,
    private val installedLanguageTags: Set<String>,
    private val nowMillis: () -> Long,
    private val newId: () -> String,
    private val timestampMillis: () -> Long = nowMillis,
) {
    private val mutex = Mutex()
    private var currentLanguage: String? = null
    private var lastSpeechAtMillis: Long? = null

    init {
        require(installedLanguageTags.isNotEmpty()) { "At least one language model must be installed" }
    }

    suspend fun processSpeech(audio: FloatArray): TranscriptSegment? = mutex.withLock {
        require(audio.isNotEmpty()) { "Speech audio must not be empty" }
        val currentTime = nowMillis()
        if (lastSpeechAtMillis?.let { currentTime - it > SPEAKER_PAUSE_MILLIS } == true) {
            currentLanguage = null
            lastSpeechAtMillis = null
        }

        val detectedLanguage = engine.detectLanguage(audio, installedLanguageTags)
            ?.takeIf(installedLanguageTags::contains)
        val language = detectedLanguage ?: currentLanguage ?: return@withLock null
        currentLanguage = language
        lastSpeechAtMillis = currentTime

        val text = engine.transcribe(audio, language).trim()
        if (text.isEmpty()) return@withLock null

        val segment = TranscriptSegment(
            id = newId(),
            languageTag = language,
            text = text,
            startedAtMillis = timestampMillis(),
            endedAtMillis = timestampMillis(),
        )
        store.append(segment)
        segment
    }

    suspend fun forceRedetection() = mutex.withLock {
        currentLanguage = null
        lastSpeechAtMillis = null
    }

    suspend fun status(): ConversationStatus = mutex.withLock {
        val language = currentLanguage ?: return@withLock ConversationStatus(null, null)
        val lastSpeech = lastSpeechAtMillis ?: return@withLock ConversationStatus(null, null)
        val elapsed = (nowMillis() - lastSpeech).coerceAtLeast(0)
        if (elapsed > SPEAKER_PAUSE_MILLIS) {
            currentLanguage = null
            lastSpeechAtMillis = null
            return@withLock ConversationStatus(null, null)
        }
        ConversationStatus(language, (SPEAKER_PAUSE_MILLIS - elapsed).coerceAtLeast(0))
    }

    /** Forget language context when a recording is explicitly stopped or fails. */
    suspend fun reset() = mutex.withLock {
        currentLanguage = null
        lastSpeechAtMillis = null
    }
}
