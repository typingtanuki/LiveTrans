package org.livetrans.core

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Serialized GPU-backed Hy-MT2 runtime; preload initializes the installed model off the main thread. */
class AndroidHyMt2Engine(private val modelFile: File) : AutoCloseable {
    private val mutex = Mutex()
    private var engine: Engine? = null

    suspend fun preload() = withContext(Dispatchers.IO) {
        mutex.withLock { initializedEngine() }
    }

    suspend fun translate(text: String, targetLanguageTag: String): String =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                initializedEngine().createConversation().use { conversation ->
                    conversation.sendMessage(
                        Message.user(hyMt2Prompt(targetLanguageTag, text)),
                    ).toString().trim()
                }
            }
        }

    private fun initializedEngine(): Engine {
        check(modelFile.isFile) { "Hy-MT2 model is not installed" }
        return engine ?: Engine(
            EngineConfig(modelPath = modelFile.absolutePath, backend = Backend.GPU()),
        ).also {
            it.initialize()
            engine = it
        }
    }

    override fun close() {
        engine?.close()
        engine = null
    }
}
