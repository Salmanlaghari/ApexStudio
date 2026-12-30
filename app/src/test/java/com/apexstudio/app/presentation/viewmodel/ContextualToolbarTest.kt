package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.picker.MediaMetadata
import com.apexstudio.app.domain.model.AdjustmentLayerClip
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.StickerOverlay
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.ui.screens.editor.CONTEXTUAL_MORE_TOOL_ORDER
import com.apexstudio.app.ui.screens.editor.CONTEXTUAL_PRIMARY_TOOL_ORDER
import com.apexstudio.app.ui.screens.editor.ToolbarSelectionKind
import com.apexstudio.app.ui.screens.editor.prepareMainMediaPickerLaunch
import com.apexstudio.app.ui.screens.editor.resolveToolbarSelection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests for the CapCut-style contextual toolbar: selection resolution,
 * mutually-exclusive clip/audio-track selection, per-clip volume,
 * the Replace flow, and the pure beat-grid computation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ContextualToolbarTest {

    private fun videoClip(id: String = "clip1") = MediaClip(
        id = id,
        name = "video.mp4",
        uri = "content://video",
        durationMs = 10_000L,
        trimEndMs = 10_000L,
        type = ClipType.VIDEO
    )

    private fun audioClip(id: String = "aclip1") = MediaClip(
        id = id,
        name = "song.mp3",
        uri = "content://audio",
        durationMs = 10_000L,
        trimEndMs = 10_000L,
        type = ClipType.AUDIO
    )

    private fun audioTrack(id: String = "track1") = AudioTrack(
        id = id,
        name = "Music",
        uri = "content://track",
        trimEndMs = 10_000L
    )

    private fun stateWith(
        clips: List<MediaClip> = emptyList(),
        tracks: List<AudioTrack> = emptyList(),
        selectedClipId: String? = null,
        selectedAudioTrackId: String? = null
    ) = EditorState(
        project = Project(id = "p", name = "p", durationMs = 10_000L, clips = clips, audioTracks = tracks),
        selectedClipId = selectedClipId,
        selectedAudioTrackId = selectedAudioTrackId
    )

    // --- Toolbar layout contract ---

    @Test
    fun `primary tools follow approved compact order`() {
        assertEquals(
            listOf("Media", "Audio", "Text", "Move & size", "Overlay", "Quality", "FX", "Auto Template", "Colour", "Mega Pack", "More"),
            CONTEXTUAL_PRIMARY_TOOL_ORDER
        )
    }

    @Test
    fun `toolbar order lists have no duplicates and are non empty`() {
        assertTrue(CONTEXTUAL_PRIMARY_TOOL_ORDER.isNotEmpty())
        assertEquals(CONTEXTUAL_PRIMARY_TOOL_ORDER.size, CONTEXTUAL_PRIMARY_TOOL_ORDER.distinct().size)
        assertTrue(CONTEXTUAL_MORE_TOOL_ORDER.isNotEmpty())
        assertEquals(CONTEXTUAL_MORE_TOOL_ORDER.size, CONTEXTUAL_MORE_TOOL_ORDER.distinct().size)
    }

    @Test
    fun `secondary toolbar tool order matches More order constant exactly`() {
        val expectedSecondaryOrder = listOf(
            "Magic", "Stickers", "Transition", "Add Image", "Add Video", "AI", "Music",
            "Face Track", "Chroma Key", "Mask", "HSL Area", "HSL", "Project tools",
            "Free Stock", "Upscale", "Settings", "History", "Signature", "Help",
            "Audio Mix", "TTS Voice", "Voiceover", "SFX", "Device Music", "Isolate Voice",
            "Captions", "Banners", "Draw", "Challenges", "AR Face", "Scopes", "BG Remove",
            "Layers", "AE Scripts", "Colourize", "Canvas", "Pin & Sway", "Layout",
            "Edit Pack", "Auto Clip", "Next"
        )
        assertEquals(expectedSecondaryOrder, CONTEXTUAL_MORE_TOOL_ORDER)
    }

    @Test
    fun `primary toolbar tool order matches More order constant exactly`() {
        val expectedPrimaryOrder = listOf(
            "Media", "Audio", "Text", "Move & size", "Overlay", "Quality", "FX",
            "Auto Template", "Colour", "Mega Pack", "More"
        )
        assertEquals(expectedPrimaryOrder, CONTEXTUAL_PRIMARY_TOOL_ORDER)
    }

    @Test
    fun `More retains the supported secondary tool routes`() {
        // 17 Dec 2026: primary-bar duplicates removed from More so the
        // editor reads simple; audio tools grouped together.
        // Prince exact grouping order: no grouped button appears outside
        // its group; grouped items are adjacent in the specified order.
        assertEquals(CONTEXTUAL_MORE_TOOL_ORDER.size, CONTEXTUAL_MORE_TOOL_ORDER.distinct().size)
        assertFalse(CONTEXTUAL_MORE_TOOL_ORDER.containsAll(listOf("Mega Pack")))
        assertTrue("Mega Pack" !in CONTEXTUAL_MORE_TOOL_ORDER)
        assertTrue("Colour & CC" !in CONTEXTUAL_MORE_TOOL_ORDER)
        assertTrue("Collections" !in CONTEXTUAL_MORE_TOOL_ORDER)
        // Device Music is now inside the Music group.
        assertTrue("Device Music" in CONTEXTUAL_MORE_TOOL_ORDER)

        // --- Music group: Audio Mix, TTS Voice, Voiceover, SFX, Device Music, Isolate Voice ---
        val music = listOf("Audio Mix", "TTS Voice", "Voiceover", "SFX", "Device Music", "Isolate Voice")
        assertTrue(CONTEXTUAL_MORE_TOOL_ORDER.containsAll(music))
        for (i in music.indices) {
            assertEquals(music[i], CONTEXTUAL_MORE_TOOL_ORDER[CONTEXTUAL_MORE_TOOL_ORDER.indexOf(music[0]) + i])
        }
        // Each music item appears exactly once (no duplicate outside the group).
        for (m in music) {
            assertEquals(1, CONTEXTUAL_MORE_TOOL_ORDER.count { it == m })
        }

        // --- Text group: Captions, Banners, Draw, Challenges ---
        val text = listOf("Captions", "Banners", "Draw", "Challenges")
        assertTrue(CONTEXTUAL_MORE_TOOL_ORDER.containsAll(text))
        for (i in text.indices) {
            assertEquals(text[i], CONTEXTUAL_MORE_TOOL_ORDER[CONTEXTUAL_MORE_TOOL_ORDER.indexOf(text[0]) + i])
        }
        for (t in text) {
            assertEquals(1, CONTEXTUAL_MORE_TOOL_ORDER.count { it == t })
        }

        // --- Effects group: AR Face, Scopes ---
        val effects = listOf("AR Face", "Scopes")
        assertTrue(CONTEXTUAL_MORE_TOOL_ORDER.containsAll(effects))
        for (i in effects.indices) {
            assertEquals(effects[i], CONTEXTUAL_MORE_TOOL_ORDER[CONTEXTUAL_MORE_TOOL_ORDER.indexOf(effects[0]) + i])
        }
        for (e in effects) {
            assertEquals(1, CONTEXTUAL_MORE_TOOL_ORDER.count { it == e })
        }

        // --- Edit group: BG Remove, Layers, AE Scripts, Colourize, Canvas,
        //     Pin & Sway, Layout, Edit Pack, Auto Clip, Next ---
        val edit = listOf(
            "BG Remove", "Layers", "AE Scripts", "Colourize", "Canvas",
            "Pin & Sway", "Layout", "Edit Pack", "Auto Clip", "Next"
        )
        assertTrue(CONTEXTUAL_MORE_TOOL_ORDER.containsAll(edit))
        for (i in edit.indices) {
            assertEquals(edit[i], CONTEXTUAL_MORE_TOOL_ORDER[CONTEXTUAL_MORE_TOOL_ORDER.indexOf(edit[0]) + i])
        }
        for (e in edit) {
            assertEquals(1, CONTEXTUAL_MORE_TOOL_ORDER.count { it == e })
        }

        assertTrue(CONTEXTUAL_MORE_TOOL_ORDER.containsAll(listOf(
            "Draw", "AI", "Canvas", "Mask", "Add Image", "Add Video", "Transition", "HSL",
            "SFX", "Audio Mix", "Voiceover", "History", "Project tools", "Scopes", "BG Remove", "Help"
        )))
    }

    @Test
    fun `image on overlay lane resolves to VIDEO not PHOTO`() {
        // Prince 17 Dec 2026 screenshot: Overlay V2 image selected but
        // the PHOTO bar (Crop/Split/Trim/Adjust/Filters) showed.
        val overlayImage = videoClip(id = "ov1").copy(
            name = "102814.jpg", uri = "content://ov", type = ClipType.IMAGE, trackIndex = 1
        )
        assertEquals(
            ToolbarSelectionKind.VIDEO,
            resolveToolbarSelection(stateWith(clips = listOf(overlayImage), selectedClipId = "ov1"))
        )
        val centered = centeredOverlayClip(overlayImage.copy(pipX = 0.85f, pipY = 0.85f, pipScale = 0.25f))
        assertEquals(ClipType.OVERLAY, centered.type)
        assertEquals(0.5f, centered.pipX, 0.001f)
        assertEquals(0.5f, centered.pipY, 0.001f)
        assertEquals(0.6f, centered.pipScale, 0.001f)
    }

    // --- resolveToolbarSelection ---

    @Test
    fun `no project resolves to NONE`() {
        assertEquals(ToolbarSelectionKind.NONE, resolveToolbarSelection(EditorState()))
    }

    @Test
    fun `no selection resolves to NONE`() {
        assertEquals(
            ToolbarSelectionKind.NONE,
            resolveToolbarSelection(stateWith(clips = listOf(videoClip())))
        )
    }

    @Test
    fun `video clip selection resolves to VIDEO`() {
        assertEquals(
            ToolbarSelectionKind.VIDEO,
            resolveToolbarSelection(stateWith(clips = listOf(videoClip()), selectedClipId = "clip1"))
        )
    }

    @Test
    fun `overlay clip selection resolves to VIDEO`() {
        val overlay = videoClip().copy(type = ClipType.OVERLAY)
        assertEquals(
            ToolbarSelectionKind.VIDEO,
            resolveToolbarSelection(stateWith(clips = listOf(overlay), selectedClipId = "clip1"))
        )
    }

    @Test
    fun `audio clip selection resolves to AUDIO`() {
        assertEquals(
            ToolbarSelectionKind.AUDIO,
            resolveToolbarSelection(stateWith(clips = listOf(audioClip()), selectedClipId = "aclip1"))
        )
    }

    @Test
    fun `image clip selection resolves to PHOTO`() {
        val photo = videoClip(id = "photo1").copy(
            name = "sunset.jpg",
            uri = "content://photo",
            durationMs = 3000L,
            trimEndMs = 3000L,
            type = ClipType.IMAGE
        )
        assertEquals(
            ToolbarSelectionKind.PHOTO,
            resolveToolbarSelection(stateWith(clips = listOf(photo), selectedClipId = "photo1"))
        )
    }

    @Test
    fun `audio track selection resolves to AUDIO`() {
        assertEquals(
            ToolbarSelectionKind.AUDIO,
            resolveToolbarSelection(
                stateWith(
                    clips = listOf(videoClip()),
                    tracks = listOf(audioTrack()),
                    selectedAudioTrackId = "track1"
                )
            )
        )
    }

    @Test
    fun `multi-select mode with a selection set resolves to MULTI`() {
        // T3: the bar keys off the multi-select mode for bulk actions.
        val state = stateWith(
            clips = listOf(videoClip(), videoClip("clip2")),
            selectedClipId = "clip1"
        ).copy(multiSelectMode = true, selectedClipIds = setOf("clip1", "clip2"))
        assertEquals(ToolbarSelectionKind.MULTI, resolveToolbarSelection(state))
        // Mode on but nothing picked yet -> falls through to normal rules.
        val empty = state.copy(selectedClipIds = emptySet())
        assertEquals(ToolbarSelectionKind.VIDEO, resolveToolbarSelection(empty))
    }

    @Test
    fun `unknown selected ids resolve to NONE`() {
        assertEquals(
            ToolbarSelectionKind.NONE,
            resolveToolbarSelection(
                stateWith(
                    clips = listOf(videoClip()),
                    selectedClipId = "missing",
                    selectedAudioTrackId = "missing"
                )
            )
        )
    }

    // --- Selection mutual exclusivity ---

    @Test
    fun `selectAudioTrack clears clip selection`() {
        val vm = EditorViewModel()
        vm.selectClip("clip1")
        vm.selectAudioTrack("track1")
        assertEquals("track1", vm.state.value.selectedAudioTrackId)
        assertNull(vm.state.value.selectedClipId)
    }

    @Test
    fun `selectClip clears audio track selection`() {
        val vm = EditorViewModel()
        vm.selectAudioTrack("track1")
        vm.selectClip("clip1")
        assertEquals("clip1", vm.state.value.selectedClipId)
        assertNull(vm.state.value.selectedAudioTrackId)
    }

    @Test
    fun `clearSelection clears both`() {
        val vm = EditorViewModel()
        vm.selectClip("clip1")
        vm.selectAudioTrack("track1")
        vm.clearSelection()
        assertNull(vm.state.value.selectedClipId)
        assertNull(vm.state.value.selectedAudioTrackId)
    }

    // --- Universal tap-to-edit: every item kind is one selection ---

    @Test
    fun `adjustment layer selection resolves to ADJUSTMENT`() {
        val state = stateWith(clips = listOf(videoClip())).let {
            it.copy(
                project = it.project!!.copy(
                    adjustmentLayers = listOf(AdjustmentLayerClip(id = "adj1"))
                ),
                selectedAdjustmentLayerId = "adj1"
            )
        }
        assertEquals(ToolbarSelectionKind.ADJUSTMENT, resolveToolbarSelection(state))
        // Stale layer id must not resurrect the bar.
        assertEquals(
            ToolbarSelectionKind.NONE,
            resolveToolbarSelection(state.copy(selectedAdjustmentLayerId = "missing"))
        )
    }

    @Test
    fun `transition junction selection resolves to TRANSITION`() {
        val state = stateWith(clips = listOf(videoClip("a"), videoClip("b"))).copy(
            selectedTransitionFromClipId = "a",
            selectedTransitionToClipId = "b"
        )
        assertEquals(ToolbarSelectionKind.TRANSITION, resolveToolbarSelection(state))
        assertEquals(
            ToolbarSelectionKind.NONE,
            resolveToolbarSelection(state.copy(selectedTransitionToClipId = "missing"))
        )
    }

    @Test
    fun `stale text and sticker ids resolve to NONE`() {
        val base = stateWith(clips = listOf(videoClip()))
        assertEquals(
            ToolbarSelectionKind.NONE,
            resolveToolbarSelection(base.copy(selectedTextOverlayId = "missing"))
        )
        assertEquals(
            ToolbarSelectionKind.NONE,
            resolveToolbarSelection(base.copy(selectedStickerId = "missing"))
        )
        val withText = stateWith(
            clips = listOf(videoClip().copy(textOverlays = listOf(TextOverlay(id = "t1"))))
        ).copy(selectedTextOverlayId = "t1")
        assertEquals(ToolbarSelectionKind.TEXT, resolveToolbarSelection(withText))
        val withSticker = stateWith(clips = listOf(videoClip())).let {
            it.copy(
                project = it.project!!.copy(stickers = listOf(StickerOverlay(id = "s1"))),
                selectedStickerId = "s1"
            )
        }
        assertEquals(ToolbarSelectionKind.STICKER, resolveToolbarSelection(withSticker))
    }

    @Test
    fun `selecting any item clears every other kind`() {
        val vm = EditorViewModel()
        vm._state.update {
            it.copy(
                project = Project(
                    id = "p", name = "p", durationMs = 10_000L,
                    clips = listOf(videoClip("a"), videoClip("b")),
                    audioTracks = listOf(audioTrack()),
                    adjustmentLayers = listOf(AdjustmentLayerClip(id = "adj1"))
                )
            )
        }
        // Adjustment tap: inspector opens, layer is the selection.
        vm.selectAdjustmentLayer("adj1")
        assertEquals("adj1", vm.state.value.selectedAdjustmentLayerId)
        assertTrue(vm.state.value.adjustmentInspectorOpen)
        assertEquals("adj1", vm.state.value.gradeTargetLayerId)
        // Closing the inspector keeps the selection (bar stays).
        vm.closeAdjustmentInspector()
        assertEquals("adj1", vm.state.value.selectedAdjustmentLayerId)
        assertFalse(vm.state.value.adjustmentInspectorOpen)
        // Text tap clears adjustment + grade target, keeps owner clip.
        vm.selectClip("a")
        vm.selectTextOverlay("t1")
        assertNull(vm.state.value.selectedAdjustmentLayerId)
        assertNull(vm.state.value.gradeTargetLayerId)
        assertEquals("a", vm.state.value.selectedClipId)
        assertEquals("t1", vm.state.value.selectedTextOverlayId)
        // Audio tap clears text + clip.
        vm.selectAudioTrack("track1")
        assertNull(vm.state.value.selectedTextOverlayId)
        assertNull(vm.state.value.selectedClipId)
        assertEquals("track1", vm.state.value.selectedAudioTrackId)
        // Transition tap clears audio and selects the junction.
        vm.openTransitionPicker("a", "b")
        assertNull(vm.state.value.selectedAudioTrackId)
        assertEquals("a", vm.state.value.selectedTransitionFromClipId)
        assertEquals("b", vm.state.value.selectedTransitionToClipId)
        assertTrue(vm.state.value.transitionPickerOpen)
        // Closing the picker keeps the junction selection (bar stays).
        vm.closeTransitionPicker()
        assertEquals("a", vm.state.value.selectedTransitionFromClipId)
        // Clip tap clears the junction.
        vm.selectClip("b")
        assertNull(vm.state.value.selectedTransitionFromClipId)
        assertEquals("b", vm.state.value.selectedClipId)
    }

    @Test
    fun `clearSelection clears adjustment transition and multi-select`() {
        val vm = EditorViewModel()
        vm._state.update {
            it.copy(
                project = Project(
                    id = "p", name = "p", durationMs = 10_000L,
                    clips = listOf(videoClip("a"), videoClip("b")),
                    adjustmentLayers = listOf(AdjustmentLayerClip(id = "adj1"))
                ),
                multiSelectMode = true,
                selectedClipIds = setOf("a", "b")
            )
        }
        vm.selectAdjustmentLayer("adj1")
        vm.clearSelection()
        assertNull(vm.state.value.selectedAdjustmentLayerId)
        assertFalse(vm.state.value.adjustmentInspectorOpen)
        assertNull(vm.state.value.gradeTargetLayerId)
        assertFalse(vm.state.value.multiSelectMode)
        assertTrue(vm.state.value.selectedClipIds.isEmpty())
        vm.openTransitionPicker("a", "b")
        vm.clearSelection()
        assertNull(vm.state.value.selectedTransitionFromClipId)
        assertNull(vm.state.value.selectedTransitionToClipId)
    }

    // --- Per-clip volume ---

    @Test
    fun `setClipVolume coerces into 0 to 2 range`() {
        val vm = EditorViewModel()
        vm._state.update {
            it.copy(project = Project(id = "p", name = "p", durationMs = 10_000L, clips = listOf(videoClip())))
        }
        vm.setClipVolume("clip1", 5f)
        assertEquals(2f, vm.state.value.project!!.clips.first().volume, 0.001f)
        vm.setClipVolume("clip1", -1f)
        assertEquals(0f, vm.state.value.project!!.clips.first().volume, 0.001f)
        vm.setClipVolume("clip1", 1.5f)
        assertEquals(1.5f, vm.state.value.project!!.clips.first().volume, 0.001f)
    }

    @Test
    fun `setClipVolume on missing clip is a no-op`() {
        val vm = EditorViewModel()
        vm.setClipVolume("nope", 1.5f) // must not crash
    }

    // --- Replace flow ---

    @Test
    fun `replaceClipMedia keeps identity and timeline position but swaps media`() {
        val vm = EditorViewModel()
        val original = videoClip().copy(timelineOffsetMs = 2000L, trimStartMs = 1000L, trimEndMs = 8000L)
        vm._state.update {
            it.copy(project = Project(id = "p", name = "p", durationMs = 10_000L, clips = listOf(original)))
        }
        vm.setPendingReplaceClip("clip1")
        val meta = MediaMetadata(
            uri = "content://newvideo",
            name = "new.mp4",
            durationMs = 20_000L,
            width = 1920,
            height = 1080,
            fps = 30,
            type = ClipType.VIDEO
        )
        vm.replaceClipMedia("clip1", meta)
        val replaced = vm.state.value.project!!.clips.first()
        assertEquals("clip1", replaced.id)
        assertEquals("content://newvideo", replaced.uri)
        assertEquals("new.mp4", replaced.name)
        assertEquals(20_000L, replaced.durationMs)
        assertEquals(2000L, replaced.timelineOffsetMs)
        assertEquals(1000L, replaced.trimStartMs)
        assertEquals(8000L, replaced.trimEndMs)
        assertNull(vm.state.value.pendingReplaceClipId)
    }

    @Test
    fun `fresh Media pick clears canceled replace so production add route preserves existing clip`() {
        val mainDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(mainDispatcher)
        val store = androidx.lifecycle.ViewModelStore()
        var createdVm: EditorViewModel? = null
        try {
            val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            val original = videoClip().copy(uri = "file:///original.mp4")
            val project = Project(id = "fresh-media-regression", name = "Media regression", durationMs = 10_000L, clips = listOf(original))
            kotlinx.coroutines.runBlocking {
                com.apexstudio.app.data.repository.ProjectRepository(context).saveProject(project)
            }
            val vm = EditorViewModel(context = context, projectId = project.id).also { createdVm = it }
            store.put("fresh-media-regression", vm)
            kotlinx.coroutines.runBlocking {
                kotlinx.coroutines.withTimeout(10_000L) {
                    vm.state.first { it.project?.id == project.id }
                }
            }
            vm.setPendingReplaceClip(original.id)

            // This is the production preparation step used immediately before
            // launching the default main-timeline Media picker.
            prepareMainMediaPickerLaunch(vm)
            assertNull(vm.state.value.pendingReplaceClipId)

            val picked = MediaMetadata(
                uri = "file:///fresh.jpg",
                name = "fresh.jpg",
                durationMs = 3000L,
                width = 1280,
                height = 720,
                fps = 30,
                type = ClipType.IMAGE
            )
            // The EditorScreen result collector's normal (non-replace) branch.
            vm.onMediaPicked(listOf(picked), replace = false)

            val clips = vm.state.value.project!!.clips
            assertEquals(2, clips.size)
            assertEquals(original.uri, clips.first { it.id == original.id }.uri)
            assertTrue(clips.any { it.uri == picked.uri && it.id != original.id })
        } finally {
            // onMediaPicked autosaves through DataStore: that IO write
            // resumes on Main from a background thread, and resetting
            // Main while the resume is in flight throws "Dispatchers.Main
            // is used concurrently with setting it", masking the real
            // result. Wait for the save to settle first (SAVING is set
            // synchronously by persistProject, SAVED/ERROR when the
            // write returns), then clear and reset.
            createdVm?.let { settledVm ->
                kotlinx.coroutines.runBlocking {
                    kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                        settledVm.state.first {
                            it.projectSaveStatus !=
                                com.apexstudio.app.presentation.state.ProjectSaveStatus.SAVING
                        }
                    }
                }
            }
            store.clear()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `replaceClipMedia clamps trims to shorter replacement`() {
        val vm = EditorViewModel()
        val original = videoClip().copy(trimStartMs = 1000L, trimEndMs = 9000L)
        vm._state.update {
            it.copy(project = Project(id = "p", name = "p", durationMs = 10_000L, clips = listOf(original)))
        }
        val meta = MediaMetadata(
            uri = "content://short",
            name = "short.mp4",
            durationMs = 3000L,
            width = 1920,
            height = 1080,
            fps = 30,
            type = ClipType.VIDEO
        )
        vm.replaceClipMedia("clip1", meta)
        val replaced = vm.state.value.project!!.clips.first()
        assertEquals(3000L, replaced.durationMs)
        assertTrue(replaced.trimEndMs <= 3000L)
        assertTrue(replaced.trimStartMs < replaced.trimEndMs)
    }

    @Test
    fun `replaceAudioTrackMedia swaps uri and resets trims`() {
        val vm = EditorViewModel()
        val track = audioTrack().copy(
            volume = 0.5f,
            trimStartMs = 1000L,
            trimEndMs = 5000L,
            kind = AudioTrack.Kind.SFX,
            sfxEffectId = "whoosh",
            sfxIntensity = 0.6f
        )
        vm._state.update {
            it.copy(project = Project(id = "p", name = "p", durationMs = 10_000L, audioTracks = listOf(track)))
        }
        val meta = MediaMetadata(
            uri = "content://newsong",
            name = "new.mp3",
            durationMs = 12_000L,
            width = 0,
            height = 0,
            fps = 0,
            type = ClipType.AUDIO
        )
        vm.replaceAudioTrackMedia("track1", meta)
        val replaced = vm.state.value.project!!.audioTracks.first()
        assertEquals("track1", replaced.id)
        assertEquals("content://newsong", replaced.uri)
        assertEquals(0L, replaced.trimStartMs)
        assertEquals(12_000L, replaced.trimEndMs)
        assertEquals(0.5f, replaced.volume, 0.001f) // volume preserved
        assertNull(replaced.sfxEffectId)
        assertEquals(1f, replaced.sfxIntensity, 0.001f)
        assertTrue(vm.state.value.beatMarkersMs.isEmpty()) // stale beats dropped
    }

    @Test
    fun `projectBeatMarkers maps source onsets through a half-open trim and timeline placement`() {
        val track = AudioTrack(
            id = "music",
            name = "Track",
            uri = "file:///music.wav",
            trimStartMs = 100L,
            trimEndMs = 1_000L,
            startTimeMs = 1_200L,
            sourceDurationMs = 1_000L
        )

        val projected = projectBeatMarkers(
            tracks = listOf(track),
            sourceMarkersByUri = mapOf(track.uri to listOf(50L, 100L, 350L, 1_000L))
        )

        // The 1,000 ms onset is exactly at the exclusive source trim end and is intentionally omitted.
        assertEquals(listOf(1_200L, 1_450L), projected)
    }

    @Test
    fun `projectBeatMarkers keeps simultaneous beats from separate tracks`() {
        val first = audioTrack().copy(
            uri = "file:///first.wav",
            trimStartMs = 0L,
            trimEndMs = 1_000L,
            startTimeMs = 500L
        )
        val second = first.copy(id = "track2", uri = "file:///second.wav")

        val projected = projectBeatMarkers(
            tracks = listOf(first, second),
            sourceMarkersByUri = mapOf(
                first.uri to listOf(100L),
                second.uri to listOf(100L)
            )
        )

        assertEquals(listOf(600L, 600L), projected)
    }
}
