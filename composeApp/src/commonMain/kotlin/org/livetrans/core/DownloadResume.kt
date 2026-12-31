package org.livetrans.core

internal enum class DownloadResume {
    APPEND,
    RESTART,
    RETRY_FROM_ZERO,
    REJECT,
}

private const val HTTP_OK = 200
private const val HTTP_PARTIAL = 206
private const val HTTP_RANGE_NOT_SATISFIABLE = 416

internal fun downloadResumeAction(offset: Long, responseCode: Int, contentRange: String?): DownloadResume {
    if (offset <= 0) return if (responseCode == HTTP_OK) DownloadResume.RESTART else DownloadResume.REJECT
    return when {
        responseCode == HTTP_PARTIAL && contentRange?.startsWith("bytes $offset-") == true ->
            DownloadResume.APPEND
        responseCode == HTTP_OK -> DownloadResume.RESTART
        responseCode == HTTP_RANGE_NOT_SATISFIABLE || responseCode == HTTP_PARTIAL -> DownloadResume.RETRY_FROM_ZERO
        else -> DownloadResume.REJECT
    }
}
