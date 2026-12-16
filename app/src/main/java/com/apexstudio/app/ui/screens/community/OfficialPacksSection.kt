package com.apexstudio.app.ui.screens.community

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.apexstudio.app.data.packs.OfficialMegaPack
import com.apexstudio.app.data.stickers.Sticker749Pack
import com.apexstudio.app.data.stickers.TextPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OfficialPacksSection(
    requireSignIn: ((() -> Unit) -> Unit),
    onUseNow: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var megaInstalled by remember { mutableStateOf(false) }
    var stickersInstalled by remember { mutableStateOf(false) }
    var textInstalled by remember { mutableStateOf(false) }

    var megaProgress by remember { mutableStateOf<Int?>(null) }
    var stickersProgress by remember { mutableStateOf<Int?>(null) }
    var textProgress by remember { mutableStateOf<Int?>(null) }

    var megaError by remember { mutableStateOf<String?>(null) }
    var stickersError by remember { mutableStateOf<String?>(null) }
    var textError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            megaInstalled = OfficialMegaPack.isInstalled(context)
            stickersInstalled = try {
                Sticker749Pack.installedItems(context).isNotEmpty()
            } catch (_: Exception) {
                false
            }
            textInstalled = try {
                TextPack.installedItems(context).isNotEmpty()
            } catch (_: Exception) {
                false
            }
        }
    }

    fun startMegaDownload() {
        if (megaProgress != null) return
        megaError = null
        megaProgress = 0
        scope.launch {
            try {
                val error = OfficialMegaPack.download(context) { percent ->
                    megaProgress = percent.coerceIn(0, 100)
                }
                if (error == null) {
                    megaInstalled = true
                    megaError = null
                } else {
                    megaError = error
                }
            } catch (e: Exception) {
                megaError = e.message?.ifBlank { "Download failed." } ?: "Download failed."
            } finally {
                megaProgress = null
            }
        }
    }

    fun startStickersDownload() {
        if (stickersProgress != null) return
        stickersError = null
        stickersProgress = 0
        scope.launch {
            try {
                val result = Sticker749Pack.download(context) { downloaded, total ->
                    stickersProgress = if (total > 0L) {
                        ((downloaded * 100L) / total).coerceIn(0L, 100L).toInt()
                    } else {
                        0
                    }
                }
                val installed = withContext(Dispatchers.IO) {
                    try {
                        Sticker749Pack.installedItems(context).isNotEmpty()
                    } catch (_: Exception) {
                        false
                    }
                }
                if (installed) {
                    stickersInstalled = true
                    stickersError = null
                } else {
                    stickersError = result?.ifBlank { "Download failed." } ?: "Download failed."
                }
            } catch (e: Exception) {
                stickersError = e.message?.ifBlank { "Download failed." } ?: "Download failed."
            } finally {
                stickersProgress = null
            }
        }
    }

    fun startTextDownload() {
        if (textProgress != null) return
        textError = null
        textProgress = 0
        scope.launch {
            try {
                val result = TextPack.download(context) { percent ->
                    textProgress = percent.coerceIn(0, 100)
                }
                val installed = withContext(Dispatchers.IO) {
                    try {
                        TextPack.installedItems(context).isNotEmpty()
                    } catch (_: Exception) {
                        false
                    }
                }
                if (installed) {
                    textInstalled = true
                    textError = null
                } else {
                    textError = result?.ifBlank { "Download failed." } ?: "Download failed."
                }
            } catch (e: Exception) {
                textError = e.message?.ifBlank { "Download failed." } ?: "Download failed."
            } finally {
                textProgress = null
            }
        }
    }

    LazyRow(
        modifier = modifier.testTag("official-packs-section"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OfficialPackCard(
                testTag = "official-pack-mega",
                title = "Mega Pack",
                description = "592 filters + 125 templates",
                meta = "20 MB",
                installed = megaInstalled,
                progress = megaProgress,
                error = megaError,
                downloadLabel = "Download (20 MB)",
                onDownload = { requireSignIn { startMegaDownload() } },
                onUseNow = { requireSignIn { onUseNow(OfficialMegaPack.FIRST_TEMPLATE_ID) } }
            )
        }
        item {
            OfficialPackCard(
                testTag = "official-pack-stickers",
                title = "Stickers 749",
                description = "749 stickers",
                meta = "25 MB",
                installed = stickersInstalled,
                progress = stickersProgress,
                error = stickersError,
                downloadLabel = "Download sticker pack (25 MB)",
                onDownload = { requireSignIn { startStickersDownload() } },
                onUseNow = { requireSignIn { onUseNow("") } }
            )
        }
        item {
            OfficialPackCard(
                testTag = "official-pack-text",
                title = "Text Pack",
                description = "1878 text styles",
                meta = "49 MB",
                installed = textInstalled,
                progress = textProgress,
                error = textError,
                downloadLabel = "Download text pack (49 MB)",
                onDownload = { requireSignIn { startTextDownload() } },
                onUseNow = { requireSignIn { onUseNow("") } }
            )
        }
        item {
            Card(
                modifier = Modifier
                    .width(220.dp)
                    .testTag("official-pack-laghari")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Laghari 078",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Bundled looks",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Included",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = { requireSignIn { onUseNow("") } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("official-pack-laghari-use-now")
                    ) {
                        Text("Use now")
                    }
                }
            }
        }
    }
}

@Composable
private fun OfficialPackCard(
    testTag: String,
    title: String,
    description: String,
    meta: String,
    installed: Boolean,
    progress: Int?,
    error: String?,
    downloadLabel: String,
    onDownload: () -> Unit,
    onUseNow: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(220.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(4.dp))
            when {
                progress != null -> {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0, 100) / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("$testTag-progress")
                    )
                    Text(
                        text = "${progress.coerceIn(0, 100)}%",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                installed -> {
                    Button(
                        onClick = onUseNow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("$testTag-use-now")
                    ) {
                        Text("Use now")
                    }
                }
                else -> {
                    Button(
                        onClick = onDownload,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("$testTag-download")
                    ) {
                        Text(if (error != null) "Retry" else downloadLabel)
                    }
                }
            }
            if (error != null && progress == null && !installed) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
