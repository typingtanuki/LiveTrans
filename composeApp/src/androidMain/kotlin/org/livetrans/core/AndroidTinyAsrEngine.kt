package org.livetrans.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class AndroidTinyAsrEngine(
    private val repository: AndroidModelRepository,
    private val native: TinyAsrNative = TinyAsrNative(),
) : LocalSpeechEngine, AutoCloseable {
    private val mutex = Mutex()
    private val repositoryMutex = Mutex()
    private var activeModel: LoadedModel? = null
    private var lidHandle = 0L

    suspend fun openInstalledModels() = withContext(Dispatchers.IO) {
        repositoryMutex.withLock {
            mutex.withLock {
                if (lidHandle == 0L && repository.installedModels().isNotEmpty()) {
                    repository.ensureFoundationalModels()
                    lidHandle =
                        native.nativeCreateLid(repository.lidFile().absolutePath, repository.vadFile().absolutePath)
                    check(lidHandle != 0L) { "Could not load the local language detector" }
                }
            }
        }
    }

    suspend fun install(model: AsrModelPackage) = withContext(Dispatchers.IO) {
        repositoryMutex.withLock {
            repository.install(model)
            mutex.withLock {
                if (lidHandle == 0L) {
                    lidHandle =
                        native.nativeCreateLid(repository.lidFile().absolutePath, repository.vadFile().absolutePath)
                    check(lidHandle != 0L) { "Could not load the local language detector" }
                }
            }
        }
    }

    suspend fun remove(model: AsrModelPackage) = withContext(Dispatchers.IO) {
        repositoryMutex.withLock {
            mutex.withLock {
                if (activeModel?.id == model.id) closeActiveModel()
                repository.remove(model)
                if (repository.installedModels().isEmpty() && lidHandle != 0L) {
                    native.nativeCloseLid(lidHandle)
                    lidHandle = 0L
                }
            }
        }
    }


    suspend fun installedLanguageTags(): Set<String> = withContext(Dispatchers.IO) {
        repository.installedModels().flatMapTo(mutableSetOf()) { it.languageTags }
    }

    suspend fun hasSpeech(audio: FloatArray): Boolean = mutex.withLock {
        lidHandle != 0L && native.nativeHasSpeech(lidHandle, audio)
    }

    override suspend fun detectLanguage(
        audio: FloatArray,
        installedLanguageTags: Set<String>,
    ): String? = mutex.withLock {
        if (lidHandle == 0L || installedLanguageTags.isEmpty()) return@withLock null
        native.nativeDetectLanguage(lidHandle, audio, installedLanguageTags.joinToString(","))
            ?.takeIf(installedLanguageTags::contains)
    }

    override suspend fun transcribe(audio: FloatArray, languageTag: String): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            val model = ASR_MODEL_CATALOG.firstOrNull { candidate ->
                repository.isInstalled(candidate) &&
                    candidate.languageTags.any { it.equals(languageTag, ignoreCase = true) }
            } ?: return@withLock ""
            val loaded = activeModel?.takeIf { it.id == model.id } ?: loadModel(model)
            native.nativeTranscribe(loaded.handle, languageTag, audio).orEmpty()
        }
    }

    override fun close() {
        closeActiveModel()
        if (lidHandle != 0L) native.nativeCloseLid(lidHandle)
        lidHandle = 0L
    }

    private fun loadModel(model: AsrModelPackage): LoadedModel {
        closeActiveModel()
        val handle = native.nativeCreateAsr(repository.asrFile(model).absolutePath, repository.vadFile().absolutePath)
        check(handle != 0L) { "Could not load ${model.displayName} model" }
        val languages = native.nativeLanguages(handle)?.split(',')?.filter(String::isNotBlank).orEmpty()
        if (languages.isEmpty()) {
            native.nativeCloseAsr(handle)
            error("The ${model.displayName} model contains no language entries")
        }
        return LoadedModel(model.id, handle).also { activeModel = it }
    }

    private fun closeActiveModel() {
        activeModel?.let { native.nativeCloseAsr(it.handle) }
        activeModel = null
    }

    private data class LoadedModel(val id: String, val handle: Long)
}
