package com.apexstudio.app.ui.lens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.lens.LensRegistry
import com.apexstudio.app.data.lens.LensSpec
import com.apexstudio.app.data.lens.LensThemeDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lens Browser 1632 (Prince, 17 Dec 2026): 10 tabs, 4-column 9:16
 * grid. Cards show a blurred preview until that one lens is
 * downloaded (circle progress on tap, then it applies itself and
 * shows clear/usable). Never the whole pack.
 */
@Composable
fun LensBrowserSection(
    activeFilterId: String?,
    onFilterSelected: (String?) -> Unit,
    onIntensityChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var all by remember { mutableStateOf<List<LensSpec>>(emptyList()) }
    var downloaded by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loadFailed by remember { mutableStateOf(false) }
    var loadAttempt by remember { mutableStateOf(0) }
    LaunchedEffect(loadAttempt) {
        loadFailed = false
        val loaded = runCatching {
            withContext(Dispatchers.IO) {
                val specs = LensRegistry.loadCached(context)
                specs to specs.filter { LensThemeDownloader.isCached(context, it) }
                    .map { it.id }.toSet()
            }
        }.getOrDefault(emptyList<LensSpec>() to emptySet())
        all = loaded.first
        downloaded = loaded.second
        loadFailed = loaded.first.isEmpty()
    }
    var tab by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val progress = remember { mutableStateMapOf<String, Float>() }
    val errors = remember { mutableStateMapOf<String, String>() }
    val visible = remember(all, tab, query) { LensRegistry.search(all, query, tab) }

    fun apply(spec: LensSpec) {
        onFilterSelected(spec.id)
        onIntensityChange(spec.intensity)
    }
    fun onCardTap(spec: LensSpec) {
        if (progress.containsKey(spec.id)) return
        errors.remove(spec.id)
        if (spec.id in downloaded) { apply(spec); return }
        progress[spec.id] = 0f
        scope.launch {
            when (val result = LensThemeDownloader.download(context, spec) { p ->
                progress[spec.id] = p
            }) {
                is LensThemeDownloader.Result.Ready -> {
                    downloaded = downloaded + spec.id
                    progress.remove(spec.id)
                    apply(spec)
                }
                is LensThemeDownloader.Result.Failed -> {
                    progress.remove(spec.id)
                    errors[spec.id] = result.message
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = {
                Text("Search 1632 lenses…", color = Color(0xFF6B7280), fontSize = 12.sp)
            },
            leadingIcon = {
                Icon(Icons.Default.Search, null, tint = Color(0xFF9CA3AF),
                    modifier = Modifier.size(18.dp))
            },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color(0xFF161626),
                unfocusedContainerColor = Color(0xFF161626),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFF49E0C0),
                unfocusedBorderColor = Color(0xFF2C2C40)
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { LensChip("All ${all.size}", tab == null) { tab = null } }
            items(LensRegistry.TABS, key = { it }) { label ->
                val count = all.count { label in it.tabs }
                LensChip("$label $count", tab == label) { tab = label }
            }
        }
        Spacer(Modifier.height(12.dp))
        when {
            loadFailed -> Column(
                Modifier.fillMaxWidth().height(160.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Lenses load nahi ho sakay.", color = Color(0xFFFF8A8A), fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Text("Dobara try karein", color = Color(0xFF49E0C0), fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { loadAttempt++ }.padding(6.dp))
            }
            all.isEmpty() -> Box(
                Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center
            ) { CircularProgressIndicator(color = Color(0xFF49E0C0)) }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().height(430.dp)
            ) {
                item {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onFilterSelected(null) }) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(9f / 16f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF1B1B24))
                                .border(if (activeFilterId == null) 2.dp else 1.dp,
                                    if (activeFilterId == null) Color.White
                                    else Color(0xFF2A2A34), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) { Text("∅", color = Color(0xFF7C8092), fontSize = 20.sp) }
                        Spacer(Modifier.height(4.dp))
                        Text("None", color = Color(0xFFB6BAC8), fontSize = 10.sp)
                    }
                }
                items(visible, key = { it.id }) { spec ->
                    LensCard(
                        spec = spec,
                        isSelected = activeFilterId == spec.id,
                        isDownloaded = spec.id in downloaded,
                        downloadProgress = progress[spec.id],
                        hasError = errors.containsKey(spec.id),
                        onClick = { onCardTap(spec) }
                    )
                }
            }
        }
        errors.values.firstOrNull()?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = Color(0xFFFF8A8A), fontSize = 12.sp)
        }
    }
}

@Composable
private fun LensChip(label: String, isSelected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(20.dp))
            .background(if (isSelected) Color(0xFF243A3A) else Color(0xFF1B1B2A))
            .border(1.dp, if (isSelected) Color(0xFF49E0C0) else Color(0xFF2C2C40),
                RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(label, color = if (isSelected) Color(0xFF49E0C0) else Color(0xFF9CA3AF),
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun LensCard(
    spec: LensSpec, isSelected: Boolean, isDownloaded: Boolean,
    downloadProgress: Float?, hasError: Boolean, onClick: () -> Unit
) {
    val context = LocalContext.current
    val thumb by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = null, key1 = spec.id, key2 = isDownloaded
    ) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (isDownloaded) {
                    val file = LensThemeDownloader.cachedFile(context, spec)
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
                } else {
                    context.assets.open(LensRegistry.thumbAsset(spec)).use {
                        BitmapFactory.decodeStream(it)?.asImageBitmap()
                    }
                }
            }.getOrNull()
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(spec.accent).copy(alpha = 0.25f))
                .border(if (isSelected) 2.dp else 1.dp,
                    if (isSelected) Color.White else Color(0xFF2A2A34),
                    RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            thumb?.let { bitmap ->
                Image(
                    bitmap = bitmap, contentDescription = spec.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                        .then(if (isDownloaded) Modifier else Modifier.blur(6.dp))
                )
            }
            if (!isDownloaded && downloadProgress == null) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
            }
            if (spec.star) {
                Box(Modifier.align(Alignment.TopStart).padding(5.dp).size(18.dp)
                    .clip(CircleShape).background(Color(0xFFFFC107)),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Star, "Star lens", tint = Color.Black,
                        modifier = Modifier.size(12.dp))
                }
            }
            spec.counter?.let { counter ->
                Box(Modifier.align(Alignment.TopEnd).padding(5.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)) {
                    Text(counter, color = Color.White, fontSize = 8.sp)
                }
            }
            when {
                downloadProgress != null -> Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        progress = { downloadProgress.coerceIn(0.02f, 1f) },
                        color = Color(0xFF49E0C0),
                        trackColor = Color.White.copy(alpha = 0.25f),
                        strokeWidth = 4.dp, modifier = Modifier.size(40.dp)
                    )
                }
                hasError -> Box(Modifier.align(Alignment.BottomEnd).padding(5.dp)
                    .size(20.dp).clip(CircleShape).background(Color(0xFFB91C1C)),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Refresh, "Retry download", tint = Color.White,
                        modifier = Modifier.size(13.dp))
                }
                isDownloaded -> Box(Modifier.align(Alignment.BottomEnd).padding(5.dp)
                    .size(18.dp).clip(CircleShape).background(Color(0xFF49E0C0)),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Check, "Downloaded", tint = Color.Black,
                        modifier = Modifier.size(12.dp))
                }
                else -> Box(Modifier.align(Alignment.BottomEnd).padding(5.dp)
                    .size(18.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Download, "Tap to download and apply",
                        tint = Color.White, modifier = Modifier.size(12.dp))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(spec.name, color = if (isSelected) Color.White else Color(0xFFB6BAC8),
            fontSize = 9.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
    }
}
