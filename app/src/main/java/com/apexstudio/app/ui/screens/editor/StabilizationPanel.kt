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
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButtonDefaults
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
import com.apexstudio.app.data.stabilization.SoftwareStabilizationAnalyzer
import com.apexstudio.app.data.stabilization.StabilizationMode
import com.apexstudio.app.data.stabilization.StabilizationAvailability
import com.apexstudio.app.data.stabilization.StabilizationCache
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.StabilizationSettings
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * Stabilization section (Wave 3) embedded in the GPU filter panel.
 *
 * Gyro metadata ho to gyro track, warna software frame-motion
 * analysis (Prince, 19 Dec 2026: "No gyro kaam nahi kar raha" — aam
 * phone video mein gyro hota hi nahi). Toggle har clip par enabled
 * hai; analysis panel khulte hi shuru hoti hai aur status saaf
 * batata hai ke kaunsa tareeqa chala. Analysis fail ho to Retry —
 * stabilization kabhi fake nahi dikhayi jati.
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

    val mode = if (clip == null) null else {
        @Suppress("UNUSED_EXPRESSION")
        cacheVersion
        StabilizationCache.modeFor(clip.id, clip.uri)
    }
    var retryNonce = androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }

    // Start analysis when the panel shows a clip that has not been
    // analyzed yet. Runs in this composition's scope; leaving the
    // panel cancels it and the cache entry resets to UNKNOWN.
    LaunchedEffect(clip?.id, clip?.uri, retryNonce.intValue) {
        val target = clip ?: return@LaunchedEffect
        if (StabilizationCache.isPrepared(target.id, target.uri)) return@LaunchedEffect
        if (StabilizationCache.availability(target.id, target.uri) ==
            StabilizationAvailability.ANALYZING
        ) return@LaunchedEffect
        StabilizationCache.prepare(
            target.id, target.uri,
            sourceProvider = { AndroidStabilizationSource.open(context, target.uri) },
            softwareFallback = {
                SoftwareStabilizationAnalyzer.analyze(
                    context, target.uri, target.trimStartMs, target.trimEndMs
                )
            }
        )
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
                checked = settings.enabled,
                onCheckedChange = { onSettingsChange(settings.copy(enabled = it)) },
                enabled = clip != null,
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
                        "Analyzing video motion…",
                        color = ApexPalette.TextTertiary,
                        fontSize = 11.sp,
                        modifier = Modifier.testTag("stabilization_status")
                    )
                }
            }
            StabilizationAvailability.NO_GYRO, StabilizationAvailability.FAILED -> {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Couldn't analyze this video for stabilization.",
                        color = ApexPalette.TextTertiary,
                        fontSize = 11.sp,
                        modifier = Modifier.testTag("stabilization_status")
                    )
                    TextButton(
                        onClick = {
                            clip?.let { StabilizationCache.invalidate(it.id) }
                            retryNonce.intValue++
                        },
                        modifier = Modifier.testTag("stabilization_retry")
                    ) {
                        Text("Retry analysis", color = ApexPalette.NeonCyan, fontSize = 11.sp)
                    }
                }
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
                        if (mode == StabilizationMode.SOFTWARE) {
                            "Software stabilization (no gyro needed). Crops the frame " +
                                "slightly (auto-zoom). The preview shows the exported framing."
                        } else {
                            "Stabilization crops the frame slightly (auto-zoom). " +
                                "The preview shows the exported framing."
                        },
                        color = ApexPalette.TextTertiary,
                        fontSize = 10.sp,
                        modifier = Modifier.testTag("stabilization_status")
                    )
                }
            }
        }
    }
}
