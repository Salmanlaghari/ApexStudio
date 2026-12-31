package com.apexstudio.app.ui.screens.editor
import androidx.compose.foundation.layout.widthIn
import com.apexstudio.app.domain.model.OverlayClip

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PictureInPicture
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.filter.HdrSmoothScan
import com.apexstudio.app.domain.model.MaskShape
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.OverlayBlend
import com.apexstudio.app.domain.model.ManualCutoutSettings
import com.apexstudio.app.domain.model.VideoMask
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import java.util.Locale

/**
 * Overlay (PiP) properties panel — the overlay clip's main editing
 * surface, opened from the clip bar's "Properties" action while an
 * overlay is selected.
 *
 * - Opacity, blend mode (Normal / Screen / Multiply / Overlay),
 *   mask shape (None / Rect / Rounded / Circle), border (width +
 *   colour), shadow, flip H/V, volume (video overlays only).
 * - Track picker (OVL1..OVL9) moves the overlay between overlay tracks.
 * - Keyframes: add one at the playhead (captures the current
 *   position/scale/rotation/opacity), tap one to seek to it, delete one.
 * - HDR Overlay: one-tap HDR Smooth Grade (OVERLAY blend) and
 *   Before/After Scan (NORMAL blend + animated LINEAR scan mask).
 *   Both ride the existing gpuFilterConfig / overlayBlend / opacity /
 *   mask paths, so preview and export already render them.
 *
 * Every control is live. Mask shape reuses the existing [VideoMask]
 * system (same numbers the export shader consumes): Rect = full-size
 * rectangle, Circle = full-size ellipse, Rounded = rectangle with a
 * soft feathered edge (VideoMask has no corner-radius field — the
 * feather is the closest approximation and is documented as such).
 * None clears the mask.
 */
/** Visual tokens matching the Photo Edit / PiP Properties dark slate-navy design. */
internal object OverlayPropertiesDesignTokens {
    val Surface = Color(0xFF101B24)
    val CardBg = Color(0xFF14222D)
    val Border = Color(0xFF22323B)
    val Accent = Color(0xFF00E5DF)
    val QUICK_SWATCHES: List<Int> = listOf(
        0xFF9C5CE6.toInt(),
        0xFF2DD4BF.toInt(),
        0xFF65C43F.toInt(),
        0xFFF58B28.toInt()
    )
}

@Composable
fun OverlayPropertiesPanel(
    clip: MediaClip,
    isVideo: Boolean,
    playheadMs: Long,
    onOpacity: (Float) -> Unit,
    // Bug 3: overlay layout (position/scale/rotation) and source trim,
    // both rendered by OverlayEditor - see its KDoc for why three
    // floats go back together and why trim binds to the source window.
    onLayout: (x: Float, y: Float, scale: Float, rotationDeg: Float) -> Unit,
    onTrim: (startMs: Long, endMs: Long) -> Unit,
    onBlend: (OverlayBlend) -> Unit,
    onBlendStrength: (Float) -> Unit = {},
    onMaskShape: (OverlayMaskShape) -> Unit,
    onBorder: (widthFraction: Float, colorArgb: Int) -> Unit,
    onShadow: (Float) -> Unit,
    onFlip: (flipH: Boolean, flipV: Boolean) -> Unit,
    onPhotoEdit: () -> Unit = {},
    onHdrGradeOverlay: () -> Unit = {},
    onBeforeAfterScan: () -> Unit = {},
    onManualCutout: (String, ManualCutoutSettings) -> Unit = { _, _ -> },
    onReplacePhoto: (String) -> Unit = {},
    onRotate: (Float) -> Unit = {},
    onVolume: (Float) -> Unit,
    onTrack: (layer: Int) -> Unit,
    onAddKeyframe: () -> Unit,
    onSeekKeyframe: (Long) -> Unit,
    onRemoveKeyframe: (String) -> Unit,
    onSpeed: (Float) -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mask = clip.mask
    val activeShape = when {
        mask == null || !mask.enabled -> OverlayMaskShape.NONE
        mask.shape == MaskShape.ELLIPSE -> OverlayMaskShape.CIRCLE
        // The detection threshold must stay BELOW the feather ROUNDED
        // writes (ROUNDED_MASK_FEATHER), or a Rounded mask would not
        // round-trip back to the Rounded chip.
        mask.shape == MaskShape.RECTANGLE && mask.feather > ROUNDED_DETECT_THRESHOLD ->
            OverlayMaskShape.ROUNDED
        mask.shape == MaskShape.RECTANGLE -> OverlayMaskShape.RECT
        else -> OverlayMaskShape.NONE
    }
    val borderColors = OverlayPropertiesDesignTokens.QUICK_SWATCHES + listOf(
        0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFE53935.toInt(),
        0xFFFFD600.toInt(), 0xFFEC4899.toInt()
    )

    // Give overlay editing enough room to feel complete on portrait phones.
    // The content scrolls vertically in one place; the 16dp outer padding on
    // each side adds 32dp to the measured sheet height.
    val maxSheetHeight = minOf((LocalConfiguration.current.screenHeightDp * 0.62f).dp, 440.dp)

    Column(
        modifier = modifier
            .widthIn(max = 224.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(OverlayPropertiesDesignTokens.Surface)
            .border(
                1.dp,
                OverlayPropertiesDesignTokens.Border,
                RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .heightIn(max = maxSheetHeight)
            .testTag("overlay-properties-panel-root")
    ) {
        // Header — matches the timeline Properties card ("Properties ⌄").
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Properties",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Edit Overlay",
                    color = OverlayPropertiesDesignTokens.Accent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(OverlayPropertiesDesignTokens.Accent.copy(alpha = 0.14f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Close",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Text(
            text = clip.name,
            color = ApexPalette.TextPrimary.copy(alpha = 0.6f),
            fontSize = 10.sp,
            modifier = Modifier.padding(top = 0.dp, bottom = 4.dp)
        )

        // All edit groups live in one vertical scroll surface, so no controls
        // are hidden behind an undiscoverable horizontal swipe.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .testTag("overlay-properties-panel-content"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Quick properties card — Opacity / Scale / Speed / Volume + colour swatches.
            PropsCard {
                val overlayView = remember(clip) { OverlayClip.from(clip) }
                PanelSliderRow(
                    label = "Opacity",
                    valueLabel = "${(clip.pipOpacity.coerceIn(0f, 1f) * 100).toInt()}%",
                    value = clip.pipOpacity.coerceIn(0f, 1f),
                    onValueChange = onOpacity
                )
                PanelSliderRow(
                    label = "Scale",
                    valueLabel = "${(overlayView.scale * 100).toInt()}%",
                    value = overlayView.scale,
                    valueRange = OverlayClip.MIN_SCALE..OverlayClip.MAX_SCALE,
                    onValueChange = { onLayout(overlayView.x, overlayView.y, it, overlayView.rotationDeg) }
                )
                PanelSliderRow(
                    label = "Speed",
                    valueLabel = "${String.format(Locale.US, "%.2f", clip.speedMultiplier.coerceIn(0.25f, 3f))}x",
                    value = clip.speedMultiplier.coerceIn(0.25f, 3f),
                    valueRange = 0.25f..3f,
                    onValueChange = onSpeed
                )
                if (isVideo) {
                    PanelSliderRow(
                        label = "Volume",
                        valueLabel = "${(clip.overlayVolume * 100).toInt()}%",
                        value = (clip.overlayVolume / 2f).coerceIn(0f, 1f),
                        onValueChange = { onVolume(it * 2f) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OverlayPropertiesDesignTokens.QUICK_SWATCHES.forEach { argb ->
                        val selectedSwatch = clip.overlayBorderColor == argb
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(argb))
                                .border(
                                    if (selectedSwatch) 2.dp else 0.dp,
                                    if (selectedSwatch) Color.White else Color.Transparent,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { onBorder(clip.overlayBorderWidth, argb) }
                        )
                    }
                }
            }

            // HDR Overlay — one-tap grade presets, right after the
            // header/clip name. The grade lands on this overlay layer;
            // Blend / Opacity / Blend strength below (and in the next
            // card) remain the live controls for it.
            PropsCard {
                PanelSectionLabel("HDR Overlay", topPadding = 0.dp)
                Text(
                    text = "Grade overlay layer par lagta hai — neeche Blend aur Opacity se control karo.",
                    color = ApexPalette.TextPrimary.copy(alpha = 0.6f),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PanelChip(
                        label = "HDR Smooth Grade",
                        selected = clip.gpuFilterConfig.activeProfileId == HdrSmoothScan.ID &&
                            clip.overlayBlend == OverlayBlend.OVERLAY,
                        onClick = onHdrGradeOverlay
                    )
                    PanelChip(
                        label = "Before / After Scan",
                        selected = clip.mask?.presetId == "before_after_scan",
                        onClick = onBeforeAfterScan
                    )
                }
            }

            // Transform and source trim.
            PropsCard {
                PanelSectionLabel("Transform & trim", topPadding = 0.dp)
                OverlayEditor(
                    clip = clip,
                    onLayout = onLayout,
                    onTrim = onTrim
                )
            }
            if (!isVideo) {
                PropsCard {
                    PanelSectionLabel("Background replace — haath se", topPadding = 0.dp)
                    Text(
                        text = "Brush se background mitao, photo layer reh jayegi. Erase / Restore, size, invert sab andar hai.",
                        color = ApexPalette.TextPrimary.copy(alpha = 0.6f),
                        fontSize = 11.sp
                    )
                    var showManualBg by remember(clip.id) { mutableStateOf(false) }
                    PanelChip(
                        label = if (clip.manualCutout == null) "✂ Background hatao (brush)" else "✂ Cutout dobara edit karo",
                        selected = clip.manualCutout != null,
                        onClick = { showManualBg = true }
                    )
                    if (showManualBg) {
                        ManualBackgroundReplacePanel(
                            clip = clip,
                            onConfirm = onManualCutout,
                            onReplacePhoto = onReplacePhoto,
                            onOpacity = onOpacity,
                            onCrop = onPhotoEdit,
                            onFlip = onFlip,
                            onRotate = onRotate,
                            onClose = { showManualBg = false }
                        )
                    }
                }
            }
            PropsCard {
                // Opacity — shows the EFFECTIVE opacity at the
                // playhead when the overlay has keyframes (the slider
                // auto-keyframes there), else the base pipOpacity.
                val effectiveOpacity = if (clip.keyframes.keyframes.isNotEmpty()) {
                    clip.keyframes.interpolateAt(playheadMs).opacity
                } else {
                    clip.pipOpacity
                }
                PanelSliderRow(
                    label = "Opacity",
                    valueLabel = "${(effectiveOpacity * 100).toInt()}%",
                    value = effectiveOpacity,
                    onValueChange = onOpacity
                )

                // Splice / blend mode (CapCut-style names, plain words).
                PanelSectionLabel("Splice — blend with video below", topPadding = 0.dp)
                OverlayBlend.entries.chunked(5).forEach { rowBlends ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        rowBlends.forEach { blend ->
                            androidx.compose.foundation.layout.Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (clip.overlayBlend == blend) ApexPalette.NeonCyan else ApexPalette.TextPrimary.copy(alpha = 0.08f))
                                    .clickable { onBlend(blend) }
                                    .padding(horizontal = 2.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = blend.label,
                                    color = if (clip.overlayBlend == blend) Color.Black else ApexPalette.TextPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = if (clip.overlayBlend == blend) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                        repeat(5 - rowBlends.size) {
                            androidx.compose.foundation.layout.Box(modifier = Modifier.weight(1f))
                        }
                    }
                }
                PanelSliderRow(
                    label = "Blend strength",
                    valueLabel = "${(clip.overlayBlendStrength.coerceIn(0f, 1f) * 100).toInt()}%",
                    value = clip.overlayBlendStrength.coerceIn(0f, 1f),
                    onValueChange = onBlendStrength
                )
            }

            // Card 2: Mask + Border + Shadow.
            PropsCard {
        // Mask shape
        PanelSectionLabel("Mask shape")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OverlayMaskShape.entries.forEach { shape ->
                PanelChip(
                    label = shape.label,
                    selected = activeShape == shape,
                    onClick = { onMaskShape(shape) }
                )
            }
        }
        if (activeShape == OverlayMaskShape.ROUNDED) {
            Text(
                text = "Rounded = rectangle with a soft edge (no corner-radius field yet).",
                color = ApexPalette.TextPrimary.copy(alpha = 0.5f),
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        // Border: the slider is 0..1; the stored width is a fraction
        // of the box width, 0..OVERLAY_MAX_BORDER_WIDTH.
        PanelSliderRow(
            label = "Border",
            valueLabel = "${(clip.overlayBorderWidth * 100).toInt()}%",
            value = clip.overlayBorderWidth / OVERLAY_MAX_BORDER_WIDTH,
            onValueChange = { onBorder(it * OVERLAY_MAX_BORDER_WIDTH, clip.overlayBorderColor) }
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            borderColors.forEach { argb ->
                val selected = clip.overlayBorderColor == argb
                val isQuickSwatch = argb in OverlayPropertiesDesignTokens.QUICK_SWATCHES
                val swatchShape = if (isQuickSwatch) RoundedCornerShape(8.dp) else CircleShape
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .size(if (isQuickSwatch) 30.dp else 24.dp)
                        .clip(swatchShape)
                        .background(Color(argb))
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) OverlayPropertiesDesignTokens.Accent
                            else Color.White.copy(alpha = 0.25f),
                            shape = swatchShape
                        )
                        .clickable {
                            onBorder(clip.overlayBorderWidth, argb)
                        }
                )
            }
        }

        // Shadow
        PanelSliderRow(
            label = "Shadow",
            valueLabel = "${(clip.overlayShadow * 100).toInt()}%",
            value = clip.overlayShadow,
            onValueChange = onShadow
        )
            } // Card 2

            // Card 3: Flip + Volume + Track.
            PropsCard {
        // Flip
        PanelSectionLabel("Flip")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PanelChip(
                label = "Flip H",
                selected = clip.overlayFlipH,
                onClick = { onFlip(!clip.overlayFlipH, clip.overlayFlipV) }
            )
            PanelChip(
                label = "Flip V",
                selected = clip.overlayFlipV,
                onClick = { onFlip(clip.overlayFlipH, !clip.overlayFlipV) }
            )
        }

        // Volume (video overlays only — images have no audio).
        if (!isVideo) {
            PanelChip(
                label = "Photo Edit",
                selected = false,
                onClick = onPhotoEdit
            )
        }
        if (isVideo) {
            PanelSliderRow(
                label = "Volume",
                valueLabel = "${(clip.overlayVolume * 100).toInt()}%",
                value = clip.overlayVolume / 2f,
                onValueChange = { onVolume(it * 2f) }
            )
        }

        // Track picker (OVL1..OVL9).
        PanelSectionLabel("Layer order — bara number = sab se upar (front)")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            (1..9).forEach { layer ->
                PanelChip(
                    label = "OVL$layer",
                    selected = clip.trackIndex == layer,
                    onClick = { onTrack(layer) }
                )
            }
        }
            } // Card 3

            // Card 4: Keyframes (position / scale / rotation / opacity).
            PropsCard {
        // Keyframes: position / scale / rotation / opacity.
        PanelSectionLabel("Keyframes")
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(ApexPalette.NeonPurple.copy(alpha = 0.18f))
                    .border(1.dp, ApexPalette.NeonPurple.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .clickable { onAddKeyframe() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = null,
                    tint = ApexPalette.NeonPurple,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Add at ${formatOverlayKfTime(playheadMs)}",
                    color = ApexPalette.NeonPurple,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "${clip.keyframes.keyframes.size} keyframe(s)",
                color = ApexPalette.TextPrimary.copy(alpha = 0.6f),
                fontSize = 12.sp
            )
        }
        if (clip.keyframes.keyframes.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                clip.keyframes.keyframes.forEach { kf ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .clickable { onSeekKeyframe(kf.timeMs) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "◆ ${formatOverlayKfTime(kf.timeMs)}",
                            color = ApexPalette.NeonCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "x ${String.format(Locale.US, "%.2f", kf.translateX)} · " +
                                    "y ${String.format(Locale.US, "%.2f", kf.translateY)} · " +
                                    "${(kf.scale * 100).toInt()}% · ${kf.rotationDeg.toInt()}°",
                            color = ApexPalette.TextPrimary.copy(alpha = 0.6f),
                            fontSize = 11.sp
                        )
                        IconButton(
                            onClick = { onRemoveKeyframe(kf.id) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Delete keyframe",
                                tint = Color(0xFFE53935),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
            } // Card 4
        } // Vertically scrollable control groups
    }
}

/** Maximum overlay border width, as a fraction of the box width. */
private const val OVERLAY_MAX_BORDER_WIDTH = 0.05f

/** Feather a Rounded mask writes (see OverlayMaskShape.ROUNDED). */
private const val ROUNDED_MASK_FEATHER = 0.08f

/**
 * Feather threshold for detecting a Rounded mask. Must stay below
 * [ROUNDED_MASK_FEATHER] so a Rounded mask round-trips, and above 0
 * so a sharp Rect (feather 0) is not misread as Rounded.
 */
private const val ROUNDED_DETECT_THRESHOLD = 0.02f

/** Mask shapes offered by the overlay properties panel. */
enum class OverlayMaskShape(val label: String) {
    NONE("None"),
    RECT("Rect"),
    ROUNDED("Rounded"),
    CIRCLE("Circle");

    /** The [VideoMask] this shape maps to (null = clear the mask). */
    fun toVideoMask(): VideoMask? = when (this) {
        NONE -> null
        RECT -> VideoMask(
            shape = MaskShape.RECTANGLE, centerX = 0.5f, centerY = 0.5f,
            sizeX = 1f, sizeY = 1f, feather = 0f, invert = false,
            opacity = 1f, enabled = true
        )
        ROUNDED -> VideoMask(
            shape = MaskShape.RECTANGLE, centerX = 0.5f, centerY = 0.5f,
            sizeX = 1f, sizeY = 1f, feather = ROUNDED_MASK_FEATHER, invert = false,
            opacity = 1f, enabled = true
        )
        CIRCLE -> VideoMask(
            shape = MaskShape.ELLIPSE, centerX = 0.5f, centerY = 0.5f,
            sizeX = 1f, sizeY = 1f, feather = 0f, invert = false,
            opacity = 1f, enabled = true
        )
    }
}

@Composable
private fun PanelSectionLabel(text: String, topPadding: Dp = 16.dp) {
    Text(
        text = text,
        color = ApexPalette.TextPrimary,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = topPadding, bottom = 8.dp)
    )
}

@Composable
private fun PropsCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(OverlayPropertiesDesignTokens.CardBg)
            .border(1.dp, OverlayPropertiesDesignTokens.Border, RoundedCornerShape(12.dp))
            .padding(12.dp),
        content = content
    )
}

@Composable
private fun PanelSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(text = valueLabel, color = OverlayPropertiesDesignTokens.Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
    Slider(
        value = value.coerceIn(valueRange.start, valueRange.endInclusive),
        valueRange = valueRange,
        onValueChange = onValueChange,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = OverlayPropertiesDesignTokens.Accent,
            inactiveTrackColor = Color(0xFF24333C)
        ),
        modifier = Modifier.fillMaxWidth().height(28.dp)
    )
}

@Composable
private fun PanelChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) ApexPalette.NeonCyan
                else ApexPalette.TextPrimary.copy(alpha = 0.08f)
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color.Black else ApexPalette.TextPrimary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

private fun formatOverlayKfTime(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0L)
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format(Locale.US, "%d:%02d", min, sec)
}
