package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.stabilization.AndroidStabilizationSource
import com.apexstudio.app.data.stabilization.StabilizationAvailability
import com.apexstudio.app.data.stabilization.StabilizationCache
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.StabilizationSettings
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * Stabilization section (Wave 3) embedded in the GPU filter panel.
 *
 * Gyro-based only: the toggle is enabled only when analysis found
 * usable gyro metadata in this clip's source. When there is none, the
 * panel says so plainly and the toggle stays disabled — stabilization
 * is never faked.
 */
@Composable
fun StabilizationPanel(
    clip: MediaClip?,
    settings: StabilizationSettings,
    onSettingsChange: (StabilizationSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cacheVersion by StabilizationCache.version.collectAsState()

    val availability = if (clip == null) StabilizationAvailability.UNKNOWN else {
        // Read after cacheVersion so recompositions track cache changes.
        @Suppress("UNUSED_EXPRESSION")
        cacheVersion
        StabilizationCache.availability(clip.id, clip.uri)
    }

    // Start analysis when the panel shows a clip that has not been
    // analyzed yet. Runs in this composition's scope; leaving the
    // panel cancels it and the cache entry resets to UNKNOWN.
    LaunchedEffect(clip?.id, clip?.uri) {
        val target = clip ?: return@LaunchedEffect
        if (StabilizationCache.isPrepared(target.id, target.uri)) return@LaunchedEffect
        if (StabilizationCache.availability(target.id, target.uri) ==
            StabilizationAvailability.ANALYZING
        ) return@LaunchedEffect
        StabilizationCache.prepare(target.id, target.uri) {
            AndroidStabilizationSource.open(context, target.uri)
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
                "Stabilization",
                color = ApexPalette.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Switch(
                checked = settings.enabled && availability == StabilizationAvailability.AVAILABLE,
                onCheckedChange = { onSettingsChange(settings.copy(enabled = it)) },
                enabled = availability == StabilizationAvailability.AVAILABLE,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ApexPalette.NeonCyan,
                    checkedTrackColor = ApexPalette.BgGlass
                ),
                modifier = Modifier.testTag("stabilization_toggle")
            )
        }

        when (availability) {
            StabilizationAvailability.UNKNOWN, StabilizationAvailability.ANALYZING -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = ApexPalette.NeonCyan,
                        modifier = Modifier.height(14.dp).width(14.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Analyzing gyro data…",
                        color = ApexPalette.TextTertiary,
                        fontSize = 11.sp,
                        modifier = Modifier.testTag("stabilization_status")
                    )
                }
            }
            StabilizationAvailability.NO_GYRO -> {
                Text(
                    "No gyro data in this video — stabilization unavailable",
                    color = ApexPalette.TextTertiary,
                    fontSize = 11.sp,
                    modifier = Modifier.testTag("stabilization_status")
                )
            }
            StabilizationAvailability.FAILED -> {
                Text(
                    "Couldn't read gyro data from this video.",
                    color = ApexPalette.TextTertiary,
                    fontSize = 11.sp,
                    modifier = Modifier.testTag("stabilization_status")
                )
            }
            StabilizationAvailability.AVAILABLE -> {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Smoothness",
                            color = ApexPalette.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "${(settings.smoothness * 100).toInt()}%",
                            color = ApexPalette.NeonCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Slider(
                        value = settings.smoothness,
                        onValueChange = { onSettingsChange(settings.copy(smoothness = it)) },
                        valueRange = 0f..1f,
                        enabled = settings.enabled,
                        colors = SliderDefaults.colors(
                            thumbColor = ApexPalette.NeonCyan,
                            activeTrackColor = ApexPalette.NeonCyan,
                            inactiveTrackColor = ApexPalette.BgBase
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                            .testTag("stabilization_smoothness")
                    )
                    Text(
                        "Stabilization crops the frame slightly (auto-zoom). The preview shows the exported framing.",
                        color = ApexPalette.TextTertiary,
                        fontSize = 10.sp,
                        modifier = Modifier.testTag("stabilization_status")
                    )
                }
            }
        }
    }
}
