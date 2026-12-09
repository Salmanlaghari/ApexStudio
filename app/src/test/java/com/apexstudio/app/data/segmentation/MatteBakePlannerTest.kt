package com.apexstudio.app.data.segmentation

import com.apexstudio.app.domain.model.BackgroundRemovalSettings
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Planner scope must match the preview's: main-track VIDEO clips only. */
class MatteBakePlannerTest {

    private fun clip(
        id: String,
        enabled: Boolean = true,
        type: ClipType = ClipType.VIDEO,
        trackIndex: Int = 0
    ) = MediaClip(
        id = id, name = id, uri = "file:///$id.mp4",
        durationMs = 1000L, trimEndMs = 1000L,
        type = type, trackIndex = trackIndex,
        backgroundRemoval = BackgroundRemovalSettings(enabled = enabled)
    )

    @Test
    fun `project plan includes enabled main-track video clips in order`() {
        val a = clip("a")
        val b = clip("b")
        val plan = MatteBakePlanner.clipsToBakeForProject(listOf(a, b))
        assertEquals(listOf(a, b), plan)
    }

    @Test
    fun `project plan excludes disabled, image, overlay and off-track clips`() {
        val disabled = clip("d", enabled = false)
        val image = clip("i", type = ClipType.IMAGE)
        val overlay = clip("o", type = ClipType.OVERLAY, trackIndex = 1)
        val offTrack = clip("t", trackIndex = 2)
        assertEquals(
            emptyList<MediaClip>(),
            MatteBakePlanner.clipsToBakeForProject(listOf(disabled, image, overlay, offTrack))
        )
    }

    @Test
    fun `project plan excludes clips on hidden layers`() {
        val a = clip("a")
        assertEquals(
            emptyList<MediaClip>(),
            MatteBakePlanner.clipsToBakeForProject(listOf(a), hiddenVideoLayers = setOf(0))
        )
    }

    @Test
    fun `selected plan returns the clip only when eligible`() {
        val a = clip("a")
        assertSame(a, MatteBakePlanner.clipToBakeForSelected(a))
        assertNull(MatteBakePlanner.clipToBakeForSelected(clip("d", enabled = false)))
        assertNull(MatteBakePlanner.clipToBakeForSelected(clip("i", type = ClipType.IMAGE)))
        assertNull(MatteBakePlanner.clipToBakeForSelected(clip("t", trackIndex = 1)))
        assertNull(MatteBakePlanner.clipToBakeForSelected(null))
    }
}
