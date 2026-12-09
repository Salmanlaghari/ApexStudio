package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.presentation.viewmodel.isBackgroundRemovalSupported
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * Background Removal panel (PR-A, preview matte only).
 *
 * One control: the per-clip enable switch. The copy is explicit that
 * the effect is preview-only for now and that export is blocked
 * while it is on — the export preflight enforces the same rule, so
 * the matte can never be silently dropped from an exported video.
 * Feather / spill controls arrive with PR-C and are intentionally
 * absent here.
 */
@Composable
fun BackgroundRemovalPanel(
    clip: MediaClip?,
    previewError: String?,
    onToggle: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(Color(0xFF141420))
            .border(1.dp, Color(0xFF2A2A3E), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.AutoFixHigh,
                contentDescription = null,
                tint = ApexPalette.NeonCyan,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Background Removal",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .weight(1f)
            )
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close",
                    tint = Color.White.copy(alpha = 0.7f)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        when {
            clip == null -> {
                Text(
                    text = "Select a clip to remove its background.",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp
                )
            }
            !clip.isBackgroundRemovalSupported() -> {
                Text(
                    text = "Background removal works on main-track video clips only.",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp
                )
            }
            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Remove background in preview",
                        color = Color.White,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = clip.backgroundRemoval.enabled,
                        onCheckedChange = onToggle
                    )
                }
                if (previewError != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = previewError,
                        color = Color(0xFFFF8080),
                        fontSize = 12.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Preview only — the removed background is not in exported videos yet. " +
                "Export stays blocked while this is on for a clip, so nothing is silently lost.",
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 11.sp
        )
    }
}
