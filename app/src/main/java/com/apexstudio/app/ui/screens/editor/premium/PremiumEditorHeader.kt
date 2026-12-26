package com.apexstudio.app.ui.screens.editor.premium

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Two-row compact header.
 *
 * One row could not fit back + title + view modes + resolution + Export on a
 * 360dp phone: "ApexStudio" was cut to "ApexStudi" and the Export pill was
 * squeezed vertical at the right edge (Prince device screenshot, 20 Dec
 * 2026). Row 1 is back / title / resolution / Export; row 2 is the
 * Fit/Cover/Compare/Fullscreen segmented box at full width, so every
 * control is fully visible with a real tap target.
 */
@Composable
fun PremiumEditorHeader(
    viewMode: PremiumViewMode,
    onViewModeChange: (PremiumViewMode) -> Unit,
    modifier: Modifier = Modifier,
    resolutionLabel: String = "1080P · 30",
    resolutionOptions: List<String> = emptyList(),
    onSelectResolution: (String) -> Unit = {},
    /** When set, tapping the resolution pill opens the export settings sheet. */
    onResolutionClick: (() -> Unit)? = null,
    onBack: () -> Unit = {},
    onExport: () -> Unit = {},
    saved: Boolean = true
) {
    var showResolutionMenu by remember { mutableStateOf(false) }
    Column(
        modifier = modifier.premiumGlass(
            shape = RoundedCornerShape(PremiumTokens.RadiusCard),
            contentPadding = PremiumTokens.HeaderPadding
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PremiumTokens.HeaderGap)
        ) {
            Box(
                modifier = Modifier
                    .size(PremiumTokens.HeaderIcon)
                    .border(1.dp, PremiumTokens.HairlineStrong, RoundedCornerShape(PremiumTokens.RadiusSmall))
                    .background(Color.White.copy(alpha = 0.035f), RoundedCornerShape(PremiumTokens.RadiusSmall))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.ArrowBack, "Back to projects", Modifier.size(17.dp), PremiumTokens.TextPrimary)
            }

            Column(Modifier.width(104.dp)) {
                Text(
                    "ApexStudio",
                    style = TextStyle(brush = PremiumTokens.Aurora, fontWeight = FontWeight.ExtraBold, fontSize = PremiumTokens.V2TitleSize.sp),
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    "PREMIUM",
                    color = PremiumTokens.TextTertiary,
                    fontSize = 7.sp,
                    letterSpacing = 1.1.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(Modifier.weight(1f))

            Box {
                Box(
                    modifier = Modifier
                        .border(1.dp, PremiumTokens.HairlineStrong, CircleShape)
                        .clickable(enabled = onResolutionClick != null || resolutionOptions.isNotEmpty()) {
                            if (onResolutionClick != null) onResolutionClick() else showResolutionMenu = true
                        }
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                ) {
                    Text(
                        resolutionLabel,
                        color = PremiumTokens.TextPrimary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                DropdownMenu(
                    expanded = showResolutionMenu && onResolutionClick == null,
                    onDismissRequest = { showResolutionMenu = false }
                ) {
                    resolutionOptions.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option, color = PremiumTokens.TextPrimary, fontSize = 11.sp) },
                            onClick = {
                                showResolutionMenu = false
                                onSelectResolution(option)
                            }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .background(PremiumTokens.Aurora, CircleShape)
                    .clickable(onClick = onExport)
                    .padding(horizontal = 13.dp, vertical = 8.dp)
            ) {
                Text(
                    "Export",
                    color = PremiumTokens.OnGradient,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            if (saved) {
                Box(
                    Modifier.size(6.dp).background(PremiumTokens.Emerald, CircleShape)
                )
            }
        }

        PremiumViewModeBox(
            viewMode = viewMode,
            onViewModeChange = onViewModeChange,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Fit / Cover / Compare / ⛶ segmented box, full width under the title row. */
@Composable
fun PremiumViewModeBox(
    viewMode: PremiumViewMode,
    onViewModeChange: (PremiumViewMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(30.dp)
            .border(1.dp, PremiumTokens.HairlineStrong, RoundedCornerShape(11.dp))
            .background(Color.White.copy(alpha = 0.035f), RoundedCornerShape(11.dp))
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PremiumViewMode.entries.forEach { mode ->
            val active = mode == viewMode
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(24.dp)
                    .background(
                        if (active) PremiumTokens.Aurora else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { onViewModeChange(mode) }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                if (mode == PremiumViewMode.FULLSCREEN) {
                    Icon(
                        Icons.Rounded.Fullscreen, "Toggle fullscreen",
                        Modifier.size(13.dp),
                        if (active) PremiumTokens.OnGradient else PremiumTokens.TextSecondary
                    )
                } else {
                    Text(
                        mode.label,
                        color = if (active) PremiumTokens.OnGradient else PremiumTokens.TextSecondary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
