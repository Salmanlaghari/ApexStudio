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
import com.apexstudio.app.data.script.ApexAiScriptProvider
import com.apexstudio.app.data.stock.StockItem
import com.apexstudio.app.data.stock.StockMediaApi
import com.apexstudio.app.data.tts.TtsAvailability
import com.apexstudio.app.data.tts.TtsGenerationOutcome
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.applyScriptToVideo
import com.apexstudio.app.presentation.viewmodel.closeScriptToVideo
import com.apexstudio.app.presentation.viewmodel.savedNarratorVoiceId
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
    var clipSearchQuery by remember { mutableStateOf("") }
    var clipSearchResults by remember { mutableStateOf<List<StockItem>>(emptyList()) }
    var clipSearchBusy by remember { mutableStateOf(false) }
    var clipSearchError by remember { mutableStateOf<String?>(null) }
    var clipSearchTried by remember { mutableStateOf(false) }

    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var status by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var workJob by remember { mutableStateOf<Job?>(null) }

    val fontOptions = remember { TEXT_FONT_OPTIONS.take(8).ifEmpty { listOf("sans" to "Sans") } }

    fun toggleSceneSearch(scene: ScriptScene) { if (clipSearchBusy && replaceTargetSceneId != scene.id) return;
        errorMessage = null
        if (replaceTargetSceneId == scene.id) {
            replaceTargetSceneId = null
            clipSearchError = null
            clipSearchTried = false
            return
        }
        replaceTargetSceneId = scene.id
        clipSearchQuery = ScriptToVideoEngine.stockSearchQuery(scene.text)
        clipSearchResults = scene.candidates
        clipSearchBusy = false
        clipSearchError = null
        clipSearchTried = false
    }

    fun runClipSearch(scene: ScriptScene) {
        if (clipSearchBusy || busy) return
        val query = clipSearchQuery.trim().ifBlank { ScriptToVideoEngine.stockSearchQuery(scene.text) }
        clipSearchQuery = query
        clipSearchBusy = true
        clipSearchError = null
        clipSearchTried = true
        scope.launch {
            try {
                var searchFailure: String? = null
                val apiItems = runCatching {
                    StockMediaApi.searchVideos(query, fallbackToNature = false)
                }.getOrElse { t ->
                    searchFailure = "Could not search free stock: ${t.message ?: "Check internet connection."}"
                    emptyList()
                }
                val pool = (apiItems + StockMediaApi.FALLBACK_ITEMS.filter { it.isVideo }).distinctBy { it.id }
                val relevant = ScriptToVideoEngine.rankStockMatches(query, pool, limit = 12)
                if (replaceTargetSceneId == scene.id) clipSearchResults = relevant
                if (replaceTargetSceneId == scene.id) clipSearchError = when {
                    relevant.isNotEmpty() -> null
                    searchFailure != null -> searchFailure
                    else -> "No free stock clip matched \"$query\". Try a simple word from the scene, like beach, city, forest or lion."
                }
            } finally {
                clipSearchBusy = false
            }
        }
    }

    fun splitAndMatchClips() {
        val parsed = ScriptToVideoEngine.splitScriptIntoScenes(scriptText)
        if (parsed.isEmpty()) {
            errorMessage = "Paste a script first."
            return
        }
        errorMessage = null
        status = "Searching free stock for ${parsed.size} scene(s)…"
        scenes = parsed
        workJob?.cancel()
        busy = true
        progress = 0f
        workJob = scope.launch {
            try {
                val matched = mutableListOf<ScriptScene>()
                val usedIds = mutableSetOf<String>()
                val failedSearchScenes = mutableListOf<Int>()
                parsed.forEachIndexed { i, scene ->
                    val query = ScriptToVideoEngine.stockSearchQuery(scene.text)
                    val apiResult = runCatching {
                        StockMediaApi.searchVideos(query, fallbackToNature = false)
                    }
                    val apiItems = apiResult.getOrDefault(emptyList())
                    val pool = (apiItems + StockMediaApi.FALLBACK_ITEMS.filter { it.isVideo }).distinctBy { it.id }
                    val ranked = ScriptToVideoEngine.rankStockMatches(scene.text, pool, limit = 24)
                    val unused = ranked.filter { it.id !in usedIds }
                    val pick = unused.firstOrNull() ?: ranked.firstOrNull()
                    if (pick != null) usedIds.add(pick.id)
                    val candidates = if (pick != null) {
                        (listOf(pick) + ranked.filter { it.id != pick.id }).take(12)
                    } else {
                        ranked.take(12)
                    }
                    if (pick == null && apiResult.isFailure) failedSearchScenes.add(i + 1)
                    matched.add(
                        scene.copy(
                            keyword = ScriptToVideoEngine.extractSceneKeyword(scene.text),
                            matchedClip = pick,
                            candidates = candidates
                        )
                    )
                    progress = (i + 1).toFloat() / parsed.size.toFloat()
                }
                scenes = matched
                val unmatched = matched.count { it.matchedClip == null }
                status = buildString {
                    append("Matched relevant free stock for ${matched.size - unmatched}/${matched.size} scene(s).")
                    if (unmatched > 0) {
                        append(" $unmatched scene(s) have no matching free clip — tap Search clip on those scenes or edit the scene text.")
                    }
                    if (failedSearchScenes.isNotEmpty()) {
                        append(" Free stock search failed for scene(s) ${failedSearchScenes.joinToString(", ")} — check internet, then tap Search clip to retry.")
                    }
                }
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
        val missingClipIndex = scenes.indexOfFirst { it.matchedClip == null }
        if (missingClipIndex >= 0) {
            errorMessage = "Scene ${missingClipIndex + 1} has no matching free clip. Tap Search clip to pick a relevant clip, or edit the scene text."
            return
        }
        val selectedVoiceId = state.ttsSelectedVoiceId ?: vm.savedNarratorVoiceId()
        when {
            selectedVoiceId == null && state.ttsInitFailed -> {
                errorMessage = "Narrator voice is unavailable: no on-device text-to-speech engine was found."
                return
            }
            selectedVoiceId == null && state.ttsVoices.isEmpty() -> {
                errorMessage = "Narrator voices are still loading. Wait a moment, then pick a voice."
                return
            }
            selectedVoiceId == null -> {
                errorMessage = "Pick a narrator voice before building."
                return
            }
            state.ttsVoices.isNotEmpty() && state.ttsVoices.none { it.id == selectedVoiceId } -> {
                errorMessage = "The saved narrator voice is not available on this device. Pick another voice."
                return
            }
            state.ttsAvailability[selectedVoiceId ?: ""] == TtsAvailability.MissingData -> {
                errorMessage = "Voice data for the selected narrator voice isn't installed. Install voice data or pick another voice."
                return
            }
        }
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
                    val sceneNo = idx + 1
                    val stockItem = scene.matchedClip
                        ?: throw IllegalStateException("Scene $sceneNo has no matched clip. Tap Search clip to choose a relevant one.")
                    status = "Scene $sceneNo/${scenes.size}: Downloading free clip…"
                    val cleanExt = fileExtension(stockItem.downloadUrl)
                    val dest = File(stockDir, "s2v_${sha256(stockItem.id)}.$cleanExt")
                    if (!dest.exists() || dest.length() == 0L) {
                        StockMediaApi.download(stockItem.downloadUrl, dest)
                    }
                    if (!dest.exists() || dest.length() <= 0L) {
                        throw IllegalStateException("Scene $sceneNo: the free clip download produced an empty file. Try again or pick another clip.")
                    }
                    doneSteps++
                    progress = doneSteps.toFloat() / totalSteps.toFloat()

                    status = "Scene $sceneNo/${scenes.size}: Generating narrator voice…"
                    val voOutcome = vm.synthesizeScriptSceneVoice(scene.text, selectedVoiceId)
                    val (voPath, voDurMs) = when (voOutcome) {
                        is TtsGenerationOutcome.Success -> {
                            if (!voOutcome.file.exists() || voOutcome.file.length() <= 0L || voOutcome.durationMs <= 0L) {
                                throw IllegalStateException("Scene $sceneNo: narrator voice produced empty or invalid audio, so nothing was added. Try again or pick another voice.")
                            }
                            voOutcome.file.absolutePath to voOutcome.durationMs
                        }
                        is TtsGenerationOutcome.InvalidText -> throw IllegalStateException(
                            "Scene $sceneNo: narrator text is empty or too long for the voice engine. Shorten the scene text and try again."
                        )
                        TtsGenerationOutcome.EngineUnavailable -> throw IllegalStateException(
                            "Scene $sceneNo: narrator voice failed — no on-device text-to-speech engine is available. Enable a TTS engine, then try again."
                        )
                        is TtsGenerationOutcome.SynthesisFailed -> throw IllegalStateException(
                            "Scene $sceneNo: narrator voice failed (${voOutcome.reason}). Try again or pick another voice."
                        )
                        TtsGenerationOutcome.InvalidOutput -> throw IllegalStateException(
                            "Scene $sceneNo: narrator voice produced empty or invalid audio, so nothing was added. Try again or pick another voice."
                        )
                        TtsGenerationOutcome.Cancelled -> throw IllegalStateException(
                            "Scene $sceneNo: narrator voice generation timed out or was cancelled. Try again."
                        )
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
                    errorMessage = "Could not build timeline — the project is not ready yet. Close and open Script to Video again."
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

            // Apex AI Script Topic Generator (with clear not-configured fallback notice)
            var topicInput by remember { mutableStateOf("") }
            var topicGenerating by remember { mutableStateOf(false) }
            var topicNotice by remember { mutableStateOf<String?>(null) }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = topicInput,
                    onValueChange = { topicInput = it },
                    label = { Text("Generate Script from Topic (Apex AI)") },
                    placeholder = { Text("e.g. Majestic waterfalls of the world") },
                    singleLine = true,
                    enabled = !busy && !topicGenerating,
                    modifier = Modifier.fillMaxWidth().testTag("s2v_topic_input")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (topicInput.isBlank()) return@Button
                            topicGenerating = true
                            topicNotice = null
                            scope.launch {
                                try {
                                    val res = ApexAiScriptProvider.generateScriptForTopic(topicInput)
                                    if (res.success) {
                                        scriptText = res.scriptText
                                    } else {
                                        topicNotice = res.errorMessage
                                    }
                                } finally {
                                    topicGenerating = false
                                }
                            }
                        },
                        enabled = !busy && !topicGenerating && topicInput.isNotBlank(),
                        modifier = Modifier.weight(1f).testTag("s2v_generate_topic_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ApexPalette.Accent)
                    ) {
                        Text(if (topicGenerating) "Generating…" else "Generate Script", fontWeight = FontWeight.SemiBold)
                    }
                }
                if (topicNotice != null) {
                    Text(
                        text = topicNotice ?: "",
                        color = ApexPalette.Accent,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.testTag("s2v_topic_notice")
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
                                    text = clip?.let { "${it.creator} · ${it.license}" } ?: "No matching free clip found",
                                    color = if (clip == null) ApexPalette.Danger else ApexPalette.TextSecondary,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = { toggleSceneSearch(scene) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("s2v_replace_${scene.index}")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (clip == null) "Search clip" else "Replace", fontSize = 11.sp)
                            }
                        }

                        if (clip == null) {
                            Text(
                                text = "No relevant free stock clip matched \"${scene.keyword}\". Tap Search clip to search with your own word.",
                                color = ApexPalette.Danger,
                                fontSize = 10.sp
                            )
                        }

                        OutlinedTextField(
                            value = scene.text,
                            onValueChange = { newText ->
                                scenes = scenes.map { s ->
                                    if (s.id == scene.id) {
                                        val staleClip = s.matchedClip?.takeIf {
                                            !ScriptToVideoEngine.matchesScene(newText, it.title)
                                        }
                                        s.copy(
                                            text = newText,
                                            keyword = ScriptToVideoEngine.extractSceneKeyword(newText),
                                            estimatedDurationMs = ScriptToVideoEngine.estimateDurationMs(newText),
                                            matchedClip = if (staleClip != null) null else s.matchedClip,
                                            candidates = if (staleClip != null) emptyList() else s.candidates,
                                            downloadedClipPath = if (staleClip != null) null else s.downloadedClipPath
                                        )
                                    } else s
                                }
                                if (replaceTargetSceneId == scene.id) {
                                    clipSearchQuery = ScriptToVideoEngine.stockSearchQuery(newText)
                                    clipSearchError = null
                                    clipSearchTried = false
                                }
                                errorMessage = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy,
                            maxLines = 3
                        )

                        if (replaceTargetSceneId == scene.id) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedTextField(
                                        value = clipSearchQuery,
                                        onValueChange = {
                                            clipSearchQuery = it
                                            clipSearchError = null
                                        },
                                        label = { Text("Search free stock", fontSize = 11.sp) },
                                        singleLine = true,
                                        enabled = !busy && !clipSearchBusy,
                                        modifier = Modifier.weight(1f).testTag("s2v_clip_query_${scene.index}")
                                    )
                                    OutlinedButton(
                                        onClick = { runClipSearch(scene) },
                                        enabled = !busy && !clipSearchBusy,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("s2v_clip_search_button_${scene.index}")
                                    ) {
                                        Text(if (clipSearchBusy) "Searching…" else "Search", fontSize = 11.sp)
                                    }
                                }
                                clipSearchError?.let {
                                    Text(it, color = ApexPalette.Danger, style = MaterialTheme.typography.bodySmall)
                                }
                                if (clipSearchResults.isEmpty() && !clipSearchBusy && !clipSearchTried) {
                                    Text(
                                        text = if (clip == null) {
                                            "No matching clip yet. Type a word from this scene and tap Search."
                                        } else {
                                            "No other matching clips loaded. Tap Search to look again."
                                        },
                                        color = ApexPalette.TextSecondary,
                                        fontSize = 10.sp
                                    )
                                }
                                if (clipSearchResults.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        clipSearchResults.forEach { candidate: StockItem ->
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
                                                        clipSearchError = null
                                                        clipSearchTried = false
                                                        errorMessage = null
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
