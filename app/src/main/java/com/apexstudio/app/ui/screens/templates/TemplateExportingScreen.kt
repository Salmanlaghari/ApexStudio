package com.apexstudio.app.ui.screens.templates

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.ui.theme.ApexPalette
import kotlin.math.min

/**
 * Premium advanced exporting screen.
 *
 * "Exporting... please don't close the app" header, live preview frame,
 * real % ring + bar, stage labels, ETA, spec chips, cancel with
 * confirmation, and completion / failure states.
 */
@Composable
fun TemplateExportingScreen(
    templateName: String,
    context: Context = LocalContext.current,
    onBack: () -> Unit,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var state by remember { mutableStateOf(ExportState.Preparing) }
    var progress by remember { mutableFloatStateOf(0f) }
    var stageLabel by remember { mutableStateOf("Preparing export…") }
    var etaMs by remember { mutableLongStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmCancel by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ApexPalette.BgBase)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        // Header: "Exporting... please don't close the app".
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ApexPalette.BgElevated)
            ) {
                Icon(
                    Icons.Default.ArrowBack,
                    contentDescription = "Back",
                    tint = ApexPalette.TextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    templateName,
                    color = ApexPalette.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    "Exporting… please don't close the app",
                    color = ApexPalette.TextSecondary,
                    fontSize = 12.sp
                )
            }
            if (state == ExportState.Exporting) {
                IconButton(onClick = { confirmCancel = true }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Cancel",
                        tint = ApexPalette.TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Live preview frame (placeholder) + % ring.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ApexPalette.BgElevated)
                .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val arcCenter = center
                val radius = min(size.width, size.height) / 2f
                drawArc(
                    color = Color(0xFF00E5FF),
                    startAngle = 270f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    style = Stroke(width = 6.dp.toPx()),
                    topLeft = Offset(arcCenter.x - radius, arcCenter.y - radius),
                    size = Size(radius * 2, radius * 2)
                )
            }
            Text(
                "${(progress * 100).toInt()}%",
                color = ApexPalette.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stageLabel, color = ApexPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(
                if (etaMs > 0) "ETA ${formatEta(etaMs)}" else "—",
                color = ApexPalette.TextSecondary,
                fontSize = 13.sp
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = Color(0xFF00E5FF)
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Spec chips.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            specChip("9:16")
            specChip("1080p")
            specChip("30 fps")
            specChip("H.264")
            specChip("Music matched")
        }
        Spacer(modifier = Modifier.height(24.dp))

        // Action.
        when (state) {
            ExportState.Complete -> {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Check, contentDescription = "Complete", tint = Color(0xFF00E5FF), modifier = Modifier.size(40.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Export complete", color = ApexPalette.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Text("Done", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
            ExportState.Failed -> {
                Text(error ?: "Export failed", color = ApexPalette.Danger, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = onBack, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Retry", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(onClick = onDone, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Done", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            else -> {
                Button(
                    onClick = { if (state == ExportState.Exporting) onCancel() else onBack() },
                    enabled = state != ExportState.Exporting,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text(
                        if (state == ExportState.Exporting) "Cancel export" else "Cancel",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    // Cancel confirmation dialog.
    if (confirmCancel) {
        CancelConfirmDialog(
            onConfirm = {
                confirmCancel = false
                onCancel()
                state = ExportState.Failed
                error = "Export cancelled"
            },
            onDismiss = { confirmCancel = false }
        )
    }
}

@Composable
private fun specChip(label: String) {
    Box(
        modifier = Modifier
            .width(70.dp)
            .height(32.dp)
            .background(ApexPalette.BgElevated)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = ApexPalette.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

private fun formatEta(ms: Long): String {
    val sec = ms / 1000
    return if (sec < 60) "${sec}s" else "${sec / 60}m ${sec % 60}s"
}

@Composable
private fun CancelConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cancel export?") },
        text = { Text("The exported video will not be saved. Continue?") },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Cancel export") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Keep exporting") }
        }
    )
}

/** Export state machine. */
enum class ExportState {
    Preparing, Exporting, Complete, Failed
}
