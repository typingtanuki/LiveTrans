package org.livetrans

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.livetrans.core.AndroidSpeakerModelRepository
import org.livetrans.ui.LiveTransState

/** Owns download and removal lifecycle for the optional local speaker model. */
internal class AndroidSpeakerModelInstaller(
    private val repository: AndroidSpeakerModelRepository,
    private val state: MutableStateFlow<LiveTransState>,
    private val scope: CoroutineScope,
    private val stopRecording: suspend () -> Unit,
) {
    private var downloadJob: Job? = null

    fun download() {
        if (downloadJob?.isActive == true || repository.isInstalled()) return
        downloadJob = scope.launch {
            state.update {
                it.copy(
                    speakerModelDownloading = true,
                    speakerModelDownloadProgress = repository.partialProgress(),
                    status = "Downloading speaker identification model (~28 MB)…",
                )
            }
            try {
                repository.download { downloaded, total ->
                    state.update {
                        it.copy(
                            speakerModelDownloadProgress =
                                (downloaded.toFloat() / total).coerceIn(0f, 1f),
                        )
                    }
                }
                state.update {
                    it.copy(
                        speakerModelInstalled = true,
                        speakerModelDownloading = false,
                        speakerModelDownloadProgress = null,
                        status = "Speaker identification is ready for new recordings.",
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: IOException) {
                reportFailure("Speaker model download failed", failure)
            } catch (failure: IllegalStateException) {
                reportFailure("Speaker model download failed", failure)
            } catch (failure: SecurityException) {
                reportFailure("Speaker model download failed", failure)
            } finally {
                state.update {
                    it.copy(
                        speakerModelInstalled = repository.isInstalled(),
                        speakerModelDownloading = false,
                        speakerModelDownloadProgress = repository.partialProgress(),
                    )
                }
            }
        }
    }

    fun remove() {
        scope.launch {
            try {
                downloadJob?.cancelAndJoin()
                if (state.value.isRecording) stopRecording()
                repository.remove()
                state.update {
                    it.copy(
                        speakerModelInstalled = false,
                        speakerModelDownloadProgress = null,
                        status = "Removed speaker identification model.",
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: IOException) {
                reportFailure("Speaker model removal failed", failure)
            } catch (failure: IllegalStateException) {
                reportFailure("Speaker model removal failed", failure)
            } catch (failure: SecurityException) {
                reportFailure("Speaker model removal failed", failure)
            }
        }
    }

    private fun reportFailure(action: String, failure: Exception) {
        state.update { it.copy(status = "$action: ${failure.message}") }
    }
}
