package com.apexstudio.app.data.export

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.test.core.app.ApplicationProvider
import com.apexstudio.app.domain.model.ClipTransition
import com.apexstudio.app.domain.model.MediaClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression coverage for the black dissolve preview (Prince, 11 Dec 2026):
 * the transition composition threw before it ever reached the player —
 * `addGap(0)` for the first entry and unset `EditedMediaItem.durationUs` are
 * both rejected by Media3 — so the editor silently fell back to the
 * single-source player, which binds a fresh item at the boundary and shows
 * black (text overlay only) until the incoming clip renders. Sequences also
 * ended at their clip's timeline end, which starves the multi-input
 * compositor (every input must hold a queued frame; the first sequence
 * drives output timestamps) for the rest of the project.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(UnstableApi::class)
class ProjectTransitionPreviewCompositionTest {

    private fun clip(id: String, durationMs: Long = 4_000L) = MediaClip(
        id = id,
        name = id,
        uri = "file:///$id.mp4",
        durationMs = durationMs,
        trimEndMs = durationMs
    )

    private fun dissolvePlan(): ProjectTransitionTimeline.Plan =
        ProjectTransitionTimeline.build(
            listOf(clip("a"), clip("b"), clip("c")),
            listOf(
                ClipTransition(
                    id = "a-b", fromClipId = "a", toClipId = "b",
                    type = "cross_dissolve", durationMs = 500L
                )
            )
        )

    /** Presentation duration of one sequence item, mirroring Media3's math. */
    private fun presentationUs(item: EditedMediaItem): Long {
        val clipping = item.mediaItem.clippingConfiguration
        return if (clipping.endPositionUs != C.TIME_END_OF_SOURCE) {
            clipping.endPositionUs - clipping.startPositionUs
        } else {
            item.durationUs - clipping.startPositionUs
        }
    }

    private fun sequenceDurationUs(sequence: EditedMediaItemSequence): Long =
        sequence.editedMediaItems.sumOf { presentationUs(it) }

    @Test
    fun `composition builds and every sequence spans the full plan`() {
        val plan = dissolvePlan()
        assertEquals(1, plan.transitions.size)
        val composition = buildProjectTransitionPreviewComposition(
            context = ApplicationProvider.getApplicationContext(),
            plan = plan,
            outputWidth = 640,
            outputHeight = 360,
            previewEffectsByClipId = emptyMap()
        )

        // Three video sequences plus the rebuilt audio sequence.
        assertEquals(4, composition.sequences.size)
        composition.sequences.forEach { sequence ->
            assertEquals(plan.durationMs * 1_000L, sequenceDurationUs(sequence))
        }
    }

    @Test
    fun `first entry has no zero-length leading gap and is padded at the tail`() {
        val plan = dissolvePlan()
        val composition = buildProjectTransitionPreviewComposition(
            context = ApplicationProvider.getApplicationContext(),
            plan = plan,
            outputWidth = 640,
            outputHeight = 360,
            previewEffectsByClipId = emptyMap()
        )

        val first = composition.sequences[0].editedMediaItems
        // Item first (a zero gap here is what Media3 rejected), then the
        // trailing padding gap that keeps the primary input fed.
        assertEquals(2, first.size)
        assertEquals("a_transition_video", first[0].mediaItem.mediaId)
        assertEquals("androidx-media3-GapMediaItem", first[1].mediaItem.mediaId)

        val second = composition.sequences[1].editedMediaItems
        assertEquals("androidx-media3-GapMediaItem", second[0].mediaItem.mediaId)
        assertEquals("b_transition_video", second[1].mediaItem.mediaId)
    }

    @Test
    fun `every item carries a duration covering its clipping end`() {
        val plan = dissolvePlan()
        val composition = buildProjectTransitionPreviewComposition(
            context = ApplicationProvider.getApplicationContext(),
            plan = plan,
            outputWidth = 640,
            outputHeight = 360,
            previewEffectsByClipId = emptyMap()
        )

        composition.sequences.flatMap { it.editedMediaItems }.forEach { item ->
            assertNotEquals(C.TIME_UNSET, item.durationUs)
            assertTrue(item.durationUs > 0L)
            val clippingEndUs = item.mediaItem.clippingConfiguration.endPositionUs
            if (clippingEndUs != C.TIME_END_OF_SOURCE) {
                assertTrue(item.durationUs >= clippingEndUs)
            }
        }
    }

    @Test
    fun `gap helper rejects non-positive and saturates overflow`() {
        assertNull(transitionGapUs(0L))
        assertNull(transitionGapUs(-5L))
        assertEquals(500_000L, transitionGapUs(500L))
        assertEquals(Long.MAX_VALUE, transitionGapUs(Long.MAX_VALUE))
    }

    @Test
    fun `item duration floors at the source end when the saved duration lags`() {
        assertEquals(4_000_000L, transitionItemDurationUs(4_000L, 3_500L))
        assertEquals(4_500_000L, transitionItemDurationUs(4_000L, 4_500L))
        assertEquals(1_000L, transitionItemDurationUs(0L, 0L))
        assertEquals(Long.MAX_VALUE, transitionItemDurationUs(Long.MAX_VALUE, 0L))
    }
}
