package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexstudio.app.data.drive.DriveEffectPreview
import com.apexstudio.app.data.drive.DriveStudioRepository
import com.apexstudio.app.data.drive.DriveStudioRepository.ItemState
import com.apexstudio.app.data.drive.DriveStudioRepository.Kind
import com.apexstudio.app.data.drive.DriveStudioRepository.ManifestState
import com.apexstudio.app.data.effect.WorkspaceFilterThumbnailGenerator
import com.apexstudio.app.ui.theme.EditorPalette
import kotlinx.coroutines.launch

/**
 * "New from Drive" rows for the real editor Filters/Effects screens.
 *
 * Cards show the actual manifest preview look, the exact file size and the
 * download state. A tap downloads only that card's file; nothing applies
 * until the SHA-256 and size check pass. A failure shows a message and a
 * Retry action, never a half-applied effect.
 */

@Composable
internal fun DriveStudioFilterRow(
    onUse: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    DriveStudioRowScaffold(
        kind = Kind.FILTER,
        title = "New from Drive · filters",
        tag = "drive-filter-row",
        onUse = onUse,
        modifier = modifier,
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
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items by DriveStudioRepository.items.collectAsStateWithLifecycle()
    val states by DriveStudioRepository.itemStates.collectAsStateWithLifecycle()
    val manifestState by DriveStudioRepository.manifestState.collectAsStateWithLifecycle()
    val visible = remember(items, kind) { items.filter { it.kind == kind } }
    var previews by remember(kind) { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    var retrying by remember { mutableStateOf(false) }

    LaunchedEffect(kind) {
        DriveStudioRepository.refresh(context, forceRefresh = false)
    }
    LaunchedEffect(visible) {
        previews = visible.mapNotNull { item ->
            val bitmap = when (kind) {
                Kind.FILTER -> item.filterPreview?.let {
                    WorkspaceFilterThumbnailGenerator.generateSinglePreview(context, it.parameters)
                }
                Kind.EFFECT -> item.effectPreview?.let {
                    DriveEffectPreview.render(context, it)
                }
            }
            bitmap?.let { item.id to it.asImageBitmap() }
        }.toMap()
    }

    if (manifestState is ManifestState.NotConfigured) return
    if (visible.isEmpty() && manifestState !is ManifestState.Failed) return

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
                "max 1 MB · download on tap",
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
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(visible, key = { it.id }) { item ->
                val state = states[item.id] ?: ItemState.Available
                val selected = kind == Kind.EFFECT && activeId == item.effectId
                DriveCard(
                    itemKey = item.id,
                    title = item.name,
                    sizeBytes = item.sizeBytes,
                    isNew = item.isNew,
                    preview = previews[item.id],
                    state = state,
                    selected = selected,
                    tag = if (kind == Kind.FILTER) "drive-filter-card" else "drive-effect-card",
                    onTap = {
                        if (state == ItemState.Downloaded) {
                            onUse(if (kind == Kind.FILTER) item.filterPresetId else item.effectId)
                        } else if (state !is ItemState.Downloading) {
                            scope.launch {
                                val result = DriveStudioRepository.downloadItem(context, item)
                                if (result == ItemState.Downloaded) {
                                    onUse(if (kind == Kind.FILTER) item.filterPresetId else item.effectId)
                                }
                            }
                        }
                    },
                )
            }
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
                    contentDescription = "$title real preview",
                    contentScale = ContentScale.Crop,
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
        val status = when (state) {
            ItemState.Downloaded -> "Ready · ${formatBytes(sizeBytes)}"
            is ItemState.Downloading -> "${(state.fraction * 100).toInt()}%"
            is ItemState.Failed -> "Retry · ${formatBytes(sizeBytes)}"
            ItemState.Available -> "Get ${formatBytes(sizeBytes)}"
        }
        Text(
            status,
            color = when (state) {
                is ItemState.Failed -> EditorPalette.Warning
                ItemState.Downloaded -> EditorPalette.NeonCyan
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

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024f * 1024f))
    bytes >= 1024L -> "%.0f KB".format(bytes / 1024f)
    else -> "$bytes B"
}
