package org.livetrans.core

private const val SPEAKER_MATCH_THRESHOLD = 0.5f
private const val SPEAKER_NEW_CANDIDATE_THRESHOLD = 0.35f
private const val SPEAKER_CONFIRMATION_SIMILARITY = 0.65f
private const val SPEAKER_CONFIRMATION_SAMPLES = 2
private const val MAX_PENDING_SPEAKERS = 4

/** Produces anonymous, session-scoped speaker IDs from local audio. */
interface SpeakerIdentifier {
    suspend fun identify(audio: FloatArray): String?
    fun reset()
}

/** Online cosine-similarity clustering for normalized speaker embeddings. */
class SpeakerIdentityTracker(private val sessionId: String = "session") {
    private val clusters = mutableListOf<SpeakerCluster>()
    private val pendingSpeakers = mutableListOf<PendingSpeaker>()

    fun assign(embedding: FloatArray): String? =
        embedding.normalized()?.takeIf(::hasCompatibleDimension)?.let(::assignNormalized)

    fun reset() {
        clusters.clear()
        pendingSpeakers.clear()
    }

    private fun hasCompatibleDimension(embedding: FloatArray): Boolean =
        clusters.firstOrNull()?.centroid?.size?.let { it == embedding.size } != false &&
            pendingSpeakers.firstOrNull()?.centroid?.size?.let { it == embedding.size } != false

    private fun assignNormalized(embedding: FloatArray): String? {
        val bestCluster = bestCluster(embedding)
        return when {
            bestCluster == null -> assignPending(embedding)
            bestCluster.similarity >= SPEAKER_MATCH_THRESHOLD -> {
                bestCluster.cluster.add(embedding)
                bestCluster.cluster.id
            }
            bestCluster.similarity >= SPEAKER_NEW_CANDIDATE_THRESHOLD -> null
            else -> assignPending(embedding)
        }
    }

    private fun bestCluster(embedding: FloatArray): ClusterMatch? {
        var best: ClusterMatch? = null
        clusters.forEach { cluster ->
            val similarity = cluster.centroid.cosineSimilarity(embedding)
            if (best == null || similarity > best.similarity) best = ClusterMatch(cluster, similarity)
        }
        return best
    }

    private fun assignPending(embedding: FloatArray): String? {
        val candidate = bestPendingSpeaker(embedding)
        return if (candidate == null) {
            if (pendingSpeakers.size == MAX_PENDING_SPEAKERS) pendingSpeakers.removeAt(0)
            pendingSpeakers += PendingSpeaker(embedding.copyOf())
            null
        } else {
            candidate.speaker.add(embedding)
            if (candidate.speaker.samples < SPEAKER_CONFIRMATION_SAMPLES) {
                null
            } else {
                pendingSpeakers.remove(candidate.speaker)
                val cluster = SpeakerCluster(
                    "$sessionId-speaker-${clusters.size + 1}",
                    candidate.speaker.centroid.copyOf(),
                    candidate.speaker.samples,
                )
                clusters += cluster
                cluster.id
            }
        }
    }

    private fun bestPendingSpeaker(embedding: FloatArray): PendingMatch? {
        var best: PendingMatch? = null
        pendingSpeakers.forEach { speaker ->
            val similarity = speaker.centroid.cosineSimilarity(embedding)
            if (best == null || similarity > best.similarity) best = PendingMatch(speaker, similarity)
        }
        return best?.takeIf { it.similarity >= SPEAKER_CONFIRMATION_SIMILARITY }
    }

    private fun FloatArray.normalized(): FloatArray? {
        val magnitude = kotlin.math.sqrt(sumOf { (it * it).toDouble() }).toFloat()
        val valid = isNotEmpty() && all(Float::isFinite) && magnitude.isFinite() && magnitude > 0f
        return if (valid) FloatArray(size) { this[it] / magnitude } else null
    }

    private fun FloatArray.cosineSimilarity(other: FloatArray): Float {
        var dotProduct = 0f
        for (index in indices) dotProduct += this[index] * other[index]
        return dotProduct
    }

    private class ClusterMatch(val cluster: SpeakerCluster, val similarity: Float)

    private class PendingMatch(val speaker: PendingSpeaker, val similarity: Float)

    private class SpeakerCluster(
        val id: String,
        val centroid: FloatArray,
        private var samples: Int = 1,
    ) {
        fun add(embedding: FloatArray) {
            val nextSamples = samples + 1
            for (index in centroid.indices) {
                centroid[index] = (centroid[index] * samples + embedding[index]) / nextSamples
            }
            centroid.normalizeInPlace()
            samples = nextSamples
        }
    }

    private class PendingSpeaker(
        val centroid: FloatArray,
        var samples: Int = 1,
    ) {
        fun add(embedding: FloatArray) {
            val nextSamples = samples + 1
            for (index in centroid.indices) {
                centroid[index] = (centroid[index] * samples + embedding[index]) / nextSamples
            }
            centroid.normalizeInPlace()
            samples = nextSamples
        }
    }

}

private fun FloatArray.normalizeInPlace() {
    val magnitude = kotlin.math.sqrt(sumOf { (it * it).toDouble() }).toFloat()
    if (magnitude > 0f) {
        for (index in indices) this[index] /= magnitude
    }
}

/** Returns a stable palette slot for the session-scoped IDs generated above. */
fun speakerColorIndex(speakerId: String, colorCount: Int): Int {
    require(colorCount > 0) { "At least one speaker color is required" }
    val ordinal = speakerId.substringAfterLast('-').toIntOrNull()
    return if (ordinal != null && ordinal > 0) {
        (ordinal - 1) % colorCount
    } else {
        (speakerId.hashCode() and Int.MAX_VALUE) % colorCount
    }
}
