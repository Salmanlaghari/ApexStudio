package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.ar.BeautyFaceCache
import com.apexstudio.app.data.media.MediaUriResolver
import com.apexstudio.app.data.media.VideoThumbnailExtractor
import com.apexstudio.app.domain.model.BeautySettings
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * Beauty section embedded in the GPU filter panel (Wave 2).
 *
 * Three sliders — skin smoothing, whitening, eye sharpening — writing into
 * `GpuFilterConfig.beauty`. Rendering is done by `BeautyGlEffect` in the
 * Media3 pipeline; this panel only edits settings and kicks off face
 * detection for the selected clip (one representative frame, cached).
 *
 * Beauty is filter-chain only: no reshaping, no generative AI. The bitmap
 * thumbnail path does not render beauty, so filter thumbnails never show it.
 */
@Composable
fun BeautyPanel(
    clip: MediaClip?,
    beauty: BeautySettings,
    onBeautyChange: (BeautySettings) -> Unit,
    onApplyToAllClips: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // Resolve face geometry when the section is shown for a clip that has
    // beauty enabled. Detection is cached per clip source, so this is cheap
    // on recomposition.
    LaunchedEffect(clip?.id, clip?.uri, beauty.isDefault) {
        val target = clip ?: return@LaunchedEffect
        if (beauty.isDefault) return@LaunchedEffect
        if (BeautyFaceCache.isPrepared(target.id, target.uri)) return@LaunchedEffect
        BeautyFaceCache.prepare(target.id, target.uri) {
            val playableUri = MediaUriResolver
                .resolvePlayableUri(context, target.uri).toString()
            val midMs = target.trimStartMs +
                ((target.trimEndMs - target.trimStartMs) / 2L).coerceAtLeast(0L)
            VideoThumbnailExtractor.extractFrame(context, playableUri, midMs)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Beauty",
                color = ApexPalette.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Apply to all",
                    color = ApexPalette.NeonCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onApplyToAllClips() }
                )
                Spacer(Modifier.width(10.dp))
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Reset Beauty",
                    tint = ApexPalette.TextTertiary,
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .clickable { onBeautyChange(BeautySettings()) }
                )
            }
        }

        BeautySlider(
            title = "Skin Smoothing",
            value = beauty.skinSmooth,
            accentColor = ApexPalette.NeonPink,
            testTag = "beauty_skin_smooth",
            onValueChange = { onBeautyChange(beauty.copy(skinSmooth = it)) },
            onReset = { onBeautyChange(beauty.copy(skinSmooth = 0f)) }
        )
        BeautySlider(
            title = "Whitening",
            value = beauty.whiten,
            accentColor = ApexPalette.NeonAmber,
            testTag = "beauty_whiten",
            onValueChange = { onBeautyChange(beauty.copy(whiten = it)) },
            onReset = { onBeautyChange(beauty.copy(whiten = 0f)) }
        )
        // Beauty Glow one-tap (Prince settings): smoothing high natural,
        // glow medium-high dewy, lips soft rose medium, teeth subtle,
        // warmth halki, face/eye shape zero change.
        Text(
            "✨ Beauty Glow — ek tap",
            color = ApexPalette.NeonCyan,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.clip(CircleShape).clickable {
                onBeautyChange(
                    BeautySettings(
                        skinSmooth = 0.8f, whiten = 0.45f, eyeSharpen = 0f,
                        glow = 0.65f, lips = 0.5f, teeth = 0.35f, warmth = 0.4f
                    )
                )
            }.testTag("beauty_glow_preset")
        )
        BeautySlider(
            title = "Glow (dewy brightening)",
            value = beauty.glow,
            accentColor = ApexPalette.NeonAmber,
            testTag = "beauty_glow",
            onValueChange = { onBeautyChange(beauty.copy(glow = it)) },
            onReset = { onBeautyChange(beauty.copy(glow = 0f)) }
        )
        BeautySlider(
            title = "Lips (soft rose-red)",
            value = beauty.lips,
            accentColor = ApexPalette.NeonPink,
            testTag = "beauty_lips",
            onValueChange = { onBeautyChange(beauty.copy(lips = it)) },
            onReset = { onBeautyChange(beauty.copy(lips = 0f)) }
        )
        BeautySlider(
            title = "Teeth whitening (subtle)",
            value = beauty.teeth,
            accentColor = ApexPalette.NeonCyan,
            testTag = "beauty_teeth",
            onValueChange = { onBeautyChange(beauty.copy(teeth = it)) },
            onReset = { onBeautyChange(beauty.copy(teeth = 0f)) }
        )
        BeautySlider(
            title = "Warmth (warm tone)",
            value = beauty.warmth,
            accentColor = ApexPalette.NeonAmber,
            testTag = "beauty_warmth",
            onValueChange = { onBeautyChange(beauty.copy(warmth = it)) },
            onReset = { onBeautyChange(beauty.copy(warmth = 0f)) }
        )
        BeautySlider(
            title = "Portrait Background Blur (bokeh)",
            value = beauty.portraitBlur,
            accentColor = ApexPalette.NeonCyan,
            testTag = "beauty_portrait_blur",
            onValueChange = { onBeautyChange(beauty.copy(portraitBlur = it)) },
            onReset = { onBeautyChange(beauty.copy(portraitBlur = 0f)) }
        )
        BeautySlider(
            title = "Eye Sharpening",
            value = beauty.eyeSharpen,
            accentColor = ApexPalette.NeonCyan,
            testTag = "beauty_eye_sharpen",
            onValueChange = { onBeautyChange(beauty.copy(eyeSharpen = it)) },
            onReset = { onBeautyChange(beauty.copy(eyeSharpen = 0f)) }
        )

        Text(
            "Works best when the face stays in frame. Shown in the preview and export; filter thumbnails don't include beauty.",
            color = ApexPalette.TextTertiary,
            fontSize = 10.sp
        )
    }
}

/** Slider row following the GpuVideoFilterPanel ColorGradeSlider pattern. */
@Composable
private fun BeautySlider(
    title: String,
    value: Float,
    accentColor: Color,
    testTag: String,
    onValueChange: (Float) -> Unit,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = ApexPalette.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Reset $title",
                    tint = ApexPalette.TextTertiary,
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .clickable { onReset() }
                )
            }
            Text(
                "${(value * 100).toInt()}%",
                color = accentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = ApexPalette.BgBase
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .testTag(testTag)
        )
    }
}

// Beauty Glow CI retrigger (VFR plugin-resolution flake)
// retrigger 2
