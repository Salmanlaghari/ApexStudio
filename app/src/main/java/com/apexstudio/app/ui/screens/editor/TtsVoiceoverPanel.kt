package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.tts.TtsAvailability
import com.apexstudio.app.data.tts.TtsTextValidator
import com.apexstudio.app.data.tts.TtsVoice
import com.apexstudio.app.ui.theme.ApexPalette

/**
 * TTS Voiceover panel: type a line, pick an installed stock voice,
 * generate. Pure state-in / events-out — the engine is owned by the
 * ViewModel via EditorTtsController.
 */
@Composable
fun TtsVoiceoverPanel(
    voices: List<TtsVoice>,
    selectedVoiceId: String?,
    availability: Map<String, TtsAvailability>,
    generating: Boolean,
    errorMessage: String?,
    initFailed: Boolean,
    onVoiceSelected: (String) -> Unit,
    onGenerate: (String) -> Unit,
    onInstallVoiceData: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var text by rememberSaveable { mutableStateOf("") }
    var demoMessage by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(selectedVoiceId) { demoMessage = null }
    val selectedAvailability = selectedVoiceId?.let { availability[it] }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(ApexPalette.BgSurface)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.RecordVoiceOver,
                    contentDescription = null,
                    tint = ApexPalette.NeonCyan,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "TTS Voiceover",
                    color = ApexPalette.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(ApexPalette.BgElevated)
                    .clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close",
                    tint = ApexPalette.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (initFailed) {
            Text(
                "No text-to-speech engine is available on this device.",
                color = ApexPalette.TextPrimary,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Install or enable a TTS engine and voice data in system settings, then reopen this panel.",
                color = ApexPalette.TextSecondary,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onInstallVoiceData,
                colors = ButtonDefaults.buttonColors(containerColor = ApexPalette.NeonCyan)
            ) {
                Text("Open TTS Settings", color = ApexPalette.BgDeep)
            }
            return@Column
        }

        OutlinedTextField(
            value = text,
            onValueChange = { if (it.trim().length <= TtsTextValidator.MAX_TEXT_LENGTH) text = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Voiceover line") },
            placeholder = { Text("Type the line to speak…") },
            minLines = 2,
            maxLines = 4,
            enabled = !generating
        )
        Text(
            "${text.length}/${TtsTextValidator.MAX_TEXT_LENGTH}",
            color = ApexPalette.TextSecondary,
            fontSize = 10.sp,
            modifier = Modifier.align(Alignment.End)
        )

        Spacer(Modifier.height(8.dp))
        Text("Demo voice checker", color = ApexPalette.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple("Urdu", "ur", "السلام علیکم، یہ ایپیکس اسٹوڈیو کی آواز کا نمونہ ہے۔"), Triple("Hindi", "hi", "नमस्ते, यह ApexStudio की आवाज़ का नमूना है।"), Triple("English", "en", "Hello, this is an ApexStudio voice sample.")).forEach { (label, lang, sample) ->
                Button(enabled = !generating && voices.isNotEmpty(), onClick = { val match = voices.firstOrNull { it.locale.language == lang && availability[it.id] == TtsAvailability.Available }; if (match != null) { text = sample; onVoiceSelected(match.id); demoMessage = label + " voice ready. Tap Generate Voiceover to hear it." } else { demoMessage = label + " voice is not installed on this device. Install voice data in TTS settings, then reopen." } }, enabled = !generating, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = ApexPalette.NeonCyan)) { Text(label, color = ApexPalette.BgDeep) }
            }
        }
        demoMessage?.let { Spacer(Modifier.height(4.dp)); Text(it, color = ApexPalette.TextSecondary, fontSize = 11.sp) }
        Spacer(Modifier.height(8.dp))
        Text(
            "Voice",
            color = ApexPalette.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))

        if (voices.isEmpty()) {
            Text(
                "Loading voices… If none appear, no offline voices are installed on this device.",
                color = ApexPalette.TextSecondary,
                fontSize = 11.sp
            )
        } else {
            voices.forEach { voice ->
                val voiceAvailability = availability[voice.id] ?: TtsAvailability.Unknown
                val missingData = voiceAvailability == TtsAvailability.MissingData
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !missingData && !generating) {
                            onVoiceSelected(voice.id)
                        }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = voice.id == selectedVoiceId,
                        onClick = if (missingData) null else ({ onVoiceSelected(voice.id) }),
                        enabled = !missingData && !generating
                    )
                    Column {
                        Text(
                            voice.displayName,
                            color = if (missingData) ApexPalette.TextSecondary else ApexPalette.TextPrimary,
                            fontSize = 13.sp
                        )
                        if (missingData) {
                            Text(
                                "Voice data missing",
                                color = ApexPalette.NeonAmber,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }

        if (selectedAvailability == TtsAvailability.MissingData) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Voice data for this language isn't installed.",
                color = ApexPalette.NeonAmber,
                fontSize = 11.sp
            )
            Button(
                onClick = onInstallVoiceData,
                colors = ButtonDefaults.buttonColors(containerColor = ApexPalette.BgElevated)
            ) {
                Text("Install Voice Data", color = ApexPalette.TextPrimary, fontSize = 12.sp)
            }
        }

        if (errorMessage != null) {
            Spacer(Modifier.height(8.dp))
            Text(errorMessage, color = ApexPalette.Danger, fontSize = 11.sp)
        }

        Spacer(Modifier.height(14.dp))
        Button(
            onClick = { onGenerate(text) },
            enabled = !generating && text.isNotBlank() && selectedVoiceId != null,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = ApexPalette.NeonCyan)
        ) {
            if (generating) {
                CircularProgressIndicator(
                    color = ApexPalette.BgDeep,
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(8.dp))
                Text("Generating…", color = ApexPalette.BgDeep)
            } else {
                Text("Generate Voiceover", color = ApexPalette.BgDeep)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Uses your device's built-in voices only. The audio is added at the playhead.",
            color = ApexPalette.TextSecondary,
            fontSize = 10.sp
        )
    }
}
