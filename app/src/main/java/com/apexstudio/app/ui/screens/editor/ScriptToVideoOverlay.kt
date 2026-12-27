package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.apexstudio.app.data.script.ScriptAspectRatio
import com.apexstudio.app.data.script.ScriptResolution
import com.apexstudio.app.data.script.ScriptScene
import com.apexstudio.app.data.script.ScriptSubtitleStyle
import com.apexstudio.app.data.script.ScriptToVideoEngine
import com.apexstudio.app.data.stock.StockItem
import com.apexstudio.app.data.stock.StockMediaApi
import com.apexstudio.app.data.tts.TtsAvailability
import com.apexstudio.app.data.tts.TtsGenerationOutcome
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.applyScriptToVideo
import com.apexstudio.app.presentation.viewmodel.closeScriptToVideo
import com.apexstudio.app.presentation.viewmodel.selectTtsVoice
import com.apexstudio.app.presentation.viewmodel.synthesizeScriptSceneVoice
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val SUBTITLE_TEXT_COLORS = listOf(
    0xFFFFFFFFL to "White",
    0xFFFFFF00L to "Yellow",
    0xFF00E5FFL to "Cyan",
    0xFFFFB74DL to "Gold",
    0xFFFF5252L to "Coral"
)

private val SUBTITLE_HIGHLIGHT_COLORS = listOf(
    0xFF00E5FFL to "Cyan",
    0xFFFFFF00L to "Yellow",
    0xFF69F0AEL to "Mint",
    0xFFFF9100L to "Amber",
    0xFFFF4081L to "Pink"
)

private val SUBTITLE_ANIMATIONS = listOf(
    "NONE" to "None",
    "POP_SPRING" to "Pop",
    "FADE_IN" to "Fade",
    "SLIDE_UP" to "Slide",
    "TYPEWRITER" to "Type",
    "WAVE_IN" to "Wave",
    "BOUNCE" to "Bounce"
)

/** Extracts the file extension from a download URL, robust to query strings and missing dots. */
private fun fileExtension(url: String): String {
    val path = url.substringBefore('?').substringBefore('#')
    val fileName = path.substringAfterLast('/')
    return fileName.substringAfterLast('.', "").takeIf { it.isNotEmpty() } ?: "webm"
}

/** SHA-256 hex digest of a string, used for cache keys to avoid String.hashCode() collisions. */
private fun sha256(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
    return digest.joinToString("") { "%02x".format(it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScriptToVideoOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.scriptToVideoOpen) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var scriptText by remember { mutableStateOf("") }
    var scenes by remember { mutableStateOf<List<ScriptScene>>(emptyList()) }
    var aspectRatio by remember { mutableStateOf(ScriptAspectRatio.PORTRAIT_9_16) }
    var resolution by remember { mutableStateOf(ScriptResolution.HD_1080P) }
    var subtitleStyle by remember { mutableStateOf(ScriptSubtitleStyle()) }
    var replaceTargetSceneId by remember { mutableStateOf<String?>(null) }

    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var status by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var workJob by remember { mutableStateOf<Job?>(null) }

    val fontOptions = remember { TEXT_FONT_OPTIONS.take(8).ifEmpty { listOf("sans" to "Sans") } }

    fun splitAndMatchClips() {
        val parsed = ScriptToVideoEngine.splitScriptIntoScenes(scriptText)
        if (parsed.isEmpty()) {
            errorMessage = "Paste a script first."
            return
        }
        errorMessage = null
        status = "Matching free stock clips for ${parsed.size} scene(s)…"
        scenes = parsed
        workJob?.cancel()
        busy = true
        progress = 0f
        workJob = scope.launch {
            try {
                val matched = mutableListOf<ScriptScene>()
                val usedIds = mutableSetOf<String>()
                parsed.forEachIndexed { i, scene ->
                    val apiItems = runCatching {
                        StockMediaApi.searchVideos(scene.keyword)
                    }.fold(
                        onSuccess = { it },
                        onFailure = { e ->
                            if (e is CancellationException) throw e
                            emptyList()
                        }
                    )
                    val pool = if (apiItems.isNotEmpty()) apiItems else StockMediaApi.FALLBACK_ITEMS.filter { it.isVideo }
                    val pick = pool.firstOrNull { it.id !in usedIds } ?: pool.firstOrNull()
                    if (pick != null) usedIds.add(pick.id)
                    matched.add(scene.copy(matchedClip = pick, candidates = pool.take(12)))
                    progress = (i + 1).toFloat() / parsed.size.toFloat()
                }
                scenes = matched
                status = "Ready! Edit any scene, replace clips, pick your saved narrator voice, then tap Build Video."
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                errorMessage = "Could not match stock clips: ${t.message ?: "Check internet connection."}"
            } finally {
                if (workJob == coroutineContext[Job]) busy = false
            }
        }
    }

    fun buildAndApply() {
        if (scenes.isEmpty()) {
            errorMessage = "Split your script into scenes first."
            return
        }
        val selectedVoiceId = state.ttsSelectedVoiceId
            ?: run { errorMessage = "Pick a narrator voice before building."; return }
        busy = true
        errorMessage = null
        progress = 0f
        workJob?.cancel()
        workJob = scope.launch {
            try {
                val stockDir = File(context.filesDir, "stock_s2v").apply { mkdirs() }
                val readyScenes = mutableListOf<ScriptScene>()
                val totalSteps = scenes.size * 2
                var doneSteps = 0

                for ((idx, scene) in scenes.withIndex()) {
                    val stockItem = scene.matchedClip
                        ?: throw IllegalStateException("Scene ${idx + 1} has no matched clip. Tap Replace to choose one.")
                    status = "Scene ${idx + 1}/${scenes.size}: Downloading free clip…"
                    val cleanExt = fileExtension(stockItem.downloadUrl)
                    val dest = File(stockDir, "s2v_${sha256(stockItem.id)}.$cleanExt")
                    if (!dest.exists() || dest.length() == 0L) {
                        StockMediaApi.download(stockItem.downloadUrl, dest)
                    }
                    doneSteps++
                    progress = doneSteps.toFloat() / totalSteps.toFloat()

                    status = "Scene ${idx + 1}/${scenes.size}: Synthesizing narrator voice…"
                    val voOutcome = vm.synthesizeScriptSceneVoice(scene.text, selectedVoiceId)
                    val (voPath, voDurMs) = when (voOutcome) {
                        is TtsGenerationOutcome.Success -> voOutcome.file.absolutePath to voOutcome.durationMs
                        else -> {
                            val reason = when (voOutcome) {
                                is TtsGenerationOutcome.InvalidText -> voOutcome.reason.toString()
                                is TtsGenerationOutcome.SynthesisFailed -> voOutcome.reason
                                TtsGenerationOutcome.EngineUnavailable -> "TTS engine unavailable"
                                TtsGenerationOutcome.InvalidOutput -> "Invalid TTS output"
                                TtsGenerationOutcome.Cancelled -> "TTS cancelled"
                                else -> "Unknown TTS error"
                            }
                            status = "Scene ${idx + 1}/${scenes.size}: Voiceover failed — $reason"
                            null to 0L
                        }
                    }
                    doneSteps++
                    progress = doneSteps.toFloat() / totalSteps.toFloat()

                    readyScenes.add(
                        scene.copy(
                            downloadedClipPath = dest.absolutePath,
                            voiceoverPath = voPath,
                            voiceoverDurationMs = voDurMs
                        )
                    )
                }

                val applied = vm.applyScriptToVideo(
                    scenes = readyScenes,
                    subtitleStyle = subtitleStyle,
                    aspectRatio = aspectRatio,
                    resolution = resolution
                )
                if (!applied) {
                    errorMessage = "Could not build timeline — please check scenes and try again."
                } else {
                    status = null
                }
            } catch (c: CancellationException) {
                status = "Cancelled."
                throw c
            } catch (t: Throwable) {
                errorMessage = t.message ?: "Failed to build video. Check internet and try again."
            } finally {
                if (workJob == coroutineContext[Job]) busy = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            workJob?.cancel()
            vm.closeScriptToVideo()
        },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ApexPalette.BgSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Script to Video",
                        style = MaterialTheme.typography.titleLarge,
                        color = ApexPalette.TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Same pipeline for preview & export · On-device narrator voice",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApexPalette.TextSecondary
                    )
                }
                IconButton(onClick = {
                    workJob?.cancel()
                    vm.closeScriptToVideo()
                }) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = ApexPalette.TextPrimary)
                }
            }

            // Copyright notice
            Surface(
                color = ApexPalette.BgElevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("s2v_copyright_notice")
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Info, contentDescription = "Copyright notice", tint = ApexPalette.Accent, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Free stock clips come from Wikimedia Commons (CC / Public Domain). Creator & license appear on every scene.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApexPalette.TextSecondary
                    )
                }
            }

            // Script input
            OutlinedTextField(
                value = scriptText,
                onValueChange = { scriptText = it },
                label = { Text("Paste your script") },
                placeholder = { Text("Write or paste narration sentences. Each sentence becomes a scene with a matched free clip.") },
                minLines = 3,
                maxLines = 6,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().testTag("s2v_script_input")
            )
            Button(
                onClick = { splitAndMatchClips() },
                enabled = !busy && scriptText.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("s2v_split_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApexPalette.Accent,
                    contentColor = ApexPalette.OnAccent
                )
            ) {
                Text("Split into Scenes & Match Free Clips", fontWeight = FontWeight.SemiBold)
            }

            // Format (16:9 / 9:16) & Resolution (1080p / 4K)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Format", style = MaterialTheme.typography.labelSmall, color = ApexPalette.TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScriptAspectRatio.values().forEach { fmt ->
                            val active = aspectRatio == fmt
                            if (active) {
                                Button(
                                    onClick = { aspectRatio = fmt },
                                    modifier = Modifier.weight(1f).testTag("s2v_aspect_${fmt.label}"),
                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                ) { Text(fmt.label, maxLines = 1) }
                            } else {
                                OutlinedButton(
                                    onClick = { aspectRatio = fmt },
                                    modifier = Modifier.weight(1f).testTag("s2v_aspect_${fmt.label}"),
                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                ) { Text(fmt.label, maxLines = 1) }
                            }
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Export", style = MaterialTheme.typography.labelSmall, color = ApexPalette.TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScriptResolution.values().forEach { res ->
                            val active = resolution == res
                            if (active) {
                                Button(
                                    onClick = { resolution = res },
                                    modifier = Modifier.weight(1f).testTag("s2v_res_${res.label}"),
                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                ) { Text(res.label, maxLines = 1) }
                            } else {
                                OutlinedButton(
                                    onClick = { resolution = res },
                                    modifier = Modifier.weight(1f).testTag("s2v_res_${res.label}"),
                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                ) { Text(res.label, maxLines = 1) }
                            }
                        }
                    }
                }
            }

            // Narrator AI voice (persisted across videos!)
            Surface(
                color = ApexPalette.BgElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = ApexPalette.Accent, modifier = Modifier.size(18.dp))
                        Text("Narrator Voice", color = ApexPalette.TextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("Saved across videos", color = ApexPalette.Accent, fontSize = 10.sp)
                    }
                    if (state.ttsVoices.isEmpty()) {
                        Text(
                            text = if (state.ttsInitFailed) "No on-device TTS engine available." else "Loading device voices…",
                            color = ApexPalette.TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.ttsVoices.forEach { voice ->
                                val available = state.ttsAvailability[voice.id] != TtsAvailability.MissingData
                                val selected = state.ttsSelectedVoiceId == voice.id
                                Surface(
                                    color = if (selected) ApexPalette.Accent else ApexPalette.BgSurface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(enabled = available && !busy) { vm.selectTtsVoice(voice.id) }
                                        .testTag("s2v_voice_${voice.id}")
                                ) {
                                    Text(
                                        text = voice.displayName,
                                        color = if (selected) ApexPalette.OnAccent else ApexPalette.TextPrimary,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Word-level subtitle style controls
            Surface(
                color = ApexPalette.BgElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Word-level Subtitles", color = ApexPalette.TextPrimary, fontWeight = FontWeight.SemiBold)

                    // Font
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        fontOptions.forEach { (key, label) ->
                            val active = subtitleStyle.fontFamily == key
                            Surface(
                                color = if (active) ApexPalette.Accent.copy(alpha = 0.22f) else ApexPalette.BgSurface,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.dp, if (active) ApexPalette.Accent else Color.Transparent, RoundedCornerShape(14.dp))
                                    .clickable { subtitleStyle = subtitleStyle.copy(fontFamily = key) }
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) ApexPalette.Accent else ApexPalette.TextPrimary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // Text colour + highlight colour
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Text", color = ApexPalette.TextSecondary, fontSize = 11.sp)
                            SUBTITLE_TEXT_COLORS.forEach { (argb, label) ->
                                val active = subtitleStyle.textColorArgb == argb
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(if (active) 2.dp else 1.dp, if (active) Color.White else Color.Gray, CircleShape)
                                        .clickable { subtitleStyle = subtitleStyle.copy(textColorArgb = argb) }
                                        .testTag("s2v_text_color_$label")
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("HL", color = ApexPalette.TextSecondary, fontSize = 11.sp)
                            SUBTITLE_HIGHLIGHT_COLORS.forEach { (argb, label) ->
                                val active = subtitleStyle.highlightColorArgb == argb
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(if (active) 2.dp else 1.dp, if (active) Color.White else Color.Gray, CircleShape)
                                        .clickable { subtitleStyle = subtitleStyle.copy(highlightColorArgb = argb) }
                                        .testTag("s2v_hl_color_$label")
                                )
                            }
                        }
                    }

                    // Position slider
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Position", color = ApexPalette.TextSecondary, fontSize = 11.sp)
                        Slider(
                            value = subtitleStyle.verticalPositionY,
                            onValueChange = { subtitleStyle = subtitleStyle.copy(verticalPositionY = it) },
                            valueRange = 0.15f..0.88f,
                            modifier = Modifier.weight(1f).testTag("s2v_subtitle_position")
                        )
                        Text(
                            text = when {
                                subtitleStyle.verticalPositionY < 0.35f -> "Top"
                                subtitleStyle.verticalPositionY > 0.65f -> "Bottom"
                                else -> "Mid"
                            },
                            color = ApexPalette.TextPrimary,
                            fontSize = 11.sp
                        )
                    }

                    // Animation chips
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SUBTITLE_ANIMATIONS.forEach { (animId, label) ->
                            val active = subtitleStyle.animationType == animId
                            Surface(
                                color = if (active) ApexPalette.Accent else ApexPalette.BgSurface,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { subtitleStyle = subtitleStyle.copy(animationType = animId) }
                                    .testTag("s2v_anim_$animId")
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) ApexPalette.OnAccent else ApexPalette.TextPrimary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Progress / status / error
            if (busy) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { workJob?.cancel() }) {
                    Text("Cancel", color = ApexPalette.Danger)
                }
            }
            status?.let { Text(it, color = ApexPalette.TextSecondary, style = MaterialTheme.typography.bodySmall) }
            errorMessage?.let { Text(it, color = ApexPalette.Danger, style = MaterialTheme.typography.bodySmall) }

            // Editable scenes list with clip replace
            scenes.forEach { scene ->
                val clip = scene.matchedClip
                Surface(
                    color = ApexPalette.BgElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("s2v_scene_${scene.index}")
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1F2229))
                            ) {
                                if (clip != null) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(clip.thumbUrl)
                                            .addHeader("User-Agent", "ApexStudio/1.0")
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = clip.title,
                                        modifier = Modifier.matchParentSize(),
                                        contentScale = ContentScale.Crop,
                                        placeholder = ColorPainter(Color(0xFF1F2229)),
                                        error = ColorPainter(Color(0xFF1F2229))
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Scene ${scene.index + 1} · ${(scene.estimatedDurationMs / 1000.0)}s · #${scene.keyword}",
                                    color = ApexPalette.Accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = clip?.let { "${it.creator} · ${it.license}" } ?: "No clip matched",
                                    color = ApexPalette.TextSecondary,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    replaceTargetSceneId = if (replaceTargetSceneId == scene.id) null else scene.id
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("s2v_replace_${scene.index}")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Replace", fontSize = 11.sp)
                            }
                        }

                        OutlinedTextField(
                            value = scene.text,
                            onValueChange = { newText ->
                                scenes = scenes.map { s ->
                                    if (s.id == scene.id) {
                                        s.copy(
                                            text = newText,
                                            keyword = ScriptToVideoEngine.extractSceneKeyword(newText),
                                            estimatedDurationMs = ScriptToVideoEngine.estimateDurationMs(newText)
                                        )
                                    } else s
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy,
                            maxLines = 3
                        )

                        if (replaceTargetSceneId == scene.id && scene.candidates.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                scene.candidates.forEach { candidate: StockItem ->
                                    val isCurrent = clip?.id == candidate.id
                                    Column(
                                        modifier = Modifier
                                            .width(84.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(
                                                width = if (isCurrent) 2.dp else 1.dp,
                                                color = if (isCurrent) ApexPalette.Accent else Color(0xFF2B2F3A),
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                scenes = ScriptToVideoEngine.replaceSceneClip(scenes, scene.id, candidate)
                                                replaceTargetSceneId = null
                                            }
                                            .padding(4.dp)
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(candidate.thumbUrl)
                                                .addHeader("User-Agent", "ApexStudio/1.0")
                                                .build(),
                                            contentDescription = candidate.title,
                                            modifier = Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(6.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                        Text(
                                            text = candidate.title.removePrefix("File:").substringBeforeLast('.'),
                                            color = ApexPalette.TextPrimary,
                                            fontSize = 9.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (scenes.isNotEmpty()) {
                Button(
                    onClick = { buildAndApply() },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApexPalette.Accent,
                        contentColor = ApexPalette.OnAccent
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("s2v_build_button")
                ) {
                    Text(
                        text = "Build Video (${aspectRatio.label} · ${resolution.label})",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
