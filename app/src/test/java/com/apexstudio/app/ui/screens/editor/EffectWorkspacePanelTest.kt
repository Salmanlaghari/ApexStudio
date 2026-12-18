package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.apexstudio.app.data.export.ExportEngine
import com.apexstudio.app.data.export.projectCompositionUnsupportedReason
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.setPlayerError
import com.apexstudio.app.presentation.viewmodel.setPlayerPosition
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class EffectWorkspacePanelTest {
    @get:Rule val compose = createComposeRule()
    private val clip = MediaClip("video", "Video", "file:///source.mp4", 2_000L, trimEndMs = 2_000L)
    private fun editor() = EditorViewModel().also { vm ->
        vm._state.value = vm.state.value.copy(project = Project("project", "Project", 2_000L, clips = listOf(clip)), selectedClipId = clip.id)
    }
    private fun showPresets() = compose.onNodeWithTag("workspace-presets-card").scrollToAndSettle(compose)
    private fun choosePreset(label: String) {
        showPresets()
        compose.onNodeWithText(label).scrollToAndSettle(compose).performSemanticsAction(SemanticsActions.OnClick) { it() }.also { compose.mainClock.advanceTimeBy(5_000) }
    }

    @Test fun `compact portrait effect cards stack at 320dp`() = assertCompactPortraitCardsStack(320)

    @Test fun `compact portrait effect cards stack at 375dp`() = assertCompactPortraitCardsStack(375)

    private fun assertCompactPortraitCardsStack(widthDp: Int) {
        val width = widthDp.dp
        val vm = editor()
        compose.setContentSettled {
            Box(Modifier.requiredSize(width, 700.dp)) {
                EffectWorkspacePanel("project", clip, vm, false, {}, {}, {}, {})
            }
        }
        compose.waitForIdle()
        val source = compose.onNodeWithTag("workspace-source-card").scrollToAndSettle(compose).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val presets = compose.onNodeWithTag("workspace-presets-card").scrollToAndSettle(compose).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val tuning = compose.onNodeWithTag("workspace-tuning-card").scrollToAndSettle(compose).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals("Compact cards share one portrait column at ${widthDp}dp", source.left, presets.left, 1f)
        assertEquals("Tuning/actions stays in that portrait column at ${widthDp}dp", source.left, tuning.left, 1f)
        assertTrue("Source card uses nearly the available phone width at ${widthDp}dp: $source",
            source.width >= width.value - 30f)
        assertTrue("Presets card uses nearly the available phone width at ${widthDp}dp: $presets",
            presets.width >= width.value - 30f)
        assertTrue("Tuning/actions card uses nearly the available phone width at ${widthDp}dp: $tuning",
            tuning.width >= width.value - 30f)
    }

    @Test fun `wide effect cards remain in one horizontal row`() {
        val wideVm = editor()
        compose.setContentSettled {
            Box(Modifier.requiredSize(920.dp, 700.dp)) {
                EffectWorkspacePanel("project", clip, wideVm, false, {}, {}, {}, {})
            }
        }
        compose.waitForIdle()
        val wideSource = compose.onNodeWithTag("workspace-source-card").fetchSemanticsNode().boundsInRoot
        val widePresets = compose.onNodeWithTag("workspace-presets-card").fetchSemanticsNode().boundsInRoot
        val wideTuning = compose.onNodeWithTag("workspace-tuning-card").fetchSemanticsNode().boundsInRoot
        assertEquals("The wide source card remains in the horizontal row", wideSource.top, widePresets.top, 1f)
        assertEquals("The wide tuning card remains in the horizontal row", wideSource.top, wideTuning.top, 1f)
    }

    @Test fun `source time maps live or fallback project playhead and clamps to clip trim`() {
        val previous = MediaClip("previous", "Previous", "file:///previous.mp4", 500L, trimEndMs = 500L)
        val clips = listOf(previous, clip)

        assertEquals(400L, sourceTimeAtProjectPlayhead(clips, clip, 900L, 100L))
        assertEquals(400L, sourceTimeAtProjectPlayhead(clips, clip, null, 900L))
        assertEquals(2_000L, sourceTimeAtProjectPlayhead(clips, clip, null, 5_000L))
    }

    @Test fun `preset previews without mutation then Apply commits exactly one undo entry`() {
        val vm = editor()
        val previews = mutableListOf<MediaClip>()
        var closed = 0
        compose.setContentSettled {
            Box(Modifier.width(400.dp)) {
                EffectWorkspacePanel("project", clip, vm, false, previews::add, {}, {}, { closed++ })
            }
        }
        showPresets()
        compose.onNodeWithTag("workspace-preset-mono").assertIsNotSelected()
        val previewCountBeforeSelection = compose.runOnIdle { previews.size }
        choosePreset("Monochrome")
        compose.onNodeWithTag("workspace-preset-mono").assertIsSelected()
        compose.runOnIdle {
            assertTrue("The first preset tap must emit a live-preview draft", previews.size > previewCountBeforeSelection)
            assertEquals(
                "The first live-preview callback must already contain the selected effect",
                "mono",
                previews[previewCountBeforeSelection].workspaceEffects.single().id
            )
        }
        compose.runOnIdle {
            assertEquals(clip, vm.state.value.project!!.clips.single())
            assertFalse(vm.state.value.canUndo)
            assertEquals("mono", previews.last().workspaceEffects.single().id)
        }
        compose.onNodeWithText("Apply").performSemanticsAction(SemanticsActions.OnClick) { it() }.also { compose.mainClock.advanceTimeBy(5_000) }
        compose.runOnIdle {
            assertEquals(1, closed)
            assertEquals("mono", vm.state.value.project!!.clips.single().workspaceEffects.single().id)
            assertEquals(1, vm.undoStack.size)
        }
    }

    @Test fun `intensity slider is reflected in preview and saved effect`() {
        val vm = editor()
        val previews = mutableListOf<MediaClip>()
        compose.setContentSettled {
            Box(Modifier.width(400.dp)) {
                EffectWorkspacePanel("project", clip, vm, false, previews::add, {}, {}, {})
            }
        }
        choosePreset("Warm")
        compose.onNodeWithTag("workspace-tuning-card").scrollToAndSettle(compose)
        compose.onNodeWithTag("workspace-effect-intensity").scrollToAndSettle(compose)
        val previewCountBeforeIntensityChange = compose.runOnIdle { previews.size }
        compose.onNodeWithTag("workspace-effect-intensity").performSemanticsAction(SemanticsActions.SetProgress) { it(0.35f) }
        compose.runOnIdle {
            assertTrue("Intensity changes must immediately emit a live-preview draft", previews.size > previewCountBeforeIntensityChange)
            assertEquals(0.35f, previews[previewCountBeforeIntensityChange].workspaceEffects.single().intensity, 0.02f)
        }
        compose.onNodeWithTag("workspace-apply").performClick().also { compose.mainClock.advanceTimeBy(5_000) }
        compose.runOnIdle {
            assertEquals(0.35f, vm.state.value.project!!.clips.single().workspaceEffects.single().intensity, 0.02f)
        }
    }

    @Test fun `split preview undo and cancel do not touch project history`() {
        val vm = editor()
        val previews = mutableListOf<MediaClip>()
        var closed = 0
        compose.setContentSettled {
            Box(Modifier.width(400.dp)) {
                EffectWorkspacePanel("project", clip, vm, false, previews::add, {}, {}, { closed++ })
            }
        }
        showPresets()
        compose.onNodeWithText("Split screen").performSemanticsAction(SemanticsActions.OnClick) { it() }.also { compose.mainClock.advanceTimeBy(5_000) }
        compose.onNodeWithText("2 tiles").performSemanticsAction(SemanticsActions.OnClick) { it() }.also { compose.mainClock.advanceTimeBy(5_000) }
        compose.runOnIdle { assertEquals("split2", previews.last().workspaceEffects.single().id) }
        compose.onNodeWithTag("workspace-source-range").scrollToAndSettle(compose)
        compose.onNodeWithContentDescription("Undo effect preview").performSemanticsAction(SemanticsActions.OnClick) { it() }.also { compose.mainClock.advanceTimeBy(5_000) }
        compose.runOnIdle { assertEquals(clip, previews.last()) }
        compose.onNodeWithText("Cancel").performSemanticsAction(SemanticsActions.OnClick) { it() }.also { compose.mainClock.advanceTimeBy(5_000) }
        compose.runOnIdle {
            assertEquals(1, closed)
            assertEquals(clip, vm.state.value.project!!.clips.single())
            assertTrue(vm.undoStack.isEmpty())
        }
    }

    @Test fun `holding play at two playback positions records a source range`() {
        val vm = editor()
        val previews = mutableListOf<MediaClip>()
        compose.setContentSettled {
            Box(Modifier.width(400.dp)) {
                EffectWorkspacePanel("project", clip, vm, false, previews::add, {}, {}, {})
            }
        }
        vm.setPlayerPosition(400L, forceStateSync = true)
        compose.runOnIdle { }
        compose.onNodeWithTag("workspace-play-range-control").performSemanticsAction(SemanticsActions.OnLongClick) { it() }
        vm.setPlayerPosition(1_400L, forceStateSync = true)
        // Simulate the intentionally throttled EditorState mirror lagging behind the live flow.
        vm._state.value = vm.state.value.copy(playerPositionMs = 500L, currentTimeMs = 500L)
        compose.runOnIdle { }
        compose.onNodeWithTag("workspace-play-range-control").performSemanticsAction(SemanticsActions.OnLongClick) { it() }
        choosePreset("Monochrome")
        compose.runOnIdle {
            val effect = previews.last().workspaceEffects.single()
            assertEquals(400L, effect.startMs)
            assertEquals(1_400L, effect.endMs)
            assertFalse(vm.state.value.canUndo)
        }
    }

    @Test fun `preview error is a warning and Apply saves the selected effect for export`() {
        val vm = editor()
        compose.setContentSettled {
            Box(Modifier.width(400.dp)) {
                EffectWorkspacePanel("project", clip, vm, false, {}, {}, {}, {})
            }
        }
        choosePreset("Monochrome")
        compose.runOnIdle { vm._state.value = vm.state.value.copy(previewOnlyError = "Transition preview unavailable") }
        compose.onNodeWithText("Transition preview unavailable", substring = true).assertExists()
        compose.onNodeWithText("Apply").assertIsEnabled().performClick().also { compose.mainClock.advanceTimeBy(5_000) }
        compose.runOnIdle {
            val savedProject = vm.state.value.project!!
            val saved = savedProject.clips.single()
            assertEquals("mono", saved.workspaceEffects.single().id)
            val json = Json { encodeDefaults = true }.encodeToString(com.apexstudio.app.domain.model.Project.serializer(), savedProject)
            val restored = Json { encodeDefaults = true }.decodeFromString<com.apexstudio.app.domain.model.Project>(json).clips.single()
            assertEquals(saved.workspaceEffects, restored.workspaceEffects)
            assertEquals(restored.workspaceEffects, workspaceEffectPreviewBinding(restored.workspaceEffects).sourceEffects)
            assertNull(projectCompositionUnsupportedReason(listOf(restored), ExportEngine.ExportConfig()))
            assertEquals(1, vm.undoStack.size)
        }
    }

    @Test fun `effect Apply disables when the captured target is no longer selected`() {
        val vm = editor()
        compose.setContentSettled {
            Box(Modifier.width(400.dp)) {
                EffectWorkspacePanel("project", clip, vm, false, {}, {}, {}, {})
            }
        }
        choosePreset("Monochrome")
        compose.runOnIdle { vm._state.value = vm.state.value.copy(selectedClipId = "another") }
        compose.onNodeWithTag("workspace-apply").assertIsNotEnabled()
        compose.onNodeWithText("This clip changed", substring = true).assertExists()
        compose.runOnIdle {
            assertEquals(clip, vm.state.value.project!!.clips.single())
            assertTrue(vm.undoStack.isEmpty())
        }
    }

    @Test fun `source playback error remains blocking after selecting an effect`() {
        val vm = editor()
        compose.setContentSettled {
            Box(Modifier.width(400.dp)) {
                EffectWorkspacePanel("project", clip, vm, false, {}, {}, {}, {})
            }
        }
        compose.runOnIdle { vm._state.value = vm.state.value.copy(playerError = "Source decoder failed") }
        choosePreset("Monochrome")
        compose.onNodeWithText("Preview isn't playing, so Apply is paused", substring = true).assertExists()
        compose.onNodeWithTag("workspace-apply").assertIsNotEnabled()
        compose.runOnIdle { assertEquals("Source decoder failed", vm.state.value.playerError) }
    }

    @Test fun `holding a preset records playback until release without saving early`() {
        val vm = editor()
        val previews = mutableListOf<MediaClip>()
        compose.setContentSettled {
            Box(Modifier.width(400.dp)) {
                EffectWorkspacePanel("project", clip, vm, false, previews::add, {}, {}, {})
            }
        }
        compose.runOnIdle { vm.setPlayerPosition(400L, forceStateSync = true) }
        showPresets()
        compose.onNodeWithText("Monochrome").scrollToAndSettle(compose).performTouchInput { longClick(durationMillis = 700L) }.also { compose.mainClock.advanceTimeBy(5_000) }
        compose.runOnIdle {
            val effect = previews.last().workspaceEffects.single()
            assertTrue(effect.startMs <= 400L)
            assertTrue(effect.endMs > effect.startMs)
            assertTrue(effect.endMs < clip.trimEndMs)
            assertFalse(vm.state.value.isPlaying)
            assertTrue(vm.undoStack.isEmpty())
        }
        compose.onNodeWithText("Apply").performSemanticsAction(SemanticsActions.OnClick) { it() }.also { compose.mainClock.advanceTimeBy(5_000) }
        compose.runOnIdle { assertEquals(1, vm.undoStack.size) }
    }

    @Test fun `Edit Pack entry opens the range render actions category`() {
        val vm = editor()
        compose.setContentSettled {
            Box(Modifier.width(400.dp)) {
                EffectWorkspacePanel("project", clip, vm, false, {}, {}, {}, {}, openTimeActions = true)
            }
        }
        compose.onNodeWithTag("workspace-category-TIME").assertIsSelected()
        compose.onNodeWithText("Slow 0.5×").assertExists()
        compose.onNodeWithText("Motion actions").assertExists()
    }

    @Test fun `compact effects drawer advertises 100 plus looks and opens transition picker`() {
        val vm = editor()
        val next = clip.copy(id = "next", name = "Next", uri = "file:///next.mp4")
        vm._state.value = vm.state.value.copy(
            project = vm.state.value.project!!.copy(clips = listOf(clip, next))
        )
        compose.setContentSettled {
            Box(Modifier.width(400.dp)) {
                EffectWorkspacePanel("project", clip, vm, false, {}, {}, {}, {})
            }
        }

        compose.onNodeWithText("Effects · ${WorkspaceEffectPresets.all.size}").assertExists()
        compose.onNodeWithTag("workspace-panel").assertHeightIsEqualTo(230.dp)
        assertTrue(WorkspaceEffectPresets.all.size >= 100)
        showPresets()
        compose.onNodeWithTag("workspace-category-TRANSITIONS")
            .performSemanticsAction(SemanticsActions.OnClick) { it() }.also { compose.mainClock.advanceTimeBy(5_000) }
        compose.onNodeWithTag("workspace-open-transitions").performClick().also { compose.mainClock.advanceTimeBy(5_000) }
        compose.runOnIdle {
            assertTrue(vm.state.value.transitionPickerOpen)
            assertEquals(clip.id, vm.state.value.transitionPickerFromClipId)
            assertEquals(next.id, vm.state.value.transitionPickerToClipId)
        }
    }

    @Test fun `visual VFX and split cards expose generated image preview tags`() {
        val vm = editor()
        compose.setContentSettled {
            Box(Modifier.width(400.dp)) {
                EffectWorkspacePanel("project", clip, vm, false, {}, {}, {}, {})
            }
        }
        showPresets()
        compose.onNodeWithText("Monochrome").scrollToAndSettle(compose)
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("workspace-effect-sample-mono", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("workspace-effect-sample-mono", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("VFX 5").performSemanticsAction(SemanticsActions.OnClick) { it() }.also { compose.mainClock.advanceTimeBy(5_000) }
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("workspace-effect-sample-vfx_chromatic_split", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("workspace-effect-sample-vfx_chromatic_split", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Split screen").performSemanticsAction(SemanticsActions.OnClick) { it() }.also { compose.mainClock.advanceTimeBy(5_000) }
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("workspace-effect-sample-split2", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("workspace-effect-sample-split2", useUnmergedTree = true).assertExists()
    }

}
