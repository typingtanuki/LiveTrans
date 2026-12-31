package org.livetrans.core

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val LID_ASSET = "tinylid.bin.gz"
private const val VAD_ASSET = "silero_vad.onnx.gz"
class AndroidModelRepository(context: Context) {
    private val directory = File(context.filesDir, "speech-models").apply { mkdirs() }
    private val downloader = AndroidGzipModelDownloader(directory)

    fun isInstalled(model: AsrModelPackage): Boolean = File(directory, "${model.id}.tzf").isFile

    fun hasPartialDownload(model: AsrModelPackage): Boolean =
        (!asrFile(model).isFile && downloader.hasPartialDownload(asrFile(model))) ||
            (!lidFile().isFile && downloader.hasPartialDownload(lidFile())) ||
            (!vadFile().isFile && downloader.hasPartialDownload(vadFile()))

    fun installedModels(): List<AsrModelPackage> = ASR_MODEL_CATALOG.filter(::isInstalled)

    fun asrFile(model: AsrModelPackage): File = File(directory, "${model.id}.tzf")

    fun lidFile(): File = File(directory, "tinylid.bin")

    fun vadFile(): File = File(directory, "silero_vad.onnx")

    suspend fun install(model: AsrModelPackage) = withContext(Dispatchers.IO) {
        require(ASR_MODEL_CATALOG.any { it.id == model.id }) { "Unknown model package" }
        ensureFoundationalModels()
        val asrTarget = asrFile(model)
        if (!asrTarget.isFile) {
            downloader.install(model.assetName, asrTarget)
        } else {
            downloader.deletePartial(asrTarget)
        }
    }

    suspend fun ensureFoundationalModels() = withContext(Dispatchers.IO) {
        if (!lidFile().isFile) downloader.install(LID_ASSET, lidFile())
        if (!vadFile().isFile) downloader.install(VAD_ASSET, vadFile())
    }

    suspend fun remove(model: AsrModelPackage) = withContext(Dispatchers.IO) {
        require(ASR_MODEL_CATALOG.any { it.id == model.id }) { "Unknown model package" }
        check(asrFile(model).delete()) { "Could not remove installed model" }
    }
}
