package org.livetrans

import com.google.ai.edge.litertlm.LiteRtLmJniException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.livetrans.core.AndroidHyMt2Engine
import org.livetrans.core.AndroidHyMt2Repository
import org.livetrans.ui.LiveTransState

/** Owns user-triggered download state for the optional local translation model. */
internal class AndroidHyMt2Installer(
    private val repository: AndroidHyMt2Repository,
    private val engine: AndroidHyMt2Engine,
    private val state: MutableStateFlow<LiveTransState>,
    private val scope: CoroutineScope,
) {
    private var downloadJob: Job? = null
    private var preloadJob: Job? = null

    fun preload() {
        if (!repository.isInstalled() || preloadJob?.isActive == true) return
        preloadJob = scope.launch(Dispatchers.IO) {
            try {
                engine.preload()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: LiteRtLmJniException) {
                reportPreloadFailure(failure)
            } catch (failure: IllegalStateException) {
                reportPreloadFailure(failure)
            } catch (failure: IllegalArgumentException) {
                reportPreloadFailure(failure)
            } catch (failure: SecurityException) {
                reportPreloadFailure(failure)
            }
        }
    }

    fun download() {
        if (downloadJob?.isActive == true || repository.isInstalled()) return
        downloadJob = scope.launch {
            state.update {
                it.copy(
                    translationModelDownloading = true,
                    translationModelDownloadProgress = null,
                    status = "Downloading Hy-MT2 1.8B (~1.83 GB)…",
                )
            }
            try {
                repository.download { downloaded, total ->
                    state.update {
                        it.copy(translationModelDownloadProgress = (downloaded.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
                state.update {
                    it.copy(
                        translationModelInstalled = true,
                        translationModelDownloading = false,
                        translationModelDownloadProgress = null,
                        status = "Hy-MT2 is ready for offline use.",
                    )
                }
                preload()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: IOException) {
                state.update { it.copy(status = "Hy-MT2 download failed: ${failure.message}") }
            } catch (failure: IllegalStateException) {
                state.update { it.copy(status = "Hy-MT2 download failed: ${failure.message}") }
            } catch (failure: SecurityException) {
                state.update { it.copy(status = "Hy-MT2 download failed: ${failure.message}") }
            } finally {
                state.update {
                    it.copy(
                        translationModelDownloading = false,
                        translationModelDownloadProgress =
                            if (repository.isInstalled()) null else repository.partialProgress(),
                    )
                }
            }
        }
    }

    private fun reportPreloadFailure(failure: Exception) {
        state.update { it.copy(status = "Hy-MT2 preload failed: ${failure.message}") }
    }
}
