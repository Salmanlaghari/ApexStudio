package com.apexstudio.app.ui.screens.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.*
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.DenoiseStrength
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * CapCut-style contextual bottom toolbar (Timeline Overhaul T3, TB-1/8/13).
 *
 * ONE bar occupies the bottom slot at a time, keyed by
 * [resolveToolbarSelection]: the primary bar (nothing selected), a clip
 * bar (Video / Photo / Text / Audio / Sticker / Multi), or the "More" bar
 * which REPLACES the primary bar. Bars swap via AnimatedContent; the
 * global dock is hidden whenever a clip bar or the More bar is active.
 *
 * A back chevron at the left of a non-primary bar pops ONE level: a
 * category (More) bar returns to primary; a clip bar returns to primary
 * AND clears the selection.
 */
enum class ToolbarSelectionKind { NONE, VIDEO, AUDIO, PHOTO, TEXT, STICKER, MULTI, ADJUSTMENT, TRANSITION }

/** Approved, always-visible global tool order. Kept explicit for UI regression tests. */
internal val CONTEXTUAL_PRIMARY_TOOL_ORDER = listOf(
    "Media", "Audio", "Text", "Music", "Effects", "Edit", "Move & size", "Overlay", "Quality", "FX", "Auto Template", "Colour", "Mega Pack", "More"
)

/** Selected-video clip-row priorities; the keyframe toggle stays in the playback row. */
internal val CONTEXTUAL_VIDEO_PRIORITY_TOOL_ORDER = listOf(
    "Split", "Trim", "Speed", "Volume", "Animation"
)

/** Tools exposed by tapping More. Duplicates of the primary bar
 * (Mega Pack, Colour, FX/Collections, Filters, Laghari Pack, Audio/Device
 * Music) were removed 17 Dec 2026 — Prince: "neeche ke har feature kis
 * kaam ke? ApexStudio complicated lagta hai." Audio tools sit together.
 *
 * Prince exact grouping order (no grouped button appears outside its group):
 *   Music:    Audio Mix, TTS Voice, Voiceover, SFX, Device Music, Isolate Voice
 *   Text:     Captions, Banners, Draw, Challenges
 *   Effects:  AR Face, Scopes
 *   Edit:     BG Remove, Layers, AE Scripts, Colourize, Canvas, Pin & Sway,
 *             Layout, Edit Pack, Auto Clip, Next
 * Non-grouped utility items (Magic, Stickers, Transition, ...) keep their
 * relative order and are not duplicated inside any group. */
internal val CONTEXTUAL_MORE_TOOL_ORDER = listOf(
    // --- Non-grouped utility items (relative order preserved) ---
    "Magic", "Stickers", "Transition", "Add Image", "Add Video", "AI", "Music",
    "Face Track", "Chroma Key", "Mask", "HSL Area", "HSL", "Project tools",
    "Free Stock", "Upscale", "Settings", "History", "Signature", "Help",
    // --- Music group ---
    "Audio Mix", "TTS Voice", "Voiceover", "SFX", "Device Music", "Isolate Voice",
    // --- Text group ---
    "Captions", "Banners", "Draw", "Challenges",
    // --- Effects group ---
    "AR Face", "Scopes",
    // --- Edit group ---
    "BG Remove", "Layers", "AE Scripts", "Colourize", "Canvas", "Pin & Sway",
    "Layout", "Edit Pack", "Auto Clip", "Next"
)

fun resolveToolbarSelection(state: EditorState): ToolbarSelectionKind {
    val project = state.project ?: return ToolbarSelectionKind.NONE
    // Multi-select is an explicit mode (MS-5): while it is active with a
    // non-empty selection set, the bar shows the bulk actions regardless
    // of any single-clip selection that also happens to be set.
    if (state.multiSelectMode && state.selectedClipIds.isNotEmpty()) {
        return ToolbarSelectionKind.MULTI
    }
    // Text / sticker selections are the most specific: a text overlay or
    // sticker sits on top of a clip, and the clip stays selected too, so
    // these win over the clip's own kind. Ids are validated against the
    // project: a stale id (item deleted elsewhere) must not resurrect
    // a bar whose actions would all no-op.
    // Text overlays exist only clip-attached in the model (logical
    // project text layers are derived from clip overlays), so the
    // clip scan is the complete existence check.
    if (state.selectedTextOverlayId != null &&
        project.clips.any { clip -> clip.textOverlays.any { it.id == state.selectedTextOverlayId } }
    ) {
        return ToolbarSelectionKind.TEXT
    }
    if (state.selectedStickerId != null &&
        (project.stickers.any { it.id == state.selectedStickerId } ||
            project.clips.any { clip -> clip.stickers.any { it.id == state.selectedStickerId } })
    ) {
        return ToolbarSelectionKind.STICKER
    }
    // Adjustment layer / transition junction are first-class item
    // selections (universal tap-to-edit), validated like the rest.
    if (state.selectedAdjustmentLayerId != null &&
        project.adjustmentLayers.any { it.id == state.selectedAdjustmentLayerId }
    ) {
        return ToolbarSelectionKind.ADJUSTMENT
    }
    if (state.selectedTransitionFromClipId != null &&
        state.selectedTransitionToClipId != null &&
        project.clips.any { it.id == state.selectedTransitionFromClipId } &&
        project.clips.any { it.id == state.selectedTransitionToClipId }
    ) {
        return ToolbarSelectionKind.TRANSITION
    }
    if (state.selectedAudioTrackId != null &&
        project.audioTracks.any { it.id == state.selectedAudioTrackId }
    ) {
        return ToolbarSelectionKind.AUDIO
    }
    val clip = project.clips.firstOrNull { it.id == state.selectedClipId } ?: return ToolbarSelectionKind.NONE
    // An IMAGE/VIDEO sitting on an overlay lane (V2..V10) is an overlay,
    // not a main-track photo: it needs Move/Center/Opacity/Delete, not
    // the PHOTO bar (Prince, 17 Dec 2026 screenshot: Overlay V2 image
    // selected, neeche Crop/Split/Trim/Adjust/Filters aa raha tha).
    if (clip.isOverlayLayerClip) return ToolbarSelectionKind.VIDEO
    return when (clip.type) {
        ClipType.VIDEO, ClipType.OVERLAY -> ToolbarSelectionKind.VIDEO
        ClipType.AUDIO, ClipType.SFX -> ToolbarSelectionKind.AUDIO
        // Still-image clips get the photo-editing tool set (PR F).
        ClipType.IMAGE -> ToolbarSelectionKind.PHOTO
    }
}

internal data class CtxToolItem(
    val label: String,
    val icon: ImageVector? = null,
    val tint: Color,
    val onClick: () -> Unit,
    val contentDescription: String? = null,
    /** Conditionally-invalid items render dimmed and non-clickable (TB-14). */
    val enabled: Boolean = true,
    /** Text glyph rendered in place of [icon] (e.g. the mockup's bold "T" for Text). */
    val glyph: String? = null,
    /** Degrees to rotate [icon] (e.g. 90 for the mockup's horizontal Adjust sliders). */
    val iconRotationDeg: Float = 0f,
    /** Optional micro badge on top-right of the icon (e.g. "HD"). */
    val badge: String? = null
) {
    init {
        require(icon != null || glyph != null) { "CtxToolItem needs an icon or a glyph" }
    }
}

/**
 * Mockup Keyframe icon: diamond (rhombus) outline, drawn as a stroked vector
 * so it pixel-matches the approved mockup (diamond, not the key glyph).
 */
private val DiamondOutlineIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DiamondOutline",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = listOf(
            androidx.compose.ui.graphics.vector.PathNode.MoveTo(12f, 3.5f),
            androidx.compose.ui.graphics.vector.PathNode.LineTo(20.5f, 12f),
            androidx.compose.ui.graphics.vector.PathNode.LineTo(12f, 20.5f),
            androidx.compose.ui.graphics.vector.PathNode.LineTo(3.5f, 12f),
            androidx.compose.ui.graphics.vector.PathNode.Close
        ),
        stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
        strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
    ).build()
}

@Composable
fun ContextualBottomToolbar(
    selectionKind: ToolbarSelectionKind,
    editorLayout: String = "APEX_PRO",
    // Global tools
    onText: () -> Unit,
    onDraw: () -> Unit = {},
    onEffects: () -> Unit,
    onMagic: () -> Unit = {},
    onQualityEnhance: () -> Unit = {},
    onStickers: () -> Unit,
    onNovaLayers: () -> Unit = {},
    onStockLibrary: () -> Unit = {},
    onUpscaleSheet: () -> Unit = {},
    onAeScripts: () -> Unit = {},
    onNovaTools: () -> Unit = {},
    onLayoutPicker: () -> Unit = {},
    onAdvancedSettings: () -> Unit = {},
    // Global tools: AR Face opens the native AR face-filter card carousel
    // (tap a card → effect applies, no camera preview opens); Lenses opens
    // the Snap Camera Kit live-camera lens browser; Filters opens
    // the GPU filter gallery directly.
    onArFace: () -> Unit,
    onFaceTrack: () -> Unit = {},
    onLenses: () -> Unit,
    onFilters: () -> Unit,
    onLaghariPack: () -> Unit = onFilters,
    // Global tools: Overlay opens the system photo/video picker and
    // adds the chosen media as an overlay (PiP) clip at the playhead.
    // P4: two explicit overlay add actions instead of one combined
    // chooser — image and video are separate buttons, same PiP route.
    onAddOverlayImage: () -> Unit,
    onAddOverlayVideo: () -> Unit,
    // Video-clip tools
    onAdjust: () -> Unit,
    onReplace: () -> Unit,
    onSpeed: () -> Unit,
    onVolume: () -> Unit,
    onVoiceIsolate: () -> Unit = {},
    onAnimation: () -> Unit,
    onDelete: () -> Unit,
    // PR-G: per-clip Background replace (MediaPipe person segmentation).
    onBackground: () -> Unit,
    // Audio tools
    onFade: () -> Unit,
    onBeats: () -> Unit,
    beatsActive: Boolean = false,
    beatsAnalyzing: Boolean = false,
    // Photo-clip tools (PR F) — shown when an IMAGE clip is selected.
    onPhotoCrop: () -> Unit,
    onPhotoAdjust: () -> Unit,
    onPhotoFilters: () -> Unit,
    onPhotoRotate: () -> Unit,
    // Phase 3 tools
    onMusic: () -> Unit,
    onSfxLibrary: () -> Unit = {},
    onAutoClip: () -> Unit,
    onHistory: () -> Unit,
    onSignature: () -> Unit = {},
    onEditPack: () -> Unit,
    onMegaPack: () -> Unit = {},
    // TikTok-style auto-templates: opens the template strip panel
    // (live preview, Apply/Cancel). See AutoTemplatesPanel.
    onAutoTemplates: () -> Unit = {},
    // Animated Banners pack (204 templates) — direct entry, not buried
    // inside Text > Templates.
    onBanners: () -> Unit = onText,
    onTextDuration: (Long?) -> Unit = {},
    onStickerDuration: (Long?) -> Unit = {},
    onScopes: () -> Unit,
    onBgRemover: () -> Unit,
    // Collapse (deselect)
    onCollapse: () -> Unit,
    // Merged clip-bar actions (previously the timeline quick-actions row
    // inside TimelineTrackArea — merged here so there is exactly one
    // clip bar, with no duplicated Split / Speed / Animation entries).
    onSplit: () -> Unit,
    onTrim: () -> Unit,
    onMask: () -> Unit,
    onPinSway: () -> Unit = {},
    onDuplicate: () -> Unit,
    // T3 (TB-11): Duplicate entries for the text / sticker bars, wired to
    // the existing duplicateTextOverlay / duplicateSticker paths. The
    // audio bar reuses [onDuplicate] (the section routes it to
    // duplicateAudioTrack when a track is selected).
    onDuplicateText: () -> Unit = {},
    onDuplicateSticker: () -> Unit = {},
    // Round-2 (TB-3): Freeze in the video clip bar — the engine
    // (freezeFrameAtPlayhead) existed but was only reachable from the
    // Edit Pack panel; CapCut puts Freeze in the selected-clip bar.
    onFreeze: () -> Unit = {},
    // Freeze needs the playhead inside the selected main video clip
    // (planFreezeInsert rejects otherwise, and its message surface is
    // the Edit Pack panel) — render disabled outside, like Split.
    freezeEnabled: Boolean = false,
    // T3 (TB-9/TB-14): Split renders disabled when the playhead is
    // outside the selected clip (splitClip no-ops in that case too).
    splitEnabled: Boolean = true,
    // Overlay properties: opens the overlay (PiP) properties panel
    // (opacity / blend / mask / border / shadow / flip / volume /
    // track / keyframes). Only shown when the selected clip is an
    // overlay — see [isOverlaySelected].
    onOverlayProps: () -> Unit,
    onCenterOverlay: () -> Unit = {},
    // True when the selected clip is an overlay (PiP) clip. The VIDEO
    // clip bar then also shows the "Properties" entry.
    isOverlaySelected: Boolean = false,
    // AUDIO can resolve from either an audio track or a legacy audio clip.
    // Track-only actions are unavailable for the latter.
    isLegacyAudioClipSelected: Boolean = false,
    // Retained for source compatibility; selection tools now follow the
    // historical selected-row behavior regardless of the former pager default.
    @Suppress("UNUSED_PARAMETER") showSelectionToolsInitially: Boolean = true,
    // Audio-bar actions (previously the AUDIO_A1 quick-actions row).
    onAudioMix: () -> Unit,
    onRecord: () -> Unit,
    onTtsVoiceover: () -> Unit = {},
    onRoyaltyMusic: () -> Unit,
    // Text / sticker-bar actions (previously the TEXT_TXT / STICKER_STK
    // quick-actions rows).
    onEditText: () -> Unit,
    onToggleTextKeyframe: () -> Unit,
    // Round-2: keyframe adding moved off the lanes (no per-lane "+"
    // chips) into the contextual bars — sticker keyframes and
    // text-mask keyframes previously ONLY had the lane chip.
    onToggleStickerKeyframe: () -> Unit = {},
    onToggleTextMaskKeyframe: () -> Unit = {},
    hasTextMaskSelected: Boolean = false,
    onDeleteText: () -> Unit,
    onDeleteSticker: () -> Unit,
    // Universal tap-to-edit wiring: every feature of the tapped item
    // is reachable from its own bar. Defaults keep standalone callers
    // compiling; EditorBottomToolbarSection supplies the real routes.
    // Text bar tab routing (TextPanelTab name: EDIT / STYLES /
    // ANIMATION / BUBBLES / EFFECTS / PRESETS) — previously Edit Text
    // and Styles both opened the panel on its default tab.
    onEditTextTab: (String) -> Unit = { onEditText() },
    onTextMask: () -> Unit = {},
    // Photo bar extra tabs (Motion / Canvas / AI Enhance live in the
    // photo sheet but had no bar entry).
    onPhotoMotion: () -> Unit = {},
    onPhotoCanvas: () -> Unit = {},
    onPhotoAiEnhance: () -> Unit = {},
    // Sticker cutout cycle (NONE -> Rect -> Oval), same action as the
    // canvas floating chip, reachable from a timeline tap too.
    onCycleStickerCutout: () -> Unit = {},
    stickerCutoutLabel: String = "Cutout",
    // Sticker crop editor (on-canvas rect crop). Lives here now; the
    // floating Crop/Cutout bar over the sticker was removed because
    // it wrapped into a tall dark block on portrait previews.
    onCropSticker: () -> Unit = {},
    // Audio-track direct actions (previously only inside the mixer
    // card for that track).
    onNormalizeAudio: () -> Unit = {},
    onFitAudioToProject: () -> Unit = {},
    onRemoveAudioSilence: () -> Unit = {},
    onAddAudioVolumeKeyframe: () -> Unit = {},
    // Transition entry on the clip bar is enabled only when the
    // selected main video clip has a neighbouring main video clip.
    transitionEnabled: Boolean = false,
    // Adjustment-layer bar actions.
    onAdjustmentProperties: () -> Unit = {},
    onAdjustmentDuplicate: () -> Unit = {},
    onAdjustmentDelete: () -> Unit = {},
    onAdjustmentToggleHidden: () -> Unit = {},
    onAdjustmentToggleLocked: () -> Unit = {},
    onAdjustmentForward: () -> Unit = {},
    onAdjustmentBackward: () -> Unit = {},
    isAdjustmentHidden: Boolean = false,
    isAdjustmentLocked: Boolean = false,
    // Transition-junction bar actions.
    onTransitionEdit: () -> Unit = {},
    onTransitionDelete: () -> Unit = {},
    // While playing, only the main tool bar shows (clip bar hides).
    isPlaying: Boolean = false,
    // Transition (main bar): opens the V1 junction nearest the
    // playhead. Moved here from the old timeline tool row — the
    // function must stay reachable after the duplicate row is gone.
    onTransition: () -> Unit,
    // Overlay-layer hide/lock (VIDEO clip bar, overlay selected):
    // relocated from the removed left sidebar pills. The selected
    // overlay clip's layer (trackIndex 1..9) is toggled.
    onToggleLayerVisibility: () -> Unit,
    onToggleLayerLock: () -> Unit,
    isLayerHidden: Boolean = false,
    isLayerLocked: Boolean = false,
    // Audio-track mute (AUDIO bar): relocated from the removed left
    // sidebar pills. Toggles the selected track's isMuted.
    onToggleTrackMute: () -> Unit,
    isTrackMuted: Boolean = false,
    onToggleTrackSolo: () -> Unit = {},
    isTrackSolo: Boolean = false,
    modifier: Modifier = Modifier,
    // New top-level entry points. Defaults preserve existing callers until
    // EditorScreen supplies its app-specific panel / media-picker routes.
    onCrop: () -> Unit = {},
    onAi: () -> Unit = {},
    onDeviceAudio: () -> Unit = {},
    onCamera: () -> Unit = {},
    onChromaKey: () -> Unit = {},
    // Subtitles opens the existing speech-recognition/captions panel. Kept
    // optional for source compatibility with standalone toolbar callers.
    onCaptions: () -> Unit = onText,
    onProjectVideoTools: () -> Unit = onEditPack,
    onChallenge: () -> Unit = onText,
    onNext: () -> Unit = {},
    // Opens the editor's normal media picker (adds primary media, not a PiP overlay).
    onMedia: () -> Unit = {},
    onOverlay: (() -> Unit)? = null,
    onColorWorkspace: () -> Unit = onAdjust,
    onHslArea: () -> Unit = onAdjust,
    onBeforeToolAction: () -> Unit = {},
    onReferenceTrim: () -> Unit = onTrim,
    referenceToolMode: Boolean = false,
    referenceActiveTool: String? = null,
    horizontalProjectLayout: Boolean = false,
    // Move & size box toggle (Prince, 12 Dec 2026): lives in the
    // bottom options next to Text, never auto-shown on the preview.
    showTransformBox: Boolean = false,
    onToggleTransformBox: () -> Unit,
    // Premium chrome hoists the More bar: its dock More opens this
    // real More-tools bar (Magic/Colour/Adjust/Audio Mix/...), not
    // Advanced Settings (Prince, 21 Dec 2026). Null = internal state.
    showMoreToolsOverride: Boolean? = null,
    onMoreToolsChange: (Boolean) -> Unit = {}
) {
    var showOverlayChoices by remember { mutableStateOf(false) }
    var showToolbarNotes by remember { mutableStateOf(false) }
    var internalShowMoreTools by remember { mutableStateOf(false) }
    val showMoreTools = showMoreToolsOverride ?: internalShowMoreTools
    fun setShowMoreTools(value: Boolean) {
        internalShowMoreTools = value
        onMoreToolsChange(value)
    }
    var showGroupTools by remember { mutableStateOf<GroupToolsKind?>(null) }
    var durationDialogTarget by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(referenceToolMode) {
        if (referenceToolMode) setShowMoreTools(false)
    }
    val hasSelection = selectionKind != ToolbarSelectionKind.NONE
    val mainItems: List<CtxToolItem> = listOf(
        CtxToolItem("Media", Icons.Outlined.VideoLibrary, tint = ApexPalette.NeonCyan, onClick = onMedia),
        CtxToolItem("Audio", Icons.Outlined.MusicNote, tint = ApexPalette.NeonCyan, onClick = onDeviceAudio),
        CtxToolItem("Text", Icons.Outlined.Title, tint = ApexPalette.NeonCyan, onClick = { showGroupTools = GroupToolsKind.TEXT }),
        CtxToolItem("Music", Icons.Outlined.MusicNote, tint = ApexPalette.NeonCyan, onClick = { showGroupTools = GroupToolsKind.MUSIC }),
        CtxToolItem("Effects", Icons.Outlined.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = { showGroupTools = GroupToolsKind.EFFECTS }),
        CtxToolItem("Edit", Icons.Default.Edit, tint = ApexPalette.NeonCyan, onClick = { showGroupTools = GroupToolsKind.EDIT }),
        CtxToolItem(
            "Move & size", Icons.Default.OpenWith,
            tint = if (showTransformBox) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
            onClick = onToggleTransformBox,
            contentDescription = if (showTransformBox) "Move and size on. Tap to turn off." else "Move and size off. Tap to turn on."
        ),
        CtxToolItem(
            "Overlay", Icons.Outlined.Collections, tint = ApexPalette.NeonCyan,
            onClick = { if (onOverlay != null) onOverlay() else showOverlayChoices = true }
        ),
        CtxToolItem(
            "Quality", Icons.Default.AutoAwesome,
            tint = Color(0xFFA855F7),
            onClick = onQualityEnhance,
            contentDescription = "Quality Enhance HD",
            badge = "HD"
        ),
        CtxToolItem("FX", Icons.Outlined.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = onEffects),
        CtxToolItem("Auto Template", Icons.Default.MovieFilter, tint = ApexPalette.NeonCyan, onClick = onAutoTemplates),
        CtxToolItem("Colour", Icons.Outlined.Palette, tint = ApexPalette.NeonCyan, onClick = onColorWorkspace),
        CtxToolItem("Mega Pack", Icons.Outlined.Dashboard, tint = ApexPalette.NeonCyan, onClick = onMegaPack),
        CtxToolItem(
            "More", Icons.Outlined.MoreHoriz,
            tint = ApexPalette.NeonCyan,
            onClick = { setShowMoreTools(!showMoreTools) }
        )
    )
    val referenceItems: List<CtxToolItem> = listOf(
        CtxToolItem("Trim", Icons.Default.ContentCut, tint = ApexPalette.NeonCyan, onClick = onReferenceTrim),
        CtxToolItem(
            "Quality", Icons.Default.AutoAwesome,
            tint = Color(0xFFA855F7),
            onClick = onQualityEnhance,
            contentDescription = "Quality Enhance HD",
            badge = "HD"
        ),
        CtxToolItem("Magic", Icons.Default.AutoFixHigh, tint = ApexPalette.NeonCyan, onClick = onMagic),
        CtxToolItem("Filters", Icons.Default.FilterVintage, tint = ApexPalette.NeonCyan, onClick = onFilters),
        CtxToolItem("Laghari Pack", Icons.Default.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = onLaghariPack),
        CtxToolItem("Effects", Icons.Default.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = onEffects),
        CtxToolItem("Text", Icons.Outlined.Title, tint = ApexPalette.NeonCyan, onClick = onText),
        CtxToolItem("Draw", Icons.Default.Brush, tint = ApexPalette.NeonCyan, onClick = onDraw)
    )

    // Supported tools formerly shown in the main scrolling row. Keep each wired
    // to its existing route; nothing is represented by a placeholder action.
    // One entry per feature, grouped by job. Nothing here duplicates
    // the primary bar; every entry opens its real panel/action.
    val secondaryItems: List<CtxToolItem> = listOf(
        // --- Non-grouped utility items (relative order preserved) ---
        CtxToolItem("Magic", Icons.Default.AutoFixHigh, tint = ApexPalette.NeonCyan, onClick = onMagic),
        CtxToolItem("Stickers", Icons.Outlined.SentimentSatisfiedAlt, tint = ApexPalette.NeonCyan, onClick = onStickers),
        CtxToolItem("Transition", Icons.Default.Transform, tint = ApexPalette.NeonCyan, onClick = onTransition),
        CtxToolItem("Add Image", Icons.Default.Image, tint = ApexPalette.NeonCyan, onClick = onAddOverlayImage),
        CtxToolItem("Add Video", Icons.Default.VideoLibrary, tint = ApexPalette.NeonCyan, onClick = onAddOverlayVideo),
        CtxToolItem("AI", Icons.Default.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = onAi),
        CtxToolItem("Music", Icons.Default.MusicNote, tint = ApexPalette.NeonCyan, onClick = onMusic),
        CtxToolItem("Face Track", Icons.Default.CenterFocusStrong, tint = ApexPalette.NeonCyan, onClick = onFaceTrack),
        CtxToolItem("Chroma Key", Icons.Default.Colorize, tint = ApexPalette.NeonCyan, onClick = onChromaKey),
        CtxToolItem("Mask", Icons.Default.Crop, tint = ApexPalette.NeonCyan, onClick = onMask),
        CtxToolItem("HSL Area", Icons.Default.Crop, tint = ApexPalette.NeonCyan, onClick = onHslArea),
        CtxToolItem("HSL", Icons.Default.Tune, tint = ApexPalette.NeonCyan, onClick = onAdjust),
        CtxToolItem("Project tools", Icons.Default.Collections, tint = ApexPalette.NeonCyan, onClick = onProjectVideoTools),
        CtxToolItem("Free Stock", Icons.Default.Collections, tint = ApexPalette.NeonCyan, onClick = onStockLibrary),
        CtxToolItem("Upscale", Icons.Default.AutoFixHigh, tint = ApexPalette.NeonCyan, onClick = onUpscaleSheet),
        CtxToolItem("Settings", Icons.Default.Settings, tint = ApexPalette.NeonCyan, onClick = onAdvancedSettings),
        CtxToolItem("History", Icons.Default.History, tint = ApexPalette.NeonCyan, onClick = onHistory),
        CtxToolItem("Signature", Icons.Default.Verified, tint = ApexPalette.NeonCyan, onClick = onSignature),
        CtxToolItem("Help", Icons.Outlined.Info, tint = ApexPalette.NeonCyan, onClick = { showToolbarNotes = true }, contentDescription = "Har feature kis kaam ka hai"),
        // --- Music group ---
        CtxToolItem("Audio Mix", Icons.Default.GraphicEq, tint = ApexPalette.NeonCyan, onClick = onAudioMix),
        CtxToolItem("TTS Voice", Icons.Default.RecordVoiceOver, tint = ApexPalette.NeonCyan, onClick = onTtsVoiceover),
        CtxToolItem("Voiceover", Icons.Default.Mic, tint = ApexPalette.NeonCyan, onClick = onRecord),
        CtxToolItem("SFX", Icons.Default.GraphicEq, tint = ApexPalette.NeonCyan, onClick = onSfxLibrary),
        CtxToolItem("Device Music", Icons.Default.LibraryMusic, tint = ApexPalette.NeonCyan, onClick = onDeviceAudio),
        CtxToolItem("Isolate Voice", Icons.Default.RecordVoiceOver, tint = ApexPalette.NeonCyan, onClick = onVoiceIsolate),
        // --- Text group ---
        CtxToolItem("Captions", Icons.Default.Subtitles, tint = ApexPalette.NeonCyan, onClick = onCaptions),
        CtxToolItem("Banners", Icons.Default.Celebration, tint = ApexPalette.NeonCyan, onClick = onBanners),
        CtxToolItem("Draw", Icons.Default.Brush, tint = ApexPalette.NeonCyan, onClick = onDraw),
        CtxToolItem("Challenges", Icons.Default.LocalFireDepartment, tint = ApexPalette.NeonCyan, onClick = onChallenge),
        // --- Effects group ---
        CtxToolItem("AR Face", Icons.Default.FaceRetouchingNatural, tint = ApexPalette.NeonCyan, onClick = onArFace),
        CtxToolItem("Scopes", Icons.Default.Insights, tint = ApexPalette.NeonCyan, onClick = onScopes),
        // --- Edit group ---
        CtxToolItem("BG Remove", Icons.Default.AutoFixHigh, tint = ApexPalette.NeonCyan, onClick = onBgRemover),
        CtxToolItem("Layers", Icons.Default.Layers, tint = ApexPalette.NeonCyan, onClick = onNovaLayers),
        CtxToolItem("AE Scripts", Icons.Default.Code, tint = ApexPalette.NeonCyan, onClick = onAeScripts),
        CtxToolItem("Colourize", Icons.Default.Palette, tint = ApexPalette.NeonCyan, onClick = onNovaTools),
        CtxToolItem("Canvas", Icons.Default.Crop, tint = ApexPalette.NeonCyan, onClick = onCrop),
        CtxToolItem("Pin & Sway", Icons.Default.PushPin, tint = ApexPalette.NeonCyan, onClick = onPinSway),
        CtxToolItem("Layout", Icons.Default.Dashboard, tint = ApexPalette.NeonCyan, onClick = onLayoutPicker),
        CtxToolItem("Edit Pack", Icons.Default.ContentCut, tint = ApexPalette.NeonCyan, onClick = onEditPack),
        CtxToolItem("Auto Clip", Icons.Default.Bolt, tint = ApexPalette.NeonCyan, onClick = onAutoClip),
        CtxToolItem("Next", Icons.Default.Share, tint = ApexPalette.NeonCyan, onClick = onNext),
    )
    check(mainItems.map { it.label } == CONTEXTUAL_PRIMARY_TOOL_ORDER)
    check(secondaryItems.map { it.label } == CONTEXTUAL_MORE_TOOL_ORDER)

    if (durationDialogTarget != null) {
        // Plain duration choices; full video only when the user
        // explicitly picks it (new text defaults to a short window).
        AlertDialog(
            onDismissRequest = { durationDialogTarget = null },
            title = { Text("How long should this stay on screen?") },
            text = {
                Column {
                    listOf(
                        "3 seconds" to 3_000L, "5 seconds" to 5_000L,
                        "10 seconds" to 10_000L, "Full video" to null
                    ).forEach { (label, durationMs) ->
                        Text(
                            label,
                            modifier = Modifier.fillMaxWidth().clickable {
                                val target = durationDialogTarget
                                durationDialogTarget = null
                                if (target == "sticker") onStickerDuration(durationMs)
                                else onTextDuration(durationMs)
                            }.padding(vertical = 12.dp)
                        )
                    }
                    Text(
                        "Tip: drag the edges of the text bar on the timeline for any length.",
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                Text(
                    "Cancel",
                    modifier = Modifier.clickable { durationDialogTarget = null }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        )
    }
    if (showOverlayChoices) {
        AlertDialog(
            onDismissRequest = { showOverlayChoices = false },
            title = { Text("Add overlay") },
            text = { Text("Choose an image or video to place over your project.") },
            confirmButton = {
                Text(
                    "Image",
                    modifier = Modifier.clickable {
                        showOverlayChoices = false
                        onAddOverlayImage()
                    }.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            },
            dismissButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Video",
                        modifier = Modifier.clickable {
                            showOverlayChoices = false
                            onAddOverlayVideo()
                        }.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                    Text(
                        "Cancel",
                        modifier = Modifier.clickable { showOverlayChoices = false }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                    )
                }
            }
        )
    }

    // Clip action bar: the merged union of the old contextual bar and the
    // old timeline quick-actions row — one entry per action, no duplicates.
    val clipItems: List<CtxToolItem> = when (selectionKind) {
        ToolbarSelectionKind.VIDEO -> buildList {
            if (isOverlaySelected) {
                // Simple overlay bar first (CapCut-style): move, one-tap
                // centre/size rescue, opacity, border, split, trim —
                // then delete/duplicate/hide. The rest follows below.
                add(CtxToolItem("Move & Transform", Icons.Default.OpenWith, tint = ApexPalette.NeonCyan, onClick = onOverlayProps))
                add(CtxToolItem("Center", Icons.Default.CenterFocusStrong, tint = ApexPalette.NeonCyan, onClick = onCenterOverlay, contentDescription = "Overlay ko centre mein bara karo"))
                add(CtxToolItem("Opacity & Blend", Icons.Default.Opacity, tint = ApexPalette.NeonCyan, onClick = onOverlayProps))
                add(CtxToolItem("Border & Shadow", Icons.Default.BorderStyle, tint = ApexPalette.NeonCyan, onClick = onOverlayProps))
                add(CtxToolItem("Split", Icons.Default.ContentCut, tint = ApexPalette.NeonCyan, onClick = onSplit, enabled = splitEnabled))
                add(CtxToolItem("Trim", Icons.Default.Tune, tint = ApexPalette.NeonCyan, onClick = onTrim))
                add(CtxToolItem("Delete", Icons.Default.DeleteOutline, tint = ApexPalette.NeonPink, onClick = onDelete))
                add(CtxToolItem("Duplicate", Icons.Default.ContentCopy, tint = ApexPalette.NeonCyan, onClick = onDuplicate))
                add(CtxToolItem(
                    if (isLayerHidden) "Show" else "Hide",
                    if (isLayerHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    tint = ApexPalette.NeonCyan, onClick = onToggleLayerVisibility
                ))
            } else {
                add(CtxToolItem("Split", Icons.Default.ContentCut, tint = ApexPalette.NeonCyan, onClick = onSplit, enabled = splitEnabled))
                add(CtxToolItem("Trim", Icons.Default.Tune, tint = ApexPalette.NeonCyan, onClick = onTrim))
            }
            // PiP playback reads speedPoints, whereas the generic Speed panel
            // writes speedMultiplier. Hide the misleading control for overlays.
            if (!isOverlaySelected) {
                add(CtxToolItem("Speed", Icons.Default.Speed, tint = ApexPalette.NeonCyan, onClick = onSpeed))
            }
            add(CtxToolItem(
                "Volume", Icons.Default.VolumeUp, tint = ApexPalette.NeonCyan,
                onClick = if (isOverlaySelected) onOverlayProps else onVolume
            ))
            add(CtxToolItem("Isolate Voice", Icons.Default.RecordVoiceOver, tint = ApexPalette.NeonCyan, onClick = onVoiceIsolate))
            // Animation opens the real keyframe/animation panel. The add/remove
            // toggle is in the fixed playback row, so it is not duplicated here.
            add(CtxToolItem("Animation", Icons.Default.Layers, tint = ApexPalette.NeonCyan, onClick = onAnimation))
            // Phase 2: Filters on video clips too — filters were unreachable
            // when a video clip was selected (main use case).
            add(CtxToolItem("Filters", Icons.Default.FilterVintage, tint = ApexPalette.NeonCyan, onClick = onFilters))
            add(CtxToolItem("Laghari Pack", Icons.Default.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = onLaghariPack))
            // Headline packs on the tapped clip's own bar, up front —
            // Prince could not find them at the end of the More scroll.
            add(CtxToolItem("Mega Pack", Icons.Default.Dashboard, tint = ApexPalette.NeonCyan, onClick = onMegaPack))
            add(CtxToolItem("Colour & CC", Icons.Default.Palette, tint = ApexPalette.NeonCyan, onClick = onColorWorkspace))
            // Overlay par HSL Area dead end hai (main-track only).
            if (!isOverlaySelected) {
                add(CtxToolItem("HSL Area", Icons.Default.Crop, tint = ApexPalette.NeonCyan, onClick = onHslArea, contentDescription = "HSL Area select — sirf selected jagah ka rang badlega"))
            }
            add(CtxToolItem(
                "Quality", Icons.Default.AutoAwesome,
                tint = Color(0xFFA855F7),
                onClick = onQualityEnhance,
                contentDescription = "Quality Enhance HD",
            badge = "HD"
            ))
            add(CtxToolItem("Magic", Icons.Default.AutoFixHigh, tint = ApexPalette.NeonCyan, onClick = onMagic))
            add(CtxToolItem("Effects", Icons.Default.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = onEffects))
            add(CtxToolItem("Crop", Icons.Default.Crop, tint = ApexPalette.NeonCyan, onClick = onCrop))
            add(CtxToolItem("Adjust", Icons.Default.Tune, tint = ApexPalette.NeonCyan, onClick = onAdjust))
            add(CtxToolItem("Mask", Icons.Default.Crop, tint = ApexPalette.NeonCyan, onClick = onMask))
            // Pin & Sway edits main-track video only in this version;
            // overlays do not get a button that would open a dead panel.
            if (!isOverlaySelected) {
                add(CtxToolItem(
                    "Pin & Sway", Icons.Default.PushPin, tint = ApexPalette.NeonCyan,
                    onClick = onPinSway,
                    contentDescription = "Pin and Sway. Pin parts of the picture and make them sway gently."
                ))
            }
            // PR-G: per-clip Background replace (MediaPipe person
            // segmentation) — blur / colour / image behind the person.
            add(CtxToolItem("Background", Icons.Default.Person, tint = ApexPalette.NeonCyan, onClick = onBackground))
            // Universal tap-to-edit: features that used to hide in the
            // global More bar (unreachable while a clip bar replaced
            // it) are on the tapped clip's own bar. Main-track video
            // only where the underlying panel targets that scope
            // (transition junction, chroma key, BG tools).
            if (!isOverlaySelected) {
                add(CtxToolItem(
                    "Transition", Icons.Default.Transform, tint = ApexPalette.NeonCyan,
                    onClick = onTransition, enabled = transitionEnabled
                ))
                add(CtxToolItem("Chroma Key", Icons.Default.Colorize, tint = ApexPalette.NeonCyan, onClick = onChromaKey))
                add(CtxToolItem("BG Remove", Icons.Default.AutoFixHigh, tint = ApexPalette.NeonCyan, onClick = onBgRemover))
                add(CtxToolItem("AI", Icons.Default.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = onAi))
            }
            add(CtxToolItem("Edit Pack", Icons.Default.ContentCut, tint = ApexPalette.NeonCyan, onClick = onEditPack))
            add(CtxToolItem("Replace", Icons.Default.Autorenew, tint = ApexPalette.NeonCyan, onClick = onReplace))
            // Round-2 (TB-3): Freeze — main-track video only (the
            // freeze engine splits the main clip at the playhead);
            // overlays keep Properties/Hide/Lock instead.
            if (!isOverlaySelected) {
                add(CtxToolItem(
                    "Freeze", Icons.Default.AcUnit, tint = ApexPalette.NeonCyan,
                    onClick = onFreeze, enabled = freezeEnabled
                ))
            }
            if (!isOverlaySelected) {
                add(CtxToolItem("Duplicate", Icons.Default.ContentCopy, tint = ApexPalette.NeonCyan, onClick = onDuplicate))
                add(CtxToolItem("Delete", Icons.Default.DeleteOutline, tint = ApexPalette.NeonCyan, onClick = onDelete))
            }
            // Overlay selected: the properties panel (opacity / blend /
            // mask / border / shadow / flip / volume / track /
            // keyframes) is the overlay's main editing surface — plus
            // Hide/Show and Lock/Unlock, relocated from the removed
            // left sidebar pills (they act on the clip's layer).
            if (isOverlaySelected) {
                add(CtxToolItem(
                    if (isLayerLocked) "Unlock" else "Lock",
                    if (isLayerLocked) Icons.Default.LockOpen else Icons.Default.Lock,
                    tint = ApexPalette.NeonCyan, onClick = onToggleLayerLock
                ))
            }
        }
        ToolbarSelectionKind.AUDIO -> buildList {
            add(CtxToolItem("Split", Icons.Default.ContentCut, tint = ApexPalette.NeonCyan, onClick = onSplit, enabled = splitEnabled))
            add(CtxToolItem("Trim", Icons.Default.Tune, tint = ApexPalette.NeonCyan, onClick = onTrim))
            if (!isLegacyAudioClipSelected) add(CtxToolItem("Fade", Icons.Default.Tune, tint = ApexPalette.NeonCyan, onClick = onFade))
            add(CtxToolItem("Replace", Icons.Default.SwapHoriz, tint = ApexPalette.NeonCyan, onClick = onReplace))
            if (!isLegacyAudioClipSelected) {
                add(CtxToolItem(
                    if (beatsAnalyzing) "Beats…" else "Beats",
                    Icons.Default.GraphicEq,
                    if (beatsActive) ApexPalette.NeonCyan else ApexPalette.TextMuted,
                    onBeats
                ))
                add(CtxToolItem("Volume", Icons.Default.VolumeUp, tint = ApexPalette.NeonCyan, onClick = onVolume))
            }
            add(CtxToolItem("Audio Mix", Icons.Default.LibraryMusic, tint = ApexPalette.NeonCyan, onClick = onAudioMix))
            add(CtxToolItem("Royalty Music", Icons.Default.MusicNote, tint = ApexPalette.NeonCyan, onClick = onRoyaltyMusic))
            add(CtxToolItem("Sound FX", Icons.Default.GraphicEq, tint = ApexPalette.NeonCyan, onClick = onSfxLibrary))
            add(CtxToolItem("Device Music", Icons.Default.LibraryMusic, tint = ApexPalette.NeonCyan, onClick = onDeviceAudio))
            add(CtxToolItem("Record", Icons.Default.Mic, tint = ApexPalette.NeonCyan, onClick = onRecord))
            if (!isLegacyAudioClipSelected) {
                // Mute/Unmute affects project audio tracks only.
                add(CtxToolItem(
                    if (isTrackMuted) "Unmute" else "Mute",
                    if (isTrackMuted) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                    tint = ApexPalette.NeonCyan,
                    onClick = onToggleTrackMute
                ))
                add(CtxToolItem(
                    if (isTrackSolo) "Unsolo" else "Solo",
                    Icons.Default.GraphicEq,
                    if (isTrackSolo) ApexPalette.NeonCyan else ApexPalette.TextMuted,
                    onClick = onToggleTrackSolo
                ))
            }
            if (!isLegacyAudioClipSelected) {
                // Direct per-track actions that previously lived only
                // inside this track's mixer card.
                add(CtxToolItem("Normalize", Icons.Default.GraphicEq, tint = ApexPalette.NeonCyan, onClick = onNormalizeAudio))
                add(CtxToolItem("Fit to Video", Icons.Default.VideoLibrary, tint = ApexPalette.NeonCyan, onClick = onFitAudioToProject))
                add(CtxToolItem("Remove Silence", Icons.Default.VolumeOff, tint = ApexPalette.NeonCyan, onClick = onRemoveAudioSilence))
                add(CtxToolItem("Vol Keyframe", DiamondOutlineIcon, tint = Color(0xFFFBBF24), onClick = onAddAudioVolumeKeyframe))
            }
            // T3 (TB-11): audio bars gain Duplicate (track → duplicateAudioTrack,
            // legacy clip → duplicateClip; routed by the section).
            add(CtxToolItem("Duplicate", Icons.Default.ContentCopy, tint = ApexPalette.NeonCyan, onClick = onDuplicate))
            add(CtxToolItem("Delete", Icons.Default.DeleteOutline, ApexPalette.NeonPink, onDelete))
        }
        // Photo clip selected → real photo-editing tools (PR F).
        ToolbarSelectionKind.PHOTO -> listOf(
            CtxToolItem("Crop", Icons.Default.Crop, ApexPalette.NeonCyan, onPhotoCrop),
            CtxToolItem("Split", Icons.Default.ContentCut, ApexPalette.NeonCyan, onSplit, enabled = splitEnabled),
            CtxToolItem("Trim", Icons.Default.Edit, ApexPalette.NeonCyan, onTrim),
            CtxToolItem("Adjust", Icons.Default.Tune, tint = ApexPalette.NeonCyan, onClick = onPhotoAdjust),
            CtxToolItem("Filters", Icons.Default.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = onPhotoFilters),
            CtxToolItem("Rotate", Icons.Default.RotateRight, tint = ApexPalette.NeonCyan, onClick = onPhotoRotate),
            // Photo-sheet tabs + clip features that had no bar entry:
            // Motion / Canvas / AI Enhance tabs, keyframe Animation,
            // project Effects, Mask and Replace — all wired to the
            // same panels the video bar uses.
            CtxToolItem("Motion", Icons.Default.Layers, ApexPalette.NeonCyan, onPhotoMotion),
            CtxToolItem("Canvas", Icons.Default.Crop, ApexPalette.NeonCyan, onPhotoCanvas),
            CtxToolItem("AI Enhance", Icons.Default.AutoFixHigh, ApexPalette.NeonPink, onPhotoAiEnhance),
            CtxToolItem("Animation", Icons.Default.Layers, ApexPalette.NeonCyan, onAnimation),
            CtxToolItem("Mega Pack", Icons.Default.Dashboard, tint = ApexPalette.NeonCyan, onClick = onMegaPack),
            CtxToolItem("Colour & CC", Icons.Default.Palette, tint = ApexPalette.NeonCyan, onClick = onColorWorkspace),
            CtxToolItem("HSL Area", Icons.Default.Crop, tint = ApexPalette.NeonCyan, onClick = onHslArea, contentDescription = "HSL Area select — sirf selected jagah ka rang badlega"),
            CtxToolItem("Effects", Icons.Default.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = onEffects),
            CtxToolItem("Mask", Icons.Default.Crop, ApexPalette.NeonCyan, onMask),
            CtxToolItem("Replace", Icons.Default.Autorenew, ApexPalette.NeonCyan, onReplace),
            CtxToolItem("Duplicate", Icons.Default.ContentCopy, ApexPalette.NeonCyan, onDuplicate),
            CtxToolItem("Delete", Icons.Default.DeleteOutline, ApexPalette.NeonPink, onDelete)
        )
        // Text overlay selected → text tools (previously TEXT_TXT
        // quick-actions row).
        ToolbarSelectionKind.TEXT -> buildList {
            // Every text feature on the tapped item's bar, routed to
            // the exact panel tab (words/font/duration, styles,
            // animation, bubble, effects, presets) plus Mask — banner
            // and bubble items are text overlays, so they share this
            // complete bar.
            add(CtxToolItem("Edit Text", Icons.Default.TextFields, tint = Color(0xFFA855F7), onClick = { onEditTextTab("EDIT") }))
            add(CtxToolItem("Duration", Icons.Default.Timer, tint = Color(0xFFA855F7), onClick = { durationDialogTarget = "text" }))
            add(CtxToolItem("Styles", Icons.Default.Palette, tint = Color(0xFFA855F7), onClick = { onEditTextTab("STYLES") }))
            add(CtxToolItem("Animation", Icons.Default.Layers, tint = Color(0xFFA855F7), onClick = { onEditTextTab("ANIMATION") }))
            add(CtxToolItem("Bubble", Icons.Default.ChatBubbleOutline, tint = Color(0xFFA855F7), onClick = { onEditTextTab("BUBBLES") }))
            add(CtxToolItem("Effects", Icons.Default.AutoAwesome, tint = Color(0xFFA855F7), onClick = { onEditTextTab("EFFECTS") }))
            add(CtxToolItem("Presets", Icons.Default.Dashboard, tint = Color(0xFFA855F7), onClick = { onEditTextTab("PRESETS") }))
            add(CtxToolItem("Banners", Icons.Default.Celebration, tint = Color(0xFFA855F7), onClick = onBanners))
            add(CtxToolItem("Mask", Icons.Default.Crop, tint = Color(0xFFA855F7), onClick = onTextMask))
            add(CtxToolItem("Keyframe", DiamondOutlineIcon, tint = Color(0xFFFBBF24), onClick = onToggleTextKeyframe))
            if (hasTextMaskSelected) {
                add(CtxToolItem(
                    "Mask Keyframe", DiamondOutlineIcon,
                    tint = Color(0xFFFFC107), onClick = onToggleTextMaskKeyframe
                ))
            }
            // T3 (TB-11): text bars gain Duplicate (duplicateTextOverlay).
            add(CtxToolItem("Duplicate", Icons.Default.ContentCopy, tint = Color(0xFFA855F7), onClick = onDuplicateText))
            add(CtxToolItem("Delete", Icons.Default.DeleteOutline, tint = ApexPalette.NeonCyan, onClick = onDeleteText))
        }
        // Sticker selected → sticker tools (previously STICKER_STK
        // quick-actions row).
        ToolbarSelectionKind.STICKER -> listOf(
            // Edit opens the sticker panel with this sticker's
            // properties strip (opacity / range / size / rotation /
            // animation presets / track); Crop opens the on-canvas
            // rect crop editor; Cutout cycles the shape mask.
            CtxToolItem("Edit", Icons.Default.EmojiEmotions, tint = Color(0xFFEC4899), onClick = onStickers),
            CtxToolItem("Animation", Icons.Default.Animation, tint = Color(0xFFEC4899), onClick = onStickers),
            CtxToolItem("Duration", Icons.Default.Timer, tint = Color(0xFFEC4899), onClick = { durationDialogTarget = "sticker" }),
            CtxToolItem("Crop", Icons.Default.Crop, tint = Color(0xFFEC4899), onClick = onCropSticker),
            CtxToolItem(stickerCutoutLabel, Icons.Default.ContentCut, tint = Color(0xFFEC4899), onClick = onCycleStickerCutout),
            // Round-2: sticker keyframe add lives here now that the
            // lane's "+" chip is gone.
            CtxToolItem("Keyframe", DiamondOutlineIcon, tint = Color(0xFFFBBF24), onClick = onToggleStickerKeyframe),
            // T3 (TB-11): sticker bars gain Duplicate (duplicateSticker).
            CtxToolItem("Duplicate", Icons.Default.ContentCopy, tint = Color(0xFFEC4899), onClick = onDuplicateSticker),
            CtxToolItem("Delete", Icons.Default.DeleteOutline, tint = ApexPalette.NeonCyan, onClick = onDeleteSticker)
        )
        // Adjustment layer selected → its complete bar (the inspector
        // sheet is the Properties surface; grade panels retarget to
        // this layer while it is selected).
        ToolbarSelectionKind.ADJUSTMENT -> listOf(
            CtxToolItem("Edit Grade", Icons.Default.Tune, ApexPalette.NeonCyan, onAdjust),
            CtxToolItem("LUT", Icons.Default.Palette, ApexPalette.NeonCyan, onColorWorkspace),
            CtxToolItem("Properties", Icons.Default.Edit, ApexPalette.NeonCyan, onAdjustmentProperties),
            CtxToolItem(
                if (isAdjustmentHidden) "Show" else "Hide",
                if (isAdjustmentHidden) Icons.Default.LayersClear else Icons.Default.Layers,
                ApexPalette.NeonCyan, onAdjustmentToggleHidden
            ),
            CtxToolItem(
                if (isAdjustmentLocked) "Unlock" else "Lock",
                if (isAdjustmentLocked) Icons.Default.LockOpen else Icons.Default.Lock,
                ApexPalette.NeonCyan, onAdjustmentToggleLocked
            ),
            CtxToolItem("Forward", Icons.Default.KeyboardArrowUp, ApexPalette.NeonCyan, onAdjustmentForward),
            CtxToolItem("Backward", Icons.Default.KeyboardArrowDown, ApexPalette.NeonCyan, onAdjustmentBackward),
            CtxToolItem("Duplicate", Icons.Default.ContentCopy, ApexPalette.NeonCyan, onAdjustmentDuplicate),
            CtxToolItem("Delete", Icons.Default.DeleteOutline, ApexPalette.NeonPink, onAdjustmentDelete)
        )
        // Transition junction selected → Edit reopens the picker
        // (type / duration / apply-to-all), Delete removes it.
        ToolbarSelectionKind.TRANSITION -> listOf(
            CtxToolItem("Edit", Icons.Default.Transform, ApexPalette.NeonCyan, onTransitionEdit),
            CtxToolItem("Delete", Icons.Default.DeleteOutline, ApexPalette.NeonPink, onTransitionDelete)
        )
        // Multi-select mode (MS-5): the bar reduces to the bulk actions.
        ToolbarSelectionKind.MULTI -> listOf(
            CtxToolItem("Duplicate", Icons.Default.ContentCopy, tint = ApexPalette.NeonCyan, onClick = onDuplicate),
            CtxToolItem("Delete", Icons.Default.DeleteOutline, tint = ApexPalette.NeonCyan, onClick = onDelete)
        )
        ToolbarSelectionKind.NONE -> emptyList()
    }

    val selectionNotice = when {
        selectionKind == ToolbarSelectionKind.AUDIO && isLegacyAudioClipSelected ->
            "Fade, Beats, Mute and Volume work on music and voice tracks, not on this clip."
        selectionKind == ToolbarSelectionKind.VIDEO && isOverlaySelected ->
            "Speed works on main timeline videos. For this overlay's volume, open Properties."
        else -> null
    }

    // The phone dock keeps clip-specific controls above the global edit row.
    // Shared actions such as Trim and Split stay in one place instead of being
    // repeated in both rows; More still exposes the complete advanced toolbox.
    fun routed(item: CtxToolItem) = item.copy(onClick = {
        onBeforeToolAction()
        item.onClick()
    })
    // Prince, 17 Dec 2026: overlay select karke play karte hue us ke
    // apne features (Properties/Opacity/Blend/Mask/Duplicate/Delete)
    // ghayab ho jate thay kyunke clip bar playback par hide tha.
    // Selected item ke tools playing mein bhi dikhne chahiye.
    val showClipBar = hasSelection && !referenceToolMode
    // A selected video already has a contextual Filters action; avoid showing
    // the same callback again in the persistent dock while that row is visible.
    val globalItems = if (showClipBar && selectionKind == ToolbarSelectionKind.VIDEO) {
        mainItems.filterNot { it.label == "Filters" }
    } else mainItems
    val toolsItems = (if (referenceToolMode) referenceItems else globalItems).map(::routed)
    // Audio in the persistent dock and Device Music both open the same phone
    // audio picker. The landscape easy dock omits Audio, so keep Device Music
    // there as the only device-import route; Music opens a separate library.
    val audioPickerInVisibleDock = (!horizontalProjectLayout || referenceToolMode) &&
        toolsItems.any { it.label == "Audio" }
    val clipPageItems = clipItems
        .filterNot { it.label == "Device Music" && audioPickerInVisibleDock }
        .map(::routed)
    val layoutOrderedSecondary = orderToolsForLayout(secondaryItems, editorLayout)
    val moreItems = layoutOrderedSecondary
    .withoutGroupToolEntries()
    .filterNot {
        it.label == "Device Music" && audioPickerInVisibleDock
    }
    .map(::routed)
    val horizontalEditItems = listOf(
        CtxToolItem("Split", Icons.Default.ContentCut, tint = ApexPalette.NeonCyan, onClick = onSplit),
        CtxToolItem("Trim", Icons.Default.Tune, tint = ApexPalette.NeonCyan, onClick = onTrim),
        CtxToolItem(if (isOverlaySelected) "Properties" else "Speed",
            if (isOverlaySelected) Icons.Default.Tune else Icons.Default.Speed,
            tint = ApexPalette.NeonCyan, onClick = if (isOverlaySelected) onOverlayProps else onSpeed),
        CtxToolItem("Volume", Icons.Default.VolumeUp, tint = ApexPalette.NeonCyan,
            onClick = if (isOverlaySelected) onOverlayProps else onVolume),
        CtxToolItem("Animation", Icons.Default.Layers, tint = ApexPalette.NeonCyan, onClick = onAnimation),
    ).map(::routed)

    // Easy mode keeps the first screen focused on the five actions most users
    // need. Clip-specific controls appear only after a timeline clip is
    // selected, while the complete advanced toolbox remains behind More.
    val easyPrimaryItems = listOf(
        CtxToolItem("Trim", Icons.Default.ContentCut, tint = ApexPalette.NeonCyan, onClick = onTrim),
        CtxToolItem("Split", Icons.Default.CallSplit, tint = ApexPalette.NeonCyan, onClick = onSplit),
        CtxToolItem("Text", Icons.Outlined.Title, tint = ApexPalette.NeonCyan, onClick = { showGroupTools = GroupToolsKind.TEXT }),
        CtxToolItem("Music", Icons.Outlined.MusicNote, tint = ApexPalette.NeonCyan, onClick = { showGroupTools = GroupToolsKind.MUSIC }),
        CtxToolItem("Effects", Icons.Outlined.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = { showGroupTools = GroupToolsKind.EFFECTS }),
        CtxToolItem("Edit", Icons.Default.Edit, tint = ApexPalette.NeonCyan, onClick = { showGroupTools = GroupToolsKind.EDIT }),
        CtxToolItem("Mega Pack", Icons.Outlined.Dashboard, tint = ApexPalette.NeonCyan, onClick = onMegaPack),
        CtxToolItem("Colour", Icons.Outlined.Palette, tint = ApexPalette.NeonCyan, onClick = onColorWorkspace),
        CtxToolItem("More", Icons.Outlined.MoreHoriz, tint = ApexPalette.NeonCyan, onClick = { setShowMoreTools(!showMoreTools) })
    ).map(::routed)
    val easyClipItems = when (selectionKind) {
        ToolbarSelectionKind.VIDEO -> listOfNotNull(
            if (isOverlaySelected) {
                CtxToolItem("Center", Icons.Default.CenterFocusStrong, tint = ApexPalette.NeonCyan, onClick = onCenterOverlay)
            } else null,
            CtxToolItem(
                if (isOverlaySelected) "Properties" else "Speed",
                if (isOverlaySelected) Icons.Default.Tune else Icons.Default.Speed,
                tint = ApexPalette.NeonCyan,
                onClick = if (isOverlaySelected) onOverlayProps else onSpeed
            ),
            CtxToolItem(
                "Volume",
                Icons.Default.VolumeUp,
                tint = ApexPalette.NeonCyan,
                onClick = if (isOverlaySelected) onOverlayProps else onVolume
            ),
            CtxToolItem("Mega Pack", Icons.Default.Dashboard, tint = ApexPalette.NeonCyan, onClick = onMegaPack),
            CtxToolItem("Colour & CC", Icons.Default.Palette, tint = ApexPalette.NeonCyan, onClick = onColorWorkspace),
            if (!isOverlaySelected) {
                CtxToolItem("HSL Area", Icons.Default.Crop, tint = ApexPalette.NeonCyan, onClick = onHslArea, contentDescription = "HSL Area select — sirf selected jagah ka rang badlega")
            } else null,
            CtxToolItem("Magic", Icons.Default.AutoFixHigh, tint = ApexPalette.NeonCyan, onClick = onMagic),
            CtxToolItem("Effects", Icons.Default.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = onEffects),
            CtxToolItem("Filters", Icons.Default.FilterVintage, tint = ApexPalette.NeonCyan, onClick = onFilters),
            CtxToolItem("Animation", Icons.Default.Layers, tint = ApexPalette.NeonCyan, onClick = onAnimation),
            if (isOverlaySelected) {
                CtxToolItem("Border & Shadow", Icons.Default.BorderStyle, tint = ApexPalette.NeonCyan, onClick = onOverlayProps)
            } else {
                CtxToolItem("Pin & Sway", Icons.Default.PushPin, tint = ApexPalette.NeonCyan, onClick = onPinSway)
            },
            if (isOverlaySelected) {
                CtxToolItem(
                    if (isLayerHidden) "Show" else "Hide",
                    if (isLayerHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    tint = ApexPalette.NeonCyan,
                    onClick = onToggleLayerVisibility
                )
            } else {
                null
            },
            CtxToolItem("Replace", Icons.Default.Autorenew, tint = ApexPalette.NeonCyan, onClick = onReplace),
            CtxToolItem("Delete", Icons.Default.DeleteOutline, tint = ApexPalette.NeonCyan, onClick = onDelete)
        ).map(::routed)
        ToolbarSelectionKind.AUDIO -> listOf(
            CtxToolItem("Split", Icons.Default.ContentCut, tint = ApexPalette.NeonCyan, onClick = onSplit, enabled = splitEnabled),
            CtxToolItem("Trim", Icons.Default.Tune, tint = ApexPalette.NeonCyan, onClick = onTrim),
            CtxToolItem("Volume", Icons.Default.VolumeUp, tint = ApexPalette.NeonCyan, onClick = onVolume),
            CtxToolItem("Fade", Icons.Default.Tune, tint = ApexPalette.NeonCyan, onClick = onFade),
            CtxToolItem("Replace", Icons.Default.SwapHoriz, tint = ApexPalette.NeonCyan, onClick = onReplace),
            CtxToolItem("Audio Mix", Icons.Default.LibraryMusic, tint = ApexPalette.NeonCyan, onClick = onAudioMix),
            CtxToolItem("Duplicate", Icons.Default.ContentCopy, tint = ApexPalette.NeonCyan, onClick = onDuplicate),
            CtxToolItem("Delete", Icons.Default.DeleteOutline, tint = ApexPalette.NeonCyan, onClick = onDelete)
        ).map(::routed)
        else -> clipItems.map(::routed)
    }
    val easyMoreShortcuts = listOf(
        CtxToolItem("Stickers", Icons.Outlined.SentimentSatisfiedAlt, tint = ApexPalette.NeonCyan, onClick = onStickers),
        CtxToolItem("History", Icons.Default.History, tint = ApexPalette.NeonCyan, onClick = onHistory),
        // Music (library) stays here; the grouped Music sheet owns the
        // Device Music option. FX is relabelled so it does not collide
        // with the new Effects group button.
        CtxToolItem("Music", Icons.Default.MusicNote, tint = ApexPalette.NeonCyan, onClick = onMusic),
        CtxToolItem("FX", Icons.Outlined.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = onEffects)
    ).map(::routed)
    val easyMoreRepeatedLabels = setOf(
        "Stickers", "History", "Music", "FX"
    )
    val easyMoreItems = easyMoreShortcuts + moreItems.filterNot { it.label in easyMoreRepeatedLabels }

    if (showToolbarNotes) {
        AlertDialog(
            onDismissRequest = { showToolbarNotes = false },
            title = { Text("Har feature kis kaam ka hai") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selectionNotice != null) Text(selectionNotice)
                    Text("Media: video/photo lagao. Audio: gana ya awaz lagao. Text: likhai lagao. Overlay: video ke oopar doosri photo/video. FX: effects. Colour: rang badlo. Mega Pack: ready looks. Transition: do clips ke beech wala effect — junction par tap karo. Audio Mix: awazon ka volume. Voiceover: apni awaz record karo. TTS Voice: likha hua bol kar sunao. Signature: apna naam/logo har video par. Jo feature lagao ge wohi preview mein dikhega aur export mein jayega; hatana ho to clip select karke Delete, ya oopar Undo.")
                }
            },
            confirmButton = {
                Text("Got it", modifier = Modifier.clickable { showToolbarNotes = false }.padding(horizontal = 16.dp, vertical = 10.dp))
            }
        )
    }

    if (horizontalProjectLayout && !referenceToolMode) {
        Column(
            modifier = modifier.fillMaxWidth()
                .background(ApexPalette.BgDeep)
                .padding(horizontal = 7.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // More replaces the clip row too (one stacked row at a
            // time beyond the primary dock); its back chevron returns
            // here. Clip + More stacked read as a double toolbar.
            AnimatedVisibility(
                visible = showClipBar && !showMoreTools,
                enter = fadeIn(animationSpec = tween(180)) + slideInVertically(animationSpec = tween(180)) { it },
                exit = fadeOut(animationSpec = tween(180)) + slideOutVertically(animationSpec = tween(180)) { it }
            ) {
                ToolbarBarRow(
                    items = easyClipItems,
                    surfaceColor = ApexPalette.ToolbarSurface,
                    modifier = Modifier.testTag("mobile-editor-clip-options"),
                    itemWidth = 58.dp,
                    fitVisibleCount = if (selectionKind == ToolbarSelectionKind.VIDEO) 6 else null,
                    barHeight = 56.dp,
                    roundedSurface = true,
                    leadingContent = {
                        Box(
                            modifier = Modifier.width(42.dp).fillMaxHeight().clickable {
                                onBeforeToolAction()
                                onCollapse()
                            },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Deselect", tint = ApexPalette.NeonCyan)
                        }
                    }
                )
            }
            // T3: in the horizontal layout the More bar REPLACES the
            // primary row (one level at a time); its back chevron pops
            // back to primary. The clip row above is the landscape easy
            // dock's selection row and stays.
            if (showMoreTools) {
                ToolbarBarRow(
                    items = easyMoreItems,
                    surfaceColor = ApexPalette.ToolbarElevated,
                    modifier = Modifier.testTag("mobile-editor-more-tools"),
                    itemWidth = 56.dp,
                    barHeight = 64.dp,
                    roundedSurface = true,
                    leadingContent = {
                        Box(
                            modifier = Modifier.width(42.dp).fillMaxHeight().clickable {
                                setShowMoreTools(false)
                            }.testTag("editor-more-back"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ApexPalette.NeonCyan)
                        }
                    }
                )
            } else {
                ToolbarBarRow(
                    items = easyPrimaryItems,
                    surfaceColor = ApexPalette.ToolbarElevated,
                    modifier = Modifier.testTag("mobile-editor-edit-tools"),
                    itemWidth = 64.dp,
                    fitVisibleCount = 6,
                    barHeight = 60.dp,
                    roundedSurface = true
                )
            }
        }
    } else Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // T3 (TB-1/13, SEL-6): ONE bar in the slot, swapped by
        // AnimatedContent. Level stack: Primary → More; a clip selection
        // takes over the slot entirely (the global dock is hidden while a
        // clip bar or the More bar is active).
        val barKey = when {
            referenceToolMode -> "reference"
            showClipBar -> "clip-$selectionKind"
            showMoreTools -> "more"
            else -> "primary"
        }
        AnimatedContent(
            targetState = barKey,
            transitionSpec = {
                (fadeIn(animationSpec = tween(180)) +
                    slideInHorizontally(animationSpec = tween(180)) { it / 3 }) togetherWith
                    (fadeOut(animationSpec = tween(120)) +
                        slideOutHorizontally(animationSpec = tween(120)) { -it / 3 })
            },
            label = "toolbarBarSwap"
        ) { key ->
            when (key) {
                "clip-$selectionKind" -> ToolbarBarRow(
                    items = clipPageItems,
                    surfaceColor = ApexPalette.ToolbarSurface,
                    modifier = Modifier.testTag("editor_clip_toolbar"),
                    itemWidth = 58.dp,
                    compact = selectionKind == ToolbarSelectionKind.VIDEO,
                    fitVisibleCount = if (selectionKind == ToolbarSelectionKind.VIDEO) 6 else null,
                    leadingContent = {
                        // Back chevron (TB-8): pops the clip level —
                        // back to primary AND clears the selection.
                        Box(
                            modifier = Modifier.width(44.dp).fillMaxHeight().clickable {
                                setShowMoreTools(false)
                                onBeforeToolAction()
                                onCollapse()
                            },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Deselect", tint = ApexPalette.NeonCyan, modifier = Modifier.size(22.dp))
                        }
                        Box(Modifier.width(1.dp).fillMaxHeight(0.6f).background(ApexPalette.BorderGlass))
                    }
                )
                "more" -> ToolbarBarRow(
                    items = moreItems,
                    surfaceColor = ApexPalette.ToolbarElevated,
                    modifier = Modifier.testTag("editor_more_toolbar"),
                    itemWidth = 58.dp,
                    leadingContent = {
                        // Back chevron (TB-8): pops ONE level — back to
                        // primary, selection (if any) untouched.
                        Box(
                            modifier = Modifier.width(44.dp).fillMaxHeight().clickable {
                                setShowMoreTools(false)
                            },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ApexPalette.NeonCyan, modifier = Modifier.size(22.dp))
                        }
                        Box(Modifier.width(1.dp).fillMaxHeight(0.6f).background(ApexPalette.BorderGlass))
                    }
                )
                else -> ToolbarBarRow(
                    items = toolsItems,
                    surfaceColor = ApexPalette.ToolbarElevated,
                    modifier = Modifier.testTag("editor_global_toolbar"),
                    itemWidth = 38.dp,
                    compact = true,
                    selectedLabel = referenceActiveTool ?: when (selectionKind) {
                        ToolbarSelectionKind.TEXT -> "Text"
                        ToolbarSelectionKind.STICKER -> "Stickers"
                        ToolbarSelectionKind.AUDIO -> "Audio"
                        else -> null
                    }
                )
            }
        }
    }

    val groupActions = GroupToolActions(
        onAudioMix = onAudioMix,
        onTtsVoiceover = onTtsVoiceover,
        onRecord = onRecord,
        onSfxLibrary = onSfxLibrary,
        onDeviceMusic = onDeviceAudio,
        onVoiceIsolate = onVoiceIsolate,
        onCaptions = onCaptions,
        onBanners = onBanners,
        onDraw = onDraw,
        onChallenge = onChallenge,
        onArFace = onArFace,
        onScopes = onScopes,
        onBgRemover = onBgRemover,
        onNovaLayers = onNovaLayers,
        onAeScripts = onAeScripts,
        onNovaTools = onNovaTools,
        onCanvas = onCrop,
        onPinSway = onPinSway,
        onLayoutPicker = onLayoutPicker,
        onEditPack = onEditPack,
        onAutoClip = onAutoClip,
        onNext = onNext
    )

    showGroupTools?.let { kind ->
        GroupToolsSheet(
            kind = kind,
            options = buildGroupToolOptions(kind, groupActions),
            onOptionClick = { option ->
                onBeforeToolAction()
                option.onClick()
                showGroupTools = null
            },
            onDismiss = { showGroupTools = null }
        )
    }
}

/**
 * One horizontally scrollable toolbar bar with reachable, full-size tool targets.
 * [leadingContent] (collapse chevron + selection chip) stays fixed while
 * the tool items scroll.
 */
@Composable
private fun ToolbarBarRow(
    items: List<CtxToolItem>,
    surfaceColor: Color,
    modifier: Modifier = Modifier,
    leadingContent: @Composable (RowScope.() -> Unit)? = null,
    itemWidth: androidx.compose.ui.unit.Dp = 66.dp,
    compact: Boolean = false,
    fitVisibleCount: Int? = null,
    selectedLabel: String? = null,
    barHeight: androidx.compose.ui.unit.Dp = 46.dp,
    roundedSurface: Boolean = false
) {
    val rowShape = RoundedCornerShape(12.dp)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .then(if (roundedSurface) Modifier.background(surfaceColor, rowShape)
                .border(1.dp, ApexPalette.BorderGlass, rowShape) else Modifier.background(Color.Black))
            .padding(horizontal = 4.dp)
    ) {
        val leadingWidth = if (leadingContent != null) 45.dp else 0.dp
        val targetWidth = when {
            fitVisibleCount != null -> ((maxWidth - leadingWidth).coerceAtLeast(0.dp) /
                fitVisibleCount.coerceAtLeast(1).toFloat()).coerceAtMost(itemWidth)
            // 9 items must fit 320dp ("Move & size" added 12 Dec 2026) - allow shrinking below default item width
            compact -> (maxWidth / items.size.coerceAtLeast(1)).coerceAtLeast(28.dp)
            else -> itemWidth
        }
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingContent != null) {
                leadingContent()
            }
            // Scrollable items: scrolling content padding + edge
            // fades so the first/last tool is never half-cut at rest.
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { item ->
                        // Disabled items (TB-14) render dimmed and do not click.
                        val itemTint = (if (item.label == selectedLabel) ApexPalette.NeonPurple else item.tint)
                            .copy(alpha = if (item.enabled) 1f else 0.35f)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .width(targetWidth)
                                .fillMaxHeight()
                                .padding(horizontal = if (compact) 1.dp else 0.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (item.label == selectedLabel) ApexPalette.NeonPurple.copy(alpha = 0.20f) else Color.Transparent)
                                .border(if (item.label == selectedLabel) 1.dp else 0.dp,
                                    if (item.label == selectedLabel) ApexPalette.NeonPurple.copy(alpha = 0.5f) else Color.Transparent,
                                    RoundedCornerShape(9.dp))
                                .clickable(enabled = item.enabled, onClick = item.onClick)
                                .testTag("toolbar_${item.label}")
                        ) {
                            if (item.glyph != null) {
                                // Mockup text glyph (e.g. the bold "T" for the Text tab).
                                Text(
                                    text = item.glyph,
                                    color = itemTint,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.size(20.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            } else {
                                Box {
                                    Icon(
                                        imageVector = item.icon!!,
                                        contentDescription = item.contentDescription ?: item.label,
                                        tint = itemTint,
                                        modifier = Modifier
                                            .size(if (compact) 21.dp else 19.dp)
                                            .graphicsLayer { rotationZ = item.iconRotationDeg }
                                    )
                                    if (item.badge != null) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(itemTint)
                                                .padding(horizontal = 2.dp)
                                        ) {
                                            Text(
                                                text = item.badge,
                                                color = Color.White,
                                                fontSize = 6.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(if (compact) 2.dp else 1.dp))
                            Text(
                                text = item.label,
                                color = itemTint,
                                fontSize = if (compact) 9.sp else 10.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(targetWidth),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
                // Edge fades (no touch handling — gestures pass
                // through to the scrollable Row below).
                if (!compact) Box(
                    Modifier.align(Alignment.CenterStart)
                        .width(20.dp).fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                listOf(surfaceColor, Color.Transparent)
                            )
                        )
                )
                if (!compact) Box(
                    Modifier.align(Alignment.CenterEnd)
                        .width(20.dp).fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, surfaceColor)
                            )
                        )
                )
            }
        }
    }
}

/**
 * Volume bottom sheet for the contextual toolbar.
 * Video clip: 0..200% per-clip gain (live preview + export).
 * Audio track: 0..100% track gain (preview + export).
 *
 * Video clips also get the Clean Voice section (null [denoiseEnabled]
 * hides it — used for audio tracks, whose MediaPlayer-based playback
 * cannot host a Media3 AudioProcessor).
 */
@Composable
fun ClipVolumeSheet(
    title: String,
    volume: Float,
    maxVolume: Float = 2f,
    onVolumeChange: (Float) -> Unit,
    onClose: () -> Unit,
    denoiseEnabled: Boolean? = null,
    denoiseStrength: DenoiseStrength = DenoiseStrength.MEDIUM,
    onDenoiseChange: ((Boolean, DenoiseStrength) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(ApexPalette.BgElevated)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = ApexPalette.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "${(volume / maxVolume * 100).toInt()}%",
                color = ApexPalette.Accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.VolumeDown, contentDescription = null, tint = ApexPalette.TextMuted, modifier = Modifier.size(20.dp))
            Slider(
                value = volume,
                onValueChange = onVolumeChange,
                valueRange = 0f..maxVolume,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                colors = SliderDefaults.colors(
                    thumbColor = ApexPalette.NeonCyan,
                    activeTrackColor = ApexPalette.NeonCyan,
                    inactiveTrackColor = ApexPalette.BgElevated
                )
            )
            Icon(Icons.Default.VolumeUp, contentDescription = null, tint = ApexPalette.TextMuted, modifier = Modifier.size(20.dp))
        }
        // Clean Voice (video clips only): one-tap voice noise cleanup.
        // Same processing in preview and export; toggle is instant
        // (real-time processor, no offline job to cancel).
        if (denoiseEnabled != null && onDenoiseChange != null) {
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Clean Voice",
                        color = ApexPalette.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Removes hiss & hum from this clip's voice",
                        color = ApexPalette.TextMuted,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = denoiseEnabled,
                    onCheckedChange = { onDenoiseChange(it, denoiseStrength) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = ApexPalette.NeonCyan,
                        uncheckedThumbColor = ApexPalette.TextMuted,
                        uncheckedTrackColor = ApexPalette.BgElevated
                    )
                )
            }
            if (denoiseEnabled) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Plain for-loop (not forEach) so Modifier.weight
                    // still sees the RowScope receiver.
                    for ((strength, label) in listOf(
                        DenoiseStrength.LIGHT to "Light",
                        DenoiseStrength.MEDIUM to "Medium",
                        DenoiseStrength.STRONG to "Strong"
                    )) {
                        val selected = strength == denoiseStrength
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) ApexPalette.NeonCyan.copy(alpha = 0.2f)
                                    else ApexPalette.BgElevated
                                )
                                .clickable {
                                    // Chips only render while denoise is
                                    // on (see the if above), so this keeps
                                    // the current enabled state — tapping
                                    // a strength never toggles on its own.
                                    onDenoiseChange(denoiseEnabled, strength)
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (selected) ApexPalette.Accent else ApexPalette.TextMuted,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Strong removes more noise but can thin very quiet speech.",
                    color = ApexPalette.TextMuted,
                    fontSize = 11.sp
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Done",
            color = ApexPalette.Accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.End)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClose)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

/**
 * Fade in / fade out sheet for a selected audio track (CapCut "Fade" tool).
 */
@Composable
fun AudioFadeSheet(
    track: AudioTrack,
    onFadeInChange: (Long) -> Unit,
    onFadeOutChange: (Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(ApexPalette.BgElevated)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Text("Fade — ${track.name}", color = ApexPalette.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        FadeSliderRow(
            label = "Fade in",
            valueMs = track.fadeInMs,
            maxMs = 10_000L,
            onChange = onFadeInChange
        )
        Spacer(Modifier.height(8.dp))
        FadeSliderRow(
            label = "Fade out",
            valueMs = track.fadeOutMs,
            maxMs = 10_000L,
            onChange = onFadeOutChange
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Done",
            color = ApexPalette.Accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.End)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClose)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun FadeSliderRow(
    label: String,
    valueMs: Long,
    maxMs: Long,
    onChange: (Long) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = ApexPalette.TextMuted, fontSize = 12.sp, modifier = Modifier.width(64.dp))
        Slider(
            value = valueMs.toFloat(),
            onValueChange = { onChange(it.toLong()) },
            valueRange = 0f..maxMs.toFloat(),
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = ApexPalette.NeonCyan,
                activeTrackColor = ApexPalette.NeonCyan,
                inactiveTrackColor = ApexPalette.BgElevated
            )
        )
        Text(
            text = "${valueMs / 1000}.${(valueMs % 1000) / 100}s",
            color = ApexPalette.NeonCyan,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(52.dp)
        )
    }
}

internal fun prepareMainMediaPickerLaunch(vm: com.apexstudio.app.presentation.viewmodel.EditorViewModel) {
    vm.clearPendingReplace()
    vm.setPendingAddAsOverlay(false)
    vm.setPendingAddAsAudio(false)
    vm.setPendingAddToLayer(null)
}

/**
 * Extracted bottom-toolbar section for EditorScreen (keeps the EditorScreen
 * composable under the JVM 64KB method limit). Always renders the
 * New contextual toolbar.
 */
@Composable
fun EditorBottomToolbarSection(
    state: EditorState,
    vm: com.apexstudio.app.presentation.viewmodel.EditorViewModel,
    mediaPicker: com.apexstudio.app.data.picker.MediaPickerHelper,
    horizontalProjectLayout: Boolean = false,
    onAi: () -> Unit = {},
    onFaceTrack: () -> Unit = {},
    onDraw: () -> Unit = {},
    onDeviceAudio: () -> Unit = {
        vm.setPendingAddAsOverlay(false)
        vm.setPendingAddAsAudio(true)
        mediaPicker.pickAudioMedia.launch("audio/*")
    },
    onCrop: () -> Unit = { vm.setCropMode(true) },
    onChromaKey: () -> Unit = { vm.openChromaKeyPanel() },
    // Optional override for hosts that own a dedicated effects workspace;
    // the default remains the real in-app FX panel route.
    onEffectsWorkspace: () -> Unit = { vm.openFxPanel() },
    onQualityEnhance: () -> Unit = { vm.openQualityEnhancePanel() },
    onProjectVideoTools: () -> Unit = { vm.openTransmissionTemplatesPanel() },
    onQuickFilters: () -> Unit = { vm.openFilterPanel() },
    onChallenge: () -> Unit = { vm.openTextPanel() },
    onNext: () -> Unit = {},
    onColorWorkspace: () -> Unit = { vm.openColorGradingLutPanel() },
    onSignature: () -> Unit = { vm.openSignaturePanel() },
    onBeforeToolAction: () -> Unit = {},
    // Main-timeline media picker; EditorScreen may override when it owns the route.
    onMedia: () -> Unit = {
        prepareMainMediaPickerLaunch(vm)
        mediaPicker.pickMultipleMedia.launch(
            androidx.activity.result.PickVisualMediaRequest(
                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageAndVideo
            )
        )
    },
    onOverlay: (() -> Unit)? = null,
    onOpenVisualPicker: ((com.apexstudio.app.data.picker.MediaPickerRequest) -> Unit)? = null,
    referenceToolMode: Boolean = false,
    referenceActiveTool: String? = null,
    onReferenceTrim: () -> Unit = { vm.openTrimPanel() },
    showTransformBox: Boolean = false,
    onToggleTransformBox: () -> Unit,
    showMoreToolsOverride: Boolean? = null,
    onMoreToolsChange: (Boolean) -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val toolbarKind = resolveToolbarSelection(state)
    val selectedAudioTrack =
        state.project?.audioTracks?.firstOrNull { it.id == state.selectedAudioTrackId }
    // Owner clip of the selected text overlay (for text keyframe/delete).
    val selectedTextOwnerClip = state.project?.clips?.firstOrNull { clip ->
        clip.textOverlays.any { it.id == state.selectedTextOverlayId }
    }
    // Overlay-layer hide/lock for the clip bar (relocated from the
    // removed left sidebar pills). Only when an overlay clip on
    // layer 1..9 is selected; V1 is the base layer and is never
    // hidden/locked.
    val selectedClip =
        state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
    fun ensureMainVideoSelected(): String? {
        val clips = state.project?.clips.orEmpty()
        val target = clips.firstOrNull {
            it.id == state.selectedClipId && it.trackIndex == 0 && it.type == ClipType.VIDEO
        } ?: timelinePreviewClip(clips, vm.livePlayheadMs())?.takeIf {
            it.trackIndex == 0 && it.type == ClipType.VIDEO
        } ?: clips.firstOrNull { it.trackIndex == 0 && it.type == ClipType.VIDEO }
        if (target != null && target.id != state.selectedClipId) vm.selectClip(target.id)
        return target?.id
    }
    // T3 (TB-9/TB-14): Split is only enabled when the playhead sits
    // inside the selected clip with room on both sides — the same
    // predicate splitClip / splitAudioTrack guard with.
    val splitEnabled = when {
        selectedAudioTrack != null -> com.apexstudio.app.ui.components.canSplitAtPlayhead(
            selectedAudioTrack.startTimeMs,
            selectedAudioTrack.startTimeMs +
                (selectedAudioTrack.trimEndMs - selectedAudioTrack.trimStartMs),
            state.playerPositionMs
        )
        selectedClip != null && isMainTrack(selectedClip) -> {
            val start = v1StartBefore(state.project?.clips.orEmpty(), selectedClip.id)
            com.apexstudio.app.ui.components.canSplitAtPlayhead(
                start, start + selectedClip.effectiveDurationMs(), state.playerPositionMs
            )
        }
        selectedClip != null && selectedClip.isOverlayLayerClip ->
            com.apexstudio.app.ui.components.canSplitAtPlayhead(
                selectedClip.timelineOffsetMs,
                selectedClip.timelineOffsetMs +
                    (selectedClip.trimEndMs - selectedClip.trimStartMs),
                state.playerPositionMs
            )
        else -> true
    }
    // Round-2 (TB-3): Freeze enabled only when the engine would accept
    // it — the shared canFreezeAtPlayhead predicate (timeline AND
    // source edge margins; they diverge on slow-mo clips, Kilo #403).
    val freezeEnabled = selectedClip != null &&
        com.apexstudio.app.domain.model.canFreezeAtPlayhead(
            // Same live time base the engine resolves on tap, not the
            // ~10Hz state mirror (Kilo, PR #403).
            state.project?.clips.orEmpty(), selectedClip, vm.livePlayheadMs()
        )
    val isLegacyAudioClipSelected = selectedClip?.type == ClipType.AUDIO || selectedClip?.type == ClipType.SFX
    // Universal tap-to-edit derived targets: adjustment layer, sticker
    // (project-level or clip-attached), and the transition junction
    // adjacent to the selected main video clip.
    val selectedAdjustmentLayer = state.project?.adjustmentLayers
        ?.firstOrNull { it.id == state.selectedAdjustmentLayerId }
    val selectedSticker = state.project?.stickers?.firstOrNull { it.id == state.selectedStickerId }
        ?: state.project?.clips?.firstNotNullOfOrNull { clip ->
            clip.stickers.firstOrNull { it.id == state.selectedStickerId }
        }
    val mainVideoClips = state.project?.clips?.filter {
        it.trackIndex == 0 && it.type == ClipType.VIDEO
    } ?: emptyList()
    val selectedMainVideoIndex = mainVideoClips.indexOfFirst { it.id == state.selectedClipId }
    // Junction for the clip bar's Transition entry: the selected
    // clip's outgoing junction, else its incoming one. Null (entry
    // disabled) when the clip has no main-video neighbour — the
    // picker/engine only apply transitions between main videos.
    val selectedClipJunction: Pair<String, String>? = when {
        selectedMainVideoIndex < 0 -> null
        selectedMainVideoIndex < mainVideoClips.lastIndex ->
            mainVideoClips[selectedMainVideoIndex].id to mainVideoClips[selectedMainVideoIndex + 1].id
        selectedMainVideoIndex > 0 ->
            mainVideoClips[selectedMainVideoIndex - 1].id to mainVideoClips[selectedMainVideoIndex].id
        else -> null
    }
    val selectedOverlayLayer =
        selectedClip?.takeIf { it.isOverlayLayerClip }?.trackIndex
            ?.takeIf { it in 1..9 }
    ContextualBottomToolbar(
        showTransformBox = showTransformBox,
        onToggleTransformBox = onToggleTransformBox,
        showMoreToolsOverride = showMoreToolsOverride,
        onMoreToolsChange = onMoreToolsChange,
        selectionKind = toolbarKind,
        splitEnabled = splitEnabled,
        freezeEnabled = freezeEnabled,
        onFreeze = { vm.freezeFrameAtPlayhead() },
        isLegacyAudioClipSelected = isLegacyAudioClipSelected,
        showSelectionToolsInitially = false,
        isPlaying = state.isPlaying,
        // Transition: nearest V1 junction to the playhead (relocated
        // from the removed timeline tool row).
        transitionEnabled = selectedClipJunction != null,
        onTransition = {
            // From a selected clip's bar, Transition edits THAT clip's
            // junction; from the global More bar it keeps the
            // nearest-to-playhead behaviour below.
            val junction = selectedClipJunction
            if (junction != null) {
                vm.openTransitionPicker(junction.first, junction.second)
            } else {
            val v1Clips = state.project?.clips?.filter {
                (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE) && it.trackIndex == 0
            } ?: emptyList()
            if (v1Clips.size >= 2) {
                var acc = 0L
                var best: Pair<String, String>? = null
                var bestDist = Long.MAX_VALUE
                for (i in 0 until v1Clips.size - 1) {
                    acc += v1Clips[i].effectiveDurationMs()
                    val d = kotlin.math.abs(acc - state.playerPositionMs)
                    if (d < bestDist) {
                        bestDist = d
                        best = v1Clips[i].id to v1Clips[i + 1].id
                    }
                }
                best?.let { (fromId, toId) -> vm.openTransitionPicker(fromId, toId) }
            } else {
                android.widget.Toast.makeText(context, "Add two videos on the main timeline first, then add a transition between them.", android.widget.Toast.LENGTH_LONG).show()
            }
            }
        },
        onToggleLayerVisibility = {
            selectedOverlayLayer?.let { vm.toggleVideoLayerVisibility(it) }
        },
        onToggleLayerLock = {
            selectedOverlayLayer?.let { vm.toggleVideoLayerLock(it) }
        },
        isLayerHidden = selectedOverlayLayer?.let { it in state.hiddenVideoLayers } == true,
        isLayerLocked = selectedOverlayLayer?.let { it in state.lockedVideoLayers } == true,
        onToggleTrackMute = {
            selectedAudioTrack?.let { vm.toggleAudioTrackMute(it.id) }
        },
        isTrackMuted = selectedAudioTrack?.isMuted == true,
        onToggleTrackSolo = {
            selectedAudioTrack?.let { vm.toggleAudioTrackSolo(it.id) }
        },
        isTrackSolo = selectedAudioTrack?.isSolo == true,
        onText = { vm.openTextHub() },
        onDraw = onDraw,
        onEffects = onEffectsWorkspace,
        onStickers = { vm.openStickerPanel() },
        editorLayout = state.editorLayout,
        onNovaLayers = { vm.openNovaLayers() },
        onStockLibrary = { vm.openStockLibrary() },
        onUpscaleSheet = { vm.openUpscaleSheet() },
        onAeScripts = { vm.openAeScripts() },
        onNovaTools = { vm.openNovaTools() },
        onLayoutPicker = { vm.openLayoutPicker() },
        onAdvancedSettings = { vm.openAdvancedSettings() },
        onArFace = { vm.openArFilterPanel() },
            onFaceTrack = onFaceTrack,
        onLenses = {}, // Legacy API only: the editor no longer exposes Camera Kit.
        onFilters = onQuickFilters,
        onLaghariPack = { vm.openLaghariPack() },
        onCrop = onCrop,
        onAi = onAi,
        onDeviceAudio = onDeviceAudio,
        onChromaKey = onChromaKey,
        onCaptions = { vm.openCaptionsPanel() },
        onProjectVideoTools = onProjectVideoTools,
        onChallenge = onChallenge,
        onNext = onNext,
        onMedia = onMedia,
        onOverlay = onOverlay,
        onColorWorkspace = onColorWorkspace,
        onHslArea = { vm.openHslAreaPanel() },
        onBeforeToolAction = onBeforeToolAction,
        onReferenceTrim = onReferenceTrim,
        referenceToolMode = referenceToolMode,
        referenceActiveTool = referenceActiveTool,
        horizontalProjectLayout = horizontalProjectLayout,
        onMagic = { vm.openMagicPanel() },
        onQualityEnhance = onQualityEnhance,
        onAdjust = { vm.openAdjustmentsPanel() },
        // Overlay: system photo/video picker → overlay (PiP) clip at
        // the playhead. Same picker path as the V2-track "+" button.
        // P4: same overlay (PiP) route and pending flags as before —
        // only the MIME filter differs per button.
        onAddOverlayImage = {
            vm.setPendingAddToLayer(null)
            vm.setPendingAddAsOverlay(true)
            vm.setPendingAddAsAudio(false)
            val request = com.apexstudio.app.data.picker.MediaPickerRequest(
                filter = com.apexstudio.app.data.picker.PickerMediaFilter.PHOTO_ONLY,
                initialTab = com.apexstudio.app.data.picker.PickerMediaTab.PHOTOS
            )
            if (onOpenVisualPicker != null) {
                onOpenVisualPicker(request)
            } else {
                mediaPicker.pickMultipleMedia.launch(
                    androidx.activity.result.PickVisualMediaRequest(
                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                    )
                )
            }
        },
        onAddOverlayVideo = {
            vm.setPendingAddToLayer(null)
            vm.setPendingAddAsOverlay(true)
            vm.setPendingAddAsAudio(false)
            val request = com.apexstudio.app.data.picker.MediaPickerRequest(
                filter = com.apexstudio.app.data.picker.PickerMediaFilter.VIDEO_ONLY,
                initialTab = com.apexstudio.app.data.picker.PickerMediaTab.VIDEOS
            )
            if (onOpenVisualPicker != null) {
                onOpenVisualPicker(request)
            } else {
                mediaPicker.pickMultipleMedia.launch(
                    androidx.activity.result.PickVisualMediaRequest(
                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.VideoOnly
                    )
                )
            }
        },
        // Overlay properties panel (only shown in the clip bar when
        // the selected clip is an overlay — see isOverlaySelected).
        onOverlayProps = { vm.openOverlayPropsPanel() },
        isOverlaySelected = state.project?.clips?.firstOrNull {
            it.id == state.selectedClipId
        }?.isOverlayLayerClip == true,
        onCenterOverlay = { vm.centerSelectedOverlay() },
        // Phase 3 tools.
        onMusic = { vm.openMusicLibraryPanel() },
        onSfxLibrary = { vm.openSfxLibraryPanel() },
        onAutoClip = { vm.openAutoClipPanel() },
        onHistory = { vm.openHistoryDraftsPanel() },
        onSignature = onSignature,
        onEditPack = { vm.openEditPackPanel() },
        onMegaPack = { vm.openMegaPackPanel() },
        onAutoTemplates = { vm.openAutoTemplatePanel() },
        onBanners = { vm.openTextPanel("BANNERS") },
        onTextDuration = { vm.setSelectedTextOverlayDuration(it) },
        onStickerDuration = { vm.setSelectedStickerDuration(it) },
        onScopes = { vm.openColorScopesPanel() },
        onBgRemover = { vm.openBgRemoverPanel() },
        // PR-G: per-clip Background replace panel (selected video clip).
        onBackground = { vm.openBackgroundPanel() },
        onReplace = {
            when (toolbarKind) {
                ToolbarSelectionKind.VIDEO -> {
                    val clip = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
                    if (clip != null) {
                        vm.setPendingReplaceClip(clip.id)
                        if (onOpenVisualPicker != null) {
                            val filter = if (clip.isOverlayLayerClip) {
                                com.apexstudio.app.data.picker.PickerMediaFilter.ALL
                            } else {
                                com.apexstudio.app.data.picker.PickerMediaFilter.VIDEO_ONLY
                            }
                            onOpenVisualPicker(
                                com.apexstudio.app.data.picker.MediaPickerRequest(
                                    filter = filter,
                                    initialTab = com.apexstudio.app.data.picker.PickerMediaTab.VIDEOS,
                                    maxSelection = 1
                                )
                            )
                        } else {
                            val request = if (clip.isOverlayLayerClip) {
                                androidx.activity.result.PickVisualMediaRequest(
                                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                )
                            } else {
                                androidx.activity.result.PickVisualMediaRequest(
                                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.VideoOnly
                                )
                            }
                            mediaPicker.pickMultipleMedia.launch(request)
                        }
                    }
                }
                ToolbarSelectionKind.AUDIO -> {
                    val audioClip = state.project?.clips?.firstOrNull {
                        it.id == state.selectedClipId && (it.type == ClipType.AUDIO || it.type == ClipType.SFX)
                    }
                    when {
                        audioClip != null -> {
                            vm.setPendingReplaceClip(audioClip.id)
                            mediaPicker.pickAudioMedia.launch("audio/*")
                        }
                        selectedAudioTrack != null -> {
                            vm.setPendingReplaceAudioTrack(selectedAudioTrack.id)
                            mediaPicker.pickAudioMedia.launch("audio/*")
                        }
                    }
                }
                ToolbarSelectionKind.NONE -> {}
                // Text / sticker / multi bars have no Replace action.
                ToolbarSelectionKind.TEXT -> {}
                ToolbarSelectionKind.STICKER -> {}
                ToolbarSelectionKind.MULTI -> {}
                ToolbarSelectionKind.ADJUSTMENT -> {}
                ToolbarSelectionKind.TRANSITION -> {}
                // Photo clip → replace with another still image.
                ToolbarSelectionKind.PHOTO -> {
                    val clip = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
                    if (clip != null) {
                        vm.setPendingReplaceClip(clip.id)
                        if (onOpenVisualPicker != null) {
                            onOpenVisualPicker(
                                com.apexstudio.app.data.picker.MediaPickerRequest(
                                    filter = com.apexstudio.app.data.picker.PickerMediaFilter.PHOTO_ONLY,
                                    initialTab = com.apexstudio.app.data.picker.PickerMediaTab.PHOTOS,
                                    maxSelection = 1
                                )
                            )
                        } else {
                            mediaPicker.pickMultipleMedia.launch(
                                androidx.activity.result.PickVisualMediaRequest(
                                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        }
                    }
                }
            }
        },
        onSpeed = {
            if (state.selectedClipId == null) ensureMainVideoSelected()
            vm.openSpeedPanel()
        },
        onVolume = {
            when {
                selectedAudioTrack != null -> vm.openClipVolumeSheet()
                else -> {
                    if (state.selectedClipId == null) ensureMainVideoSelected()
                    vm.openClipVolumeSheet()
                }
            }
        },
        onVoiceIsolate = {
            if (state.selectedClipId == null && selectedAudioTrack == null) ensureMainVideoSelected()
            vm.openVoiceIsolatePanel()
        },
        onAnimation = {
            if (state.selectedClipId == null) ensureMainVideoSelected()
            vm.openKeyframeAnimationPanel()
        },
        onDelete = {
            when (toolbarKind) {
                ToolbarSelectionKind.VIDEO ->
                    state.selectedClipId?.let { vm.deleteClip(it); vm.clearSelection() }
                ToolbarSelectionKind.PHOTO ->
                    state.selectedClipId?.let { vm.deleteClip(it); vm.clearSelection() }
                ToolbarSelectionKind.AUDIO -> {
                    val audioClip = state.project?.clips?.firstOrNull {
                        it.id == state.selectedClipId && (it.type == ClipType.AUDIO || it.type == ClipType.SFX)
                    }
                    when {
                        audioClip != null -> { vm.deleteClip(audioClip.id); vm.clearSelection() }
                        selectedAudioTrack != null -> {
                            vm.removeAudioTrack(selectedAudioTrack.id); vm.clearSelection()
                        }
                    }
                }
                ToolbarSelectionKind.NONE -> {}
                // Text / sticker Delete buttons use onDeleteText /
                // onDeleteSticker (separate params), not this handler.
                ToolbarSelectionKind.TEXT -> {}
                ToolbarSelectionKind.STICKER -> {}
                ToolbarSelectionKind.ADJUSTMENT -> {}
                ToolbarSelectionKind.TRANSITION -> {}
                ToolbarSelectionKind.MULTI -> { vm.deleteSelectedClips() }
            }
        },
        onFade = { vm.openAudioFadeSheet() },
        onBeats = {
            selectedAudioTrack?.let { vm.toggleBeatsForTrack(it.id) }
        },
        beatsActive = state.beatSourceTrackId != null && state.beatMarkersMs.isNotEmpty(),
        beatsAnalyzing = state.beatsAnalyzing,
        // Photo-editing tools (PR F): open the Edit Photo sheet on the
        // requested tab so the tool appears the moment a photo clip is
        // selected.
        onPhotoCrop = { vm.openPhotoEditPanel(com.apexstudio.app.presentation.state.PhotoEditTab.CROP) },
        onPhotoAdjust = { vm.openPhotoEditPanel(com.apexstudio.app.presentation.state.PhotoEditTab.ADJUST) },
        onPhotoFilters = { vm.openPhotoEditPanel(com.apexstudio.app.presentation.state.PhotoEditTab.FILTERS) },
        onPhotoRotate = { vm.openPhotoEditPanel(com.apexstudio.app.presentation.state.PhotoEditTab.ROTATE) },
        onCollapse = { vm.clearSelection() },
        // Merged clip-bar actions (previously the timeline quick-actions row).
        onSplit = {
            if (selectedAudioTrack != null) vm.splitAudioTrack(selectedAudioTrack.id, vm.playerPositionFlow.value)
            else {
                val clipId = state.selectedClipId ?: ensureMainVideoSelected()
                clipId?.let { vm.splitClip(it, vm.livePlayheadMs()) }
            }
        },
        onTrim = {
            if (state.selectedClipId == null && selectedAudioTrack == null) ensureMainVideoSelected()
            vm.openTrimPanel()
        },
        onMask = { vm.openMaskPanelTopLevel() },
        onPinSway = { vm.openPinSwayPanelTopLevel() },
        // T3 (TB-11): Duplicate routing per bar kind — audio tracks use
        // duplicateAudioTrack, multi-select uses the bulk path, anything
        // else duplicates the selected clip.
        onDuplicate = {
            when {
                toolbarKind == ToolbarSelectionKind.MULTI -> vm.duplicateSelectedClips()
                selectedAudioTrack != null -> vm.duplicateAudioTrack(selectedAudioTrack.id)
                else -> state.selectedClipId?.let { vm.duplicateClip(it) }
            }
        },
        onDuplicateText = {
            val overlayId = state.selectedTextOverlayId
            if (overlayId != null && selectedTextOwnerClip != null) {
                vm.duplicateTextOverlay(selectedTextOwnerClip.id, overlayId)
            }
        },
        onDuplicateSticker = { state.selectedStickerId?.let { vm.duplicateSticker(it) } },
        onAudioMix = { vm.openAudioMixer() },
        onRecord = { vm.openVoiceRecorder() },
        onTtsVoiceover = { vm.openTtsPanel() },
        onRoyaltyMusic = { vm.openRoyaltyMusicDialog() },
        onEditText = { vm.openTextPanel() },
        onToggleTextKeyframe = {
            val overlayId = state.selectedTextOverlayId
            if (overlayId != null && selectedTextOwnerClip != null) {
                vm.toggleTextKeyframeAtPlayhead(selectedTextOwnerClip.id, overlayId)
            }
        },
        onToggleStickerKeyframe = {
            val stickerId = state.selectedStickerId
            if (stickerId != null) {
                val ownerClip = state.project?.clips?.firstOrNull { clip ->
                    clip.stickers.any { it.id == stickerId }
                }
                if (ownerClip != null) {
                    vm.toggleClipStickerKeyframeAtPlayhead(ownerClip.id, stickerId)
                } else {
                    vm.toggleStickerKeyframeAtPlayhead(stickerId)
                }
            }
        },
        onToggleTextMaskKeyframe = {
            val overlayId = state.selectedTextOverlayId
            if (overlayId != null && selectedTextOwnerClip != null) {
                vm.toggleTextMaskKeyframeAtPlayhead(selectedTextOwnerClip.id, overlayId)
            }
        },
        hasTextMaskSelected = selectedTextOwnerClip?.textOverlays
            ?.firstOrNull { it.id == state.selectedTextOverlayId }?.mask != null,
        onDeleteText = {
            val overlayId = state.selectedTextOverlayId
            if (overlayId != null && selectedTextOwnerClip != null) {
                vm.removeTextOverlay(selectedTextOwnerClip.id, overlayId)
            }
        },
        onDeleteSticker = { state.selectedStickerId?.let { vm.removeSticker(it) } },
        // Universal tap-to-edit routes (see ContextualBottomToolbar).
        onEditTextTab = { tab -> vm.openTextPanel(tab) },
        onTextMask = { vm.openTextMaskPanel() },
        onPhotoMotion = { vm.openPhotoEditPanel(com.apexstudio.app.presentation.state.PhotoEditTab.MOTION) },
        onPhotoCanvas = { vm.openPhotoEditPanel(com.apexstudio.app.presentation.state.PhotoEditTab.CANVAS) },
        onPhotoAiEnhance = { vm.openPhotoEditPanel(com.apexstudio.app.presentation.state.PhotoEditTab.AI_ENHANCE) },
        onCycleStickerCutout = {
            val sticker = selectedSticker
            if (sticker != null) {
                val next = when (sticker.cutoutShape.uppercase()) {
                    "NONE" -> "RECT"
                    "RECT" -> "OVAL"
                    else -> "NONE"
                }
                vm.setStickerCutout(sticker.id, next)
            }
        },
        stickerCutoutLabel = when (selectedSticker?.cutoutShape?.uppercase()) {
            "RECT" -> "Rect"
            "OVAL" -> "Oval"
            else -> "Cutout"
        },
        onCropSticker = {
            state.selectedStickerId?.let { vm.setStickerCropTarget(it) }
        },
        onNormalizeAudio = { selectedAudioTrack?.let { vm.normalizeTrackLoudness(it.id) } },
        onFitAudioToProject = { selectedAudioTrack?.let { vm.fitMusicToProjectLength(it.id) } },
        onRemoveAudioSilence = { selectedAudioTrack?.let { vm.removeSilenceFromAudioTrack(it.id) } },
        onAddAudioVolumeKeyframe = {
            selectedAudioTrack?.let { vm.addAudioVolumeKeyframe(it.id, vm.livePlayheadMs()) }
        },
        onAdjustmentProperties = { vm.openAdjustmentInspector() },
        onAdjustmentDuplicate = { selectedAdjustmentLayer?.let { vm.duplicateAdjustmentLayer(it.id) } },
        onAdjustmentDelete = {
            selectedAdjustmentLayer?.let { vm.deleteAdjustmentLayer(it.id); vm.clearSelection() }
        },
        onAdjustmentToggleHidden = { selectedAdjustmentLayer?.let { vm.toggleAdjustmentLayerHidden(it.id) } },
        onAdjustmentToggleLocked = { selectedAdjustmentLayer?.let { vm.toggleAdjustmentLayerLocked(it.id) } },
        onAdjustmentForward = { selectedAdjustmentLayer?.let { vm.reorderAdjustmentLayer(it.id, +1) } },
        onAdjustmentBackward = { selectedAdjustmentLayer?.let { vm.reorderAdjustmentLayer(it.id, -1) } },
        isAdjustmentHidden = selectedAdjustmentLayer?.id in (state.project?.hiddenAdjustmentLayers ?: emptySet()),
        isAdjustmentLocked = selectedAdjustmentLayer?.id in (state.project?.lockedAdjustmentLayers ?: emptySet()),
        onTransitionEdit = {
            val fromId = state.selectedTransitionFromClipId
            val toId = state.selectedTransitionToClipId
            if (fromId != null && toId != null) vm.openTransitionPicker(fromId, toId)
        },
        onTransitionDelete = {
            val fromId = state.selectedTransitionFromClipId
            val toId = state.selectedTransitionToClipId
            if (fromId != null && toId != null) {
                vm.removeTransition(fromId, toId)
                vm.clearSelection()
            }
        }
    )
}

/**
 * Volume bottom-sheet overlay (extracted from EditorScreen).
 */
@Composable
fun ClipVolumeSheetOverlay(
    state: EditorState,
    vm: com.apexstudio.app.presentation.viewmodel.EditorViewModel
) {
    if (!state.clipVolumeSheetOpen) return
    val toolbarKind = resolveToolbarSelection(state)
    val volClip = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
    val volTrack = state.project?.audioTracks?.firstOrNull { it.id == state.selectedAudioTrackId }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .clickable { vm.closeClipVolumeSheet() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            when {
                toolbarKind == ToolbarSelectionKind.VIDEO && volClip != null -> {
                    ClipVolumeSheet(
                        title = "Volume — ${volClip.name}",
                        volume = volClip.volume,
                        maxVolume = 2f,
                        onVolumeChange = { vm.setClipVolume(volClip.id, it) },
                        onClose = { vm.closeClipVolumeSheet() },
                        denoiseEnabled = volClip.denoiseEnabled,
                        denoiseStrength = volClip.denoiseStrength,
                        onDenoiseChange = { enabled, strength ->
                            vm.setClipDenoise(volClip.id, enabled, strength)
                        }
                    )
                }
                toolbarKind == ToolbarSelectionKind.AUDIO && volTrack != null -> {
                    ClipVolumeSheet(
                        title = "Volume — ${volTrack.name}",
                        volume = volTrack.volume,
                        maxVolume = 1f,
                        onVolumeChange = { vm.setAudioTrackVolumeFull(volTrack.id, it) },
                        onClose = { vm.closeClipVolumeSheet() }
                    )
                }
                else -> {
                    androidx.compose.runtime.LaunchedEffect(Unit) { vm.closeClipVolumeSheet() }
                }
            }
        }
    }
}

/**
 * Audio fade bottom-sheet overlay (extracted from EditorScreen).
 */
@Composable
fun AudioFadeSheetOverlay(
    state: EditorState,
    vm: com.apexstudio.app.presentation.viewmodel.EditorViewModel
) {
    if (!state.audioFadeSheetOpen) return
    val fadeTrack = state.project?.audioTracks?.firstOrNull { it.id == state.selectedAudioTrackId }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .clickable { vm.closeAudioFadeSheet() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            if (fadeTrack != null) {
                AudioFadeSheet(
                    track = fadeTrack,
                    onFadeInChange = { vm.setAudioTrackFadeIn(fadeTrack.id, it) },
                    onFadeOutChange = { vm.setAudioTrackFadeOut(fadeTrack.id, it) },
                    onClose = { vm.closeAudioFadeSheet() }
                )
            } else {
                androidx.compose.runtime.LaunchedEffect(Unit) { vm.closeAudioFadeSheet() }
            }
        }
    }
}
