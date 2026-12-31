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

private const val MODEL_REVISION = "a45b06a66177e5cbc6d95babe2f89c1df75c0219"
private const val MODEL_PATH = "artifacts/int4-generic/translategemma-4b-it-int4-generic.litertlm"
private const val MODEL_SHA256 = "94d2edceddeefe94aeb81fa3446f0b392c91e62f187392e049d4f74b2bb2315b"
private const val MODEL_SIZE_BYTES = 2_011_201_536L
private const val MODEL_URL =
    "https://huggingface.co/barakplasma/translategemma-4b-it-android-task-quantized/resolve/$MODEL_REVISION/$MODEL_PATH"
private const val CONNECT_TIMEOUT_MILLIS = 15_000
private const val READ_TIMEOUT_MILLIS = 60_000
private const val BUFFER_SIZE_BYTES = 64 * 1024
private const val PROGRESS_INTERVAL_BYTES = 4 * 1024 * 1024L
private const val BYTE_MASK = 0xff

/** Downloads a pinned third-party INT4 conversion of Google's TranslateGemma 4B model. */
class AndroidTranslateGemmaRepository(context: Context) {
    private val directory = File(context.filesDir, "translation-models").apply { mkdirs() }
    val modelFile = File(directory, "translategemma-4b-it-int4-generic.litertlm")

    fun isInstalled(): Boolean = modelFile.isFile && modelFile.length() == MODEL_SIZE_BYTES

    suspend fun download(onProgress: (Long, Long) -> Unit) = withContext(Dispatchers.IO) {
        if (isInstalled()) return@withContext
        val temporary = File(directory, "${modelFile.name}.part")
        val digest = try {
            MessageDigest.getInstance("SHA-256")
        } catch (failure: NoSuchAlgorithmException) {
            throw IllegalStateException("SHA-256 is unavailable", failure)
        }
        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MILLIS
            readTimeout = READ_TIMEOUT_MILLIS
            requestMethod = "GET"
            instanceFollowRedirects = true
        }
        try {
            check(connection.responseCode == HttpURLConnection.HTTP_OK) {
                "Translation model download failed: HTTP ${connection.responseCode}"
            }
            connection.inputStream.use { input ->
                FileOutputStream(temporary).buffered().use { output ->
                    val buffer = ByteArray(BUFFER_SIZE_BYTES)
                    var downloaded = 0L
                    var lastReportedBytes = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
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
            }
            check(temporary.length() == MODEL_SIZE_BYTES) { "Downloaded translation model has an unexpected size" }
            val actualHash = digest.digest().joinToString("") { "%02x".format(it.toInt() and BYTE_MASK) }
            check(actualHash == MODEL_SHA256) { "Downloaded translation model failed SHA-256 verification" }
            try {
                Files.move(temporary.toPath(), modelFile.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), modelFile.toPath(), REPLACE_EXISTING)
            }
        } finally {
            connection.disconnect()
            temporary.delete()
        }
    }
}
