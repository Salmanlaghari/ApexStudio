package com.apexstudio.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.Keyframe
import java.util.Locale

private val SublaneBg = Color(0xFF0A1B2D)
private val SublaneLabel = Color(0xFF9FB6CC)
private val SublaneDiamond = Color(0xFFFFD54F)
private val SublaneLine = Color(0xFF2A4A66)
private val SublaneAccent = Color(0xFF00E5FF)

private data class SublaneProperty(
    val label: String,
    val alwaysShow: Boolean,
    val value: (Keyframe) -> String
)

private val sublaneProperties = listOf(
    SublaneProperty("Position", true) { "${it.translateX.toInt()},${it.translateY.toInt()}" },
    SublaneProperty("Scale", true) { String.format(Locale.US, "%.2f", it.scale) },
    SublaneProperty("Rotation", true) { "${it.rotationDeg.toInt()}deg" },
    SublaneProperty("Opacity", true) { String.format(Locale.US, "%.2f", it.opacity) },
    SublaneProperty("Effect", false) { String.format(Locale.US, "%.2f", it.effectIntensity) },
    SublaneProperty("Filter", false) { String.format(Locale.US, "%.2f", it.filterIntensity) }
)

fun varyingProperties(keyframes: List<Keyframe>): List<String> {
    if (keyframes.size < 2) return emptyList()
    val result = mutableListOf<String>()
    if (keyframes.any { it.translateX != keyframes[0].translateX } ||
        keyframes.any { it.translateY != keyframes[0].translateY }
    ) result += "Position"
    if (keyframes.any { it.scale != keyframes[0].scale }) result += "Scale"
    if (keyframes.any { it.rotationDeg != keyframes[0].rotationDeg }) result += "Rotation"
    if (keyframes.any { it.opacity != keyframes[0].opacity }) result += "Opacity"
    if (keyframes.any { it.effectIntensity != keyframes[0].effectIntensity }) result += "Effect"
    if (keyframes.any { it.filterIntensity != keyframes[0].filterIntensity } ||
        keyframes.any { it.saturation != keyframes[0].saturation }
    ) result += "Filter"
    return result
}

@Composable
fun KeyframePropertySubLanes(
    keyframes: List<Keyframe>,
    msToDp: Float,
    title: String,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(SublaneBg)
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        if (keyframes.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = SublaneAccent,
                    fontSize = 11.sp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "No keyframes yet — add one at the playhead",
                    color = SublaneLabel,
                    fontSize = 10.sp
                )
            }
            return@Column
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = SublaneAccent,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${keyframes.size} keyframe${if (keyframes.size == 1) "" else "s"}",
                color = SublaneLabel,
                fontSize = 10.sp
            )
        }

        val varying = varyingProperties(keyframes).toSet()
        val visible = sublaneProperties.filter { it.alwaysShow || it.label in varying }
        val last = keyframes.last()

        visible.forEach { property ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .testTag("keyframe-sublane-${property.label.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = property.label,
                    color = SublaneLabel,
                    fontSize = 10.sp,
                    modifier = Modifier.width(64.dp)
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(SublaneLine)
                    )
                    keyframes.forEach { keyframe ->
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .offset(x = (keyframe.timeMs * msToDp).dp)
                                .size(9.dp)
                                .rotate(45f)
                                .background(SublaneDiamond)
                                .clickable { onSeek(keyframe.timeMs) }
                                .testTag("keyframe-sublane-diamond-${property.label.lowercase()}-${keyframe.id}")
                        )
                    }
                }

                Text(
                    text = property.value(last),
                    color = SublaneLabel,
                    fontSize = 9.sp,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(52.dp)
                )
            }
        }
    }
}
