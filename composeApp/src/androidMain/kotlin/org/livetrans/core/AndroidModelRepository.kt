package org.livetrans.core

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val UPSTREAM_REVISION = "c2e03f26442ab2e4b9e14c3919a85eede2f86d84"
private const val MODEL_BASE_URL = "https://raw.githubusercontent.com/dkaraush/tinyasr/$UPSTREAM_REVISION/models"
private const val LID_ASSET = "tinylid.bin.gz"
private const val VAD_ASSET = "silero_vad.onnx.gz"
private const val CONNECT_TIMEOUT_MILLIS = 15_000
private const val READ_TIMEOUT_MILLIS = 60_000

class AndroidModelRepository(context: Context) {
    private val directory = File(context.filesDir, "speech-models").apply { mkdirs() }

    fun isInstalled(model: AsrModelPackage): Boolean = File(directory, "${model.id}.tzf").isFile

    fun installedModels(): List<AsrModelPackage> = ASR_MODEL_CATALOG.filter(::isInstalled)

    fun asrFile(model: AsrModelPackage): File = File(directory, "${model.id}.tzf")

    fun lidFile(): File = File(directory, "tinylid.bin")

    fun vadFile(): File = File(directory, "silero_vad.onnx")

    suspend fun install(model: AsrModelPackage) = withContext(Dispatchers.IO) {
        require(ASR_MODEL_CATALOG.any { it.id == model.id }) { "Unknown model package" }
        val asrTarget = asrFile(model)
        if (!asrTarget.isFile) downloadAndInflate(model.assetName, asrTarget)
        ensureFoundationalModels()
    }

    suspend fun ensureFoundationalModels() = withContext(Dispatchers.IO) {
        if (!lidFile().isFile) downloadAndInflate(LID_ASSET, lidFile())
        if (!vadFile().isFile) downloadAndInflate(VAD_ASSET, vadFile())
    }

    suspend fun remove(model: AsrModelPackage) = withContext(Dispatchers.IO) {
        require(ASR_MODEL_CATALOG.any { it.id == model.id }) { "Unknown model package" }
        check(asrFile(model).delete()) { "Could not remove installed model" }
    }

    private fun downloadAndInflate(assetName: String, destination: File) {
        val temporary = File(directory, "${destination.name}.part")
        val connection = (URL("$MODEL_BASE_URL/$assetName").openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MILLIS
            readTimeout = READ_TIMEOUT_MILLIS
            requestMethod = "GET"
        }
        try {
            check(connection.responseCode == HttpURLConnection.HTTP_OK) {
                "Model download failed: HTTP ${connection.responseCode}"
            }
            GZIPInputStream(connection.inputStream).use { input ->
                temporary.outputStream().buffered().use { output -> input.copyTo(output) }
            }
            check(temporary.length() > 0) { "Downloaded model was empty" }
            try {
                Files.move(temporary.toPath(), destination.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), destination.toPath(), REPLACE_EXISTING)
            }
        } finally {
            connection.disconnect()
            temporary.delete()
        }
    }
}
