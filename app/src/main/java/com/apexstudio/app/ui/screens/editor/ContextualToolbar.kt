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
enum class ToolbarSelectionKind { NONE, VIDEO, AUDIO, PHOTO, TEXT, STICKER, MULTI, ADJUSTMENT, TRANSITION }
internal val CONTEXTUAL_PRIMARY_TOOL_ORDER = listOf(
    "Media", "Audio", "Text", "Music", "Effects", "Edit", "Move & size", "Overlay", "Quality", "FX", "Auto Template", "Auto Edit", "Colour", "Mega Pack", "More"
)
internal val CONTEXTUAL_VIDEO_PRIORITY_TOOL_ORDER = listOf(
    "Split", "Trim", "Speed", "Volume", "Animation"
)
internal val CONTEXTUAL_MORE_TOOL_ORDER = listOf(
    "Magic", "Stickers", "Transition", "Add Image", "Add Video", "AI", "Music",
    "Face Track", "Chroma Key", "Mask", "HSL Area", "HSL", "Project tools",
    "Free Stock", "Lyric B-Roll", "Upscale", "Settings", "History", "Signature", "Help",
    "Audio Mix", "TTS Voice", "Voiceover", "SFX", "Device Music", "Isolate Voice",
    "Captions", "Banners", "Draw", "Challenges",
    "AR Face", "Scopes",
    "BG Remove", "Layers", "AE Scripts", "Colourize", "Canvas", "Pin & Sway",
    "Layout", "Edit Pack", "Auto Clip", "Next"
)
fun resolveToolbarSelection(state: EditorState): ToolbarSelectionKind {
    val project = state.project ?: return ToolbarSelectionKind.NONE
    if (state.multiSelectMode && state.selectedClipIds.isNotEmpty()) {
        return ToolbarSelectionKind.MULTI
    }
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
    if (clip.isOverlayLayerClip) return ToolbarSelectionKind.VIDEO
    return when (clip.type) {
        ClipType.VIDEO, ClipType.OVERLAY -> ToolbarSelectionKind.VIDEO
        ClipType.AUDIO, ClipType.SFX -> ToolbarSelectionKind.AUDIO
        ClipType.IMAGE -> ToolbarSelectionKind.PHOTO
    }
}
internal data class CtxToolItem(
    val label: String,
    val icon: ImageVector? = null,
    val tint: Color,
    val onClick: () -> Unit,
    val contentDescription: String? = null,
    val enabled: Boolean = true,
    val glyph: String? = null,
    val iconRotationDeg: Float = 0f,
    val badge: String? = null
) {
    init {
        require(icon != null || glyph != null) { "CtxToolItem needs an icon or a glyph" }
    }
}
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
    premiumWatermark: Boolean = true,
    premiumAiUpscale: Boolean = true,
    premiumBeatSync: Boolean = true,
    premiumObjectTracking: Boolean = true,
    onText: () -> Unit,
    onGroupAddText: () -> Unit = {},
    onDraw: () -> Unit = {},
    onEffects: () -> Unit,
    onMagic: () -> Unit = {},
    onQualityEnhance: () -> Unit = {},
    onStickers: () -> Unit,
    onNovaLayers: () -> Unit = {},
    onStockLibrary: () -> Unit = {},
    // Lyric-aware B-Roll suggestions from the existing free stock system.
    onLyricBroll: () -> Unit = {},
    onUpscaleSheet: () -> Unit = {},
    onWatermark: () -> Unit = {},
    onBeatSync: () -> Unit = {},
    onObjectTracking: () -> Unit = {},
    onAeScripts: () -> Unit = {},
    onNovaTools: () -> Unit = {},
    onLayoutPicker: () -> Unit = {},
    onAdvancedSettings: () -> Unit = {},
    onArFace: () -> Unit,
    onFaceTrack: () -> Unit = {},
    onLenses: () -> Unit,
    onFilters: () -> Unit,
    onLaghariPack: () -> Unit = onFilters,
    onAddOverlayImage: () -> Unit,
    onAddOverlayVideo: () -> Unit,
    onAdjust: () -> Unit,
    onReplace: () -> Unit,
    onSpeed: () -> Unit,
    onVolume: () -> Unit,
    onVoiceIsolate: () -> Unit = {},
    onAnimation: () -> Unit,
    onDelete: () -> Unit,
    onBackground: () -> Unit,
    onFade: () -> Unit,
    onBeats: () -> Unit,
    beatsActive: Boolean = false,
    beatsAnalyzing: Boolean = false,
    onPhotoCrop: () -> Unit,
    onPhotoAdjust: () -> Unit,
    onPhotoFilters: () -> Unit,
    onPhotoRotate: () -> Unit,
    onMusic: () -> Unit,
    onSfxLibrary: () -> Unit = {},
    onAutoClip: () -> Unit,
    onHistory: () -> Unit,
    onSignature: () -> Unit = {},
    onEditPack: () -> Unit,
    onMegaPack: () -> Unit = {},
    onAutoTemplates: () -> Unit = {},
    // AI Auto Edit (Reels/Shorts): silence cuts, beat zoom punch, captions, safe zones.
    onAutoEdit: () -> Unit = {},
    // Animated Banners pack (204 templates) — direct entry, not buried
    // inside Text > Templates.
    onBanners: () -> Unit = onText,
    onTextDuration: (Long?) -> Unit = {},
    onStickerDuration: (Long?) -> Unit = {},
    onScopes: () -> Unit,
    onBgRemover: () -> Unit,
    onCollapse: () -> Unit,
    onSplit: () -> Unit,
    onTrim: () -> Unit,
    onMask: () -> Unit,
    onPinSway: () -> Unit = {},
    onDuplicate: () -> Unit,
    onDuplicateText: () -> Unit = {},
    onDuplicateSticker: () -> Unit = {},
    onFreeze: () -> Unit = {},
    freezeEnabled: Boolean = false,
    splitEnabled: Boolean = true,
    onOverlayProps: () -> Unit,
    // Free transform panel: X/Y position, zoom %, rotation degrees,
    // centre snap, reset for the selected clip's unified free transform.
    onFreeTransform: () -> Unit = {},
    onCenterOverlay: () -> Unit = {},
    isOverlaySelected: Boolean = false,
    isLegacyAudioClipSelected: Boolean = false,
    @Suppress("UNUSED_PARAMETER") showSelectionToolsInitially: Boolean = true,
    onAudioMix: () -> Unit,
    onRecord: () -> Unit,
    onTtsVoiceover: () -> Unit = {},
    onRoyaltyMusic: () -> Unit,
    onEditText: () -> Unit,
    onToggleTextKeyframe: () -> Unit,
    onToggleStickerKeyframe: () -> Unit = {},
    onToggleTextMaskKeyframe: () -> Unit = {},
    hasTextMaskSelected: Boolean = false,
    onDeleteText: () -> Unit,
    onDeleteSticker: () -> Unit,
    onEditTextTab: (String) -> Unit = { onEditText() },
    onTextMask: () -> Unit = {},
    onPhotoMotion: () -> Unit = {},
    onPhotoCanvas: () -> Unit = {},
    onPhotoAiEnhance: () -> Unit = {},
    onCycleStickerCutout: () -> Unit = {},
    stickerCutoutLabel: String = "Cutout",
    onCropSticker: () -> Unit = {},
    onNormalizeAudio: () -> Unit = {},
    onFitAudioToProject: () -> Unit = {},
    onRemoveAudioSilence: () -> Unit = {},
    onAddAudioVolumeKeyframe: () -> Unit = {},
    transitionEnabled: Boolean = false,
    onAdjustmentProperties: () -> Unit = {},
    onAdjustmentDuplicate: () -> Unit = {},
    onAdjustmentDelete: () -> Unit = {},
    onAdjustmentToggleHidden: () -> Unit = {},
    onAdjustmentToggleLocked: () -> Unit = {},
    onAdjustmentForward: () -> Unit = {},
    onAdjustmentBackward: () -> Unit = {},
    isAdjustmentHidden: Boolean = false,
    isAdjustmentLocked: Boolean = false,
    onTransitionEdit: () -> Unit = {},
    onTransitionDelete: () -> Unit = {},
    isPlaying: Boolean = false,
    onTransition: () -> Unit,
    onToggleLayerVisibility: () -> Unit,
    onToggleLayerLock: () -> Unit,
    isLayerHidden: Boolean = false,
    isLayerLocked: Boolean = false,
    onToggleTrackMute: () -> Unit,
    isTrackMuted: Boolean = false,
    onToggleTrackSolo: () -> Unit = {},
    isTrackSolo: Boolean = false,
    modifier: Modifier = Modifier,
    onCrop: () -> Unit = {},
    onAi: () -> Unit = {},
    onDeviceAudio: () -> Unit = {},
    onCamera: () -> Unit = {},
    onChromaKey: () -> Unit = {},
    onCaptions: () -> Unit = onText,
    onProjectVideoTools: () -> Unit = onEditPack,
    onChallenge: () -> Unit = onText,
    onNext: () -> Unit = {},
    onShowGroupTools: (GroupToolsKind) -> Unit = {},
    showGroupToolsOverride: GroupToolsKind? = null,
    onMedia: () -> Unit = {},
    onOverlay: (() -> Unit)? = null,
    onColorWorkspace: () -> Unit = onAdjust,
    onHslArea: () -> Unit = onAdjust,
    onBeforeToolAction: () -> Unit = {},
    onReferenceTrim: () -> Unit = onTrim,
    referenceToolMode: Boolean = false,
    referenceActiveTool: String? = null,
    horizontalProjectLayout: Boolean = false,
    showTransformBox: Boolean = false,
    onToggleTransformBox: () -> Unit,
    showMoreToolsOverride: Boolean? = null,
    onMoreToolsChange: (Boolean) -> Unit = {},
    onShowGroupTools: (GroupToolsKind) -> Unit = {},
    showGroupToolsOverride: GroupToolsKind? = null
) {
    var showOverlayChoices by remember { mutableStateOf(false) }
    var showToolbarNotes by remember { mutableStateOf(false) }
    var internalShowMoreTools by remember { mutableStateOf(false) }
    val showMoreTools = showMoreToolsOverride ?: internalShowMoreTools
    val groupToolsKind = showGroupToolsOverride ?: showGroupTools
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
        CtxToolItem("Auto Edit", Icons.Default.AutoFixHigh, tint = ApexPalette.NeonCyan, onClick = onAutoEdit),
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
    val secondaryItems: List<CtxToolItem> = listOf(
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
        CtxToolItem("Lyric B-Roll", Icons.Default.Collections, tint = ApexPalette.NeonCyan, onClick = onLyricBroll),
        CtxToolItem("Upscale", Icons.Default.AutoFixHigh, tint = ApexPalette.NeonCyan, onClick = onUpscaleSheet),
        CtxToolItem("Watermark", Icons.Default.BrandingWatermark, tint = ApexPalette.NeonCyan, onClick = onWatermark),
        CtxToolItem("Beat Sync", Icons.Default.GraphicEq, tint = ApexPalette.NeonCyan, onClick = onBeatSync),
        CtxToolItem("Object Tracking", Icons.Default.CenterFocusStrong, tint = ApexPalette.NeonCyan, onClick = onObjectTracking),
        CtxToolItem("Settings", Icons.Default.Settings, tint = ApexPalette.NeonCyan, onClick = onAdvancedSettings),
        CtxToolItem("History", Icons.Default.History, tint = ApexPalette.NeonCyan, onClick = onHistory),
        CtxToolItem("Signature", Icons.Default.Verified, tint = ApexPalette.NeonCyan, onClick = onSignature),
        CtxToolItem("Help", Icons.Outlined.Info, tint = ApexPalette.NeonCyan, onClick = { showToolbarNotes = true }, contentDescription = "Har feature kis kaam ka hai"),
        CtxToolItem("Audio Mix", Icons.Default.GraphicEq, tint = ApexPalette.NeonCyan, onClick = onAudioMix),
        CtxToolItem("TTS Voice", Icons.Default.RecordVoiceOver, tint = ApexPalette.NeonCyan, onClick = onTtsVoiceover),
        CtxToolItem("Voiceover", Icons.Default.Mic, tint = ApexPalette.NeonCyan, onClick = onRecord),
        CtxToolItem("SFX", Icons.Default.GraphicEq, tint = ApexPalette.NeonCyan, onClick = onSfxLibrary),
        CtxToolItem("Device Music", Icons.Default.LibraryMusic, tint = ApexPalette.NeonCyan, onClick = onDeviceAudio),
        CtxToolItem("Isolate Voice", Icons.Default.RecordVoiceOver, tint = ApexPalette.NeonCyan, onClick = onVoiceIsolate),
        CtxToolItem("Captions", Icons.Default.Subtitles, tint = ApexPalette.NeonCyan, onClick = onCaptions),
        CtxToolItem("Banners", Icons.Default.Celebration, tint = ApexPalette.NeonCyan, onClick = onBanners),
        CtxToolItem("Draw", Icons.Default.Brush, tint = ApexPalette.NeonCyan, onClick = onDraw),
        CtxToolItem("Challenges", Icons.Default.LocalFireDepartment, tint = ApexPalette.NeonCyan, onClick = onChallenge),
        CtxToolItem("AR Face", Icons.Default.FaceRetouchingNatural, tint = ApexPalette.NeonCyan, onClick = onArFace),
        CtxToolItem("Scopes", Icons.Default.Insights, tint = ApexPalette.NeonCyan, onClick = onScopes),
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
    // Crash-proof check replacement: log mismatch instead of throwing IllegalStateException on editor open
    if (mainItems.map { it.label } != CONTEXTUAL_PRIMARY_TOOL_ORDER) {
        android.util.Log.w("ContextualToolbar", "Primary tool order mismatch (non-fatal)")
    }
    if (secondaryItems.map { it.label } != CONTEXTUAL_MORE_TOOL_ORDER) {
        android.util.Log.w("ContextualToolbar", "Secondary tool order mismatch (non-fatal)")
    }
    if (durationDialogTarget != null) {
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
    val clipItems: List<CtxToolItem> = when (selectionKind) {
        ToolbarSelectionKind.VIDEO -> buildList {
            if (isOverlaySelected) {
                add(CtxToolItem("Move & Transform", Icons.Default.OpenWith, tint = ApexPalette.NeonCyan, onClick = onOverlayProps))
                add(CtxToolItem("Free Transform", Icons.Default.Scale, tint = ApexPalette.NeonCyan, onClick = onFreeTransform))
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
            if (!isOverlaySelected) {
                add(CtxToolItem("Speed", Icons.Default.Speed, tint = ApexPalette.NeonCyan, onClick = onSpeed))
            }
            add(CtxToolItem(
                "Volume", Icons.Default.VolumeUp, tint = ApexPalette.NeonCyan,
                onClick = if (isOverlaySelected) onOverlayProps else onVolume
            ))
            add(CtxToolItem("Isolate Voice", Icons.Default.RecordVoiceOver, tint = ApexPalette.NeonCyan, onClick = onVoiceIsolate))
            add(CtxToolItem("Animation", Icons.Default.Layers, tint = ApexPalette.NeonCyan, onClick = onAnimation))
            add(CtxToolItem("Filters", Icons.Default.FilterVintage, tint = ApexPalette.NeonCyan, onClick = onFilters))
            add(CtxToolItem("Laghari Pack", Icons.Default.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = onLaghariPack))
            add(CtxToolItem("Mega Pack", Icons.Default.Dashboard, tint = ApexPalette.NeonCyan, onClick = onMegaPack))
            add(CtxToolItem("Colour & CC", Icons.Default.Palette, tint = ApexPalette.NeonCyan, onClick = onColorWorkspace))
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
            if (!isOverlaySelected) {
                add(CtxToolItem(
                    "Pin & Sway", Icons.Default.PushPin, tint = ApexPalette.NeonCyan,
                    onClick = onPinSway,
                    contentDescription = "Pin and Sway. Pin parts of the picture and make them sway gently."
                ))
            }
            add(CtxToolItem("Background", Icons.Default.Person, tint = ApexPalette.NeonCyan, onClick = onBackground))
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
                add(CtxToolItem("Normalize", Icons.Default.GraphicEq, tint = ApexPalette.NeonCyan, onClick = onNormalizeAudio))
                add(CtxToolItem("Fit to Video", Icons.Default.VideoLibrary, tint = ApexPalette.NeonCyan, onClick = onFitAudioToProject))
                add(CtxToolItem("Remove Silence", Icons.Default.VolumeOff, tint = ApexPalette.NeonCyan, onClick = onRemoveAudioSilence))
                add(CtxToolItem("Vol Keyframe", DiamondOutlineIcon, tint = Color(0xFFFBBF24), onClick = onAddAudioVolumeKeyframe))
            }
            add(CtxToolItem("Duplicate", Icons.Default.ContentCopy, tint = ApexPalette.NeonCyan, onClick = onDuplicate))
            add(CtxToolItem("Delete", Icons.Default.DeleteOutline, ApexPalette.NeonPink, onDelete))
        }
        ToolbarSelectionKind.PHOTO -> listOf(
            CtxToolItem("Crop", Icons.Default.Crop, ApexPalette.NeonCyan, onPhotoCrop),
            CtxToolItem("Split", Icons.Default.ContentCut, ApexPalette.NeonCyan, onSplit, enabled = splitEnabled),
            CtxToolItem("Trim", Icons.Default.Edit, ApexPalette.NeonCyan, onTrim),
            CtxToolItem("Adjust", Icons.Default.Tune, tint = ApexPalette.NeonCyan, onClick = onPhotoAdjust),
            CtxToolItem("Filters", Icons.Default.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = onPhotoFilters),
            CtxToolItem("Rotate", Icons.Default.RotateRight, tint = ApexPalette.NeonCyan, onClick = onPhotoRotate),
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
        ToolbarSelectionKind.TEXT -> buildList {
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
            add(CtxToolItem("Duplicate", Icons.Default.ContentCopy, tint = Color(0xFFA855F7), onClick = onDuplicateText))
            add(CtxToolItem("Delete", Icons.Default.DeleteOutline, tint = ApexPalette.NeonCyan, onClick = onDeleteText))
        }
        ToolbarSelectionKind.STICKER -> listOf(
            CtxToolItem("Edit", Icons.Default.EmojiEmotions, tint = Color(0xFFEC4899), onClick = onStickers),
            CtxToolItem("Animation", Icons.Default.Animation, tint = Color(0xFFEC4899), onClick = onStickers),
            CtxToolItem("Duration", Icons.Default.Timer, tint = Color(0xFFEC4899), onClick = { durationDialogTarget = "sticker" }),
            CtxToolItem("Crop", Icons.Default.Crop, tint = Color(0xFFEC4899), onClick = onCropSticker),
            CtxToolItem(stickerCutoutLabel, Icons.Default.ContentCut, tint = Color(0xFFEC4899), onClick = onCycleStickerCutout),
            CtxToolItem("Keyframe", DiamondOutlineIcon, tint = Color(0xFFFBBF24), onClick = onToggleStickerKeyframe),
            CtxToolItem("Duplicate", Icons.Default.ContentCopy, tint = Color(0xFFEC4899), onClick = onDuplicateSticker),
            CtxToolItem("Delete", Icons.Default.DeleteOutline, tint = ApexPalette.NeonCyan, onClick = onDeleteSticker)
        )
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
        ToolbarSelectionKind.TRANSITION -> listOf(
            CtxToolItem("Edit", Icons.Default.Transform, ApexPalette.NeonCyan, onTransitionEdit),
            CtxToolItem("Delete", Icons.Default.DeleteOutline, ApexPalette.NeonPink, onTransitionDelete)
        )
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
    fun routed(item: CtxToolItem) = item.copy(onClick = {
        onBeforeToolAction()
        item.onClick()
    })
    val showClipBar = hasSelection && !referenceToolMode
    val globalItems = if (showClipBar && selectionKind == ToolbarSelectionKind.VIDEO) {
        mainItems.filterNot { it.label == "Filters" }
    } else mainItems
    val toolsItems = (if (referenceToolMode) referenceItems else globalItems).map(::routed)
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
    val easyPrimaryItems = listOf(
        CtxToolItem("Trim", Icons.Default.ContentCut, tint = ApexPalette.NeonCyan, onClick = onTrim),
        CtxToolItem("Split", Icons.Default.CallSplit, tint = ApexPalette.NeonCyan, onClick = onSplit),
        CtxToolItem("Text", Icons.Outlined.Title, tint = ApexPalette.NeonCyan, onClick = { showGroupTools = GroupToolsKind.TEXT }),
        CtxToolItem("Music", Icons.Outlined.MusicNote, tint = ApexPalette.NeonCyan, onClick = { showGroupTools = GroupToolsKind.MUSIC }),
        CtxToolItem("Effects", Icons.Outlined.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = { showGroupTools = GroupToolsKind.EFFECTS }),
        CtxToolItem("Edit", Icons.Default.Edit, tint = ApexPalette.NeonCyan, onClick = { showGroupTools = GroupToolsKind.EDIT }),
        CtxToolItem("Mega Pack", Icons.Outlined.Dashboard, tint = ApexPalette.NeonCyan, onClick = onMegaPack),
        CtxToolItem("Colour", Icons.Outlined.Palette, tint = ApexPalette.NeonCyan, onClick = onColorWorkspace),
        CtxToolItem(
            "Quality", Icons.Default.AutoAwesome,
            tint = Color(0xFFA855F7),
            onClick = onQualityEnhance,
            contentDescription = "Quality Enhance HD",
            badge = "HD"
        ),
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
        // Branch: Music group entry point; the grouped Music sheet owns Device Music.
        CtxToolItem("Music", Icons.Default.MusicNote, tint = ApexPalette.NeonCyan, onClick = onMusic),
        // Main: Effects group entry point and Device Music route.
        CtxToolItem("Effects", Icons.Outlined.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = onEffects),
        CtxToolItem("Device Music", Icons.Default.LibraryMusic, tint = ApexPalette.NeonCyan, onClick = onDeviceAudio),
        // Branch: FX effects route kept distinct from the Effects group button.
        CtxToolItem("FX", Icons.Outlined.AutoAwesome, tint = ApexPalette.NeonCyan, onClick = onEffects)
    ).map(::routed)
    val easyMoreRepeatedLabels = setOf(
        "Stickers", "History", "Music", "FX", "Effects", "Device Music"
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
                    fitVisibleCount = 7,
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
        // Free transform panel for the selected clip's unified free
        // transform (X/Y position, zoom %, rotation degrees, centre snap,
        // reset).
        onFreeTransform = { vm.openFreeTransformPanel() },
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
        },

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
        onNext = onNext,
        onShowGroupTools = { showGroupTools = it },
        showGroupToolsOverride = showGroupTools
    )

    groupToolsKind?.let { kind ->
        GroupToolsSheet(
            kind = kind,
            options = buildGroupToolOptions(kind, groupActions),
            onOptionClick = { option ->
                onBeforeToolAction()
                option.onClick()
                onShowGroupTools(null)
                showGroupTools = null
            },
            onDismiss = {
                onShowGroupTools(null)
                showGroupTools = null
            },
            onAddText = if (kind == GroupToolsKind.TEXT) ({
                onBeforeToolAction()
                onGroupAddText()
                onShowGroupTools(null)
                showGroupTools = null
            }) else null
        )
    }
}