package com.apexstudio.app.ui.screens.ailab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.ai.AiFeatureRegistry
import com.apexstudio.app.data.ailab.AiLabCatalog
import com.apexstudio.app.ui.screens.editor.ModelDownloadsDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Tier A — the "AI Lab" screen: one honest home for the 21 on-device AI
 * features already shipped in the repo.
 *
 * It only reads [AiFeatureRegistry.all] on Dispatchers.IO (SHA-verified file
 * inventory), maps it through [AiLabCatalog.capabilities], and shows the
 * registry's own status message verbatim. No inference, no new model, no new
 * dependency, no network — so it cannot worsen the transition/preview path.
 *
 * "Optional AI models" opens the EXISTING ModelDownloadsDialog (user-driven
 * download, only after a tap). Action buttons call [onOpenWorkspace], which
 * the host wires to the existing Home editor entry workspaces; informational
 * entries get no action at all.
 */
@Composable
fun AiLabScreen(
    onBack: () -> Unit,
    onOpenWorkspace: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current.applicationContext
    var items by remember { mutableStateOf(emptyList<AiLabCatalog.Capability>()) }
    var summary by remember { mutableStateOf("Checking which AI tools are available…") }
    var showDownloads by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(context, revision) {
        try {
            val inventory = withContext(Dispatchers.IO) { AiFeatureRegistry.all(context) }
            items = AiLabCatalog.capabilities(inventory)
            summary = AiLabCatalog.summary(inventory)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            summary = "Could not check AI availability. Your project is unchanged."
        }
    }

    val shown = remember(items, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) items else items.filter {
            it.title.lowercase().contains(q) || it.summary.lowercase().contains(q) ||
                it.group.lowercase().contains(q)
        }
    }

    Column(modifier.fillMaxSize().background(Color(0xFF080A0F))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, "Back", tint = Color.White)
            }
            Text("AI Lab", color = Color.White, fontSize = 18.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { showDownloads = true }) {
                Icon(Icons.Default.Download, "Optional AI models", tint = Color(0xFF00E5FF))
            }
        }
        Text(summary, color = Color(0xFF00E5FF), fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 14.dp))
        Text(AiLabCatalog.HONESTY_NOTICE, color = Color(0xFF9C90A8), fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        Text("On-device tools · no key · optional model downloads only when you tap",
            color = Color(0xFF6FE39A), fontSize = 10.sp,
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp))
        androidx.compose.material3.OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search on-device AI tools", fontSize = 11.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                .height(50.dp),
            shape = RoundedCornerShape(10.dp)
        )

        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            item(key = "script_to_video_featured") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .background(Color(0xFF121826), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFF00E5FF), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Script to Video",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "NEW",
                            color = Color(0xFF080A0F),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(Color(0xFF00E5FF), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Paste script -> auto scenes, free stock clips, saved narrator voice, word-level subtitles (16:9 / 9:16, 1080p / 4K).",
                        color = Color(0xFFB8C0D0),
                        fontSize = 11.sp
                    )
                    TextButton(onClick = { onOpenWorkspace("script-to-video") }) {
                        Text("Open Script to Video", color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold)
                    }
                }
            }
            AiLabCatalog.GROUPS.forEach { group ->
                val groupItems = shown.filter { it.group == group }
                if (groupItems.isNotEmpty()) {
                    item(key = "header-$group") {
                        Text(group, color = Color(0xFFB79CFF), fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 8.dp))
                    }
                    items(groupItems, key = { it.id.name }) { c ->
                        AiLabCapabilityCard(c) {
                            c.route?.let { onOpenWorkspace(it.workspace) }
                        }
                    }
                }
            }
        }
    }

    if (showDownloads) {
        ModelDownloadsDialog(onDismiss = { showDownloads = false; revision++ })
    }
}

@Composable
private fun AiLabCapabilityCard(c: AiLabCatalog.Capability, onOpen: () -> Unit) {
    val ready = c.status == "Available"
    Column(
        Modifier.fillMaxWidth().padding(vertical = 5.dp)
            .background(Color(0xFF12151F), RoundedCornerShape(12.dp))
            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.title, color = Color.White, fontSize = 13.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(c.status, color = if (ready) Color(0xFF6FE39A) else Color(0xFFFFB347),
                fontSize = 10.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(c.summary, color = Color(0xFFB0B8C8), fontSize = 10.sp)
        Spacer(Modifier.height(4.dp))
        Text(c.detail, color = Color(0xFF7C8598), fontSize = 10.sp)
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val models = c.modelFiles.joinToString(", ").ifBlank { "no model file (signal/heuristic)" }
            Text(
                (if (c.bundledByDefault) "Bundled · " else "Optional pack · ") + models,
                color = Color(0xFF667085), fontSize = 9.sp,
                modifier = Modifier.weight(1f), maxLines = 2
            )
            if (c.route != null) {
                TextButton(onClick = onOpen) {
                    Text("Open", color = Color(0xFF00E5FF), fontSize = 11.sp)
                }
            }
        }
    }
}
