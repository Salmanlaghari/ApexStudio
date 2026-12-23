package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.export.ProjectCompositionTimeline
import com.apexstudio.app.domain.model.*
import kotlinx.coroutines.flow.update
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TextDurationParityTest {
    private fun editor(): EditorViewModel {
        val title = TextOverlay(id = "title", text = "Original", startMs = 500L, endMs = 2_000L)
        val clips = listOf(
            MediaClip("a", "First", "file:///a.mp4", 4_000L, trimEndMs = 4_000L, textOverlays = listOf(title)),
            MediaClip("b", "Second", "file:///b.mp4", 4_000L, trimEndMs = 4_000L)
        )
        return EditorViewModel().apply {
            _state.update { it.copy(project = Project("text-ranges", "Text ranges",
                ProjectCompositionTimeline.build(clips).durationMs, clips = clips),
                selectedClipId = "a", selectedTextOverlayId = "title") }
        }
    }

    @Test fun durationButtonMatchesTimelineTrimStart() {
        val vm = editor()
        // Timeline trim: drag start edge to 1000ms
        vm.updateTextOverlayProjectRange("title", 1_000L, 2_000L)
        val afterTrim = vm.textOverlayProjectRange("title")!!
        assertEquals(1_000L, afterTrim.startMs)
        assertEquals(2_000L, afterTrim.endMs)

        // Duration button: 1000ms duration keeps start, sets end = start+1000
        vm.setSelectedTextOverlayDuration(1_000L)
        val afterDur = vm.textOverlayProjectRange("title")!!
        assertEquals(afterTrim.startMs, afterDur.startMs)
        assertEquals(afterTrim.startMs + 1_000L, afterDur.endMs)
    }

    @Test fun durationButtonFullVideoSpansClip() {
        val vm = editor()
        vm.setSelectedTextOverlayDuration(null)
        val r = vm.textOverlayProjectRange("title")!!
        assertTrue(r.durationMs > 0L)
    }

    @Test fun boundsClampingKeepsNonEmpty() {
        val vm = editor()
        vm.updateTextOverlayProjectRange("title", -100L, 999_999L)
        val r = vm.textOverlayProjectRange("title")!!
        assertTrue(r.startMs >= 0L)
        assertTrue(r.endMs > r.startMs)
    }
}