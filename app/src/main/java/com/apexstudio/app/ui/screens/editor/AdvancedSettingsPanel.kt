package com.apexstudio.app.ui.screens.editor

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.closeAdvancedSettings
import com.apexstudio.app.ui.screens.settings.SettingsPreferences
import com.apexstudio.app.ui.theme.ApexThemeOption
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlinx.coroutines.launch

private fun strings(lang: String): Map<String, String> = when (lang) {
    "ur" -> mapOf(
        "title" to "Advanced Settings", "language" to "Zaban", "light" to "Light theme",
        "fit" to "Preset clip ke hisaab se fit karo", "send" to "Mere presets Community library bhejo",
        "learn" to "Import se seekho (sirf phone par)",
        "privacy" to "Seekhna sirf is phone par hota hai — koi photo/video server par nahi jata."
    )
    "ar" -> mapOf(
        "title" to "الإعدادات المتقدمة", "language" to "اللغة", "light" to "المظهر الفاتح",
        "fit" to "ملاءمة الإعدادات المسبقة للمقطع", "send" to "إرسال إعداداتي إلى مكتبة المجتمع",
        "learn" to "التعلم من الاستيراد (على الهاتف فقط)",
        "privacy" to "التعلم على هذا الهاتف فقط — لا تُرسل أي صور أو فيديو إلى خادم."
    )
    else -> mapOf(
        "title" to "Advanced Settings", "language" to "Language", "light" to "Light theme",
        "fit" to "Fit presets to clip", "send" to "Send my presets to Community library",
        "learn" to "Learn from what I import (on this phone only)",
        "privacy" to "Learning stays on this phone — no photo or video is sent to a server."
    )
}

/**
 * Advanced settings (Prince, 13 Dec): language, light theme, fit
 * presets to clip, send presets to Community, local-only learning.
 * Every toggle persists and does real work; no sign-in gate.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedSettingsOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.advancedSettingsOpen) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("advanced_settings", Context.MODE_PRIVATE) }
    var lang by remember { mutableStateOf(prefs.getString("language", "auto") ?: "auto") }
    var light by remember { mutableStateOf(prefs.getBoolean("light_theme", false)) }
    var fit by remember { mutableStateOf(prefs.getBoolean("fit_presets", true)) }
    var send by remember { mutableStateOf(prefs.getBoolean("send_presets", false)) }
    var learn by remember { mutableStateOf(prefs.getBoolean("learn_imports", false)) }
    val t = strings(if (lang == "auto") "en" else lang)

    fun save(key: String, value: Boolean) { prefs.edit().putBoolean(key, value).apply() }

    ModalBottomSheet(
        onDismissRequest = { vm.closeAdvancedSettings() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = ApexPalette.BgSurface
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(t.getValue("title"), style = MaterialTheme.typography.titleLarge)
            Text(t.getValue("language"), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("auto" to "Automatic", "en" to "English", "ur" to "اردو", "ar" to "العربية").forEach { (id, label) ->
                    OutlinedButton(onClick = {
                        lang = id; prefs.edit().putString("language", id).apply()
                    }) { Text(if (lang == id) "✓ $label" else label) }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(t.getValue("light"), Modifier.weight(1f))
                Switch(light, { on ->
                    light = on; save("light_theme", on)
                    scope.launch {
                        SettingsPreferences.setTheme(
                            context,
                            if (on) ApexThemeOption.LIGHT else ApexThemeOption.default
                        )
                    }
                })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(t.getValue("fit"), Modifier.weight(1f))
                Switch(fit, { fit = it; save("fit_presets", it) })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(t.getValue("send"), Modifier.weight(1f))
                Switch(send, { send = it; save("send_presets", it) })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(t.getValue("learn"), Modifier.weight(1f))
                Switch(learn, { learn = it; save("learn_imports", it) })
            }
            Text(t.getValue("privacy"), style = MaterialTheme.typography.bodySmall)
        }
    }
}
