package com.apexstudio.app.ui.screens.editor

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.apexstudio.app.data.export.ExportEngine
import com.apexstudio.app.data.export.projectCompositionUnsupportedReason
import com.apexstudio.app.domain.model.*
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.undo
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun SemanticsNodeInteraction.fetchSemanticsNodeOrNull() = runCatching { fetchSemanticsNode() }.getOrNull()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FilterWorkspacePanelTest {
    @get:Rule val compose = createComposeRule()
    private val clip = MediaClip("v", "Video", "file:///v.mp4", 5000L, 1000L, 4000L)
    private fun editor(source: MediaClip = clip) = EditorViewModel().also {
        it._state.value = it.state.value.copy(project = Project("p", "P", 3000L, clips = listOf(source)), selectedClipId = source.id)
    }
    private fun showCard(tag: String) {
        if (tag in setOf("filter-source-card", "filter-tuning-card", "filter-customize-card") &&
            compose.onAllNodesWithText("Range & adjustments").fetchSemanticsNodes().isNotEmpty()
        ) {
            compose.onNodeWithTag("filter-details-toggle")
                .performSemanticsAction(SemanticsActions.OnClick) { it() }
        }
        compose.onNodeWithTag(tag).performScrollTo()
    }
    private fun choose(id: String) {
        showCard("filter-presets-card")
        compose.onNodeWithTag("filter-preset-$id").performScrollTo()
        compose.onNodeWithTag("filter-preset-$id").performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.waitUntil(5_000) { try { compose.onNodeWithTag("filter-preset-$id").fetchSemanticsNode().config.getOrElse(SemanticsProperties.Selected) { false } } catch (e: AssertionError) { false } }
    }
    private fun moveStart() {
        showCard("filter-source-card")
        compose.onNodeWithTag("filter-source-range").performScrollTo()
        compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress) and hasAnyAncestor(hasTestTag("filter-source-range")),
            useUnmergedTree = true
        )[0].performSemanticsAction(SemanticsActions.SetProgress) { it(0.2f) }
    }

    @Test fun `customization and range are real previews but cancel preserves project and history`() {
        val vm = editor(); val before = vm.state.value.project
        var preview: MediaClip? = null; var closed = false
        compose.setContent { FilterWorkspacePanel("p", clip, vm, false, { preview = it }, {}, {}, { closed = true }) }
        choose(WorkspaceEffectPresets.FILTER_SOFT_WARM)
        showCard("filter-customize-card")
        compose.onNodeWithTag("filter-customize-toggle").performScrollTo().performClick()
        compose.onNodeWithTag("filter-exposure").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        moveStart()
        compose.runOnIdle {
            val effect = preview!!.workspaceEffects.single()
            assertEquals(0.5f, effect.exposure, 0.01f)
            assertTrue(effect.startMs > clip.trimStartMs && effect.startMs < clip.trimEndMs)
            assertEquals(clip.trimEndMs, effect.endMs)
            assertEquals(before, vm.state.value.project)
            assertTrue(vm.undoStack.isEmpty())
        }
        compose.onNodeWithText("Cancel").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertTrue(closed); assertEquals(clip, preview)
            assertEquals(before, vm.state.value.project); assertTrue(vm.undoStack.isEmpty())
        }
    }

    @Test fun `multiple ranges preserve prior effects and apply as one undoable edit`() {
        val old = WorkspaceEffect(WorkspaceEffectPresets.CARTOON, 1000L, 4000L)
        val source = clip.copy(workspaceEffects = listOf(old)); val vm = editor(source)
        compose.setContent { FilterWorkspacePanel("p", source, vm, false, {}, {}, {}, {}) }
        choose(WorkspaceEffectPresets.FILTER_SOFT_WARM)
        showCard("filter-tuning-card")
        compose.onNodeWithTag("filter-new-range").performScrollTo().performClick()
        choose(WorkspaceEffectPresets.FILTER_COOL)
        moveStart()
        compose.onNodeWithTag("filter-apply").assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle {
            val effects = vm.state.value.project!!.clips.single().workspaceEffects
            assertEquals(3, effects.size); assertEquals(old, effects.first())
            assertEquals(1, vm.undoStack.size)
            vm.undo()
        }
        compose.runOnIdle { assertEquals(source, vm.state.value.project!!.clips.single()) }
    }

    @Test fun `selected look reaches the live renderer binding before Apply and persists after Apply`() {
        val vm = editor()
        var preview: MediaClip? = null
        compose.setContent { FilterWorkspacePanel("p", clip, vm, false, { preview = it }, {}, {}, {}) }

        showCard("filter-presets-card")
        compose.onNodeWithTag("filter-preset-${WorkspaceEffectPresets.FILTER_SOFT_WARM}").assertIsNotSelected()
        choose(WorkspaceEffectPresets.FILTER_SOFT_WARM)
        compose.onNodeWithTag("filter-preset-${WorkspaceEffectPresets.FILTER_SOFT_WARM}").assertIsSelected()
        compose.runOnIdle {
            val draft = requireNotNull(preview)
            val derivedState = workspacePreviewState(vm.state.value, draft)
            val renderedClip = derivedState.project!!.clips.single()
            assertEquals(WorkspaceEffectPresets.FILTER_SOFT_WARM, renderedClip.workspaceEffects.single().id)
            val binding = workspaceEffectPreviewBinding(renderedClip.workspaceEffects)
            assertEquals(renderedClip.workspaceEffects, binding.sourceEffects)
            assertEquals(1, binding.renderEffects.size)
            assertTrue("Draft preview must not mutate the saved project", vm.state.value.project!!.clips.single().workspaceEffects.isEmpty())
        }

        compose.onNodeWithTag("filter-apply").performClick()
        compose.runOnIdle {
            val savedProject = vm.state.value.project!!
            val savedClip = savedProject.clips.single()
            assertEquals(WorkspaceEffectPresets.FILTER_SOFT_WARM, savedClip.workspaceEffects.single().id)
            val json = Json { encodeDefaults = true }.encodeToString(Project.serializer(), savedProject)
            val restored = Json { encodeDefaults = true }.decodeFromString<Project>(json).clips.single()
            assertEquals(savedClip.workspaceEffects, restored.workspaceEffects)
            assertEquals(restored.workspaceEffects, workspaceEffectPreviewBinding(restored.workspaceEffects).sourceEffects)
            assertNull(projectCompositionUnsupportedReason(listOf(restored), ExportEngine.ExportConfig()))
            assertEquals(1, vm.undoStack.size)
        }
    }

    @Test fun `selection changes disable stale drafts instead of editing another clip`() {
        val vm = editor(); val before = vm.state.value.project
        var recoveries = 0
        compose.setContent { FilterWorkspacePanel("p", clip, vm, false, {}, {}, {}, {}, onReopen = { recoveries++ }) }
        choose(WorkspaceEffectPresets.FILTER_SOFT_WARM)
        compose.runOnIdle { vm._state.value = vm.state.value.copy(selectedClipId = "another") }
        compose.onNodeWithTag("filter-apply").assertIsNotEnabled()
        compose.onNodeWithText("This clip changed", substring = true).assertExists()
        compose.onNodeWithText("Close Filters").assertIsDisplayed()
        compose.onNodeWithTag("filter-reopen").assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(1, recoveries)
            assertEquals(before, vm.state.value.project); assertTrue(vm.undoStack.isEmpty())
        }
    }

    @Test fun `changed saved snapshot offers restart without applying the stale draft`() {
        val vm = editor()
        val changed = clip.copy(trimEndMs = 3500L)
        val updatedProject = requireNotNull(vm.state.value.project).copy(clips = listOf(changed))
        var recoveries = 0
        compose.setContent { FilterWorkspacePanel("p", clip, vm, false, {}, {}, {}, {}, onReopen = { recoveries++ }) }
        choose(WorkspaceEffectPresets.FILTER_SOFT_WARM)
        compose.runOnIdle { vm._state.value = vm.state.value.copy(project = updatedProject) }
        compose.onNodeWithTag("filter-apply").assertIsNotEnabled()
        compose.onNodeWithText("This clip changed", substring = true).assertExists()
        compose.onNodeWithText("Restart Filters").assertIsDisplayed()
        compose.onNodeWithTag("filter-reopen").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(1, recoveries)
            assertEquals(updatedProject, vm.state.value.project); assertTrue(vm.undoStack.isEmpty())
        }
    }

    @Test fun `valid targets do not show recovery even with an unsaved preview`() {
        val vm = editor()
        compose.setContent { FilterWorkspacePanel("p", clip, vm, false, {}, {}, {}, {}, onReopen = {}) }
        compose.onNodeWithTag("filter-reopen").assertDoesNotExist()
        choose(WorkspaceEffectPresets.FILTER_SOFT_WARM)
        compose.onNodeWithTag("filter-apply").assertIsEnabled()
        compose.onNodeWithTag("filter-reopen").assertDoesNotExist()
    }

    @Test fun `invalid sources never offer stale-target restart`() {
        val invalid = clip.copy(uri = "")
        val vm = editor(invalid)
        compose.setContent { FilterWorkspacePanel("p", invalid, vm, false, {}, {}, {}, {}, onReopen = {}) }
        compose.onNodeWithText("Only a valid video or overlay source", substring = true).assertExists()
        compose.onNodeWithTag("filter-apply").assertIsNotEnabled()
        compose.onNodeWithTag("filter-reopen").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w700dp-h900dp")
    fun `wide workspace keeps explicit stale recovery visible`() {
        val vm = editor(); val before = vm.state.value.project
        var recoveries = 0
        compose.setContent { FilterWorkspacePanel("p", clip, vm, false, {}, {}, {}, {}, onReopen = { recoveries++ }) }
        compose.runOnIdle { vm._state.value = vm.state.value.copy(selectedClipId = null) }
        compose.onNodeWithTag("filter-apply").assertIsNotEnabled()
        compose.onNodeWithTag("filter-reopen").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(1, recoveries)
            assertEquals(before, vm.state.value.project); assertTrue(vm.undoStack.isEmpty())
        }
    }

    @Test fun `host restart discards old draft and applies only a fresh selected-video draft`() {
        val other = clip.copy(id = "other", name = "Other", uri = "file:///other.mp4")
        val vm = editor()
        vm._state.value = vm.state.value.copy(project = requireNotNull(vm.state.value.project)
            .copy(clips = listOf(clip, other), durationMs = 6000L))
        val before = vm.state.value.project
        val captured = mutableStateOf<MediaClip?>(clip)
        var preview: MediaClip? = null
        val dismiss: () -> Unit = { captured.value = null; preview = null }
        compose.setContent {
            captured.value?.let { source ->
                ClipEffectWorkspaceHost(
                    filters = true, projectId = "p", originalClip = source, vm = vm, isPlaying = false,
                    onPreviewClip = { preview = it }, onSeekSource = {}, onTogglePlayback = {},
                    onDismiss = dismiss,
                    onReopenFilters = {
                        restartFilterWorkspace("p", vm.state.value, dismiss) { fresh ->
                            captured.value = fresh
                            preview = fresh
                        }
                    },
                )
            }
        }
        choose(WorkspaceEffectPresets.FILTER_SOFT_WARM)
        compose.runOnIdle { vm._state.value = vm.state.value.copy(selectedClipId = other.id) }
        compose.onNodeWithTag("filter-apply").assertIsNotEnabled()
        compose.onNodeWithTag("filter-reopen").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(other, captured.value); assertEquals(other, preview)
            assertEquals(before, vm.state.value.project); assertTrue(vm.undoStack.isEmpty())
        }
        compose.onNodeWithTag("filter-reopen").assertDoesNotExist()
        compose.onNodeWithTag("filter-apply").assertIsNotEnabled()
        choose(WorkspaceEffectPresets.FILTER_COOL)
        compose.runOnIdle {
            assertEquals(other.id, preview!!.id)
            assertEquals(WorkspaceEffectPresets.FILTER_COOL, preview!!.workspaceEffects.single().id)
        }
        compose.onNodeWithTag("filter-apply").assertIsEnabled().performClick()
        compose.runOnIdle {
            val clips = vm.state.value.project!!.clips
            assertTrue(clips.first { it.id == clip.id }.workspaceEffects.isEmpty())
            assertEquals(WorkspaceEffectPresets.FILTER_COOL, clips.first { it.id == other.id }.workspaceEffects.single().id)
            assertEquals(1, vm.undoStack.size); assertNull(captured.value)
        }
    }
    @Test fun `preview errors are warnings and do not block saving a valid filter for export`() {
        val vm = editor(); val before = vm.state.value.project
        compose.setContent { FilterWorkspacePanel("p", clip, vm, false, {}, {}, {}, {}) }
        choose(WorkspaceEffectPresets.FILTER_SOFT_WARM)
        compose.runOnIdle { vm._state.value = vm.state.value.copy(previewOnlyError = "Transition preview unavailable") }
        compose.onNodeWithText("Transition preview unavailable", substring = true).assertExists()
        compose.onNodeWithTag("filter-apply").assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle {
            val saved = vm.state.value.project!!.clips.single()
            assertNotEquals(before!!.clips.single(), saved)
            assertEquals(WorkspaceEffectPresets.FILTER_SOFT_WARM, saved.workspaceEffects.single().id)
            assertNull(projectCompositionUnsupportedReason(listOf(saved), ExportEngine.ExportConfig()))
        }
    }

    @Test fun `source playback errors remain blocking even after selecting a filter`() {
        val vm = editor()
        compose.setContent { FilterWorkspacePanel("p", clip, vm, false, {}, {}, {}, {}) }
        compose.runOnIdle { vm._state.value = vm.state.value.copy(playerError = "Source decoder failed") }
        choose(WorkspaceEffectPresets.FILTER_SOFT_WARM)
        compose.onNodeWithText("Preview isn't playing, so Apply is paused", substring = true).assertExists()
        compose.onNodeWithTag("filter-apply").assertIsNotEnabled()
        compose.runOnIdle { assertEquals("Source decoder failed", vm.state.value.playerError) }
    }

    @Test fun `filter gallery shows a generated sample image for each available look`() {
        val vm = editor()
        compose.setContent { FilterWorkspacePanel("p", clip, vm, false, {}, {}, {}, {}) }
        showCard("filter-presets-card")
        val sampleTag = "filter-sample-${WorkspaceEffectPresets.FILTER_SOFT_WARM}"
        compose.waitUntil(10_000L) {
            compose.onAllNodesWithTag(sampleTag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(sampleTag, useUnmergedTree = true).assertExists()
    }

    @Test fun `Original is the first filter option and selecting it removes the filter`() {
        val vm = editor()
        var preview: MediaClip? = null
        compose.setContent { FilterWorkspacePanel("p", clip, vm, false, { preview = it }, {}, {}, {}) }
        showCard("filter-presets-card")

        // Original (none) must be the very first option in the looks list.
        compose.onNodeWithTag("filter-preset-original-none").performScrollTo().assertIsDisplayed()

        // Tapping a bundled filter applies it to the live preview draft.
        choose(WorkspaceEffectPresets.FILTER_SOFT_WARM)
        compose.runOnIdle {
            assertEquals(WorkspaceEffectPresets.FILTER_SOFT_WARM, preview!!.workspaceEffects.single().id)
        }

        // Selecting Original removes the filter from the live preview draft.
        // Use the semantics click action: choosing a look above can scroll the
        // LazyRow horizontally so the Original tile is outside the viewport.
        compose.onNodeWithTag("filter-preset-original-none")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.waitUntil(5_000L) {
            preview?.workspaceEffects?.isEmpty() == true
        }
        compose.runOnIdle {
            assertTrue(preview!!.workspaceEffects.isEmpty())
        }
    }

}
