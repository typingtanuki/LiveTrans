package org.livetrans

import android.database.sqlite.SQLiteException
import com.google.ai.edge.litertlm.LiteRtLmJniException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.livetrans.core.AndroidTranscriptStore
import org.livetrans.core.AndroidTranslateGemmaEngine
import org.livetrans.core.AndroidTranslateGemmaRepository
import org.livetrans.core.TranscriptSegment
import org.livetrans.core.shouldTranslate
import org.livetrans.ui.LiveTransState

private data class TranslationRequest(val segment: TranscriptSegment, val targetLanguageTag: String)

/** Keeps inference off the audio-capture path and serializes access to the local model. */
internal class AndroidTranscriptTranslator(
    private val repository: AndroidTranslateGemmaRepository,
    private val engine: AndroidTranslateGemmaEngine,
    private val store: AndroidTranscriptStore,
    private val state: MutableStateFlow<LiveTransState>,
    scope: CoroutineScope,
) {
    private val requests = Channel<TranslationRequest>(Channel.UNLIMITED)

    init {
        scope.launch(Dispatchers.IO) {
            for (request in requests) process(request)
        }
    }

    fun queue(segment: TranscriptSegment) {
        val target = state.value.targetLanguageTag ?: return
        if (!repository.isInstalled() || !shouldTranslate(segment.languageTag, target)) return
        state.update { it.copy(pendingTranslationSegmentIds = it.pendingTranslationSegmentIds + segment.id) }
        if (requests.trySend(TranslationRequest(segment, target)).isFailure) clearPending(segment.id)
    }

    fun close() {
        requests.close()
        engine.close()
    }

    private suspend fun process(request: TranslationRequest) {
        try {
            if (!isCurrentRequest(request)) return
            val translatedText = engine.translate(
                request.segment.text,
                request.segment.languageTag,
                request.targetLanguageTag,
            )
            if (translatedText.isBlank()) return
            storeTranslation(request, translatedText)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: LiteRtLmJniException) {
            state.update { it.copy(status = "Local translation failed: ${failure.message}") }
        } catch (failure: IllegalStateException) {
            state.update { it.copy(status = "Local translation failed: ${failure.message}") }
        } catch (failure: IllegalArgumentException) {
            state.update { it.copy(status = "Local translation failed: ${failure.message}") }
        } catch (failure: SecurityException) {
            state.update { it.copy(status = "Local translation failed: ${failure.message}") }
        } catch (failure: SQLiteException) {
            state.update { it.copy(status = "Could not save translation: ${failure.message}") }
        } finally {
            clearPending(request.segment.id)
        }
    }

    private fun isCurrentRequest(request: TranslationRequest): Boolean {
        val current = state.value
        val segment = current.transcripts.firstOrNull { it.id == request.segment.id }
        val segmentMatches = segment?.let {
            it.text == request.segment.text && it.languageTag == request.segment.languageTag
        } == true
        return repository.isInstalled() &&
            current.targetLanguageTag == request.targetLanguageTag &&
            shouldTranslate(request.segment.languageTag, request.targetLanguageTag) &&
            segmentMatches
    }

    private suspend fun storeTranslation(request: TranslationRequest, translatedText: String) {
        val current = state.value
        val segment = current.transcripts.firstOrNull { it.id == request.segment.id } ?: return
        if (
            current.targetLanguageTag != request.targetLanguageTag ||
            segment.text != request.segment.text ||
            segment.languageTag != request.segment.languageTag
        ) {
            return
        }
        val translated = segment.copy(
            translationText = translatedText,
            translationLanguageTag = request.targetLanguageTag,
        )
        if (store.update(translated)) {
            state.update { latest ->
                latest.copy(
                    transcripts = latest.transcripts.map { item -> if (item.id == translated.id) translated else item },
                )
            }
        }
    }

    private fun clearPending(segmentId: String) {
        state.update { it.copy(pendingTranslationSegmentIds = it.pendingTranslationSegmentIds - segmentId) }
    }
}
