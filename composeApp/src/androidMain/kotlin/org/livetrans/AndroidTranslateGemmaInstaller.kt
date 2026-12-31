package org.livetrans

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.livetrans.core.AndroidTranslateGemmaRepository
import org.livetrans.ui.LiveTransState

/** Owns user-triggered download state for the optional local translation model. */
internal class AndroidTranslateGemmaInstaller(
    private val repository: AndroidTranslateGemmaRepository,
    private val state: MutableStateFlow<LiveTransState>,
    private val scope: CoroutineScope,
) {
    private var downloadJob: Job? = null

    fun download() {
        if (downloadJob?.isActive == true || repository.isInstalled()) return
        downloadJob = scope.launch {
            state.update {
                it.copy(
                    translationModelDownloading = true,
                    translationModelDownloadProgress = null,
                    status = "Downloading TranslateGemma 4B (~2 GB)…",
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
                        status = "TranslateGemma is ready for offline use.",
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: IOException) {
                state.update { it.copy(status = "TranslateGemma download failed: ${failure.message}") }
            } catch (failure: IllegalStateException) {
                state.update { it.copy(status = "TranslateGemma download failed: ${failure.message}") }
            } catch (failure: SecurityException) {
                state.update { it.copy(status = "TranslateGemma download failed: ${failure.message}") }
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
}
