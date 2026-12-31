package org.livetrans

import android.content.Context
import android.os.SystemClock
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.livetrans.core.AndroidModelRepository
import org.livetrans.core.AndroidTinyAsrEngine
import org.livetrans.core.AndroidTranscriptStore
import org.livetrans.core.ConversationProcessor
import org.livetrans.core.MicrophoneCapture
import org.livetrans.core.ASR_MODEL_CATALOG
import org.livetrans.core.TranscriptSegment
import org.livetrans.ui.LiveTransState
import org.livetrans.ui.ModelOption

class AndroidAppController(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val repository = AndroidModelRepository(appContext)
    private val store = AndroidTranscriptStore(appContext)
    private val engine = AndroidTinyAsrEngine(repository)
    private val microphone = MicrophoneCapture(appContext)
    private var captureJob: Job? = null
    private var processor: ConversationProcessor? = null

    private val mutableState = MutableStateFlow(
        LiveTransState(
            models = ASR_MODEL_CATALOG.map { ModelOption(it.id, it.displayName, false) },
            transcripts = emptyList(),
            isRecording = false,
            status = "Download one or more language packages to begin.",
        ),
    )
    val state: StateFlow<LiveTransState> = mutableState.asStateFlow()

    init {
        scope.launch {
            refreshModels()
            mutableState.value = mutableState.value.copy(transcripts = store.loadAll())
        }
    }

    fun installModel(id: String) {
        val model = ASR_MODEL_CATALOG.firstOrNull { it.id == id } ?: return
        scope.launch {
            mutableState.value = mutableState.value.copy(status = "Downloading ${model.displayName}…")
            try {
                engine.install(model)
                refreshModels()
                mutableState.value = mutableState.value.copy(status = "${model.displayName} is ready for offline use.")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: IOException) {
                setFailureStatus("Model install failed", failure)
            } catch (failure: IllegalStateException) {
                setFailureStatus("Model install failed", failure)
            } catch (failure: SecurityException) {
                setFailureStatus("Model install failed", failure)
            }
        }
    }

    fun removeModel(id: String) {
        val model = ASR_MODEL_CATALOG.firstOrNull { it.id == id } ?: return
        scope.launch {
            if (mutableState.value.isRecording) stopRecording()
            try {
                engine.remove(model)
                refreshModels()
                mutableState.value = mutableState.value.copy(status = "Removed ${model.displayName}.")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: IOException) {
                setFailureStatus("Model removal failed", failure)
            } catch (failure: IllegalStateException) {
                setFailureStatus("Model removal failed", failure)
            } catch (failure: SecurityException) {
                setFailureStatus("Model removal failed", failure)
            }
        }
    }

    fun toggleRecording() {
        if (mutableState.value.isRecording) {
            scope.launch { stopRecording() }
        } else {
            startRecording()
        }
    }

    fun startRecording() {
        if (mutableState.value.isRecording || captureJob?.isActive == true) return
        scope.launch {
            try {
                engine.openInstalledModels()
                val languageTags = engine.installedLanguageTags()
                check(languageTags.isNotEmpty()) { "Install a language package first" }
                processor = ConversationProcessor(
                    engine = engine,
                    store = store,
                    installedLanguageTags = languageTags,
                    nowMillis = SystemClock::elapsedRealtime,
                    timestampMillis = System::currentTimeMillis,
                    newId = { UUID.randomUUID().toString() },
                )
                mutableState.value = mutableState.value.copy(isRecording = true, status = "Listening on this device.")
                captureJob = scope.launch(Dispatchers.IO) {
                    try {
                        microphone.capture { audio ->
                            if (engine.hasSpeech(audio)) {
                                processor?.processSpeech(audio)?.let(::addTranscript)
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: IOException) {
                        setFailureStatus("Recording stopped", failure)
                    } catch (failure: IllegalStateException) {
                        setFailureStatus("Recording stopped", failure)
                    } catch (failure: IllegalArgumentException) {
                        setFailureStatus("Recording stopped", failure)
                    } catch (failure: SecurityException) {
                        setFailureStatus("Recording stopped", failure)
                    } finally {
                        processor?.reset()
                        mutableState.value = mutableState.value.copy(isRecording = false)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: IOException) {
                setFailureStatus("Could not start recording", failure, isRecording = false)
            } catch (failure: IllegalStateException) {
                setFailureStatus("Could not start recording", failure, isRecording = false)
            } catch (failure: IllegalArgumentException) {
                setFailureStatus("Could not start recording", failure, isRecording = false)
            } catch (failure: SecurityException) {
                setFailureStatus("Could not start recording", failure, isRecording = false)
            }
        }
    }

    fun clearTranscripts() {
        scope.launch {
            store.deleteAll()
            mutableState.value = mutableState.value.copy(
                transcripts = emptyList(),
                status = "Transcript history cleared.",
            )
        }
    }

    fun close() {
        scope.coroutineContext[Job]?.invokeOnCompletion {
            engine.close()
            store.close()
        }
        scope.cancel()
    }

    private suspend fun stopRecording() {
        captureJob?.cancelAndJoin()
        captureJob = null
        processor?.reset()
        mutableState.value = mutableState.value.copy(isRecording = false, status = "Recording stopped.")
    }

    private suspend fun refreshModels() {
        val installedIds = repository.installedModels().mapTo(mutableSetOf()) { it.id }
        mutableState.value = mutableState.value.copy(
            models = ASR_MODEL_CATALOG.map { model ->
                ModelOption(model.id, model.displayName, model.id in installedIds)
            },
        )
    }

    private fun setFailureStatus(action: String, failure: Throwable, isRecording: Boolean? = null) {
        mutableState.value = mutableState.value.copy(
            isRecording = isRecording ?: mutableState.value.isRecording,
            status = "$action: ${failure.message}",
        )
    }

    private fun addTranscript(segment: TranscriptSegment) {
        mutableState.value = mutableState.value.copy(
            transcripts = listOf(segment) + mutableState.value.transcripts,
        )
    }
}
