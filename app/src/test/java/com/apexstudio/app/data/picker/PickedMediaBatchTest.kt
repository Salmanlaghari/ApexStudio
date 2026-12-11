package com.apexstudio.app.data.picker

import com.apexstudio.app.domain.model.ClipType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression (Prince, 11 Dec 2026): adding ONE overlay image created
 * TWO identical layers (V2 + V3). The picker emitted the payload and
 * its generation on two separate StateFlows and the editor combined
 * them — combine() emits on each source update, so one pick was
 * handled twice. A pick is now one atomic [PickedMediaBatch], and
 * [shouldHandlePickedBatch] accepts each generation exactly once.
 */
class PickedMediaBatchTest {

    private fun meta(name: String) = MediaMetadata(
        uri = "file:///tmp/$name",
        name = name,
        durationMs = 3_000L,
        width = 1080,
        height = 1920,
        fps = 30,
        type = ClipType.IMAGE
    )

    @Test
    fun onePickIsHandledExactlyOnce() {
        val batch = PickedMediaBatch(media = listOf(meta("96687.jpg")), generation = 1L)
        var lastHandled = 0L
        var adds = 0
        // Simulate duplicate delivery / StateFlow replay of the same batch.
        repeat(3) {
            if (shouldHandlePickedBatch(batch, lastHandled)) {
                lastHandled = batch.generation
                adds++
            }
        }
        assertTrue(adds == 1)
    }

    @Test
    fun emptyAndInitialBatchesNeverAdd() {
        assertFalse(shouldHandlePickedBatch(PickedMediaBatch(), 0L))
        assertFalse(shouldHandlePickedBatch(PickedMediaBatch(media = emptyList(), generation = 5L), 0L))
    }

    @Test
    fun repickingTheSameFileIsANewBatchAndAddsAgain() {
        val first = PickedMediaBatch(media = listOf(meta("96687.jpg")), generation = 1L)
        val second = PickedMediaBatch(media = listOf(meta("96687.jpg")), generation = 2L)
        assertTrue(shouldHandlePickedBatch(first, 0L))
        assertTrue(shouldHandlePickedBatch(second, first.generation))
        assertFalse(shouldHandlePickedBatch(second, second.generation))
    }
}
