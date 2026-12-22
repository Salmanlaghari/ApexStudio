package com.apexstudio.app.ui.screens.templates

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexstudio.app.data.template.TemplateCatalogRepository
import com.apexstudio.app.data.template.TemplatePackage
import com.apexstudio.app.presentation.viewmodel.TemplateGalleryViewModel
import com.apexstudio.app.presentation.viewmodel.TemplateGalleryViewModelFactory
import com.apexstudio.app.ui.theme.ApexPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Drive-hosted template gallery: real style cards in a 2-column lazy grid,
 * each card showing its lazy-loaded (Drive, SHA-cached) preview image with a
 * duration/slot badge, title and category, plus search and All + category
 * chips. Tapping Apply hands the template id to the caller so the media
 * picker + apply flow can start.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateGalleryScreen(
    onBack: () -> Unit,
    onApplyTemplate: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModelFactory: TemplateGalleryViewModelFactory,
) {
    val viewModel: TemplateGalleryViewModel = viewModel(
        factory = viewModelFactory
    )
    val context = LocalContext.current
    val packages by viewModel.filtered.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedDurationSec by viewModel.selectedDurationSec.collectAsStateWithLifecycle()

    var selectedId by remember { mutableStateOf<String?>(null) }
    val selected = packages.firstOrNull { it.id == selectedId }

    // Duration options exposed as first-class filter chips.
    val durationOptions = listOf(10, 15, 30)

    if (selected != null) {
        TemplateFullScreenPreview(
            template = selected,
            onBack = { selectedId = null },
            onApply = { onApplyTemplate(selected.id) },
            context = context,
        )
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier
            .fillMaxSize()
            .background(ApexPalette.BgBase)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(14.dp, 8.dp, 14.dp, 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ApexPalette.BgElevated)
                ) {
                    Icon(
                        Icons.Default.ArrowBack,
                        contentDescription = "Back",
                        tint = ApexPalette.TextPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Templates",
                        color = ApexPalette.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (loading) "Templates load rahe hain…"
                        else "${packages.size} templates · search · category · duration",
                        color = ApexPalette.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.setQuery(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search name, category, music") },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = ApexPalette.BgElevated,
                    unfocusedContainerColor = ApexPalette.BgElevated,
                    focusedTextColor = ApexPalette.TextPrimary,
                    unfocusedTextColor = ApexPalette.TextPrimary,
                    focusedIndicatorColor = Color(0xFF00E5FF),
                    unfocusedIndicatorColor = ApexPalette.BorderGlass
                )
            )
        }
        // Duration filter chips: 10 / 15 / 30 sec.
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedDurationSec == null,
                    onClick = { viewModel.setSelectedDurationSec(null) },
                    label = { Text("Sab durations") }
                )
                durationOptions.forEach { sec ->
                    FilterChip(
                        selected = selectedDurationSec == sec,
                        onClick = { viewModel.setSelectedDurationSec(sec) },
                        label = { Text("$sec sec") }
                    )
                }
            }
        }
        // Category chips: All + 23 categories.
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { viewModel.setSelectedCategory(null) },
                    label = { Text("All") }
                )
                categories.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { viewModel.setSelectedCategory(category) },
                        label = { Text(category) }
                    )
                }
            }
        }
        error?.let {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    it,
                    color = Color(0xFFFFB4AB),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
        if (packages.isEmpty() && !loading && error == null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "No templates match this search",
                    color = ApexPalette.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
        }
        items(packages, key = { it.id }) { pkg ->
            TemplateCard(
                pkg = pkg,
                selected = pkg.id == selectedId,
                onClick = { selectedId = pkg.id },
                onApply = { onApplyTemplate(pkg.id) },
                context = context,
            )
        }
    }
}

/** One gallery card: lazy cached Drive preview image, duration/slot badge, title, category. */
@Composable
private fun TemplateCard(
    pkg: TemplatePackage,
    selected: Boolean,
    onClick: () -> Unit,
    onApply: () -> Unit,
    context: Context,
) {
    val previewBitmap = produceState<Bitmap?>(
        initialValue = null,
        pkg.id,
        pkg.previewImageSha256
    ) {
        value = withContext(Dispatchers.IO) {
            TemplateCatalogRepository.previewImageFile(context, pkg)?.let { file ->
                BitmapFactory.decodeFile(file.absolutePath)
            }
        }
    }.value

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ApexPalette.BgElevated)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) Color(0xFF00E5FF) else ApexPalette.BorderGlass,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.5625f)
                .clip(RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "Template preview",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(pkg.recipe.themeBackground.fallbackStartArgb.toInt()),
                                    Color(pkg.recipe.themeBackground.fallbackEndArgb.toInt())
                                )
                            )
                        )
                )
            }
            // Duration badge.
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF00E5FF))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    "${pkg.durationMs / 1000}s",
                    color = Color.Black,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            pkg.name,
            color = ApexPalette.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "${pkg.durationMs / 1000} sec · ${pkg.category} · ${pkg.slotCount} clips · ${pkg.aspectRatio}",
            color = Color(0xFF00E5FF),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2
        )
        Text(
            "Music: ${pkg.musicTrack.title}",
            color = ApexPalette.TextSecondary,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Button(onClick = onApply, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Text(
                "Apply — ${pkg.durationMs / 1000} sec template",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** Full-screen preview for the selected template (apply entry point). */
@Composable
private fun TemplateFullScreenPreview(
    template: TemplatePackage,
    onBack: () -> Unit,
    onApply: () -> Unit,
    context: Context,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ApexPalette.BgBase)
    ) {
        // Background: lazy cached preview or theme gradient.
        val previewBitmap = produceState<Bitmap?>(
            initialValue = null,
            template.id,
            template.previewImageSha256
        ) {
            value = withContext(Dispatchers.IO) {
                TemplateCatalogRepository.previewImageFile(context, template)?.let { file ->
                    BitmapFactory.decodeFile(file.absolutePath)
                }
            }
        }.value

        Box(modifier = Modifier.fillMaxSize()) {
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "Template preview",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(template.recipe.themeBackground.fallbackStartArgb.toInt()),
                                    Color(template.recipe.themeBackground.fallbackEndArgb.toInt())
                                )
                            )
                        )
                )
            }
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.45f),
                            Color.Transparent,
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.65f)
                        )
                    )
                )
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                ) {
                    Icon(
                        Icons.Default.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        template.name,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${template.category} · ${template.durationMs / 1000}s · ${template.aspectRatio} · ${template.musicTrack.title} · ${template.musicTrack.bpm} BPM",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    template.recipe.textStyle.sampleTitle,
                    color = Color(template.recipe.textStyle.titleColorArgb.toInt()),
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    template.recipe.textStyle.sampleSubtitle,
                    color = Color(template.recipe.textStyle.subtitleColorArgb.toInt()),
                    fontSize = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.weight(1f))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                template.recipe.slots.forEach { s ->
                    Box(
                        modifier = Modifier
                            .weight(s.durationMs.toFloat())
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = 0.35f))
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Button(onClick = onApply, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("Apply — video chuno", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
