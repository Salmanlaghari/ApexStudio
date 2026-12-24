package com.apex.editor.ui.v2

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object ApexColorsV2 {
    // Background Gradient
    val BgIndigoTop = Color(0xFF0B0F26)
    val BgBlackBottom = Color(0xFF04050A)
    val AmbientGlowCyan = Color(0x2400F0FF)
    val AmbientGlowViolet = Color(0x1F8B5CF6)

    // Glass Surfaces
    val GlassSurface = Color(0xB810142A) // rgba(16, 20, 42, 0.72)
    val GlassSurfaceDense = Color(0xCC10142A) // rgba(16, 20, 42, 0.80)
    val GlassBorderCyan = Color(0x3800F0FF) // rgba(0, 240, 255, 0.22)
    val GlassBorderBright = Color(0x5900F0FF) // rgba(0, 240, 255, 0.35)
    val GlassBorderSubtle = Color(0x1AFFFFFF) // rgba(255, 255, 255, 0.10)
    val GlassInnerHighlight = Color(0x14FFFFFF) // rgba(255, 255, 255, 0.08)

    // Accents
    val CyanAccent = Color(0xFF00F0FF)
    val VioletAccent = Color(0xFF8B5CF6)
    val BlueAccent = Color(0xFF2563EB)

    // Text
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFFCBD5E1)
    val TextMuted = Color(0xFF94A3B8)
    val TextDisabled = Color(0xFF475569)
    val TextOnAccent = Color(0xFF05060A)

    // Timeline Lane Gradients
    val VideoStart = Color(0xFF1D4ED8)
    val VideoEnd = Color(0xFF00F0FF)
    val OverlayStart = Color(0xFF7C3AED)
    val OverlayEnd = Color(0xFFEC4899)
    val TextLaneStart = Color(0xFFD97706)
    val TextLaneEnd = Color(0xFFFACC15)
    val AudioStart = Color(0xFF059669)
    val AudioEnd = Color(0xFF14B8A6)
    val EffectStart = Color(0xFFDB2777)
    val EffectEnd = Color(0xFFF43F5E)

    // Brushes
    val ScreenBackgroundBrush = Brush.verticalGradient(
        colors = listOf(BgIndigoTop, BgBlackBottom)
    )

    val PrimaryAccentBrush = Brush.linearGradient(
        colors = listOf(CyanAccent, VioletAccent)
    )

    val VideoClipBrush = Brush.horizontalGradient(listOf(VideoStart, VideoEnd))
    val OverlayClipBrush = Brush.horizontalGradient(listOf(OverlayStart, OverlayEnd))
    val TextClipBrush = Brush.horizontalGradient(listOf(TextLaneStart, TextLaneEnd))
    val AudioClipBrush = Brush.horizontalGradient(listOf(AudioStart, AudioEnd))
}

object ApexDimensV2 {
    val TopBarHeight = 58.dp
    val FloatingToolbarHeight = 66.dp
    val BottomNavHeight = 64.dp
    val PreviewRadius = 24.dp
    val PanelRadius = 20.dp
    val SheetTopRadius = 28.dp
    val CardRadius = 18.dp
    val ToolbarRadius = 22.dp
    val ScreenHorizontalPadding = 16.dp
}

private val ApexDarkColorScheme = darkColorScheme(
    primary = ApexColorsV2.CyanAccent,
    onPrimary = ApexColorsV2.TextOnAccent,
    secondary = ApexColorsV2.VioletAccent,
    onSecondary = ApexColorsV2.TextPrimary,
    background = ApexColorsV2.BgBlackBottom,
    onBackground = ApexColorsV2.TextPrimary,
    surface = ApexColorsV2.GlassSurface,
    onSurface = ApexColorsV2.TextPrimary,
    outline = ApexColorsV2.GlassBorderCyan
)

val ApexTypographyV2 = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        color = ApexColorsV2.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        color = ApexColorsV2.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = ApexColorsV2.TextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        color = ApexColorsV2.TextSecondary
    )
)

@Composable
fun ApexThemeV2(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ApexDarkColorScheme,
        typography = ApexTypographyV2,
        content = content
    )
}

fun Modifier.apexGlassBackground(
    cornerRadius: Dp = ApexDimensV2.PanelRadius,
    backgroundColor: Color = ApexColorsV2.GlassSurface,
    borderColor: Color = ApexColorsV2.GlassBorderCyan,
    borderWidth: Dp = 1.dp,
    glowColor: Color = ApexColorsV2.AmbientGlowCyan,
    glowElevation: Dp = 12.dp
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.graphicsLayer {
            renderEffect = android.graphics.RenderEffect
                .createBlurEffect(22f, 22f, Shader.TileMode.CLAMP)
                .asComposeRenderEffect()
        }
    } else {
        Modifier
    }
    return this
        .shadow(
            elevation = glowElevation,
            shape = shape,
            ambientColor = glowColor,
            spotColor = glowColor
        )
        .clip(shape)
        .then(blurModifier)
        .background(backgroundColor, shape)
        .border(BorderStroke(borderWidth, borderColor), shape)
}

@Composable
fun ApexGlassPanelV2(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = ApexDimensV2.PanelRadius,
    backgroundColor: Color = ApexColorsV2.GlassSurface,
    borderColor: Color = ApexColorsV2.GlassBorderCyan,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .apexGlassBackground(
                cornerRadius = cornerRadius,
                backgroundColor = backgroundColor,
                borderColor = borderColor
            ),
        content = content
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF04050A)
@Composable
private fun ApexThemeV2Preview() {
    ApexThemeV2 {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ApexColorsV2.ScreenBackgroundBrush)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            ApexGlassPanelV2(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    Text(
                        text = "Obsidian Indigo Glass V2",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Frosted glass panel with cyan-violet glow",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }
    }
}
