package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexstudio.app.data.drive.DownloadedShaderStore
import com.apexstudio.app.data.drive.DriveStudioRepository
import com.apexstudio.app.data.drive.DriveStudioRepository.ItemState
import com.apexstudio.app.data.drive.DriveStudioRepository.Kind
import com.apexstudio.app.data.drive.DriveStudioRepository.ManifestState
import com.apexstudio.app.data.drive.ShaderBlendModes
import com.apexstudio.app.data.drive.ShaderSettings
import com.apexstudio.app.data.drive.ShaderSettingsStore
import com.apexstudio.app.data.effect.WorkspaceFilterThumbnailGenerator
import com.apexstudio.app.ui.theme.EditorPalette
import kotlinx.coroutines.launch

/**
 * "New from Drive" rows for the real editor Filters/Effects screens.
 *
 * Every item is one GLSL shader file. A tap downloads only that card's file.
 * Nothing applies until size, SHA-256 and shader source checks pass. Thumbnails
 * are rendered by GL from the downloaded shader, and the selected shader shows
 * its strength + 15 settings controls. The same shader and settings run in
 * preview and export.
 */

@Composable
internal fun DriveStudioFilterRow(
    onUse: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    originalSelected: Boolean = false,
    onOriginal: (() -> Unit)? = null,
) {
    DriveStudioRowScaffold(
        kind = Kind.FILTER,
        title = "New from Drive · filters",
        tag = "drive-filter-row",
        onUse = onUse,
        modifier = modifier,
        enabled = enabled,
        originalSelected = originalSelected,
        onOriginal = onOriginal,
    )
}

@Composable
internal fun DriveStudioEffectRow(
    activeFxId: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    DriveStudioRowScaffold(
        kind = Kind.EFFECT,
        title = "New from Drive · effects",
        tag = "drive-effect-row",
        activeId = activeFxId,
        onUse = onSelect,
        modifier = modifier,
    )
}

@Composable
private fun DriveStudioRowScaffold(
    kind: Kind,
    title: String,
    tag: String,
    activeId: String? = null,
    onUse: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    originalSelected: Boolean = false,
    onOriginal: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items by DriveStudioRepository.items.collectAsStateWithLifecycle()
    val states by DriveStudioRepository.itemStates.collectAsStateWithLifecycle()
    val manifestState by DriveStudioRepository.manifestState.collectAsStateWithLifecycle()
    val downloadedEntries by DownloadedShaderStore.entries.collectAsStateWithLifecycle()
    val allSettings by ShaderSettingsStore.settings.collectAsStateWithLifecycle()
    var query by remember(kind) { mutableStateOf("") }
    var category by remember(kind) { mutableStateOf("All") }
    var previews by remember(kind) { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    var selectedKey by remember(kind) { mutableStateOf<String?>(null) }
    var retrying by remember { mutableStateOf(false) }

    LaunchedEffect(kind) {
        DriveStudioRepository.refresh(context, forceRefresh = false)
    }
    val scoped = remember(items, kind) {
        items.filter { it.kind == kind }.sortedWith(
            compareByDescending<DriveStudioRepository.DriveStudioItem> { it.isNew }.thenBy { it.name.lowercase() },
        )
    }
    val categories = remember(scoped) {
        listOf("All") + scoped.map { it.category }.distinct().sorted()
    }
    val visible = remember(scoped, query, category) {
        val q = query.trim().lowercase()
        scoped.filter { item ->
            (category == "All" || item.category == category) &&
                (q.isEmpty() || (item.name + " " + item.category + " " + item.id).lowercase().contains(q))
        }
    }
    val downloadedIds = remember(downloadedEntries, visible, allSettings) {
        visible.map { it.registryId }.filter { id -> downloadedEntries.any { it.id == id } }
    }
    val settingsKey = remember(allSettings, downloadedIds) {
        downloadedIds.joinToString("|") { it + ":" + ShaderSettingsStore.get(it).hashCode() }
    }
    LaunchedEffect(downloadedIds, settingsKey) {
        if (downloadedIds.isNotEmpty()) {
            previews = previews + WorkspaceFilterThumbnailGenerator.generateShaderThumbnails(
                context = context,
                ids = downloadedIds,
            )
        }
    }

    if (manifestState is ManifestState.NotConfigured) return
    if (scoped.isEmpty() && manifestState !is ManifestState.Failed) return

    Column(modifier = modifier.fillMaxWidth().testTag(tag)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                color = EditorPalette.TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${scoped.size} shaders · max 1 MB · tap to get",
                color = EditorPalette.TextTertiary,
                fontSize = 9.sp,
            )
        }
        (manifestState as? ManifestState.Ready)?.offlineMessage?.let { note ->
            Text(
                note,
                color = EditorPalette.Warning,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val failure = manifestState as? ManifestState.Failed
        if (failure != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    failure.message,
                    color = EditorPalette.Warning,
                    fontSize = 10.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    enabled = !retrying,
                    onClick = {
                        retrying = true
                        scope.launch {
                            DriveStudioRepository.refresh(context, forceRefresh = true)
                            retrying = false
                        }
                    },
                    modifier = Modifier.testTag("$tag-retry"),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Retry", fontSize = 11.sp)
                }
            }
        }
        if (manifestState is ManifestState.Loading) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    color = EditorPalette.NeonPurple,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Loading Drive catalog…", color = EditorPalette.TextSecondary, fontSize = 10.sp)
            }
            return@Column
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(EditorPalette.BgSurface)
                    .border(1.dp, EditorPalette.BorderGlass, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text("Search ${kind.wire}s…", color = EditorPalette.TextTertiary, fontSize = 10.sp)
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = EditorPalette.TextPrimary, fontSize = 10.sp),
                    cursorBrush = SolidColor(EditorPalette.NeonCyan),
                    modifier = Modifier.fillMaxWidth().testTag("$tag-search"),
                )
            }
            Spacer(Modifier.width(6.dp))
            Text("${visible.size}/${scoped.size}", color = EditorPalette.TextTertiary, fontSize = 9.sp)
        }
        if (categories.size > 2) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                categories.forEach { name ->
                    val selected = category == name
                    Text(
                        name,
                        color = if (selected) EditorPalette.BgDeep else EditorPalette.TextSecondary,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) EditorPalette.NeonCyan else EditorPalette.BgSurface)
                            .clickable { category = name }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 3.dp),
        ) {
            if (kind == Kind.FILTER && onOriginal != null &&
                (query.isBlank() || "original".contains(query.trim().lowercase()))
            ) {
                item(key = "original-none") {
                    Column(
                        modifier = Modifier
                            .width(84.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (originalSelected) EditorPalette.BgElevated else EditorPalette.BgDeep)
                            .border(
                                if (originalSelected) 2.dp else 1.dp,
                                if (originalSelected) EditorPalette.NeonPurple else EditorPalette.BorderGlass,
                                RoundedCornerShape(10.dp),
                            )
                            .testTag("$tag-original")
                            .clickable(enabled = enabled) {
                                selectedKey = null
                                onOriginal()
                            }
                            .padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(EditorPalette.BgSurface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = androidx.compose.ui.res.painterResource(
                                    com.apexstudio.app.R.drawable.filter_sample_portrait
                                ),
                                contentDescription = "Original, no filter",
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text("Original", color = EditorPalette.TextPrimary, fontSize = 9.sp, maxLines = 1)
                        Text("No filter", color = EditorPalette.TextTertiary, fontSize = 8.sp, maxLines = 1)
                    }
                }
            }
            items(visible, key = { it.id }) { item ->
                val state = states[item.id] ?: ItemState.Available
                val registryId = item.registryId
                val selected = if (kind == Kind.EFFECT) activeId == registryId else selectedKey == registryId
                DriveCard(
                    itemKey = item.id,
                    title = item.name,
                    sizeBytes = item.sizeBytes,
                    isNew = item.isNew,
                    preview = previews[registryId],
                    state = state,
                    selected = selected,
                    tag = if (kind == Kind.FILTER) "drive-filter-card" else "drive-effect-card",
                    onTap = {
                        if (!enabled) {
                            // Stale target: panel shows the reason;
                            // never silently preview the original.
                        } else if (state == ItemState.Downloaded) {
                            selectedKey = registryId
                            onUse(registryId)
                        } else if (state !is ItemState.Downloading) {
                            scope.launch {
                                val result = DriveStudioRepository.downloadItem(context, item)
                                if (result == ItemState.Downloaded) {
                                    selectedKey = registryId
                                    onUse(registryId)
                                }
                            }
                        }
                    },
                )
            }
        }
        val settingsId = if (kind == Kind.EFFECT) activeId else selectedKey
        val settingsEntry = downloadedEntries.firstOrNull { it.id == settingsId }
        if (settingsEntry != null) {
            ShaderSettingsPanel(
                itemId = settingsEntry.id,
                title = settingsEntry.name,
                modifier = Modifier.padding(top = 4.dp).testTag("$tag-settings"),
            )
        }
    }
}

@Composable
private fun DriveCard(
    itemKey: String,
    title: String,
    sizeBytes: Long,
    isNew: Boolean,
    preview: ImageBitmap?,
    state: ItemState,
    selected: Boolean,
    tag: String,
    onTap: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(84.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) EditorPalette.BgElevated else EditorPalette.BgDeep)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) EditorPalette.NeonPurple else EditorPalette.BorderGlass,
                RoundedCornerShape(10.dp),
            )
            .testTag("$tag-$itemKey")
            .clickable(onClick = onTap)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(EditorPalette.BgSurface),
        ) {
            if (preview != null) {
                Image(
                    bitmap = preview,
                    contentDescription = "$title shader preview",
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // Show bundled sample thumbnail instead of "GLSL" debug text.
                // This ensures every filter card shows a real frame thumbnail.
                Image(
                    painter = androidx.compose.ui.res.painterResource(
                        com.apexstudio.app.R.drawable.filter_sample_portrait
                    ),
                    contentDescription = "$title shader preview",
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (isNew) {
                Box(
                    modifier = Modifier
                        .padding(3.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(EditorPalette.NeonCyan)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text("NEW", color = EditorPalette.BgDeep, fontSize = 7.sp, fontWeight = FontWeight.Black)
                }
            }
            if (state == ItemState.Downloaded) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = "Downloaded",
                    tint = EditorPalette.NeonCyan,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp).size(14.dp),
                )
            } else if (state !is ItemState.Downloading) {
                Icon(
                    Icons.Default.CloudDownload,
                    contentDescription = "Download",
                    tint = EditorPalette.TextPrimary,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp).size(14.dp),
                )
            }
            if (state is ItemState.Downloading) {
                LinearProgressIndicator(
                    progress = { state.fraction.coerceIn(0f, 1f) },
                    color = EditorPalette.NeonCyan,
                    trackColor = EditorPalette.BgDeep,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            title,
            color = EditorPalette.TextPrimary,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val status = when {
            state == ItemState.Downloaded -> "Ready · ${formatBytes(sizeBytes)}"
            state is ItemState.Downloading -> "${(state.fraction * 100).toInt()}%"
            state is ItemState.Failed -> "Retry · ${formatBytes(sizeBytes)}"
            else -> "Get ${formatBytes(sizeBytes)}"
        }
        Text(
            status,
            color = when {
                state is ItemState.Failed -> EditorPalette.Warning
                state == ItemState.Downloaded -> EditorPalette.NeonCyan
                else -> EditorPalette.TextTertiary
            },
            fontSize = 8.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        (state as? ItemState.Failed)?.let {
            Text(
                it.message,
                color = EditorPalette.Warning,
                fontSize = 7.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Strength + the 15 pack settings. Changes are live in preview, export and thumbnails. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ShaderSettingsPanel(
    itemId: String,
    title: String,
    modifier: Modifier = Modifier,
) {
    val settingsMap by ShaderSettingsStore.settings.collectAsState()
    // Observed as Compose state so each manual slider (Speed, Size, Angle,
    // Tint, Blend, Brightness, Contrast, Saturation) tracks its dragged value
    // and persists in the UI; the store is also read live by GlslShaderGlEffect
    // / FxGlEffect every frame, so preview == export.
    val current = settingsMap[itemId] ?: ShaderSettings()
    val update: (ShaderSettings) -> Unit = { next -> ShaderSettingsStore.update(itemId, next) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(EditorPalette.BgSurface)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Shader settings · $title",
                color = EditorPalette.TextSecondary,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (current.compareBypass) "Before" else "Reset",
                color = EditorPalette.NeonCyan,
                fontSize = 9.sp,
                modifier = Modifier.clickable {
                    if (current.compareBypass) update(current.copy(compareBypass = false))
                    else ShaderSettingsStore.reset(itemId)
                }.padding(horizontal = 4.dp),
            )
        }
        SettingSlider("Strength", current.strength, 0f..1f, "s-strength") { update(current.copy(strength = it)) }
        SettingSlider("Speed", current.speed, 0f..3f, "s-speed") { update(current.copy(speed = it)) }
        SettingSlider("Size / Scale", current.size, 0.25f..4f, "s-size") { update(current.copy(size = it)) }
        SettingSlider("Angle", current.angle, -180f..180f, "s-angle") { update(current.copy(angle = it)) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Tint", color = EditorPalette.TextTertiary, fontSize = 8.sp, modifier = Modifier.width(62.dp))
            TINT_CHOICES.forEach { hex ->
                val on = current.tintHex == hex
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(parseTint(hex))
                        .border(if (on) 2.dp else 1.dp, if (on) EditorPalette.NeonCyan else EditorPalette.BorderGlass, RoundedCornerShape(8.dp))
                        .clickable { update(current.copy(tintHex = hex)) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Blend", color = EditorPalette.TextTertiary, fontSize = 8.sp, modifier = Modifier.width(62.dp))
            ShaderBlendModes.names.forEachIndexed { index, name ->
                val on = current.blendMode == index
                Text(
                    name.take(4),
                    color = if (on) EditorPalette.BgDeep else EditorPalette.TextSecondary,
                    fontSize = 8.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (on) EditorPalette.NeonCyan else EditorPalette.BgDeep)
                        .clickable { update(current.copy(blendMode = index)) }
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
        SettingSlider("Brightness", current.brightness, -0.5f..0.5f, "s-brightness") { update(current.copy(brightness = it)) }
        SettingSlider("Contrast", current.contrast, 0.5f..1.8f, "s-contrast") { update(current.copy(contrast = it)) }
        SettingSlider("Saturation", current.saturation, 0f..2f, "s-saturation") { update(current.copy(saturation = it)) }
        SettingSlider("Temperature", current.temperature, -1f..1f, "s-temperature") { update(current.copy(temperature = it)) }
        SettingSlider("Tint Shift", current.tintShift, -1f..1f, "s-tintShift") { update(current.copy(tintShift = it)) }
        SettingSlider("Sharpness", current.sharpness, 0f..2f, "s-sharpness") { update(current.copy(sharpness = it)) }
        SettingSlider("Vignette", current.vignette, 0f..1f, "s-vignette") { update(current.copy(vignette = it)) }
        SettingSlider("Grain", current.grain, 0f..1f, "s-grain") { update(current.copy(grain = it)) }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { update(current.copy(compareBypass = !current.compareBypass)) },
        ) {
            Text("Compare (Before)", color = EditorPalette.TextSecondary, fontSize = 9.sp, modifier = Modifier.weight(1f))
            Text(
                if (current.compareBypass) "ON" else "OFF",
                color = if (current.compareBypass) EditorPalette.NeonCyan else EditorPalette.TextTertiary,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("s-compare"),
            )
        }
    }
}

@Composable
private fun SettingSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    tag: String,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = EditorPalette.TextTertiary, fontSize = 8.sp, modifier = Modifier.width(62.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f).height(22.dp).testTag(tag),
        )
        Text("%.2f".format(value), color = EditorPalette.TextSecondary, fontSize = 8.sp, modifier = Modifier.width(34.dp))
    }
}

private fun parseTint(hex: String): androidx.compose.ui.graphics.Color = runCatching {
    androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(androidx.compose.ui.graphics.Color.White)

private val TINT_CHOICES = listOf("#ffffff", "#ffd6a5", "#ff8fa3", "#8ecbff", "#b8f2b0", "#d0b3ff")

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024f * 1024f))
    bytes >= 1024L -> "%.0f KB".format(bytes / 1024f)
    else -> "$bytes B"
}
