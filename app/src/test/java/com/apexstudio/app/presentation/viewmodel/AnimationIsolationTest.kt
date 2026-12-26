package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.animation.ClipAnimationCategory
import com.apexstudio.app.data.animation.ClipAnimationPresets
import com.apexstudio.app.domain.model.ClipAnimationSettings
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Per-clip animation isolation (Wave 4C).
 *
 * Regression pinned: applying or removing a clip animation must touch
 * ONLY the selected (anchor) clip — never a sibling clip — and split /
 * duplicate must deep-clone the animation config onto the new clip(s).
 * Undo must restore the pre-apply state exactly.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class AnimationIsolationTest {
    private val mainDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private fun video(id: String) = MediaClip(
        id = id, name = id, uri = "file:///$id.mp4", durationMs = 10_000L,
        trimEndMs = 10_000L, type = ClipType.VIDEO, trackIndex = 0
    )

    private fun settings(inPreset: String? = null) = ClipAnimationSettings(
        inPreset = inPreset, durationMs = 1_000L, intensity = 1f
    )

    /** selectedClipId is already the first clip via [vm], which is the target in every test. */
    private fun vm(vararg clips: MediaClip) = EditorViewModel().also { vm ->
        vm._state.update {
            it.copy(project = Project(id = "p", name = "p", durationMs = 40_000L,
                clips = clips.toList()), durationMs = 40_000L,
                selectedClipId = clips.firstOrNull()?.id)
        }
    }

    private fun clipAnimationOf(vm: EditorViewModel, id: String) =
        vm.state.value.project!!.clips.first { it.id == id }.clipAnimation

    @Test
    fun `applying animation to selected clip leaves sibling clip untouched`() = runBlocking {
        val a = video("a")
        val b = video("b")
        val vm = vm(a, b)

        val applied = vm.applyClipAnimation(
            ClipAnimationCategory.COMBO, ClipAnimationPresets.COMBO_ZOOM_FADE,
            1_000L, 1f
        )

        assertEquals(true, applied)
        assertEquals(ClipAnimationPresets.COMBO_ZOOM_FADE,
            clipAnimationOf(vm, "a")?.comboPreset)
        // Sibling clip B must carry no animation.
        assertNull(clipAnimationOf(vm, "b"))
    }

    @Test
    fun `clearing animation on selected clip leaves sibling clip untouched`() = runBlocking {
        val a = video("a").copy(clipAnimation = settings("ZOOM_IN"))
        val b = video("b").copy(clipAnimation = settings("FADE_IN"))
        val vm = vm(a, b)

        val cleared = vm.clearClipAnimation()

        assertEquals(true, cleared)
        assertNull(clipAnimationOf(vm, "a"))
        // Sibling clip B keeps its animation.
        assertEquals("FADE_IN", clipAnimationOf(vm, "b")!!.inPreset)
    }

    @Test
    fun `clearing a clip with no animation is a no-op and does not touch siblings`() = runBlocking {
        val a = video("a")
        val b = video("b").copy(clipAnimation = settings("ZOOM_IN"))
        val vm = vm(a, b)

        assertEquals(false, vm.clearClipAnimation())
        assertNull(clipAnimationOf(vm, "a"))
        assertEquals("ZOOM_IN", clipAnimationOf(vm, "b")!!.inPreset)
    }

    @Test
    fun `unknown preset id is rejected without touching any clip`() = runBlocking {
        val a = video("a")
        val b = video("b")
        val vm = vm(a, b)

        assertEquals(false, vm.applyClipAnimation(
            ClipAnimationCategory.IN, "BOGUS_PRESET", 1_000L, 1f
        ))
        assertNull(clipAnimationOf(vm, "a"))
        assertNull(clipAnimationOf(vm, "b"))
    }

    @Test
    fun `undo restores pre-apply animation state and leaves sibling untouched`() = runBlocking {
        val a = video("a")
        val b = video("b").copy(clipAnimation = settings("FADE_IN"))
        val vm = vm(a, b)

        vm.applyClipAnimation(
            ClipAnimationCategory.COMBO, ClipAnimationPresets.COMBO_ZOOM_FADE,
            1_000L, 1f
        )
        assertEquals(ClipAnimationPresets.COMBO_ZOOM_FADE,
            clipAnimationOf(vm, "a")!!.comboPreset)

        vm.undo()

        assertNull(clipAnimationOf(vm, "a"))
        // Sibling B unchanged through apply and undo.
        assertEquals("FADE_IN", clipAnimationOf(vm, "b")!!.inPreset)
    }

    @Test
    fun `split deep-clones animation config onto both halves`() = runBlocking {
        val original = video("orig").copy(clipAnimation = settings("ZOOM_IN"))
        val b = video("b")
        val vm = vm(original, b)

        vm.splitClip("orig", 5_000L)

        val project = vm.state.value.project!!
        val halves = project.clips.filter { it.id != "b" }
        assertEquals(2, halves.size)
        // The original ("orig", first half) and the new split clip (second half)
        // both carry the source clip's animation config (deep clone).
        assertEquals("ZOOM_IN", halves.first { it.id == "orig" }.clipAnimation!!.inPreset)
        val splitClip = halves.first { it.id != "orig" }
        assertNotNull(splitClip.clipAnimation)
        assertEquals("ZOOM_IN", splitClip.clipAnimation!!.inPreset)
        // Sibling b untouched.
        assertNull(clipAnimationOf(vm, "b"))
    }

    @Test
    fun `duplicate deep-clones animation config onto the copy`() = runBlocking {
        val original = video("orig").copy(clipAnimation = settings("ZOOM_IN"))
        val b = video("b")
        val vm = vm(original, b)

        vm.duplicateClip("orig")

        val project = vm.state.value.project!!
        val copies = project.clips.filter { it.id != "b" }
        assertEquals(2, copies.size)
        assertEquals("ZOOM_IN", copies.first { it.id == "orig" }.clipAnimation!!.inPreset)
        val copy = copies.first { it.id != "orig" }
        assertNotNull(copy.clipAnimation)
        assertEquals("ZOOM_IN", copy.clipAnimation!!.inPreset)
        // Sibling b untouched.
        assertNull(clipAnimationOf(vm, "b"))
    }

    @Test
    fun `apply and clear target the captured clip even if live selection changes`() = runBlocking {
        val a = video("a")
        val b = video("b")
        val vm = vm(a, b)
        vm._state.update { it.copy(selectedClipId = "b") }

        // Panel opened with "a" captured; user then retargets selection to "b"
        // while the panel stays open — apply must still land on "a".
        vm.applyClipAnimation(
            ClipAnimationCategory.COMBO, ClipAnimationPresets.COMBO_ZOOM_FADE,
            1_000L, 1f, targetClipId = "a"
        )
        assertEquals(ClipAnimationPresets.COMBO_ZOOM_FADE,
            clipAnimationOf(vm, "a")!!.comboPreset)
        assertNull(clipAnimationOf(vm, "b"))

        // Clear must likewise remove from the captured clip "a", not "b".
        vm.clearClipAnimation(targetClipId = "a")
        assertNull(clipAnimationOf(vm, "a"))
        assertNull(clipAnimationOf(vm, "b"))
    }

    @Test
    fun `stale captured target fails instead of silently retargeting live clip`() = runBlocking {
        val vm = vm(video("b"))
        val presetId = ClipAnimationPresets.entriesFor(ClipAnimationCategory.IN).first().id

        assertFalse(vm.applyClipAnimation(
            ClipAnimationCategory.IN, presetId, 800L, 1f, targetClipId = "deleted"
        ))
        assertNull(clipAnimationOf(vm, "b"))
        assertFalse(vm.clearClipAnimation(targetClipId = "deleted"))
    }
}
