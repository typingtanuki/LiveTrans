package org.livetrans.core

const val RECENT_AUDIO_RETENTION_MILLIS: Long = 120_000
private const val PCM16_SCALE = 32_768f

/** Keeps recent recognition windows in memory only so a segment can be transcribed again. */
class RecentAudioBuffer(
    private val nowMillis: () -> Long,
    private val retentionMillis: Long = RECENT_AUDIO_RETENTION_MILLIS,
) {
    private val audioBySegmentId = LinkedHashMap<String, RetainedAudio>()

    init {
        require(retentionMillis > 0) { "Audio retention must be positive" }
    }

    @Synchronized
    fun retain(segmentId: String, audio: FloatArray) {
        val now = nowMillis()
        pruneExpired(now)
        audioBySegmentId[segmentId] = RetainedAudio(audio.toPcm16(), now + retentionMillis)
    }

    @Synchronized
    fun audioFor(segmentId: String): FloatArray? {
        pruneExpired(nowMillis())
        return audioBySegmentId[segmentId]?.samples?.toFloatAudio()
    }

    @Synchronized
    fun remainingMillisBySegment(): Map<String, Long> {
        val now = nowMillis()
        pruneExpired(now)
        return audioBySegmentId.mapValues { (_, retained) -> retained.expiresAtMillis - now }
    }

    @Synchronized
    fun clear() {
        audioBySegmentId.clear()
    }

    private fun FloatArray.toPcm16(): ShortArray = ShortArray(size) { index ->
        (this[index] * PCM16_SCALE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }

    private fun ShortArray.toFloatAudio(): FloatArray = FloatArray(size) { index ->
        this[index].toFloat() / PCM16_SCALE
    }

    private fun pruneExpired(now: Long) {
        val iterator = audioBySegmentId.values.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().expiresAtMillis <= now) iterator.remove()
        }
    }

    private data class RetainedAudio(val samples: ShortArray, val expiresAtMillis: Long)
}
