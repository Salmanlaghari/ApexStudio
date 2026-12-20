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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.stabilization.AndroidSoftwareStabilization
import com.apexstudio.app.data.stabilization.AndroidStabilizationSource
import com.apexstudio.app.data.stabilization.StabilizationAvailability
import com.apexstudio.app.data.stabilization.StabilizationCache
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.StabilizationMode
import com.apexstudio.app.domain.model.StabilizationSettings
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * Stabilization section (Wave 3) embedded in the GPU filter panel.
 *
 * Gyro mode uses motion metadata embedded in the source. When there
 * is none, the panel offers software stabilization instead: real
 * frame analysis (translation-only, slight crop) that works on every
 * video (Prince, 19 Dec 2026). Nothing is faked — the toggle only
 * applies a track computed from the frames themselves.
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

    val softwareAvailability = if (clip == null) {
        StabilizationAvailability.UNKNOWN
    } else {
        @Suppress("UNUSED_EXPRESSION")
        cacheVersion
        StabilizationCache.softwareAvailability(clip.id, clip.uri)
    }
    val softwareOn = settings.enabled && settings.mode == StabilizationMode.SOFTWARE

    // Retry nonce (PR #545): bumping it re-runs software analysis
    // after a FAILED result was reset via invalidateSoftware.
    val retryNonce = remember { mutableIntStateOf(0) }

    // Software analysis starts when the user turns it on (and resumes
    // if the panel reopens with it already enabled but unanalyzed).
    LaunchedEffect(clip?.id, clip?.uri, softwareOn, retryNonce.intValue) {
        val target = clip ?: return@LaunchedEffect
        if (!softwareOn) return@LaunchedEffect
        if (StabilizationCache.isSoftwarePrepared(target.id, target.uri)) {
            return@LaunchedEffect
        }
        if (StabilizationCache.softwareAvailability(target.id, target.uri) ==
            StabilizationAvailability.ANALYZING
        ) return@LaunchedEffect
        StabilizationCache.prepareSoftware(target.id, target.uri) {
            AndroidSoftwareStabilization.analyzePath(
                context, target.uri, target.trimStartMs, target.trimEndMs
            )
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
                checked = settings.enabled &&
                    (availability == StabilizationAvailability.AVAILABLE || softwareOn),
                onCheckedChange = {
                    onSettingsChange(
                        if (softwareOn) settings.copy(enabled = it)
                        else settings.copy(enabled = it, mode = StabilizationMode.GYRO)
                    )
                },
                enabled = availability == StabilizationAvailability.AVAILABLE || softwareOn,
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
            StabilizationAvailability.NO_GYRO,
            StabilizationAvailability.FAILED -> {
                Text(
                    if (availability == StabilizationAvailability.NO_GYRO) {
                        "Is video mein gyro data nahi hai. Software stabilization " +
                            "frames analyze karke shake kam karega — har video par chalta hai."
                    } else {
                        "Gyro data read nahi ho saka. Software stabilization " +
                            "frames analyze karke shake kam karega."
                    },
                    color = ApexPalette.TextTertiary,
                    fontSize = 11.sp,
                    modifier = Modifier.testTag("stabilization_status")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Software stabilization",
                        color = ApexPalette.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Switch(
                        checked = softwareOn,
                        onCheckedChange = {
                            onSettingsChange(
                                settings.copy(
                                    enabled = it,
                                    mode = StabilizationMode.SOFTWARE
                                )
                            )
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ApexPalette.NeonCyan,
                            checkedTrackColor = ApexPalette.BgGlass
                        ),
                        modifier = Modifier.testTag("stabilization_software_toggle")
                    )
                }
                if (softwareOn) {
                    when (softwareAvailability) {
                        StabilizationAvailability.ANALYZING,
                        StabilizationAvailability.UNKNOWN -> Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = ApexPalette.NeonCyan,
                                modifier = Modifier.height(14.dp).width(14.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Frames analyze ho rahe hain…",
                                color = ApexPalette.TextTertiary,
                                fontSize = 11.sp,
                                modifier = Modifier.testTag("stabilization_software_status")
                            )
                        }
                        StabilizationAvailability.FAILED -> Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                "Frame analysis fail ho gaya — is video par software " +
                                    "stabilization nahi lag sakta.",
                                color = ApexPalette.TextTertiary,
                                fontSize = 11.sp,
                                modifier = Modifier.testTag("stabilization_software_status")
                            )
                            TextButton(
                                onClick = {
                                    clip?.let {
                                        StabilizationCache.invalidateSoftware(it.id, it.uri)
                                    }
                                    retryNonce.intValue++
                                },
                                modifier = Modifier.testTag("stabilization_retry")
                            ) {
                                Text(
                                    "Retry analysis",
                                    color = ApexPalette.NeonCyan,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        else -> Text(
                            "Software stabilization ready hai. Preview mein " +
                                "stabilized frame dikhega, export mein bhi wahi lagega.",
                            color = ApexPalette.TextTertiary,
                            fontSize = 11.sp,
                            modifier = Modifier.testTag("stabilization_software_status")
                        )
                    }
                    SmoothnessSlider(settings, onSettingsChange)
                    Text(
                        "Note: software mode sirf left-right/up-down shake kam " +
                            "karta hai (rotation nahi), aur frame halka sa crop " +
                            "hota hai (auto-zoom).",
                        color = ApexPalette.TextTertiary,
                        fontSize = 10.sp
                    )
                }
            }
            StabilizationAvailability.AVAILABLE -> {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SmoothnessSlider(settings, onSettingsChange)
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

@Composable
private fun SmoothnessSlider(
    settings: StabilizationSettings,
    onSettingsChange: (StabilizationSettings) -> Unit
) {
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
    }
}
