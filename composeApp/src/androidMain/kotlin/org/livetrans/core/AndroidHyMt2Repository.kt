package org.livetrans.core

import android.content.Context
import java.io.File
import java.io.FileOutputStream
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

private const val MODEL_REVISION = "f61d275c76d097fa9b3728bd51ff8ade4c3328b6"
private const val MODEL_PATH = "Hy-MT2-1.8B_int8.litertlm"
private const val MODEL_SHA256 = "275ff52bf04c4d577e1bf48733daa77d873d78b0637841574d7a10e1560a011a"
private const val MODEL_SIZE_BYTES = 1_827_026_224L
private const val MODEL_URL =
    "https://huggingface.co/litert-community/Hy-MT2-1.8B/resolve/$MODEL_REVISION/$MODEL_PATH"
private const val LEGACY_MODEL_FILE_NAME = "translategemma-4b-it-int4-generic.litertlm"
private const val CONNECT_TIMEOUT_MILLIS = 15_000
private const val READ_TIMEOUT_MILLIS = 60_000
private const val BUFFER_SIZE_BYTES = 64 * 1024
private const val PROGRESS_INTERVAL_BYTES = 4 * 1024 * 1024L
private const val BYTE_MASK = 0xff

/** Downloads the pinned LiteRT-LM conversion of Tencent Hy-MT2-1.8B. */
class AndroidHyMt2Repository(context: Context) {
    private val directory = File(context.filesDir, "translation-models").apply { mkdirs() }
    val modelFile = File(directory, MODEL_PATH)

    fun isInstalled(): Boolean = modelFile.isFile && modelFile.length() == MODEL_SIZE_BYTES

    fun partialProgress(): Float? {
        val partialLength = File(directory, "${modelFile.name}.part").length()
        return partialLength.takeIf { it > 0 && !isInstalled() }
            ?.div(MODEL_SIZE_BYTES.toFloat())
            ?.coerceIn(0f, 1f)
    }

    suspend fun download(onProgress: (Long, Long) -> Unit) = withContext(Dispatchers.IO) {
        if (isInstalled()) return@withContext
        val temporary = File(directory, "${modelFile.name}.part")
        if (prepareCompletePartial(temporary)) return@withContext

        val digest = newSha256()
        var downloaded = temporary.length()
        if (downloaded > 0) updateDigest(temporary, digest)
        onProgress(downloaded, MODEL_SIZE_BYTES)
        downloaded = downloadResumable(temporary, digest, downloaded, onProgress)
        check(temporary.length() == MODEL_SIZE_BYTES) { "Downloaded translation model has an unexpected size" }
        val verified = digest.toHexString() == MODEL_SHA256
        if (!verified) temporary.delete()
        check(verified) { "Downloaded translation model failed SHA-256 verification" }
        installPartial(temporary)
    }

    private suspend fun prepareCompletePartial(temporary: File): Boolean {
        if (temporary.length() > MODEL_SIZE_BYTES) temporary.delete()
        val completePartial = if (temporary.length() == MODEL_SIZE_BYTES) {
            val digest = newSha256()
            updateDigest(temporary, digest)
            digest.toHexString() == MODEL_SHA256
        } else {
            false
        }
        if (completePartial) {
            installPartial(temporary)
            return true
        }
        if (temporary.length() == MODEL_SIZE_BYTES) temporary.delete()
        return false
    }

    private suspend fun downloadResumable(
        temporary: File,
        digest: MessageDigest,
        startingOffset: Long,
        onProgress: (Long, Long) -> Unit,
    ): Long {
        var downloaded = startingOffset
        var complete = false
        while (!complete) {
            val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MILLIS
                readTimeout = READ_TIMEOUT_MILLIS
                requestMethod = "GET"
                instanceFollowRedirects = true
                if (downloaded > 0) setRequestProperty("Range", "bytes=$downloaded-")
            }
            try {
                val action = downloadResumeAction(
                    downloaded,
                    connection.responseCode,
                    connection.getHeaderField("Content-Range"),
                )
                val offset = responseOffset(action, temporary, digest, downloaded)
                if (offset == null) {
                    downloaded = 0
                } else {
                    downloaded = writeDownloadResponse(connection, temporary, digest, offset, onProgress)
                    complete = true
                }
            } finally {
                connection.disconnect()
            }
        }
        return downloaded
    }

    private fun responseOffset(
        action: DownloadResume,
        temporary: File,
        digest: MessageDigest,
        downloaded: Long,
    ): Long? =
        when (action) {
            DownloadResume.APPEND -> downloaded
            DownloadResume.RESTART -> 0L.also { digest.reset() }
            DownloadResume.RETRY_FROM_ZERO -> {
                temporary.delete()
                digest.reset()
                null
            }
            DownloadResume.REJECT -> error("Translation model download response cannot be resumed")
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

    private fun MessageDigest.toHexString(): String =
        digest().joinToString("") { "%02x".format(it.toInt() and BYTE_MASK) }

    private fun installPartial(temporary: File) {
        try {
            Files.move(temporary.toPath(), modelFile.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary.toPath(), modelFile.toPath(), REPLACE_EXISTING)
        }
        File(directory, LEGACY_MODEL_FILE_NAME).delete()
        File(directory, "$LEGACY_MODEL_FILE_NAME.part").delete()
    }
}
private fun newSha256(): MessageDigest =
    try {
        MessageDigest.getInstance("SHA-256")
    } catch (failure: NoSuchAlgorithmException) {
        throw IllegalStateException("SHA-256 is unavailable", failure)
    }

private suspend fun writeDownloadResponse(
    connection: HttpURLConnection,
    temporary: File,
    digest: MessageDigest,
    offset: Long,
    onProgress: (Long, Long) -> Unit,
): Long {
    val append = offset > 0
    connection.inputStream.use { input ->
        FileOutputStream(temporary, append).buffered().use { output ->
            return copyDownloadedBytes(input, output, digest, offset, onProgress)
        }
    }
}

private suspend fun copyDownloadedBytes(
    input: java.io.InputStream,
    output: java.io.OutputStream,
    digest: MessageDigest,
    startingOffset: Long,
    onProgress: (Long, Long) -> Unit,
): Long {
    val buffer = ByteArray(BUFFER_SIZE_BYTES)
    var downloaded = startingOffset
    var lastReportedBytes = startingOffset
    while (true) {
        coroutineContext.ensureActive()
        val count = input.read(buffer)
        if (count < 0) return downloaded
        output.write(buffer, 0, count)
        digest.update(buffer, 0, count)
        downloaded += count
        if (
            downloaded - lastReportedBytes >= PROGRESS_INTERVAL_BYTES ||
            downloaded == MODEL_SIZE_BYTES
        ) {
            onProgress(downloaded, MODEL_SIZE_BYTES)
            lastReportedBytes = downloaded
        }
    }
}
