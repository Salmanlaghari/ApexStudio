package com.apexstudio.app.data.export

import androidx.media3.common.util.Size
import com.apexstudio.app.domain.model.ClipTransition
import com.apexstudio.app.domain.model.MediaClip
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectTransitionCompositorSettingsTest {
    private fun clip(id: String, durationMs: Long = 1_000L) = MediaClip(
        id = id,
        name = id,
        uri = "file:///$id.mp4",
        durationMs = durationMs,
        trimEndMs = durationMs
    )

    private fun transitionPlan(): ProjectTransitionTimeline.Plan {
        val a = clip("a")
        val b = clip("b")
        return ProjectTransitionTimeline.build(
            listOf(a, b),
            listOf(ClipTransition(id = "a-b", fromClipId = "a", toClipId = "b", durationMs = 200L))
        )
    }

    @Test
    fun `role is left for normal active clip and hidden for inactive clip`() {
        val plan = ProjectTransitionTimeline.build(listOf(clip("a"), clip("b")))

        assertEquals(ProjectTransitionCompositorRole.LEFT, roleAt(plan, 0, 500L))
        assertEquals(ProjectTransitionCompositorRole.HIDDEN, roleAt(plan, 1, 500L))
    }

    @Test
    fun `transition maps outgoing left and incoming right`() {
        val plan = transitionPlan()
        val transition = plan.transitions.single()

        assertEquals(ProjectTransitionCompositorRole.LEFT, roleAt(plan, 0, transition.startMs))
        assertEquals(ProjectTransitionCompositorRole.RIGHT, roleAt(plan, 1, transition.startMs))
        assertEquals(ProjectTransitionCompositorRole.HIDDEN, roleAt(plan, 0, transition.endMs))
        assertEquals(ProjectTransitionCompositorRole.LEFT, roleAt(plan, 1, transition.endMs))
    }

    @Test
    fun `settings expose a doubled packed frame size`() {
        val plan = transitionPlan()
        val settings = ProjectTransitionCompositorSettings(plan, 1_920, 1_080)

        assertEquals(Size(3_840, 1_080), settings.getOutputSize(listOf(Size(640, 360))))
    }

    @Test
    fun `overlay scale fills exactly one packed half without double halving`() {
        // Media3's OverlayMatrixProvider multiplies by
        // (inputSize / backgroundSize): input pinned to 1920x1080,
        // packed background 3840x1080, so the aspect term already
        // halves horizontally. Scale must be (1, 1) or each clip
        // occupies only the middle quarter of its half and the rest
        // of the packed texture stays clear-black — the transition
        // preview black-frame bug (Prince, 16 Dec 2026).
        val plan = transitionPlan()
        val settings = ProjectTransitionCompositorSettings(plan, 1_920, 1_080)
        val transition = plan.transitions.single()

        val left = settings.getOverlaySettings(0, transition.startMs * 1_000L)
        val right = settings.getOverlaySettings(1, transition.startMs * 1_000L)
        val hidden = settings.getOverlaySettings(0, transition.endMs * 1_000L)

        assertEquals(1f, left.scale.first)
        assertEquals(1f, left.scale.second)
        assertEquals(-0.5f, left.backgroundFrameAnchor.first)
        assertEquals(1f, left.alphaScale)
        assertEquals(1f, right.scale.first)
        assertEquals(1f, right.scale.second)
        assertEquals(0.5f, right.backgroundFrameAnchor.first)
        assertEquals(1f, right.alphaScale)
        assertEquals(0f, hidden.alphaScale)
    }

    @Test
    fun `dimensions clamp without integer overflow`() {
        val settings = ProjectTransitionCompositorSettings(
            transitionPlan(),
            Int.MAX_VALUE,
            -10
        )

        assertEquals(Size(Int.MAX_VALUE - 1, 0), settings.getOutputSize(emptyList()))
    }
}
