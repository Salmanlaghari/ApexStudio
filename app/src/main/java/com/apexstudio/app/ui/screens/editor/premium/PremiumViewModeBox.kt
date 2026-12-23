package com.apexstudio.app.ui.screens.editor.premium

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

@Composable
fun PremiumViewModeBox(
    isCoverMode: Boolean,
    onSelectFit: () -> Unit,
    onSelectCover: () -> Unit,
    onFullscreenToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(listOf(ApexPalette.BgSurface, ApexPalette.BgElevated)))
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp))
            .padding(horizontal = 2.dp, vertical = 3.dp)
            .height(PremiumTokens.ViewBoxHeight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ViewModeSegment(
            label = PremiumViewMode.FIT.label,
            isActive = !isCoverMode,
            description = "Preview fit mode",
            onClick = onSelectFit
        )
        ViewModeSegment(
            label = PremiumViewMode.COVER.label,
            isActive = isCoverMode,
            description = "Preview cover mode",
            onClick = onSelectCover
        )
        Box(
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .size(22.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onFullscreenToggle, role = Role.Button)
                .semantics { contentDescription = "Toggle fullscreen" },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Fullscreen,
                contentDescription = null,
                tint = ApexPalette.TextSecondary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun ViewModeSegment(
    label: String,
    isActive: Boolean,
    description: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(22.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isActive) Brush.linearGradient(listOf(ApexPalette.Accent, ApexPalette.AccentSecondary))
                else Brush.verticalGradient(listOf(ApexPalette.BgElevated, ApexPalette.BgElevated))
            )
            .border(
                width = 1.dp,
                color = if (isActive) ApexPalette.Accent.copy(alpha = 0.5f) else ApexPalette.BorderGlass,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick, role = Role.Button)
            .semantics { contentDescription = description }
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isActive) ApexPalette.OnAccent else ApexPalette.TextSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
