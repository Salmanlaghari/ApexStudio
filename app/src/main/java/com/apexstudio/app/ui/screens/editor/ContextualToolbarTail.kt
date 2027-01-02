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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import com.apexstudio.app.ui.components.PremiumGroupedButton
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * Bottom feature menu / clip-tool bar, Flow Premium V2 'Obsidian Indigo Glass'
 * (Prince, 2 Jan 2027).
 *
 * Shape and design (not just colours):
 *  - Floating glass dock: 24dp rounded capsule panel with vertical indigo glass
 *    fill, 1px cyan-violet-magenta aurora border, soft ambient glow shadow and
 *    side margins so it reads as a floating dock, not a black strip.
 *  - Each tool is its own rounded item; the selected tool gets an aurora
 *    gradient pill fill + cyan-violet border + cyan icon + bold white label
 *    (clear selected state). Unselected tools use slate outline icons and
 *    slate labels.
 *  - Labels wrap to 2 lines (softWrap) and items keep a 64-68dp width in a
 *    horizontally scrollable row, so "Mega Pack", "Colour & CC" and
 *    "Auto Template" show their full name instead of getting cut.
 *  - [leadingContent] (collapse chevron) stays fixed while items scroll, and
 *    edge fades blend to the glass fill.
 */
@Composable
internal fun ToolbarBarRow(
    items: List<CtxToolItem>,
    surfaceColor: Color,
    modifier: Modifier = Modifier,
    leadingContent: @Composable (RowScope.() -> Unit)? = null,
    itemWidth: androidx.compose.ui.unit.Dp = 68.dp,
    compact: Boolean = false,
    fitVisibleCount: Int? = null,
    selectedLabel: String? = null,
    barHeight: androidx.compose.ui.unit.Dp = 66.dp,
    roundedSurface: Boolean = false
) {
    val dockShape = RoundedCornerShape(24.dp)
    val itemShape = RoundedCornerShape(16.dp)
    val glassFill = Brush.verticalGradient(
        listOf(Color(0xD9141A33), Color(0xF7070A16))
    )
    val auroraBorder = Brush.linearGradient(
        listOf(Color(0x9900F0FF), Color(0x778B5CF6), Color(0x55FF4DCE))
    )
    val selectedFill = Brush.verticalGradient(
        listOf(Color(0x3800F0FF), Color(0x308B5CF6))
    )
    val selectedBorder = Brush.linearGradient(
        listOf(Color(0xFF00F0FF), Color(0xFF8B5CF6))
    )
    val fadeEdge = Color(0xF7070A16)
    val slate = Color(0xFFCBD5E1)
    val slateDisabled = Color(0x66CBD5E1)
    val cyan = Color(0xFF00F0FF)
    val white = Color(0xFFF8FAFC)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        val leadingWidth = if (leadingContent != null) 44.dp else 0.dp
        val targetWidth = when {
            fitVisibleCount != null -> ((maxWidth - leadingWidth - 8.dp).coerceAtLeast(0.dp) /
                fitVisibleCount.coerceAtLeast(1).toFloat()).coerceIn(52.dp, itemWidth)
            // Scrollable items keep a full readable width; compact mode no
            // longer squeezes 9+ tools into tiny cut labels.
            else -> itemWidth
        }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .shadow(
                    elevation = 16.dp,
                    shape = dockShape,
                    ambientColor = Color(0x6600F0FF),
                    spotColor = Color(0x668B5CF6)
                )
                .clip(dockShape)
                .background(glassFill)
                .border(1.dp, auroraBorder, dockShape)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingContent != null) {
                leadingContent()
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items.forEach { item ->
                        val isSelected = item.label == selectedLabel
                        Box(
                            modifier = Modifier
                                .padding(vertical = 5.dp)
                                .width(targetWidth)
                                .fillMaxHeight()
                                .clip(itemShape)
                                .then(
                                    if (isSelected) {
                                        Modifier
                                            .background(selectedFill)
                                            .border(1.dp, selectedBorder, itemShape)
                                    } else Modifier
                                )
                                .clickable(
                                    enabled = item.enabled,
                                    role = Role.Button,
                                    onClick = item.onClick
                                )
                                .testTag("toolbar_${item.label}")
                                .semantics {
                                    contentDescription = item.contentDescription ?: item.label
                                    selected = isSelected
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            ) {
                                if (item.icon != null) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = null,
                                        tint = when {
                                            !item.enabled -> slateDisabled
                                            isSelected -> cyan
                                            else -> slate
                                        },
                                        modifier = Modifier.size(if (compact) 19.dp else 21.dp)
                                    )
                                    Spacer(Modifier.height(2.dp))
                                } else if (item.glyph != null) {
                                    Text(
                                        text = item.glyph!!,
                                        color = if (isSelected) cyan else slate,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Spacer(Modifier.height(2.dp))
                                }
                                Text(
                                    text = item.label,
                                    color = when {
                                        !item.enabled -> slateDisabled
                                        isSelected -> white
                                        else -> slate
                                    },
                                    fontSize = if (compact) 9.sp else 10.sp,
                                    lineHeight = if (compact) 10.sp else 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 2,
                                    softWrap = true,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                // Edge fades matched to the glass fill (no touch handling).
                Box(
                    Modifier.align(Alignment.CenterStart)
                        .width(14.dp).fillMaxHeight()
                        .background(Brush.horizontalGradient(listOf(fadeEdge, Color.Transparent)))
                )
                Box(
                    Modifier.align(Alignment.CenterEnd)
                        .width(14.dp).fillMaxHeight()
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, fadeEdge)))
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
            onChange = onFadeInChange,
            mutedColor = ApexPalette.TextMuted
        )
        Spacer(Modifier.height(8.dp))
        FadeSliderRow(
            label = "Fade out",
            valueMs = track.fadeOutMs,
            maxMs = 10_000L,
            onChange = onFadeOutChange,
            mutedColor = ApexPalette.TextMuted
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
    onChange: (Long) -> Unit,
    mutedColor: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = mutedColor, fontSize = 12.sp, modifier = Modifier.width(64.dp))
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
    // Resolved overlay video hints, shared with the Photo Properties open
    // predicate so open and render use the same "is this a photo" logic.
    overlayIsVideo: Map<String, Boolean> = emptyMap(),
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
    onMoreToolsChange: (Boolean) -> Unit = {},
    onWatermark: () -> Unit = {},
    onBeatSync: () -> Unit = {},
    onObjectTracking: () -> Unit = {},
    premiumWatermark: Boolean = true,
    premiumAiUpscale: Boolean = true,
    premiumBeatSync: Boolean = true,
    premiumObjectTracking: Boolean = true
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
        onGroupAddText = {
            val clip = state.project?.clips?.firstOrNull {
                it.id == state.selectedClipId && it.trackIndex == 0 &&
                    (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE)
            } ?: state.project?.clips?.firstOrNull {
                it.trackIndex == 0 && (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE)
            } ?: state.project?.clips?.firstOrNull()
            if (clip != null) {
                vm.addTextOverlay(clip.id)
            } else {
                android.widget.Toast.makeText(
                    context, "Add a video clip first, then add text", android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        },
        onDraw = onDraw,
        onEffects = onEffectsWorkspace,
        onStickers = { vm.openStickerPanel() },
        editorLayout = state.editorLayout,
        onNovaLayers = { vm.openNovaLayers() },
        onStockLibrary = { vm.openStockLibrary() },
        onLyricBroll = { vm.openLyricBrollPanel() },
        onUpscaleSheet = { vm.openUpscaleSheet() },
        onWatermark = onWatermark,
        onBeatSync = onBeatSync,
        onObjectTracking = onObjectTracking,
        premiumWatermark = premiumWatermark,
        premiumAiUpscale = premiumAiUpscale,
        premiumBeatSync = premiumBeatSync,
        premiumObjectTracking = premiumObjectTracking,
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
        onAutoEdit = { vm.openAutoEditPanel() },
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
        onOpacity = { vm.openOpacityPanel() },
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
        onPhotoProperties = { vm.openPhotoPropertiesPanel(overlayIsVideo) },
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
        onFreeTransform = { vm.openFreeTransformPanel() }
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
