package com.apexstudio.app.studio.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.R

object StudioColors {
    val Background = Color(0xFF0B0B10)
    val Panel = Color(0xFF15151D)
    val PanelElevated = Color(0xFF1C1C27)
    val InputBg = Color(0xFF101018)
    val Border = Color(0xFF28283A)
    val BorderStrong = Color(0xFF3A3A52)

    val Violet = Color(0xFF8B5CF6)
    val VioletSoft = Color(0xFF7C3AED)
    val Cyan = Color(0xFF00E5FF)
    val CyanMuted = Color(0xFF06B6D4)
    val Emerald = Color(0xFF10B981)
    val Amber = Color(0xFFF59E0B)
    val Rose = Color(0xFFF43F5E)

    val TextPrimary = Color(0xFFF5F6FA)
    val TextSecondary = Color(0xFFA0A4BA)
    val TextMuted = Color(0xFF6B7088)

    val AccentGradient: Brush = Brush.horizontalGradient(
        colors = listOf(Violet, Cyan)
    )

    val AccentGradientDiagonal: Brush = Brush.linearGradient(
        colors = listOf(Violet, CyanMuted, Cyan)
    )
}

val DisplayFontFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold),
)

val BodyFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
)

val MonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
)

private val ApexDarkColorScheme = darkColorScheme(
    primary = StudioColors.Cyan,
    onPrimary = StudioColors.Background,
    primaryContainer = Color(0xFF1E1B36),
    onPrimaryContainer = StudioColors.TextPrimary,
    secondary = StudioColors.Violet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF231D3D),
    onSecondaryContainer = StudioColors.TextPrimary,
    tertiary = StudioColors.Emerald,
    background = StudioColors.Background,
    onBackground = StudioColors.TextPrimary,
    surface = StudioColors.Panel,
    onSurface = StudioColors.TextPrimary,
    surfaceVariant = StudioColors.PanelElevated,
    onSurfaceVariant = StudioColors.TextSecondary,
    outline = StudioColors.Border,
    outlineVariant = StudioColors.BorderStrong,
    error = StudioColors.Rose,
    onError = Color.White,
)

private val ApexTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        color = StudioColors.TextPrimary,
    ),
    titleMedium = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        color = StudioColors.TextPrimary,
    ),
    titleSmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = StudioColors.TextPrimary,
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = StudioColors.TextPrimary,
    ),
    bodySmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        color = StudioColors.TextSecondary,
    ),
    labelMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = StudioColors.TextPrimary,
    ),
    labelSmall = TextStyle(
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        color = StudioColors.TextSecondary,
    ),
)

private val ApexShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

@Composable
fun ApexStudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ApexDarkColorScheme,
        typography = ApexTypography,
        shapes = ApexShapes,
        content = content,
    )
}
