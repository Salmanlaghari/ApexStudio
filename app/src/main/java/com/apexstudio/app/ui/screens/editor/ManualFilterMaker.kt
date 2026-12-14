package com.apexstudio.app.ui.screens.editor

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.apexstudio.app.domain.model.GpuFilterConfig
import kotlin.math.abs
import kotlin.math.pow

/** Pure, testable .cube (LUT_3D) exporter. Grain/vignette/sharpness/clarity are spatial and intentionally NOT baked in. */
object CubeExporter {
    const val LUT_SIZE = 17

    fun transform(config: GpuFilterConfig, r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        var x = r.coerceIn(0f, 1f); var y = g.coerceIn(0f, 1f); var z = b.coerceIn(0f, 1f)
        val exposureFactor = 2f.pow(config.exposure.coerceIn(-3f, 3f))
        x *= exposureFactor; y *= exposureFactor; z *= exposureFactor
        val gamma = config.gamma.coerceIn(0.2f, 3f)
        if (abs(gamma - 1f) > 1e-6f) {
            x = x.coerceAtLeast(0f).pow(1f / gamma); y = y.coerceAtLeast(0f).pow(1f / gamma); z = z.coerceAtLeast(0f).pow(1f / gamma)
        }
        // Highlights/shadows/whites/blacks as simple tonal offsets around pivots.
        fun tone(v: Float): Float {
            var o = v
            o += config.shadows * 0.25f * (1f - o) * (1f - o)
            o += config.whites * 0.15f * o * o
            o += config.blacks * 0.15f * (1f - o) * (1f - o)
            o += config.lightness * 0.2f
            o += config.brightness
            if (o > 0.5f) o = 0.5f + (o - 0.5f) * config.highlights.coerceIn(0f, 2f)
            return o
        }
        x = tone(x); y = tone(y); z = tone(z)
        val c = config.contrast.coerceIn(0f, 3f)
        x = (x - 0.5f) * c + 0.5f; y = (y - 0.5f) * c + 0.5f; z = (z - 0.5f) * c + 0.5f
        // Hue (degrees, -180..180) approximated by rotating r/g/b weights — keeps default identity exact.
        val hue = config.hue.coerceIn(-180f, 180f)
        if (abs(hue) > 0.001f) {
            val rad = Math.toRadians(hue.toDouble()); val cos = Math.cos(rad).toFloat(); val sin = Math.sin(rad).toFloat()
            val nr = x * (0.299f + 0.701f * cos + 0.168f * sin) + y * (0.587f - 0.587f * cos + 0.330f * sin) + z * (0.114f - 0.114f * cos - 0.500f * sin)
            val ng = x * (0.299f - 0.299f * cos - 0.328f * sin) + y * (0.587f + 0.413f * cos + 0.035f * sin) + z * (0.114f - 0.114f * cos + 0.292f * sin)
            val nb = x * (0.299f - 0.300f * cos + 1.250f * sin) + y * (0.587f - 0.588f * cos - 1.050f * sin) + z * (0.114f + 0.886f * cos - 0.203f * sin)
            x = nr; y = ng; z = nb
        }
        // Temperature / tint gains (5000K neutral, tint -100..100 neutral 0).
        val t = ((config.temperature - 5000f) / 3000f).coerceIn(-1f, 1f)
        val tint = (config.tint / 100f).coerceIn(-1f, 1f)
        x *= (1f + 0.14f * t + 0.04f * tint); y *= (1f + 0.02f * t - 0.06f * tint); z *= (1f - 0.20f * t + 0.04f * tint)
        // Saturation + vibrance (vibrance protects already-saturated / skin-tone pixels less aggressively).
        val luma = 0.2126f * x + 0.7152f * y + 0.0722f * z
        val sat = config.saturation.coerceIn(0f, 3f) * (1f + config.vibrance.coerceIn(-1f, 1f) * 0.5f * (1f - abs(x - luma) - abs(y - luma)))
        x = luma + (x - luma) * sat; y = luma + (y - luma) * sat; z = luma + (z - luma) * sat
        return Triple(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f), z.coerceIn(0f, 1f))
    }

    fun cubeText(config: GpuFilterConfig): String = buildString {
        appendLine("# ApexStudio Manual Filter (grain/vignette/sharpness/clarity not baked)")
        appendLine("TITLE \"ApexStudio Manual Filter\"")
        appendLine("LUT_3D_SIZE $LUT_SIZE")
        appendLine("DOMAIN_MIN 0.0 0.0 0.0")
        appendLine("DOMAIN_MAX 1.0 1.0 1.0")
        val n = LUT_SIZE - 1
        for (bi in 0..n) for (gi in 0..n) for (ri in 0..n) {
            val (r, g, b) = transform(config, ri / n.toFloat(), gi / n.toFloat(), bi / n.toFloat())
            appendLine("%.6f %.6f %.6f".format(r, g, b))
        }
    }
}

private data class PaletteChip(val label: String, val hex: Long, val apply: (GpuFilterConfig) -> GpuFilterConfig)
private data class SavedManualFilter(val name: String, val config: GpuFilterConfig)

private val PALETTES = listOf(
    PaletteChip("Sky", 0xFF3FB9FE) { it.copy(exposure = 0.15f, contrast = 1.08f, saturation = 1.18f, vibrance = 0.45f, temperature = 4600f, tint = -8f, highlights = 1.05f, filterPresetId = null, activeProfileId = null) },
    PaletteChip("Tan", 0xFFD69E7B) { it.copy(exposure = 0.10f, contrast = 1.04f, saturation = 1.08f, vibrance = 0.25f, temperature = 5600f, tint = 6f, shadows = 0.20f, filterPresetId = null, activeProfileId = null) },
    PaletteChip("Black", 0xFF191616) { it.copy(exposure = -0.10f, contrast = 1.22f, saturation = 0.92f, vibrance = 0.10f, temperature = 5000f, highlights = 0.85f, blacks = -0.20f, vignette = 0.35f, filterPresetId = null, activeProfileId = null) },
    PaletteChip("Coral", 0xFFE55B4B) { it.copy(exposure = 0.12f, contrast = 1.10f, saturation = 1.25f, vibrance = 0.35f, temperature = 5400f, tint = 10f, filterPresetId = null, activeProfileId = null) },
    PaletteChip("Olive", 0xFF8B8C69) { it.copy(exposure = 0f, contrast = 1.12f, saturation = 1.05f, vibrance = 0.20f, temperature = 5000f, tint = -4f, grain = 0.15f, filterPresetId = null, activeProfileId = null) },
    PaletteChip("White", 0xFFF5F7FA) { it.copy(exposure = 0.20f, contrast = 1.00f, saturation = 0.95f, vibrance = 0.05f, temperature = 5200f, highlights = 1.15f, whites = 0.15f, filterPresetId = null, activeProfileId = null) },
)

// SharedPreferences persistence: name \t csv(exposure,contrast,saturation,vibrance,temperature,tint,brightness,highlights,shadows,whites,blacks,lightness,hue,gamma,vignette,grain,clarity,sharpness,denoise,skinSmooth,lips)
private fun GpuFilterConfig.encode(): String = listOf(
    exposure, contrast, saturation, vibrance, temperature, tint, brightness, highlights, shadows, whites, blacks,
    lightness, hue, gamma, vignette, grain, clarity, sharpness, denoise, beauty.skinSmooth, beauty.lips
).joinToString(",")

private fun decodeConfig(s: String): GpuFilterConfig? {
    val v = s.split(",").mapNotNull { it.toFloatOrNull() }
    if (v.size < 21) return null
    return GpuFilterConfig(
        exposure = v[0], contrast = v[1], saturation = v[2], vibrance = v[3], temperature = v[4], tint = v[5],
        brightness = v[6], highlights = v[7], shadows = v[8], whites = v[9], blacks = v[10], lightness = v[11],
        hue = v[12], gamma = v[13], vignette = v[14], grain = v[15], clarity = v[16], sharpness = v[17], denoise = v[18],
        beauty = com.apexstudio.app.domain.model.BeautySettings(skinSmooth = v[19], lips = v[20])
    )
}

private fun loadSaved(context: Context): List<SavedManualFilter> =
    context.getSharedPreferences("manual_filters", Context.MODE_PRIVATE).getString("presets", "")
        .orEmpty().lines().mapNotNull { line ->
            val p = line.split("\t", limit = 2); if (p.size == 2) decodeConfig(p[1])?.let { SavedManualFilter(p[0], it) } else null
        }

private fun persistSaved(context: Context, list: List<SavedManualFilter>) {
    val text = list.joinToString("\n") { "${it.name.replace("\t", " ")}\t${it.config.encode()}" }
    context.getSharedPreferences("manual_filters", Context.MODE_PRIVATE).edit().putString("presets", text).apply()
}

@Composable
private fun ManualSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, format: (Float) -> String = { "%.2f".format(it) }, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(format(value), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = value.coerceIn(range), onValueChange = onChange, valueRange = range)
    }
}

@Composable
fun ManualFilterMakerCard(config: GpuFilterConfig, onConfigChange: (GpuFilterConfig) -> Unit) {
    val context = LocalContext.current
    var saved by remember { mutableStateOf(loadSaved(context)) }
    var presetName by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    // LIVE preview: every slider below calls onConfigChange immediately; editor preview renders it.
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        uri?.let { runCatching { context.contentResolver.openOutputStream(it)?.bufferedWriter()?.use { w -> w.write(CubeExporter.cubeText(config)) } } }
    }

    Card(Modifier.fillMaxWidth().padding(8.dp).testTag("manual_filter_maker")) {
        Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (expanded) "Manual Filter Maker ▾" else "Manual Filter Maker — apna filter banao ▸", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.testTag("manual_filter_maker_toggle"))
            if (expanded) {
            Text("Sliders update the live video preview instantly.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Text("1 · Palette starting point", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PALETTES.forEach { chip ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(Color(chip.hex))
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable { onConfigChange(chip.apply(config)) }
                        )
                        Text(chip.label, style = MaterialTheme.typography.labelSmall)
                        Text("#%06X".format(chip.hex and 0xFFFFFF), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Text("2 · Exposure / Contrast / Highlights", fontWeight = FontWeight.SemiBold)
            ManualSlider("Exposure", config.exposure, -2f..2f) { onConfigChange(config.copy(exposure = it)) }
            ManualSlider("Contrast", config.contrast, 0.5f..1.8f) { onConfigChange(config.copy(contrast = it)) }
            ManualSlider("Highlights", config.highlights, 0f..2f) { onConfigChange(config.copy(highlights = it)) }
            ManualSlider("Shadows", config.shadows, -1f..1f) { onConfigChange(config.copy(shadows = it)) }
            ManualSlider("Brightness", config.brightness, -0.5f..0.5f) { onConfigChange(config.copy(brightness = it)) }
            ManualSlider("Gamma", config.gamma, 0.5f..1.8f) { onConfigChange(config.copy(gamma = it)) }

            Text("3 · HSL — sky pop + skin warm", fontWeight = FontWeight.SemiBold)
            ManualSlider("Saturation", config.saturation, 0f..2f) { onConfigChange(config.copy(saturation = it)) }
            ManualSlider("Vibrance", config.vibrance, -1f..1f) { onConfigChange(config.copy(vibrance = it)) }
            ManualSlider("Temperature", config.temperature, 2500f..9000f, { "${it.toInt()}K" }) { onConfigChange(config.copy(temperature = it)) }
            ManualSlider("Tint (green↔magenta)", config.tint, -100f..100f) { onConfigChange(config.copy(tint = it)) }
            ManualSlider("Hue shift", config.hue, -180f..180f, { "${it.toInt()}°" }) { onConfigChange(config.copy(hue = it)) }
            ManualSlider("Whites / Blacks · Lightness", config.whites, -1f..1f) { onConfigChange(config.copy(whites = it)) }
            ManualSlider("Blacks", config.blacks, -1f..1f) { onConfigChange(config.copy(blacks = it)) }
            ManualSlider("Lightness", config.lightness, -1f..1f) { onConfigChange(config.copy(lightness = it)) }

            Text("4 · Skin / lips preserve + detail", fontWeight = FontWeight.SemiBold)
            Text("Tip: raise Vibrance/Temperature for sky & warm skin, keep Skin Smooth low and Lips at 0 to preserve natural skin/lip texture.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ManualSlider("Skin smooth (preserve detail)", config.beauty.skinSmooth, 0f..1f) { onConfigChange(config.copy(beauty = config.beauty.copy(skinSmooth = it))) }
            ManualSlider("Lips preserve boost", config.beauty.lips, 0f..1f) { onConfigChange(config.copy(beauty = config.beauty.copy(lips = it))) }
            ManualSlider("Sharpness", config.sharpness, 0f..1f) { onConfigChange(config.copy(sharpness = it)) }
            ManualSlider("Clarity", config.clarity, -1f..1f) { onConfigChange(config.copy(clarity = it)) }
            ManualSlider("Denoise", config.denoise, 0f..1f) { onConfigChange(config.copy(denoise = it)) }

            Text("5 · Grain / Vignette", fontWeight = FontWeight.SemiBold)
            ManualSlider("Grain (not baked into .cube)", config.grain, 0f..1f) { onConfigChange(config.copy(grain = it)) }
            ManualSlider("Vignette (not baked into .cube)", config.vignette, 0f..1f) { onConfigChange(config.copy(vignette = it)) }

            Spacer(Modifier.height(4.dp))
            Text("Saved presets", fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(presetName, { presetName = it }, Modifier.weight(1f), label = { Text("Preset name") }, singleLine = true)
                Button(
                    onClick = {
                        val name = presetName.trim().ifBlank { "Manual ${saved.size + 1}" }
                        saved = (saved.filterNot { it.name.equals(name, true) } + SavedManualFilter(name, config)).also { persistSaved(context, it) }
                        presetName = ""
                    },
                    Modifier.testTag("save_manual_filter")
                ) { Text("Save") }
            }
            saved.forEach { item ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onConfigChange(item.config) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(item.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    IconButton(onClick = { saved = saved.filterNot { it.name == item.name }.also { persistSaved(context, it) } }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete ${item.name}")
                    }
                }
            }
            OutlinedButton(onClick = { exportLauncher.launch("ManualFilter.cube") }, Modifier.fillMaxWidth().testTag("export_cube")) {
                Text("Export .cube (17³)")
            }
            Text("Grain, vignette, sharpness & clarity are applied live in-app and are not baked into the .cube export.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
