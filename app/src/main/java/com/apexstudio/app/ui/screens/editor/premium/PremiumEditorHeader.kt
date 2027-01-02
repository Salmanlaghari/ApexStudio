package com.apexstudio.app.ui.screens.editor.premium

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Premium editor header (Prince order, 2 Jan 2027):
 * "top sirf chota Export, title/Saved/1080P hatao" — one compact row with the
 * back arrow and a small Export pill. The "ApexStudio / PREMIUM" title block,
 * the resolution pill, the saved dot and the Fit/Cover/Compare view-mode row
 * are removed from the chrome. View modes stay reachable from the preview's
 * own controls; resolution lives in the export sheet.
 *
 * Legacy parameters are kept so existing call sites compile unchanged; they
 * no longer render chrome.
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PremiumTokens.HeaderGap)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .border(1.dp, PremiumTokens.HairlineStrong, RoundedCornerShape(PremiumTokens.RadiusSmall))
                .background(Color.White.copy(alpha = 0.035f), RoundedCornerShape(PremiumTokens.RadiusSmall))
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.ArrowBack, "Back to projects", Modifier.size(17.dp), PremiumTokens.TextPrimary)
        }

        Spacer(Modifier.weight(1f))

        Box(
            modifier = Modifier
                .height(30.dp)
                .background(PremiumTokens.Aurora, RoundedCornerShape(50))
                .clickable(onClick = onExport)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Export",
                color = PremiumTokens.OnGradient,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(Modifier.width(2.dp))
    }
}

/** Fit / Cover / Compare / ⛶ segmented box. Kept for the preview's own
 *  view-mode controls; no longer rendered inside the header chrome. */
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
                        if (active) PremiumTokens.Aurora else androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(Color.Transparent, Color.Transparent)
                        ),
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
