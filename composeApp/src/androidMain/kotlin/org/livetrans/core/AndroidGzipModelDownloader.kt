package org.livetrans.core

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

private const val UPSTREAM_REVISION = "c2e03f26442ab2e4b9e14c3919a85eede2f86d84"
private const val MODEL_BASE_URL = "https://raw.githubusercontent.com/dkaraush/tinyasr/$UPSTREAM_REVISION/models"
private const val CONNECT_TIMEOUT_MILLIS = 15_000
private const val READ_TIMEOUT_MILLIS = 60_000
private const val BUFFER_SIZE_BYTES = 64 * 1024

internal class AndroidGzipModelDownloader(private val directory: File) {
    fun hasPartialDownload(destination: File): Boolean = partialFile(destination).length() > 0

    fun deletePartial(destination: File) {
        partialFile(destination).delete()
    }

    suspend fun install(assetName: String, destination: File) {
        val compressed = partialFile(destination)
        downloadCompressed(assetName, compressed)
        val temporary = File(directory, "${destination.name}.part")
        try {
            inflate(compressed, temporary)
            check(temporary.length() > 0) { "Downloaded model was empty" }
            moveAtomically(temporary, destination)
            compressed.delete()
        } finally {
            temporary.delete()
        }
    }

    private suspend fun downloadCompressed(assetName: String, temporary: File) {
        var downloadComplete = false
        while (!downloadComplete) {
            downloadComplete = downloadIteration(assetName, temporary)
        }
    }

    private suspend fun downloadIteration(assetName: String, temporary: File): Boolean {
        val offset = temporary.length()
        val connection = (URL("$MODEL_BASE_URL/$assetName").openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MILLIS
            readTimeout = READ_TIMEOUT_MILLIS
            requestMethod = "GET"
            if (offset > 0) setRequestProperty("Range", "bytes=$offset-")
        }
        try {
            val responseCode = connection.responseCode
            val action = downloadResumeAction(offset, responseCode, connection.getHeaderField("Content-Range"))
            if (action == DownloadResume.RETRY_FROM_ZERO) {
                temporary.delete()
                return false
            }
            check(action != DownloadResume.REJECT) { "Model download failed: HTTP $responseCode" }
            writeResponse(connection, temporary, action == DownloadResume.APPEND)
            return true
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun writeResponse(connection: HttpURLConnection, temporary: File, append: Boolean) {
        connection.inputStream.use { input ->
            FileOutputStream(temporary, append).buffered().use { output -> copyCancellable(input, output) }
        }
    }

    private suspend fun inflate(compressed: File, temporary: File) {
        GZIPInputStream(compressed.inputStream().buffered()).use { input ->
            temporary.outputStream().buffered().use { output -> copyCancellable(input, output) }
        }
    }

    private suspend fun copyCancellable(input: InputStream, output: OutputStream) {
        val buffer = ByteArray(BUFFER_SIZE_BYTES)
        while (true) {
            coroutineContext.ensureActive()
            val count = input.read(buffer)
            if (count < 0) return
            output.write(buffer, 0, count)
        }
    }

    private fun partialFile(destination: File): File = File(directory, "${destination.name}.gz.part")

    private fun moveAtomically(source: File, destination: File) {
        try {
            Files.move(source.toPath(), destination.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), destination.toPath(), REPLACE_EXISTING)
        }
    }

}
