package org.livetrans

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.livetrans.core.AndroidTranscriptStore
import org.livetrans.core.AndroidTinyAsrEngine
import org.livetrans.core.RecentAudioBuffer
import org.livetrans.core.TranscriptSegment
import org.livetrans.ui.LiveTransState

internal class AndroidTranscriptCorrection(
    private val engine: AndroidTinyAsrEngine,
    private val store: AndroidTranscriptStore,
    private val recentAudio: RecentAudioBuffer,
) {
    suspend fun correct(
        segmentId: String,
        languageTag: String,
        state: MutableStateFlow<LiveTransState>,
        onCorrected: (TranscriptSegment) -> Unit,
    ) {
        val segment = state.value.transcripts.firstOrNull { it.id == segmentId } ?: return
        val audio = recentAudio.audioFor(segmentId)
        if (audio == null) {
            state.update {
                it.copy(
                    recentAudioRemainingMillis = it.recentAudioRemainingMillis - segmentId,
                    status = "Audio for that segment has expired.",
                )
            }
            return
        }

        state.update { it.copy(correctingSegmentIds = it.correctingSegmentIds + segmentId) }
        try {
            val correctedText = engine.transcribe(audio, languageTag)
            if (correctedText.isBlank()) {
                state.update { it.copy(status = "No speech was recognized in that language.") }
            } else {
                val corrected = segment.copy(
                    languageTag = languageTag,
                    text = correctedText,
                    translationText = null,
                    translationLanguageTag = null,
                )
                if (store.update(corrected)) {
                    state.update { current ->
                        current.copy(
                            transcripts = current.transcripts.map { candidate ->
                                if (candidate.id == corrected.id) corrected else candidate
                            },
                            status = "Transcript language changed to $languageTag.",
                        )
                    }
                    onCorrected(corrected)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: IOException) {
            state.update { it.copy(status = "Could not re-transcribe segment: ${failure.message}") }
        } catch (failure: IllegalStateException) {
            state.update { it.copy(status = "Could not re-transcribe segment: ${failure.message}") }
        } catch (failure: IllegalArgumentException) {
            state.update { it.copy(status = "Could not re-transcribe segment: ${failure.message}") }
        } finally {
            state.update { it.copy(correctingSegmentIds = it.correctingSegmentIds - segmentId) }
        }
    }
}
