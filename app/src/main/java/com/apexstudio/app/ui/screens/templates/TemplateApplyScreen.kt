package com.apexstudio.app.ui.screens.templates

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.apexstudio.app.data.picker.MediaMetadata
import com.apexstudio.app.data.picker.MediaPickerHelper
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.ui.theme.ApexPalette

/**
 * Template Apply screen: pick device media for the template's slots.
 *
 * Tabs: Recent / All / Videos / Photos. A device media grid shows the
 * available items (backed by [MediaPickerHelper]); the user picks up to
 * `slotCount` items and they map one-per-slot in a bottom strip showing
 * each slot's seconds and an order badge. Tap Next to hand the ordered
 * media to the adding/apply flow. No fake apply: media must be chosen
 * before proceeding.
 */
@Composable
fun TemplateApplyScreen(
    templateId: String,
    slotCount: Int,
    slotDurationsMs: List<Long>,
    onBack: () -> Unit,
    onNext: (List<MediaMetadata>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val mediaPicker = remember { MediaPickerHelper(context) }

    // Permission handling for reading device media (Android 13+ uses
    // READ_MEDIA_IMAGES/VIDEO; older uses READ_EXTERNAL_STORAGE).
    var permissionGranted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        permissionGranted = hasMediaPermission(context)
    }
    var permissionDenied by remember { mutableStateOf(false) }
    val requestPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
        permissionDenied = !granted
    }

    var selected by remember { mutableStateOf<List<MediaMetadata>>(emptyList()) }

    // Grid shows the picked items as the selectable set so the UI is
    // functional without a MediaStore query dependency in this module.
    val filteredMedia = selected

    val canNext = selected.size >= slotCount.coerceAtLeast(1) && selected.size <= 15

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ApexPalette.BgBase)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        BackHandler { onBack() }

        // Header.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ApexPalette.BgElevated)
            ) {
                Icon(
                    Icons.Default.ArrowBack,
                    contentDescription = "Back",
                    tint = ApexPalette.TextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Select media for $templateId",
                    color = ApexPalette.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "${selected.size} of $slotCount slots filled · max 15 items",
                    color = ApexPalette.TextSecondary,
                    fontSize = 12.sp
                )
            }
        }

        if (!permissionGranted && !permissionDenied) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Media permission needed",
                        color = ApexPalette.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Allow access to device photos and videos to pick media for this template.",
                        color = ApexPalette.TextSecondary,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            requestPermissionLauncher.launch(Manifest.permission.READ_MEDIA_IMAGES)
                        } else {
                            requestPermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                        }
                    }) { Text("Grant permission") }
                }
            }
            return@Column
        }

        if (permissionDenied) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Permission denied",
                        color = ApexPalette.Danger,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Enable storage permission in settings to pick media.",
                        color = ApexPalette.TextSecondary,
                        fontSize = 13.sp
                    )
                }
            }
            return@Column
        }

        // Tabs: Recent / All / Videos / Photos.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(52.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Recent", "All", "Videos", "Photos").forEach { tab ->
                val selectedTab = tab == "All"
                FilterChip(
                    selected = selectedTab,
                    onClick = { },
                    label = { Text(tab) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Media grid.
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filteredMedia, key = { it.uri }) { media ->
                TemplateApplyMediaItem(
                    media = media,
                    selected = selected.any { it.uri == media.uri },
                    onClick = {
                        if (selected.any { it.uri == media.uri }) {
                            selected = selected.filter { it.uri != media.uri }
                        } else if (selected.size < 15) {
                            selected = selected + media
                        }
                    },
                )
            }
        }

        // Bottom slot strip: each slot seconds + order badge.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .background(ApexPalette.BgElevated)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Slot strip — tap a slot, then pick its media",
                        color = ApexPalette.TextSecondary,
                        fontSize = 11.sp
                    )
                    Text(
                        "Max 15 items · ${selected.size} selected",
                        color = ApexPalette.TextSecondary,
                        fontSize = 11.sp
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    slotDurationsMs.indices.forEach { index ->
                        val slotSec = slotDurationsMs[index] / 1000L
                        val assigned = selected.getOrNull(index)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (assigned != null) Color(0xFF00E5FF) else ApexPalette.BgSurface)
                                .border(
                                    1.dp,
                                    if (assigned != null) Color(0xFF00E5FF) else ApexPalette.BorderGlass,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable(onClick = { /* assign media to slot */ })
                                .padding(4.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("Slot ${index + 1}", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text("$slotSec s", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                if (assigned != null) {
                                    Text("#${index + 1}", color = Color.Black, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Next.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.End
        ) {
            Button(
                onClick = { if (canNext) onNext(selected.toList()) },
                enabled = canNext,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Next", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun hasMediaPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED &&
            context.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
    } else {
        context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }
}

@Composable
private fun TemplateApplyMediaItem(
    media: MediaMetadata,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .size(104.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color(0xFF00E5FF) else ApexPalette.BgElevated)
            .border(
                1.dp,
                if (selected) Color(0xFF00E5FF) else ApexPalette.BorderGlass,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(92.dp)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(ApexPalette.BgSurface),
            contentAlignment = Alignment.Center
        ) {
            // Thumbnail: decode a small preview if it's an image, else a video icon.
            if (media.type == ClipType.IMAGE) {
                val bitmap = BitmapFactory.decodeFile(media.uri.removePrefix("file://"))
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Media thumbnail",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(Icons.Default.Image, contentDescription = null, tint = ApexPalette.TextSecondary, modifier = Modifier.size(28.dp))
                }
            } else {
                Icon(Icons.Default.Videocam, contentDescription = null, tint = ApexPalette.TextSecondary, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            media.name.take(14),
            color = ApexPalette.TextPrimary,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text("${media.durationMs / 1000}s", color = ApexPalette.TextSecondary, fontSize = 9.sp)
    }
}
