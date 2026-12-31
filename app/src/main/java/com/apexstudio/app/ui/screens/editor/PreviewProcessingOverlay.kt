package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * A legible, screen-reader-announced processing state rendered as a slim
 * strip pinned to the bottom of the preview (directly above the timeline/dock).
 *
 * The preview stays visible behind the strip. Previously this was a full-screen
 * dimmed card that hid the preview (and made "Enhancing video" cover it); now
 * the progress is a small translucent strip with a thin progress bar.
 */
@Composable
internal fun PreviewProcessingOverlay(
    title: String,
    status: String,
    progress: Float?,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null,
) {
    val safeProgress = progress?.coerceIn(0f, 1f)
    val accessibilityStatus = if (safeProgress == null) "$title. $status" else
        "$title. $status. ${(safeProgress * 100).toInt()} percent complete"
    // Overlay the whole stage (so progress keeps its position relative to the
    // preview it describes) but paint only a narrow strip at the BOTTOM of the
    // preview, directly above the timeline/dock. Previously this was a full
    //-screen dimmed card that hid the preview; now the preview stays visible.
    Box(
        modifier = modifier
            .fillMaxSize()
            .semantics(mergeDescendants = true) {
                contentDescription = accessibilityStatus
                liveRegion = LiveRegionMode.Polite
                safeProgress?.let { progressBarRangeInfo = ProgressBarRangeInfo(it, 0f..1f) }
            }
            .testTag("preview_processing_overlay"),
    ) {
        // Slim translucent scrim behind the strip so the copy stays readable
        // over moving video without hiding the preview itself.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f))
                .testTag("preview_processing_strip")
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xF20B1020))
                .border(1.dp, ApexPalette.NeonCyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .testTag("preview_processing_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (safeProgress == null) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = ApexPalette.NeonCyan,
                        strokeWidth = 2.dp
                    )
                } else {
                    CircularProgressIndicator(
                        progress = { safeProgress },
                        modifier = Modifier.size(18.dp),
                        color = ApexPalette.NeonCyan,
                        trackColor = ApexPalette.NeonCyan.copy(alpha = 0.22f),
                        strokeWidth = 2.dp
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = ApexPalette.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = status,
                            color = ApexPalette.TextPrimary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        safeProgress?.let {
                            Text(
                                text = "${(it * 100).toInt()}%",
                                color = ApexPalette.NeonCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("preview_processing_percentage")
                            )
                        }
                    }
                    if (safeProgress != null) {
                        LinearProgressIndicator(
                            progress = { safeProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = ApexPalette.NeonCyan,
                            trackColor = ApexPalette.NeonCyan.copy(alpha = 0.22f)
                        )
                    }
                }
                onCancel?.let { cancel ->
                    TextButton(
                        onClick = cancel,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("preview_processing_cancel")
                    ) {
                        Text("Cancel", color = ApexPalette.NeonCyan, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
