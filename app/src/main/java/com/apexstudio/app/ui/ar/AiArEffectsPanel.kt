package com.apexstudio.app.ui.ar

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.ar.AiArEffectsRegistry
import com.apexstudio.app.data.ar.AiArThemeDownloader
import com.apexstudio.app.data.ar.ArEffectSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * AI/AR 644 effects section (Prince, 17 Dec 2026).
 *
 * Every card shows its real preview image immediately (bundled 128px
 * thumbnail). Tapping a card that is not downloaded yet starts that
 * one effect's download with a circular progress ring on the card;
 * when it finishes the effect applies itself — no second tap, no
 * manual downloading, never the whole pack. Downloaded effects are
 * cached and apply instantly next time.
 */
@Composable
fun AiArEffectsSection(
    activeFilterId: String?,
    onFilterSelected: (String?) -> Unit,
    onIntensityChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var all by remember { mutableStateOf<List<ArEffectSpec>>(emptyList()) }
    var downloaded by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loadFailed by remember { mutableStateOf(false) }
    var loadAttempt by remember { mutableStateOf(0) }
    LaunchedEffect(loadAttempt) {
        loadFailed = false
        val loaded = withContext(Dispatchers.IO) {
            val specs = AiArEffectsRegistry.loadCached(context)
            // Verified cache: length must match the manifest entry, a
            // stray/truncated file never shows as downloaded.
            specs to specs.filter { AiArThemeDownloader.isCached(context, it) }
                .map { it.id }.toSet()
        }
        all = loaded.first
        downloaded = loaded.second
        loadFailed = loaded.first.isEmpty()
    }

    var category by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val progress = remember { mutableStateMapOf<String, Float>() }
    val errors = remember { mutableStateMapOf<String, String>() }

    val categories = remember(all) { AiArEffectsRegistry.categories(all) }
    val visible = remember(all, category, query) {
        AiArEffectsRegistry.search(all, query, category)
    }

    fun apply(spec: ArEffectSpec) {
        onFilterSelected(spec.id)
        onIntensityChange(spec.intensity)
    }

    fun onCardTap(spec: ArEffectSpec) {
        if (progress.containsKey(spec.id)) return
        errors.remove(spec.id)
        if (spec.id in downloaded) {
            apply(spec)
            return
        }
        progress[spec.id] = 0f
        scope.launch {
            when (val result = AiArThemeDownloader.download(context, spec) { p ->
                progress[spec.id] = p
            }) {
                is AiArThemeDownloader.Result.Ready -> {
                    downloaded = downloaded + spec.id
                    progress.remove(spec.id)
                    apply(spec)
                }
                is AiArThemeDownloader.Result.Failed -> {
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
                Text(
                    "Search 644 effects, glasses, big eyes, motion…",
                    color = Color(0xFF6B7280),
                    fontSize = 12.sp
                )
            },
            leadingIcon = {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    tint = Color(0xFF9CA3AF),
                    modifier = Modifier.size(18.dp)
                )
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
            item {
                CategoryChip("All", category == null) { category = null }
            }
            items(categories, key = { it }) { label ->
                CategoryChip(label, category == label) { category = label }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (loadFailed) {
            Column(
                Modifier.fillMaxWidth().height(132.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    "Effects load nahi ho sakay.",
                    color = Color(0xFFFF8A8A),
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Dobara try karein",
                    color = Color(0xFF49E0C0),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { loadAttempt++ }.padding(6.dp)
                )
            }
        } else if (all.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().height(132.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Color(0xFF49E0C0))
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 2.dp)
            ) {
                item {
                    NoneCard(
                        isSelected = activeFilterId == null,
                        onClick = { onFilterSelected(null) }
                    )
                }
                items(visible, key = { it.id }) { spec ->
                    EffectCard(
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

        val firstError = errors.values.firstOrNull()
        if (firstError != null) {
            Spacer(Modifier.height(8.dp))
            Text(firstError, color = Color(0xFFFF8A8A), fontSize = 12.sp)
        }
    }
}

@Composable
private fun CategoryChip(label: String, isSelected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (isSelected) Color(0xFF243A3A) else Color(0xFF1B1B2A))
            .border(
                1.dp,
                if (isSelected) Color(0xFF49E0C0) else Color(0xFF2C2C40),
                RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            label,
            color = if (isSelected) Color(0xFF49E0C0) else Color(0xFF9CA3AF),
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun NoneCard(isSelected: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(84.dp).clickable(onClick = onClick)
    ) {
        Box(
            Modifier.size(84.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1B1B24))
                .border(
                    if (isSelected) 2.dp else 1.dp,
                    if (isSelected) Color(0xFF49E0C0) else Color(0xFF2A2A34),
                    RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF25252F)),
                contentAlignment = Alignment.Center
            ) {
                Text("∅", color = Color(0xFF7C8092), fontSize = 18.sp)
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            "None",
            color = if (isSelected) Color.White else Color(0xFFB6BAC8),
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun EffectCard(
    spec: ArEffectSpec,
    isSelected: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    hasError: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    // Preview image: bundled thumbnail instantly; once downloaded,
    // the card shows the full 512px theme that was fetched for this
    // effect (the download's consumer), decoded down to card size.
    val thumb by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = null,
        key1 = spec.id,
        key2 = isDownloaded
    ) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (isDownloaded) {
                    val file = AiArThemeDownloader.cachedFile(context, spec)
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
                } else {
                    context.assets.open(AiArEffectsRegistry.thumbAsset(spec)).use { input ->
                        BitmapFactory.decodeStream(input)?.asImageBitmap()
                    }
                }
            }.getOrNull()
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(84.dp).clickable(onClick = onClick)
    ) {
        Box(
            Modifier.size(84.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(spec.accent).copy(alpha = 0.25f))
                .border(
                    if (isSelected) 2.dp else 1.dp,
                    if (isSelected) Color(0xFF49E0C0) else Color(0xFF2A2A34),
                    RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            val bitmap = thumb
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = spec.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            when {
                downloadProgress != null -> {
                    Box(
                        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            progress = { downloadProgress.coerceIn(0.02f, 1f) },
                            color = Color(0xFF49E0C0),
                            trackColor = Color.White.copy(alpha = 0.25f),
                            strokeWidth = 4.dp,
                            modifier = Modifier.size(42.dp)
                        )
                    }
                }
                hasError -> {
                    Box(
                        Modifier.align(Alignment.BottomEnd).padding(5.dp)
                            .size(20.dp).clip(CircleShape)
                            .background(Color(0xFFB91C1C)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Retry download",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                isDownloaded -> {
                    Box(
                        Modifier.align(Alignment.BottomEnd).padding(5.dp)
                            .size(18.dp).clip(CircleShape)
                            .background(Color(0xFF49E0C0)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = "Downloaded",
                            tint = Color.Black,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                else -> {
                    Box(
                        Modifier.align(Alignment.BottomEnd).padding(5.dp)
                            .size(18.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = "Tap to download and apply",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            spec.name,
            color = if (isSelected) Color.White else Color(0xFFB6BAC8),
            fontSize = 10.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            spec.categoryLabel,
            color = Color(0xFF6E7284),
            fontSize = 9.sp,
            maxLines = 1
        )
    }
}
