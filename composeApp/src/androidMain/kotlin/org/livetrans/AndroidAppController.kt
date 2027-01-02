package org.livetrans

import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.livetrans.core.AndroidModelRepository
import org.livetrans.core.AndroidSpeakerIdentifier
import org.livetrans.core.AndroidSpeakerModelRepository
import org.livetrans.core.AndroidTinyAsrEngine
import org.livetrans.core.AndroidTranscriptStore
import org.livetrans.core.AndroidHyMt2Engine
import org.livetrans.core.AndroidHyMt2Repository
import org.livetrans.core.ConversationProcessor
import org.livetrans.core.ConversationProcessorOptions
import org.livetrans.core.MicrophoneCapture
import org.livetrans.core.RecentAudioBuffer
import org.livetrans.core.ASR_MODEL_CATALOG
import org.livetrans.core.TRANSLATION_TARGET_LANGUAGES
import org.livetrans.ui.LiveTransCommand
import org.livetrans.ui.LiveTransState
import org.livetrans.ui.ModelOption

private const val SESSION_STATUS_REFRESH_MILLIS = 250L
private const val AUDIO_EXPIRY_REFRESH_MILLIS = 1_000L
private const val NO_MODELS_STATUS = "Download one or more language packages to begin."
private const val SETTINGS_PREFERENCES = "live_trans_settings"
private const val TRANSLATION_TARGET_KEY = "translation_target_language"

class AndroidAppController(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val repository = AndroidModelRepository(appContext)
    private val speakerModelRepository = AndroidSpeakerModelRepository(appContext)
    private val store = AndroidTranscriptStore(appContext)
    private val engine = AndroidTinyAsrEngine(repository)
    private val translationRepository = AndroidHyMt2Repository(appContext)
    private val translationEngine = AndroidHyMt2Engine(translationRepository.modelFile)
    private lateinit var transcriptTranslator: AndroidTranscriptTranslator
    private lateinit var translationModelInstaller: AndroidHyMt2Installer
    private lateinit var speakerModelInstaller: AndroidSpeakerModelInstaller
    private val microphone = MicrophoneCapture(appContext)
    private val recentAudio = RecentAudioBuffer(SystemClock::elapsedRealtime)
    private val transcriptCorrection = AndroidTranscriptCorrection(engine, store, recentAudio)
    private var captureJob: Job? = null
    private var countdownJob: Job? = null
    private var audioExpiryJob: Job? = null
    private var processor: ConversationProcessor? = null
    private var activeSpeakerIdentifier: AndroidSpeakerIdentifier? = null

    private val mutableState = MutableStateFlow(
        LiveTransState(
            models = ASR_MODEL_CATALOG.map {
                ModelOption(it.id, it.displayName, it.languageChoices, it.languageTags, installed = false)
            },
            transcripts = emptyList(),
            isRecording = false,
            status = NO_MODELS_STATUS,
            targetLanguageTag = appContext
                .getSharedPreferences(SETTINGS_PREFERENCES, Context.MODE_PRIVATE)
                .getString(TRANSLATION_TARGET_KEY, null)
                ?.takeIf { target -> TRANSLATION_TARGET_LANGUAGES.any { it.tag == target } },
            translationModelInstalled = translationRepository.isInstalled(),
            translationModelDownloadProgress = translationRepository.partialProgress(),
            speakerModelInstalled = speakerModelRepository.isInstalled(),
            speakerModelDownloadProgress = speakerModelRepository.partialProgress(),
        ),
    )
    val state: StateFlow<LiveTransState> = mutableState.asStateFlow()

    init {
        transcriptTranslator = AndroidTranscriptTranslator(
            translationRepository,
            translationEngine,
            store,
            mutableState,
            scope,
        )
        translationModelInstaller = AndroidHyMt2Installer(
            translationRepository,
            translationEngine,
            mutableState,
            scope,
        )
        speakerModelInstaller = AndroidSpeakerModelInstaller(
            speakerModelRepository,
            mutableState,
            scope,
        ) { stopRecording() }
        translationModelInstaller.preload()
        scope.launch {
            refreshModels()
            mutableState.value = mutableState.value.copy(transcripts = store.loadAll())
        }
    }

    fun installModel(id: String) {
        val model = ASR_MODEL_CATALOG.firstOrNull { it.id == id } ?: return
        scope.launch {
            mutableState.value = mutableState.value.copy(
                status = "Downloading ${model.displayName}…",
                models = mutableState.value.models.map { option ->
                    if (option.id == id) option.copy(isDownloading = true) else option
                },
            )
            try {
                engine.install(model)
                refreshModels()
                mutableState.value = mutableState.value.copy(status = "${model.displayName} is ready for offline use.")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: IOException) {
                mutableState.setFailureStatus("Model install failed", failure)
            } catch (failure: IllegalStateException) {
                mutableState.setFailureStatus("Model install failed", failure)
            } catch (failure: SecurityException) {
                mutableState.setFailureStatus("Model install failed", failure)
            } finally {
                mutableState.value = mutableState.value.copy(
                    models = mutableState.value.models.map { option ->
                        if (option.id == id) {
                            option.copy(
                                installed = repository.isInstalled(model),
                                isDownloading = false,
                                hasPartialDownload = repository.hasPartialDownload(model),
                            )
                        } else {
                            option
                        }
                    },
                )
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
                mutableState.setFailureStatus("Model removal failed", failure)
            } catch (failure: IllegalStateException) {
                mutableState.setFailureStatus("Model removal failed", failure)
            } catch (failure: SecurityException) {
                mutableState.setFailureStatus("Model removal failed", failure)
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
                activeSpeakerIdentifier = if (speakerModelRepository.isInstalled()) {
                    AndroidSpeakerIdentifier(speakerModelRepository.modelFile)
                } else {
                    null
                }
                val activeProcessor = ConversationProcessor(
                    engine = engine,
                    store = store,
                    installedLanguageTags = languageTags,
                    options = ConversationProcessorOptions(
                        nowMillis = SystemClock::elapsedRealtime,
                        timestampMillis = System::currentTimeMillis,
                        newId = { UUID.randomUUID().toString() },
                        speakerIdentifier = activeSpeakerIdentifier,
                    ),
                )
                processor = activeProcessor
                mutableState.value = mutableState.value.copy(isRecording = true, status = "Listening on this device.")
                countdownJob = scope.launch {
                    while (isActive) {
                        updateSessionStatus()
                        delay(SESSION_STATUS_REFRESH_MILLIS)
                    }
                }
                captureJob = scope.launch(Dispatchers.IO) { captureAudio(activeProcessor) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: IOException) {
                mutableState.setFailureStatus("Could not start recording", failure, isRecording = false)
            } catch (failure: IllegalStateException) {
                mutableState.setFailureStatus("Could not start recording", failure, isRecording = false)
            } catch (failure: IllegalArgumentException) {
                mutableState.setFailureStatus("Could not start recording", failure, isRecording = false)
            } catch (failure: SecurityException) {
                mutableState.setFailureStatus("Could not start recording", failure, isRecording = false)
            }
        }
    }

    fun dispatch(command: LiveTransCommand) {
        when (command) {
            LiveTransCommand.OpenSettings -> mutableState.value = mutableState.value.copy(showSettings = true)
            LiveTransCommand.CloseSettings -> mutableState.value = mutableState.value.copy(showSettings = false)
            is LiveTransCommand.FilterLanguages -> {
                mutableState.value = mutableState.value.copy(languageFilter = command.query)
            }
            LiveTransCommand.ClearHistory -> scope.launch {
                recentAudio.clear()
                store.deleteAll()
                mutableState.update {
                    it.copy(
                        transcripts = emptyList(),
                        recentAudioRemainingMillis = emptyMap(),
                        pendingTranslationSegmentIds = emptySet(),
                        status = "Transcript history cleared.",
                    )
                }
            }
            LiveTransCommand.ForceRedetection -> scope.launch {
                processor?.forceRedetection()
                updateSessionStatus()
                mutableState.value = mutableState.value.copy(status = "Will detect language on the next speech.")
            }
            is LiveTransCommand.CorrectTranscript -> scope.launch {
                transcriptCorrection.correct(
                    command.segmentId,
                    command.languageTag,
                    mutableState,
                    transcriptTranslator::queue,
                )
            }
            is LiveTransCommand.SetTranslationTarget -> {
                val languageIsSupported =
                    command.languageTag == null || TRANSLATION_TARGET_LANGUAGES.any { it.tag == command.languageTag }
                require(languageIsSupported)
                appContext.getSharedPreferences(SETTINGS_PREFERENCES, Context.MODE_PRIVATE).edit {
                    if (command.languageTag == null) {
                        remove(TRANSLATION_TARGET_KEY)
                    } else {
                        putString(TRANSLATION_TARGET_KEY, command.languageTag)
                    }
                }
                mutableState.update { it.copy(targetLanguageTag = command.languageTag) }
            }
            LiveTransCommand.DownloadTranslationModel -> translationModelInstaller.download()
            LiveTransCommand.DownloadSpeakerModel -> speakerModelInstaller.download()
            LiveTransCommand.RemoveSpeakerModel -> speakerModelInstaller.remove()
        }
    }


    fun close() {
        scope.coroutineContext[Job]?.invokeOnCompletion {
            activeSpeakerIdentifier?.close()
            activeSpeakerIdentifier = null
            engine.close()
            transcriptTranslator.close()
            store.close()
        }
        recentAudio.clear()
        scope.cancel()
    }

    private suspend fun captureAudio(activeProcessor: ConversationProcessor) {
        try {
            microphone.capture { audio ->
                if (engine.hasSpeech(audio)) {
                    activeProcessor.processSpeech(audio)?.let { segment ->
                        recentAudio.retain(segment.id, audio)
                        scope.launch {
                            mutableState.update { state ->
                                state.copy(
                                    transcripts = listOf(segment) + state.transcripts,
                                    recentAudioRemainingMillis = recentAudio.remainingMillisBySegment(),
                                )
                            }
                            transcriptTranslator.queue(segment)
                            if (audioExpiryJob?.isActive != true) {
                                audioExpiryJob = scope.launch {
                                    while (isActive) {
                                        val remaining = recentAudio.remainingMillisBySegment()
                                        mutableState.update { it.copy(recentAudioRemainingMillis = remaining) }
                                        if (remaining.isEmpty()) break
                                        delay(AUDIO_EXPIRY_REFRESH_MILLIS)
                                    }
                                    audioExpiryJob = null
                                }
                            }
                        }
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: IOException) {
            mutableState.setFailureStatus("Recording stopped", failure)
        } catch (failure: IllegalStateException) {
            mutableState.setFailureStatus("Recording stopped", failure)
        } catch (failure: IllegalArgumentException) {
            mutableState.setFailureStatus("Recording stopped", failure)
        } catch (failure: SecurityException) {
            mutableState.setFailureStatus("Recording stopped", failure)
        } finally {
            countdownJob?.cancel()
            countdownJob = null
            activeProcessor.reset()
            activeSpeakerIdentifier?.close()
            activeSpeakerIdentifier = null
            updateSessionStatus()
            mutableState.value = mutableState.value.copy(isRecording = false)
        }
    }

    private suspend fun stopRecording() {
        captureJob?.cancelAndJoin()
        captureJob = null
        countdownJob?.cancelAndJoin()
        countdownJob = null
        processor?.reset()
        updateSessionStatus()
        mutableState.value = mutableState.value.copy(isRecording = false, status = "Recording stopped.")
    }

    private suspend fun refreshModels() {
        val installedIds = repository.installedModels().mapTo(mutableSetOf()) { it.id }
        val currentState = mutableState.value
        mutableState.value = currentState.copy(
            models = ASR_MODEL_CATALOG.map { model ->
                ModelOption(
                    model.id,
                    model.displayName,
                    model.languageChoices,
                    model.languageTags,
                    model.id in installedIds,
                    currentState.models.firstOrNull { it.id == model.id }?.isDownloading == true,
                    repository.hasPartialDownload(model),
                )
            },
            status = if (currentState.status == NO_MODELS_STATUS && installedIds.isNotEmpty()) {
                "Ready to transcribe."
            } else {
                currentState.status
            },
        )
    }

    private suspend fun updateSessionStatus() {
        val sessionStatus = processor?.status()
        mutableState.value = mutableState.value.copy(
            activeLanguageTag = sessionStatus?.languageTag,
            languageSwitchRemainingMillis = sessionStatus?.languageSwitchRemainingMillis,
        )
    }
}

private fun MutableStateFlow<LiveTransState>.setFailureStatus(
    action: String,
    failure: Throwable,
    isRecording: Boolean? = null,
) {
    value = value.copy(
        isRecording = isRecording ?: value.isRecording,
        status = "$action: ${failure.message}",
    )
}
