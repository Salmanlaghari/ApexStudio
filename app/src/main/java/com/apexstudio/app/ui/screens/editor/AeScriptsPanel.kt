package com.apexstudio.app.ui.screens.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.apexstudio.app.data.script.AeImportReview
import com.apexstudio.app.data.script.AeScriptParser
import com.apexstudio.app.data.script.AeScriptPreset
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.applyAeScriptPreset
import com.apexstudio.app.presentation.viewmodel.applyColorize
import com.apexstudio.app.presentation.viewmodel.applyDepthParallax
import com.apexstudio.app.presentation.viewmodel.closeAeScripts
import com.apexstudio.app.presentation.viewmodel.closeNovaTools
import com.apexstudio.app.presentation.viewmodel.splitClipIntoParts
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * AE Scripts (Prince, 13 Dec): original expression presets one-tap on
 * the selected layer + .jsx/.js import that is data-only — code is
 * never executed, recognised patterns convert with a plain review.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AeScriptsOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.aeScriptsOpen) return
    val context = LocalContext.current
    var review by remember { mutableStateOf<AeImportReview?>(null) }
    var matched by remember { mutableStateOf<AeScriptPreset?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var aeStrength by remember { mutableFloatStateOf(1f) }
    var aeSpeed by remember { mutableFloatStateOf(1f) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalArgumentException("File nahi khuli")
            if (!AeScriptParser.isSafeSize(bytes.size)) throw IllegalArgumentException("File bahut bari hai (256KB max)")
            val text = bytes.toString(Charsets.UTF_8)
            review = AeScriptParser.review(text)
            matched = AeScriptParser.presetFor(text)
            status = null
        }.onFailure { status = it.message ?: "Import nahi hua" }
    }
    ModalBottomSheet(
        onDismissRequest = { vm.closeAeScripts() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = ApexPalette.BgSurface
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("AE Scripts — expression presets", style = MaterialTheme.typography.titleLarge)
            Text("Ek tap mein selected layer par lag jata hai. Apni .jsx/.js file bhi la sakte ho — code kabhi execute nahi hota, sirf pehchane hue patterns convert hote hain.",
                style = MaterialTheme.typography.bodySmall)
            Text("Customize — Strength ${(aeStrength * 100).toInt()}% (Halka 40 · Darmiyana 70 · Full 100)")
            Slider(aeStrength, { aeStrength = it }, valueRange = 0.1f..2f,
                modifier = Modifier.testTag("ae_strength_slider"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { aeStrength = 0.4f }) { Text("Halka") }
                OutlinedButton(onClick = { aeStrength = 0.7f }) { Text("Darmiyana") }
                OutlinedButton(onClick = { aeStrength = 1f }) { Text("Full") }
            }
            Text("Speed / duration ${(aeSpeed * 100).toInt()}%")
            Slider(aeSpeed, { aeSpeed = it }, valueRange = 0.25f..3f,
                modifier = Modifier.testTag("ae_speed_slider"))
            AeScriptPreset.entries.forEach { preset ->
                OutlinedButton(onClick = { vm.applyAeScriptPreset(preset, aeStrength, aeSpeed) },
                    modifier = Modifier.fillMaxWidth().testTag("ae_script_${preset.name}")) {
                    Column {
                        Text(preset.label)
                        Text("${preset.description} · ${preset.expression}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Button(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text(".jsx / .js file import karo")
            }
            status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            review?.let { r ->
                Text("Converted: ${r.converted.joinToString().ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                Text("Approximately: ${r.approximately.joinToString().ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                Text("Left out: ${r.leftOut.joinToString().ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                matched?.let { preset ->
                    Button(onClick = { vm.applyAeScriptPreset(preset, aeStrength, aeSpeed) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Match mila: ${preset.label} lagao")
                    }
                } ?: Text("Is file se koi ready preset match nahi hua — upar se preset chuno.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Colorize + Depth + Split into parts (Prince, 13 Dec). On-device only. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaToolsOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.novaToolsOpen) return
    var strength by remember { mutableFloatStateOf(0.7f) }
    ModalBottomSheet(
        onDismissRequest = { vm.closeNovaTools() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = ApexPalette.BgSurface
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Colorize · Depth · Split", style = MaterialTheme.typography.titleLarge)
            Text("Colorize: black-white video/photo ko garam rang deta hai, phone par hi. Ye asal rang wapas nahi laata — imaandar rang-bharai hai, preview aur export ek jaisa.",
                style = MaterialTheme.typography.bodySmall)
            Text("Strength ${(strength * 100).toInt()}%")
            Slider(strength, { strength = it }, valueRange = 0f..1f)
            Button(onClick = { vm.applyColorize(strength) }, modifier = Modifier.fillMaxWidth()) {
                Text("Colorize lagao")
            }
            Text("Depth: cloud ke baghair on-device 3D photo jaisa parallax — slow zoom + pan. Sign-in nahi chahiye.",
                style = MaterialTheme.typography.bodySmall)
            Button(onClick = { vm.applyDepthParallax() }, modifier = Modifier.fillMaxWidth()) {
                Text("Depth parallax lagao")
            }
            Text("Split into parts: selected clip barabar hisson mein kat jayega.",
                style = MaterialTheme.typography.bodySmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(2, 3, 4, 6, 8)) { n ->
                    OutlinedButton(onClick = { vm.splitClipIntoParts(n) }) { Text("$n hisse") }
                }
            }
        }
    }
}
