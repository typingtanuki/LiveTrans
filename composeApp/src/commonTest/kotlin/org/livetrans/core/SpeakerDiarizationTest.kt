package org.livetrans.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SpeakerDiarizationTest {
    @Test
    fun assignsSimilarEmbeddingsToSameSpeakerAndDifferentVoiceToNewSpeaker() {
        val tracker = SpeakerIdentityTracker("call-123")

        assertNull(tracker.assign(floatArrayOf(1f, 0f)))
        assertEquals("call-123-speaker-1", tracker.assign(floatArrayOf(0.8f, 0.6f)))
        assertEquals("call-123-speaker-1", tracker.assign(floatArrayOf(1f, 0f)))
        assertNull(tracker.assign(floatArrayOf(-1f, 0f)))
        assertEquals("call-123-speaker-2", tracker.assign(floatArrayOf(-1f, 0f)))
    }

    @Test
    fun rejectsInvalidAndInconsistentEmbeddingsWithoutCreatingSpeakers() {
        val tracker = SpeakerIdentityTracker("call-123")

        assertNull(tracker.assign(floatArrayOf()))
        assertNull(tracker.assign(floatArrayOf(Float.NaN, 1f)))
        assertNull(tracker.assign(floatArrayOf(1f, 0f)))
        assertNull(tracker.assign(floatArrayOf(0f, 1f, 0f)))
        assertEquals("call-123-speaker-1", tracker.assign(floatArrayOf(1f, 0f)))
    }

    @Test
    fun leavesAmbiguousEmbeddingsUnassigned() {
        val tracker = SpeakerIdentityTracker("call-123")

        assertNull(tracker.assign(floatArrayOf(1f, 0f)))
        assertEquals("call-123-speaker-1", tracker.assign(floatArrayOf(1f, 0f)))
        val ambiguous = floatArrayOf(0.4f, 0.9165f)

        assertNull(tracker.assign(ambiguous))
        assertNull(tracker.assign(ambiguous))
    }

    @Test
    fun resetsSessionScopedSpeakerIdsAndKeepsPaletteSlotsStable() {
        val tracker = SpeakerIdentityTracker("call-123")

        assertNull(tracker.assign(floatArrayOf(1f, 0f)))
        assertEquals("call-123-speaker-1", tracker.assign(floatArrayOf(1f, 0f)))
        assertEquals(0, speakerColorIndex("call-123-speaker-1", 8))
        assertEquals(0, speakerColorIndex("another-call-speaker-9", 8))
        assertEquals(1, speakerColorIndex("another-call-speaker-2", 8))
        tracker.reset()
        assertNull(tracker.assign(floatArrayOf(1f, 0f)))
        assertEquals("call-123-speaker-1", tracker.assign(floatArrayOf(1f, 0f)))
    }
}
