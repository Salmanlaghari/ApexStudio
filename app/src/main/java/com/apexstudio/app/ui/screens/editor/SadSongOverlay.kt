package com.apexstudio.app.ui.screens.editor

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.audio.AudioDurationProbe
import com.apexstudio.app.data.script.*
import com.apexstudio.app.data.stock.StockItem
import com.apexstudio.app.domain.model.WatermarkSettings
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.applySadSongAutoVideo
import com.apexstudio.app.presentation.viewmodel.closeSadSongModal
import com.apexstudio.app.ui.theme.ApexThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SadSongOverlay(
    vm: EditorViewModel,
    onDismiss: () -> Unit
) {
    var lyrics by remember { mutableStateOf("ہم دیکھیں گے\nلازم ہے کہ ہم بھی دیکھیں گے\nوہ دن کہ جس کا وعدہ ہے") }
    var audioPath by remember { mutableStateOf("") }
    var detectedDurationMs by remember { mutableStateOf<Long?>(null) }
    var manualDurationSec by remember { mutableStateOf("") }
    var probeMessage by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    val mp3Picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }
            audioPath = uri.toString()
        }
    }

    // Derive the song duration from the selected MP3. Manual input can override it.
    LaunchedEffect(audioPath) {
        val source = audioPath.trim()
        detectedDurationMs = null
        probeMessage = null
        manualDurationSec = ""
        if (source.isEmpty()) return@LaunchedEffect
        delay(300)
        val probed = withContext(Dispatchers.IO) { AudioDurationProbe.probe(context, source) }
        detectedDurationMs = probed
        if (probed != null) {
            manualDurationSec = formatSecondsInput(probed)
            probeMessage = "Detected duration: ${formatDurationLabel(probed)}"
        } else {
            probeMessage = "Could not read duration from this file. Enter it manually."
        }
    }

    val manualDurationMs = manualDurationSec.trim().toDoubleOrNull()
        ?.takeIf { it > 0.0 }
        ?.let { (it * 1000.0).toLong() } ?: 0L
    val audioDurationMs = manualDurationMs.takeIf { it > 0L } ?: detectedDurationMs ?: 0L
    var aspectRatio by remember { mutableStateOf(ScriptAspectRatio.PORTRAIT_9_16) }
    var resolution by remember { mutableStateOf(ScriptResolution.HD_1080P) }
    var textColor by remember { mutableStateOf(0xFFFFFFFFL) }
    var highlightColor by remember { mutableStateOf(0xFFFF4081L) }
    var verticalPos by remember { mutableStateOf(0.78f) }
    var fontSize by remember { mutableStateOf(1.0f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ApexThemeTokens.current.bgDeep,
        modifier = Modifier.testTag("sad-song-modal")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = ApexThemeTokens.current.primary)
                    Text("Sad Song Auto Video", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = ApexThemeTokens.current.textPrimary)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("sad-song-close")) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = ApexThemeTokens.current.textSecondary)
                }
            }

            // MP3 audio picker / info
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Audio Source (MP3)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ApexThemeTokens.current.textSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = audioPath,
                        onValueChange = { audioPath = it },
                        label = { Text("MP3 File Path / URI") },
                        modifier = Modifier.weight(1f).testTag("sad-song-audio-input"),
                        singleLine = true
                    )
                    OutlinedButton(
                        onClick = { mp3Picker.launch(arrayOf("audio/*")) },
                        modifier = Modifier.testTag("sad-song-pick-audio")
                    ) {
                        Text("Pick MP3", fontSize = 11.sp)
                    }
                }
                OutlinedTextField(
                    value = manualDurationSec,
                    onValueChange = { manualDurationSec = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Duration in seconds (optional override)") },
                    modifier = Modifier.fillMaxWidth().testTag("sad-song-duration-input"),
                    singleLine = true
                )
                val hint = probeMessage
                    ?: "If duration is empty, it is estimated from the lyric lines (4 seconds each)."
                Text(hint, fontSize = 10.sp, color = ApexThemeTokens.current.textTertiary)
            }

            // User lyrics input
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Song Lyrics (Line-by-Line)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ApexThemeTokens.current.textSecondary)
                OutlinedTextField(
                    value = lyrics,
                    onValueChange = { lyrics = it },
                    label = { Text("Enter your lyrics") },
                    modifier = Modifier.fillMaxWidth().height(120.dp).testTag("sad-song-lyrics-input"),
                    minLines = 3
                )
                Text("Timed karaoke subtitles will be generated from your lyrics with Nastaliq/RTL support.", fontSize = 10.sp, color = ApexThemeTokens.current.textTertiary)
            }

            // Aspect ratio & resolution
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Aspect Ratio", fontSize = 11.sp, color = ApexThemeTokens.current.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScriptAspectRatio.entries.forEach { ar ->
                            val sel = aspectRatio == ar
                            OutlinedButton(
                                onClick = { aspectRatio = ar },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.textSecondary
                                ),
                                modifier = Modifier.weight(1f).testTag("sad-song-ar-${ar.label}")
                            ) {
                                Text(ar.label, fontSize = 11.sp)
                            }
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Resolution", fontSize = 11.sp, color = ApexThemeTokens.current.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScriptResolution.entries.forEach { res ->
                            val sel = resolution == res
                            OutlinedButton(
                                onClick = { resolution = res },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.textSecondary
                                ),
                                modifier = Modifier.weight(1f).testTag("sad-song-res-${res.value}")
                            ) {
                                Text(res.label, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // Title and Hashtag suggestions box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ApexThemeTokens.current.bgElevated)
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Suggested Title & Tags", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ApexThemeTokens.current.primary)
                    Text("Title: Sad Emotional Lofi - Poetry & Melancholy", fontSize = 11.sp, color = ApexThemeTokens.current.textPrimary)
                    Text("Hashtags: #SadSongs #UrduPoetry #Emotional #Melancholy #LoFi", fontSize = 10.sp, color = ApexThemeTokens.current.textSecondary)
                }
            }

            Button(
                onClick = {
                    val subtitleStyle = ScriptSubtitleStyle(
                        fontFamily = "urdu_nastaliq",
                        textColorArgb = textColor,
                        highlightColorArgb = highlightColor,
                        verticalPositionY = verticalPos,
                        sizeScale = fontSize
                    )
                    vm.applySadSongAutoVideo(
                        lyrics = lyrics,
                        audioPath = audioPath,
                        audioDurationMs = audioDurationMs,
                        selectedStock = emptyList(),
                        aspectRatio = aspectRatio,
                        resolution = resolution,
                        subtitleStyle = subtitleStyle,
                        watermarkSettings = null
                    )
                },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sad-song-generate-button"),
                colors = ButtonDefaults.buttonColors(containerColor = ApexThemeTokens.current.primary)
            ) {
                Text("Generate Sad Song Video", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ApexThemeTokens.current.bgDeep)
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun formatSecondsInput(durationMs: Long): String {
    val seconds = durationMs / 1000.0
    return if (seconds == seconds.toLong().toDouble()) {
        seconds.toLong().toString()
    } else {
        String.format(java.util.Locale.US, "%.1f", seconds)
    }
}

private fun formatDurationLabel(durationMs: Long): String {
    val totalSeconds = (durationMs + 500L) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
