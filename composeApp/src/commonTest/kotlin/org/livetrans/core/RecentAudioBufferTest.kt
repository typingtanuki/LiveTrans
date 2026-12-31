package org.livetrans.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecentAudioBufferTest {
    @Test
    fun retainsCopyAndExpiresAtTwoMinutes() {
        var now = 20_000L
        val buffer = RecentAudioBuffer(nowMillis = { now })
        val input = floatArrayOf(0.25f, -0.5f)

        buffer.retain("segment-1", input)
        input[0] = 1.0f

        assertContentEquals(floatArrayOf(0.25f, -0.5f), buffer.audioFor("segment-1"))
        now += RECENT_AUDIO_RETENTION_MILLIS - 1
        assertEquals(mapOf("segment-1" to 1L), buffer.remainingMillisBySegment())
        now += 1
        assertNull(buffer.audioFor("segment-1"))
        assertEquals(emptyMap(), buffer.remainingMillisBySegment())
    }

    @Test
    fun clearDropsEveryRetainedWindow() {
        val buffer = RecentAudioBuffer(nowMillis = { 0L })
        buffer.retain("segment-1", floatArrayOf(1.0f))
        buffer.clear()

        assertNull(buffer.audioFor("segment-1"))
    }
}
