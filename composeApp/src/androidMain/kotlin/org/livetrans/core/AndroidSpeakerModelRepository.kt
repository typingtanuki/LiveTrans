package org.livetrans.core

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

private const val SPEAKER_MODEL_SIZE_BYTES = 28_281_165L
private const val SPEAKER_MODEL_SHA256 = "53cab20ba8f2eb2f6e2d89ecc18e88ef3222169b61b4419cbc13666744a4574b"
private const val SPEAKER_MODEL_URL =
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/" +
        "3dspeaker_speech_campplus_sv_zh_en_16k-common_advanced.onnx"
private const val CONNECT_TIMEOUT_MILLIS = 15_000
private const val READ_TIMEOUT_MILLIS = 60_000
private const val BUFFER_SIZE_BYTES = 64 * 1024
private const val BYTE_MASK = 0xff

/** Downloads and verifies the optional Apache-2.0 3D-Speaker CAM++ model. */
class AndroidSpeakerModelRepository(context: Context) {
    private val directory = File(context.filesDir, "speaker-models").apply { mkdirs() }
    val modelFile = File(directory, "speaker-campplus.onnx")
    private val downloader = VerifiedSpeakerModelDownload(directory, modelFile)

    fun isInstalled(): Boolean = modelFile.isFile && modelFile.length() == SPEAKER_MODEL_SIZE_BYTES

    fun partialProgress(): Float? = File(directory, "${modelFile.name}.part").length()
        .takeIf { it > 0 && !isInstalled() }
        ?.div(SPEAKER_MODEL_SIZE_BYTES.toFloat())
        ?.coerceIn(0f, 1f)

    suspend fun download(onProgress: (Long, Long) -> Unit) = downloader.download(onProgress)

    suspend fun remove() = downloader.remove()
}

private class VerifiedSpeakerModelDownload(
    private val directory: File,
    private val modelFile: File,
) {
    private val partialFile = File(directory, "${modelFile.name}.part")

    suspend fun download(onProgress: (Long, Long) -> Unit) = withContext(Dispatchers.IO) {
        if (modelFile.isFile && modelFile.length() == SPEAKER_MODEL_SIZE_BYTES) return@withContext
        if (partialFile.length() > SPEAKER_MODEL_SIZE_BYTES) partialFile.delete()
        if (partialFile.length() == SPEAKER_MODEL_SIZE_BYTES) {
            if (sha256(partialFile) == SPEAKER_MODEL_SHA256) {
                installPartial()
                return@withContext
            }
            partialFile.delete()
        }

        val digest = newSha256()
        var downloaded = partialFile.length()
        if (downloaded > 0) updateDigest(partialFile, digest)
        onProgress(downloaded, SPEAKER_MODEL_SIZE_BYTES)
        downloaded = downloadResumable(digest, downloaded, onProgress)
        check(downloaded == SPEAKER_MODEL_SIZE_BYTES) { "Downloaded speaker model has an unexpected size" }
        val verified = digest.toHexString() == SPEAKER_MODEL_SHA256
        if (!verified) partialFile.delete()
        check(verified) { "Downloaded speaker model failed SHA-256 verification" }
        installPartial()
    }

    suspend fun remove() = withContext(Dispatchers.IO) {
        check(!modelFile.exists() || modelFile.delete()) { "Could not remove speaker model" }
        partialFile.delete()
    }

    private suspend fun downloadResumable(
        digest: MessageDigest,
        startingOffset: Long,
        onProgress: (Long, Long) -> Unit,
    ): Long {
        var downloaded = startingOffset
        while (true) {
            val connection = (URL(SPEAKER_MODEL_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MILLIS
                readTimeout = READ_TIMEOUT_MILLIS
                requestMethod = "GET"
                instanceFollowRedirects = true
                if (downloaded > 0) setRequestProperty("Range", "bytes=$downloaded-")
            }
            try {
                when (
                    downloadResumeAction(
                        downloaded,
                        connection.responseCode,
                        connection.getHeaderField("Content-Range"),
                    )
                ) {
                    DownloadResume.APPEND -> return writeResponse(connection, digest, downloaded, onProgress)
                    DownloadResume.RESTART -> {
                        digest.reset()
                        return writeResponse(connection, digest, 0L, onProgress)
                    }
                    DownloadResume.RETRY_FROM_ZERO -> {
                        partialFile.delete()
                        digest.reset()
                        downloaded = 0
                    }
                    DownloadResume.REJECT -> error("Speaker model download response cannot be resumed")
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    private suspend fun writeResponse(
        connection: HttpURLConnection,
        digest: MessageDigest,
        offset: Long,
        onProgress: (Long, Long) -> Unit,
    ): Long {
        val append = offset > 0
        connection.inputStream.use { input ->
            FileOutputStream(partialFile, append).buffered().use { output ->
                return copyBytes(input, output, digest, offset, onProgress)
            }
        }
    }

    private suspend fun copyBytes(
        input: InputStream,
        output: java.io.OutputStream,
        digest: MessageDigest,
        startingOffset: Long,
        onProgress: (Long, Long) -> Unit,
    ): Long {
        val buffer = ByteArray(BUFFER_SIZE_BYTES)
        var total = startingOffset
        while (true) {
            coroutineContext.ensureActive()
            val count = input.read(buffer)
            if (count < 0) return total
            output.write(buffer, 0, count)
            digest.update(buffer, 0, count)
            total += count
            onProgress(total, SPEAKER_MODEL_SIZE_BYTES)
        }
    }

    private suspend fun updateDigest(file: File, digest: MessageDigest) {
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(BUFFER_SIZE_BYTES)
            while (true) {
                coroutineContext.ensureActive()
                val count = input.read(buffer)
                if (count < 0) return
                digest.update(buffer, 0, count)
            }
        }
    }

    private suspend fun sha256(file: File): String = newSha256().also { updateDigest(file, it) }.toHexString()

    private fun installPartial() {
        try {
            Files.move(partialFile.toPath(), modelFile.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(partialFile.toPath(), modelFile.toPath(), REPLACE_EXISTING)
        }
    }

    private fun newSha256(): MessageDigest =
        try {
            MessageDigest.getInstance("SHA-256")
        } catch (failure: NoSuchAlgorithmException) {
            throw IllegalStateException("SHA-256 is unavailable", failure)
        }
}

private fun MessageDigest.toHexString(): String = digest().joinToString("") {
    "%02x".format(it.toInt() and BYTE_MASK)
}
