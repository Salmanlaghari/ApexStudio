package com.apexstudio.app.data.media

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.PhotoEditSettings
import com.apexstudio.app.domain.model.SpeedPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class TimelineThumbnailCacheKeyTest {
    private fun image() = MediaClip(
        id = "image-1",
        name = "still.jpg",
        uri = "content://media/still.jpg",
        durationMs = 5_000L,
        trimEndMs = 5_000L,
        type = ClipType.IMAGE,
    )

    @Test
    fun `photo edit changes invalidate still thumbnail at same source frame`() {
        val original = image()
        val originalKey = TimelineThumbnailCacheKey.from(original, 0L, 160, 90)
        val editedKey = TimelineThumbnailCacheKey.from(
            original.copy(photoEdit = PhotoEditSettings(rotationSteps = 1)), 0L, 160, 90,
        )
        assertNotEquals(originalKey, editedKey)
    }

    @Test
    fun `photo edit changes invalidate image-backed overlay thumbnail`() {
        val overlay = image().copy(type = ClipType.OVERLAY)
        val originalKey = TimelineThumbnailCacheKey.from(overlay, 0L, 160, 90)
        val editedKey = TimelineThumbnailCacheKey.from(
            overlay.copy(photoEdit = PhotoEditSettings(rotationSteps = 1)), 0L, 160, 90,
        )
        assertNotEquals(originalKey, editedKey)
    }

    @Test
    fun `trim source time dimensions and media kind participate in frame identity`() {
        val original = image()
        val key = TimelineThumbnailCacheKey.from(original, 500L, 160, 90)
        assertEquals(500L, key.sourceTimeMs)
        // Bucketing is 500ms: a 100ms re-trim lands in the same bucket by
        // design (filmstrip tiles are approximate), a 1s re-trim must not.
        assertNotEquals(key, TimelineThumbnailCacheKey.from(original.copy(trimStartMs = 1_000L), 500L, 160, 90))
        assertNotEquals(key, TimelineThumbnailCacheKey.from(original, 500L, 320, 90))
        assertNotEquals(key, TimelineThumbnailCacheKey.from(original.copy(type = ClipType.VIDEO), 500L, 160, 90))
    }

    @Test
    fun `main video filmstrip output time maps through speed curve to the same source clock`() {
        val clip = MediaClip(
            id = "main-speed", name = "main", uri = "file:///main.mp4",
            durationMs = 10_000L, trimStartMs = 1_000L, trimEndMs = 9_000L,
            type = ClipType.VIDEO, trackIndex = 0,
            speedPoints = listOf(SpeedPoint(0f, 2f), SpeedPoint(1f, 2f)),
        )

        val key = TimelineThumbnailCacheKey.from(clip, 1_500L, 160, 90)

        // Bucketed to 500ms (Wave 3): the mapped source time is 4000ms
        // modulo sub-ms curve rounding, so allow one bucket of slack.
        assertEquals(4_000.0, key.sourceTimeMs.toDouble(), 500.0)
    }

    @Test
    fun `overlay filmstrip output time maps through its overlay speed curve`() {
        val clip = image().copy(
            type = ClipType.OVERLAY,
            durationMs = 10_000L,
            trimStartMs = 500L,
            trimEndMs = 8_500L,
            speedPoints = listOf(SpeedPoint(0f, 2f), SpeedPoint(1f, 2f)),
        )

        val key = TimelineThumbnailCacheKey.from(clip, 1_000L, 160, 90)

        // Bucketed to 500ms (Wave 3): allow one bucket of slack.
        assertEquals(2_500.0, key.sourceTimeMs.toDouble(), 500.0)
    }

    @Test
    fun `layer movement does not invalidate unchanged source frame`() {
        val original = image()
        assertEquals(
            TimelineThumbnailCacheKey.from(original, 1_000L, 160, 90),
            TimelineThumbnailCacheKey.from(original.copy(trackIndex = 4, timelineOffsetMs = 2_000L), 1_000L, 160, 90),
        )
    }

    @Test
    fun `source timestamp arithmetic saturates rather than wrapping`() {
        val clip = image().copy(trimStartMs = Long.MAX_VALUE - 10)
        assertEquals(Long.MAX_VALUE, TimelineThumbnailCacheKey.from(clip, 20L, 160, 90).sourceTimeMs)
    }

    @Test
    fun `timestamps share a 500ms bucket`() {
        val clip = image()
        assertEquals(
            TimelineThumbnailCacheKey.from(clip, 501L, 160, 90),
            TimelineThumbnailCacheKey.from(clip, 999L, 160, 90),
        )
        assertNotEquals(
            TimelineThumbnailCacheKey.from(clip, 999L, 160, 90),
            TimelineThumbnailCacheKey.from(clip, 1_000L, 160, 90),
        )
    }

    @Test
    fun `clip identity participates in the key`() {
        val clip = image()
        assertNotEquals(
            TimelineThumbnailCacheKey.from(clip, 0L, 160, 90),
            TimelineThumbnailCacheKey.from(clip.copy(id = "image-2"), 0L, 160, 90),
        )
    }

    @Test
    fun `preview crop participates in the key`() {
        val clip = MediaClip(
            id = "video-1", name = "v.mp4", uri = "file:///v.mp4",
            durationMs = 10_000L, trimEndMs = 10_000L, type = ClipType.VIDEO,
        )
        assertNotEquals(
            TimelineThumbnailCacheKey.from(clip, 0L, 160, 90),
            TimelineThumbnailCacheKey.from(
                clip.copy(videoCrop = com.apexstudio.app.domain.model.VideoCropSettings(left = 0.1f, top = 0.1f, right = 0.9f, bottom = 0.9f)),
                0L, 160, 90,
            ),
        )
    }
}
