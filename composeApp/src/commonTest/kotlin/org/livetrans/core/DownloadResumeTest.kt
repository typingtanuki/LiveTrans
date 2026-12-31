package org.livetrans.core

import kotlin.test.Test
import kotlin.test.assertEquals

class DownloadResumeTest {
    @Test
    fun resumesOnlyAnExactPartialContentRange() {
        assertEquals(
            DownloadResume.APPEND,
            downloadResumeAction(256, 206, "bytes 256-511/512"),
        )
        assertEquals(
            DownloadResume.RETRY_FROM_ZERO,
            downloadResumeAction(256, 206, "bytes 255-511/512"),
        )
    }

    @Test
    fun restartsWhenRangeIsIgnoredOrRejected() {
        assertEquals(DownloadResume.RESTART, downloadResumeAction(256, 200, null))
        assertEquals(DownloadResume.RETRY_FROM_ZERO, downloadResumeAction(256, 416, null))
        assertEquals(DownloadResume.RESTART, downloadResumeAction(0, 200, null))
        assertEquals(DownloadResume.REJECT, downloadResumeAction(0, 206, "bytes 0-255/512"))
    }
}
