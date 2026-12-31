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

/** Serialized, lazy CPU-backed TranslateGemma runtime for the downloaded LiteRT-LM model. */
class AndroidTranslateGemmaEngine(private val modelFile: File) : AutoCloseable {
    private val mutex = Mutex()
    private var engine: Engine? = null

    suspend fun translate(text: String, sourceLanguageTag: String, targetLanguageTag: String): String =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                check(modelFile.isFile) { "TranslateGemma model is not installed" }
                val runtime = engine ?: Engine(
                    EngineConfig(modelPath = modelFile.absolutePath, backend = Backend.CPU()),
                ).also {
                    it.initialize()
                    engine = it
                }
                runtime.createConversation().use { conversation ->
                    conversation.sendMessage(
                        Message.user(translateGemmaPrompt(sourceLanguageTag, targetLanguageTag, text)),
                    ).toString().trim()
                }
            }
        }

    override fun close() {
        engine?.close()
        engine = null
    }
}
