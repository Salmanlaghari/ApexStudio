package com.apexstudio.app.ai.motiontracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MotionTrackAssociationTest {

    private fun box(cx: Float, cy: Float, w: Float = 0.2f, h: Float = 0.2f) = TrackBoxF(cx, cy, w, h)

    @Test
    fun `exact match wins over a distant detection`() {
        val predicted = box(0.5f, 0.5f)
        val near = box(0.52f, 0.5f)
        val far = box(0.1f, 0.1f)
        assertEquals(near, MotionTrackAssociation.associate(predicted, listOf(far, near)))
    }

    @Test
    fun `crossing objects - detection nearer the prediction wins`() {
        val predicted = box(0.6f, 0.5f)
        val crossing = box(0.45f, 0.5f)
        val continuing = box(0.62f, 0.5f)
        assertEquals(continuing, MotionTrackAssociation.associate(predicted, listOf(crossing, continuing)))
    }

    @Test
    fun `velocity prediction follows fast motion`() {
        val previous = box(0.3f, 0.5f)
        val current = box(0.45f, 0.5f)
        val velocity = MotionTrackAssociation.velocityPerSample(previous, current, 1)
        val predicted = MotionTrackAssociation.predictBox(current, velocity, 1)
        assertEquals(0.6f, predicted.cx, 0.001f)
        val detection = box(0.61f, 0.5f)
        assertEquals(detection, MotionTrackAssociation.associate(predicted, listOf(detection)))
    }

    @Test
    fun `empty detections associate to null`() {
        assertNull(MotionTrackAssociation.associate(box(0.5f, 0.5f), emptyList()))
    }

    @Test
    fun `far detection is rejected by strict gates but accepted when loosened`() {
        val predicted = box(0.5f, 0.5f)
        val drifted = box(0.72f, 0.5f)
        assertNull(MotionTrackAssociation.associate(predicted, listOf(drifted), loosened = false))
        assertEquals(drifted, MotionTrackAssociation.associate(predicted, listOf(drifted), loosened = true))
    }

    @Test
    fun `loosened mode prefers the nearer of two competing detections`() {
        val predicted = box(0.5f, 0.5f)
        val driftedTarget = box(0.72f, 0.5f) // ~0.78 box diagonals away
        val otherPerson = box(0.85f, 0.5f) // ~1.24 diagonals away: outside the loosened gate
        assertEquals(
            driftedTarget,
            MotionTrackAssociation.associate(predicted, listOf(otherPerson, driftedTarget), loosened = true),
        )
        // And the far detection alone is not a valid re-acquisition.
        assertNull(MotionTrackAssociation.associate(predicted, listOf(otherPerson), loosened = true))
    }

    @Test
    fun `velocity is clamped per sample`() {
        val velocity = MotionTrackAssociation.velocityPerSample(box(0.1f, 0.5f), box(0.95f, 0.5f), 1)
        assertEquals(0.25f, velocity.first, 0.001f)
    }
}
