package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * Compact bottom sheet for editor tool panels (Quality, Watermark, Beat Sync,
 * Object Tracking, Lyric B-Roll, ...).
 *
 * Hard requirements for every device-reported panel bug (design PR #669 vs
 * actual device):
 *  - rendered BELOW the preview and ABOVE the timeline/dock: the sheet is
 *    pinned to the bottom of the editor content area, never centred and never
 *    full-screen, so it cannot cover the preview, the timeline or the dock;
 *  - content is scrollable so nothing is cut off on small phones;
 *  - default text sizes (12-16sp) so previews are never crushed;
 *  - every action is at normal touch size (44dp+) and buttons are premium
 *    purple, not flat cyan.
 *
 * The sheet is anchored to the bottom of whatever [modifier] region it is
 * placed in and reserves room for the system navigation bar automatically.
 * Tapping outside the card dismisses it; the card itself swallows taps.
 */
@Composable
fun EditorCompactBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 520.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .testTag("compact_sheet_tap_outside")
            .clickable(
                onClick = onDismiss
            )
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (maxHeight < Dp.Infinity) Modifier.heightIn(max = maxHeight) else Modifier)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .background(ApexPalette.BgSurface.copy(alpha = 0.99f))
                    .border(
                        1.dp,
                        ApexPalette.NeonPurple.copy(alpha = 0.45f),
                        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                    )
                    .testTag("compact_sheet_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    content()
                }
            }
        }
    }
}

/**
 * Applies a test tag when non-null, resolving the [testTag] modifier extension
 * in a plain extension scope (avoids ambiguous resolution inside `.then` lambdas).
 */
private fun Modifier.withTestTag(tag: String?): Modifier = if (tag != null) testTag(tag) else this

/** Sheet header with the compact, readable title and a normal-size Close button. */
@Composable
fun EditorCompactSheetHeader(
    title: String,
    subtitle: String? = null,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = ApexPalette.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = ApexPalette.TextTertiary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        EditorCompactActionButton(label = "Close", onClick = onClose)
    }
}

/** Premium purple primary/secondary action used inside every compact sheet. */
@Composable
fun EditorCompactActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    tag: String? = null
) {
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) ApexPalette.NeonPurple.copy(alpha = 0.24f)
                else ApexPalette.NeonPurple.copy(alpha = 0.16f)
            )
            .border(
                1.dp,
                if (selected) ApexPalette.NeonPurple else ApexPalette.NeonPurple.copy(alpha = 0.55f),
                RoundedCornerShape(12.dp)
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .withTestTag(tag)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (selected) ApexPalette.NeonPurple else ApexPalette.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** Premium purple primary action used by editor panels/dock/toolbars (replaces
 * flat cyan primary buttons). Normal 44dp+ touch size, purple-tinted surface,
 * purple border, readable primary text.
 */
@Composable
fun PremiumActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    tag: String? = null
) {
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.NeonPurple.copy(alpha = 0.18f))
            .border(1.dp, ApexPalette.NeonPurple.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .withTestTag(tag)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ApexPalette.NeonPurple,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = label,
                color = ApexPalette.NeonPurple,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/** Secondary ghost action (Cancel / Remove) in compact sheets. */
@Composable
fun EditorCompactGhostButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = ApexPalette.TextSecondary,
    tag: String? = null
) {
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgElevated.copy(alpha = 0.7f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .withTestTag(tag)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (enabled) tint else ApexPalette.TextTertiary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}