package com.apexstudio.app.ui.screens.picker

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.apexstudio.app.data.picker.DeviceMediaItem
import com.apexstudio.app.data.picker.isNewItem
import com.apexstudio.app.data.picker.MediaPermissionLevel
import com.apexstudio.app.data.picker.MediaPickerRequest
import com.apexstudio.app.data.picker.MediaPickerSelectionState
import com.apexstudio.app.data.picker.PickerMediaFilter
import com.apexstudio.app.data.picker.PickerMediaTab
import com.apexstudio.app.data.picker.PickerTopTab
import com.apexstudio.app.data.picker.PickerVideoThumbnailLoader
import com.apexstudio.app.data.picker.formatVideoDurationMs
import com.apexstudio.app.data.picker.mediaPermissionLevel
import com.apexstudio.app.data.picker.queryDeviceMedia
import com.apexstudio.app.data.picker.requiredMediaPermissions
import com.apexstudio.app.data.picker.sortDeviceMediaNewestFirst
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.ui.screens.editor.StockLibraryContent
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import java.io.File

/**
 * Unified CapCut-style full-screen media picker shared by every entry point
 * (New Project, Edit Photo, Timeline +, Overlay +, Replace, Cover, Signature,
 * Background Replace image, and Templates).
 *
 * - Top tabs: Recent / Stock (reusing the real [StockLibraryContent] library).
 * - Inside Recent: Videos / Photos sub-tabs backed by real MediaStore queries.
 * - 3-column grid with real thumbnails and `m:ss` duration labels on videos.
 * - Multi-select circles displaying tap-order count badges (1, 2, 3...).
 * - Bottom bar: real HD (original quality) toggle + Add button.
 */
@Composable
fun CapCutMediaPickerScreen(
    request: MediaPickerRequest,
    onDismiss: () -> Unit,
    onConfirm: (uris: List<Uri>, originalQuality: Boolean) -> Unit,
    onStockFilePicked: (file: File, title: String, isVideo: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Injected media list used instead of querying MediaStore. Kept `emptyList()` by default
     * so production behavior is unchanged (real device queries via [queryDeviceMedia]).
     * Non-empty bypasses MediaStore/permission gating — a seam for Compose UI tests.
     */
    initialMediaItems: List<DeviceMediaItem> = emptyList(),
    /**
     * Whether the grid tiles load real images/thumbnails. Kept `true` by default for
     * production. Tests pass `false` to avoid Coil lifecycle observers and network I/O.
     */
    loadImages: Boolean = true
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var topTab by remember { mutableStateOf(PickerTopTab.RECENT) }
    var mediaTab by remember(request.filter, request.initialTab) {
        mutableStateOf(
            if (request.filter.allows(request.initialTab)) request.initialTab
            else request.filter.defaultTab()
        )
    }
    var selection by remember(request.maxSelection) {
        mutableStateOf(MediaPickerSelectionState(maxSelection = request.maxSelection))
    }
    var hdEnabled by remember { mutableStateOf(false) }

    var permissionTick by remember { mutableIntStateOf(0) }
    var askedPermissionOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        askedPermissionOnce = true
        permissionTick++
    }

    // Re-check permissions when returning from system Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLevel = remember(mediaTab, permissionTick) {
        mediaPermissionLevel(context, mediaTab)
    }

    // Automatically prompt once on open when permission hasn't been granted yet.
    // Never prompts when a media list was injected (test seam).
    LaunchedEffect(topTab, request.filter, initialMediaItems) {
        if (topTab == PickerTopTab.RECENT &&
            initialMediaItems.isEmpty() &&
            !askedPermissionOnce &&
            mediaPermissionLevel(context, mediaTab) == MediaPermissionLevel.DENIED
        ) {
            askedPermissionOnce = true
            permissionLauncher.launch(requiredMediaPermissions(request.filter))
        }
    }

    var loading by remember { mutableStateOf(false) }
    var mediaItems by remember(initialMediaItems) { mutableStateOf<List<DeviceMediaItem>>(initialMediaItems) }

    LaunchedEffect(topTab, mediaTab, permissionLevel, permissionTick, initialMediaItems) {
        if (topTab != PickerTopTab.RECENT) {
            mediaItems = emptyList()
            loading = false
            return@LaunchedEffect
        }
        // Injected list (tests): skip MediaStore query and permission gating entirely.
        if (initialMediaItems.isNotEmpty()) {
            mediaItems = sortDeviceMediaNewestFirst(initialMediaItems)
            loading = false
            return@LaunchedEffect
        }
        if (permissionLevel == MediaPermissionLevel.DENIED) {
            mediaItems = emptyList()
            loading = false
            return@LaunchedEffect
        }
        loading = true
        mediaItems = sortDeviceMediaNewestFirst(queryDeviceMedia(context, mediaTab))
        loading = false
    }

    BackHandler(onBack = onDismiss)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ApexPalette.BgBase)
            .windowInsetsPadding(
                WindowInsets.statusBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
            .testTag("capcut_media_picker")
    ) {
        // Header: Close + Top Tabs (Recent / Stock).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .testTag("picker_header"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp).testTag("picker_close")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close picker",
                    tint = ApexPalette.TextPrimary
                )
            }
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PickerTopTabItem(
                    label = "Recent",
                    selected = topTab == PickerTopTab.RECENT,
                    onClick = { topTab = PickerTopTab.RECENT },
                    testTag = "picker_tab_recent"
                )
                if (request.allowStock) {
                    Spacer(Modifier.width(24.dp))
                    PickerTopTabItem(
                        label = "Stock",
                        selected = topTab == PickerTopTab.STOCK,
                        onClick = { topTab = PickerTopTab.STOCK },
                        testTag = "picker_tab_stock"
                    )
                }
            }
            // Balance the leading close button so tabs stay centered.
            Spacer(Modifier.size(48.dp))
        }

        if (topTab == PickerTopTab.STOCK && request.allowStock) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                StockLibraryContent(
                    onStockDownloaded = { title, file, isVideo ->
                        onStockFilePicked(file, title, isVideo)
                    },
                    allowedFilter = request.filter,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {

        // Sub-tabs inside Recent: Videos / Photos.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PickerSubTabItem(
                label = "Videos",
                selected = mediaTab == PickerMediaTab.VIDEOS,
                enabled = request.filter.allows(PickerMediaTab.VIDEOS),
                onClick = { mediaTab = PickerMediaTab.VIDEOS },
                testTag = "picker_subtab_videos"
            )
            PickerSubTabItem(
                label = "Photos",
                selected = mediaTab == PickerMediaTab.PHOTOS,
                enabled = request.filter.allows(PickerMediaTab.PHOTOS),
                onClick = { mediaTab = PickerMediaTab.PHOTOS },
                testTag = "picker_subtab_photos"
            )
        }

        // Android 14+ partial access hint so users can expand access.
        if (permissionLevel == MediaPermissionLevel.PARTIAL) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ApexPalette.BgElevated)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Showing selected photos & videos only.",
                    color = ApexPalette.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = {
                        permissionLauncher.launch(requiredMediaPermissions(request.filter))
                    }
                ) {
                    Text("Manage", color = ApexPalette.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Main grid / permission / loading / empty area.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
        ) {
            when {
                permissionLevel == MediaPermissionLevel.DENIED && initialMediaItems.isEmpty() -> {
                    PickerPermissionDeniedState(
                        mediaTab = mediaTab,
                        onGrant = {
                            permissionLauncher.launch(requiredMediaPermissions(request.filter))
                        },
                        onOpenSettings = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            runCatching { context.startActivity(intent) }
                        }
                    )
                }
                loading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = ApexPalette.Accent
                    )
                }
                mediaItems.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (mediaTab == PickerMediaTab.VIDEOS) Icons.Default.Videocam else Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            tint = ApexPalette.TextTertiary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = if (mediaTab == PickerMediaTab.VIDEOS) {
                                "No videos found on this device"
                            } else {
                                "No photos found on this device"
                            },
                            color = ApexPalette.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                else -> {
                    // Recomputed per recomposition; the badge is purely visual.
                    val nowSec = System.currentTimeMillis() / 1000L
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("picker_media_grid"),
                        contentPadding = PaddingValues(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(mediaItems, key = { it.uri }) { item ->
                            val badge = selection.badgeNumber(item.uri)
                            PickerMediaGridTile(
                                item = item,
                                badgeNumber = badge,
                                isNew = isNewItem(item.dateAddedSec, nowSec),
                                loadImages = loadImages,
                                onToggle = { selection = selection.toggle(item.uri) }
                            )
                        }
                    }
                }
            }
        }

        }
        // Bottom bar: Selection summary + HD toggle + Add button.
        // Background spans behind the system navigation bar while the row
        // applies navigationBars + ime insets once (matching BottomNavBar),
        // keeping Add (N) strictly above 3-button/gesture nav and keyboard.
        Surface(
            color = ApexPalette.BgSurface,
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(width = 1.dp, color = ApexPalette.BorderGlass)
                .testTag("picker_bottom_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.navigationBars
                            .union(WindowInsets.ime)
                            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (selection.count > 0) "${selection.count} selected" else "Select media",
                    color = ApexPalette.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )

                // HD toggle: ON = original quality; OFF = standard 1080p-optimized import.
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (hdEnabled) ApexPalette.AccentSoft else ApexPalette.BgElevated
                        )
                        .border(
                            width = 1.dp,
                            color = if (hdEnabled) ApexPalette.Accent else ApexPalette.BorderGlass,
                            shape = RoundedCornerShape(18.dp)
                        )
                        .clickable(role = Role.Switch) { hdEnabled = !hdEnabled }
                        .semantics {
                            selected = hdEnabled
                            contentDescription = if (hdEnabled) {
                                "HD original quality enabled"
                            } else {
                                "HD original quality disabled"
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                        .testTag("picker_hd_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Hd,
                        contentDescription = null,
                        tint = if (hdEnabled) ApexPalette.Accent else ApexPalette.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "HD",
                        color = if (hdEnabled) ApexPalette.Accent else ApexPalette.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = {
                        val ordered = selection.orderedUris().map { Uri.parse(it) }
                        if (ordered.isNotEmpty()) {
                            onConfirm(ordered, hdEnabled)
                        }
                    },
                    enabled = selection.canAdd,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApexPalette.Accent,
                        contentColor = ApexPalette.OnAccent,
                        disabledContainerColor = ApexPalette.BgElevated,
                        disabledContentColor = ApexPalette.TextMuted
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    modifier = Modifier
                        .testTag("picker_add_button")
                        .semantics {
                            contentDescription = if (selection.count > 0) {
                                "Add ${selection.count} selected media"
                            } else {
                                "Add media"
                            }
                        }
                ) {
                    val label = if (selection.count > 0) {
                        "${request.confirmLabel} (${selection.count})"
                    } else {
                        request.confirmLabel
                    }
                    Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PickerTopTabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = if (selected) ApexPalette.TextPrimary else ApexPalette.TextTertiary,
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(28.dp)
                .height(2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (selected) ApexPalette.Accent else Color.Transparent)
        )
    }
}

@Composable
private fun PickerSubTabItem(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val textColor = when {
        !enabled -> ApexPalette.TextMuted
        selected -> ApexPalette.TextPrimary
        else -> ApexPalette.TextSecondary
    }
    Column(
        modifier = Modifier
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp)
            .heightIn(min = 48.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(22.dp)
                .height(2.dp)
                .background(if (selected) ApexPalette.Accent else Color.Transparent)
        )
    }
}

@Composable
private fun PickerMediaGridTile(
    item: DeviceMediaItem,
    badgeNumber: Int?,
    isNew: Boolean,
    loadImages: Boolean = true,
    onToggle: () -> Unit
) {
    val context = LocalContext.current
    val isSelected = badgeNumber != null

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .background(ApexPalette.BgElevated)
            .then(
                if (isSelected) Modifier.border(2.dp, ApexPalette.Accent) else Modifier
            )
            .clickable(onClick = onToggle)
            .testTag("picker_item_${item.id}")
    ) {
        if (!loadImages) {
            Icon(
                imageVector = if (item.type == ClipType.IMAGE) Icons.Default.PhotoLibrary else Icons.Default.Videocam,
                contentDescription = item.name,
                tint = ApexPalette.TextTertiary,
                modifier = Modifier
                    .size(28.dp)
                    .align(Alignment.Center)
            )
        } else if (item.type == ClipType.IMAGE) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(Uri.parse(item.uri))
                    .size(256)
                    .crossfade(false)
                    .build(),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val thumbnail by produceState<Bitmap?>(initialValue = null, key1 = item.uri) {
                value = PickerVideoThumbnailLoader.load(context, item, sizePx = 256)
            }
            if (thumbnail != null) {
                Image(
                    bitmap = thumbnail!!.asImageBitmap(),
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Videocam,
                    contentDescription = item.name,
                    tint = ApexPalette.TextTertiary,
                    modifier = Modifier
                        .size(28.dp)
                        .align(Alignment.Center)
                )
            }
        }

        // Dim selected items slightly so the count badge pops cleanly.
        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f))
            )
        }

        // Selection circle / tap-order count badge (top-right).
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(
                    if (isSelected) ApexPalette.Accent else Color.Black.copy(alpha = 0.45f)
                )
                .border(
                    width = 1.5.dp,
                    color = if (isSelected) ApexPalette.Accent else Color.White,
                    shape = CircleShape
                )
                .testTag("picker_badge_${item.id}")
                .semantics(mergeDescendants = true) {
                    if (badgeNumber != null) contentDescription = badgeNumber.toString()
                },
            contentAlignment = Alignment.Center
        ) {
            if (badgeNumber != null) {
                Text(
                    text = badgeNumber.toString(),
                    color = ApexPalette.OnAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Real video duration formatted as m:ss (bottom-right).
        if (item.type == ClipType.VIDEO) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = formatVideoDurationMs(item.durationMs),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // "New" pill (top-left). The selection badge is top-right and the
        // duration label is bottom-right, so this never covers either.
        if (isNew) {
            Surface(
                color = ApexPalette.Accent,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
            ) {
                Text(
                    text = "New",
                    color = ApexPalette.OnAccent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun PickerPermissionDeniedState(
    mediaTab: PickerMediaTab,
    onGrant: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp)
            .testTag("picker_permission_denied"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = if (mediaTab == PickerMediaTab.VIDEOS) Icons.Default.Videocam else Icons.Default.PhotoLibrary,
            contentDescription = null,
            tint = ApexPalette.Accent,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Allow access to your photos & videos",
            color = ApexPalette.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "ApexStudio needs permission to display your device's videos and photos in this picker. Nothing leaves your phone.",
            color = ApexPalette.TextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onGrant,
            colors = ButtonDefaults.buttonColors(
                containerColor = ApexPalette.Accent,
                contentColor = ApexPalette.OnAccent
            ),
            modifier = Modifier.fillMaxWidth().testTag("picker_grant_permission")
        ) {
            Text("Grant access", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onOpenSettings,
            modifier = Modifier.fillMaxWidth().testTag("picker_open_settings")
        ) {
            Text("Open Settings", color = ApexPalette.TextPrimary)
        }
    }
}

internal class HostedMediaPickerEntry(
    val key: Any,
    val request: MediaPickerRequest,
    val onDismiss: () -> Unit,
    val onConfirm: (uris: List<Uri>, originalQuality: Boolean) -> Unit,
    val onStockFilePicked: (file: File, title: String, isVideo: Boolean) -> Unit,
    val initialMediaItems: List<DeviceMediaItem>,
    val loadImages: Boolean
)

/**
 * In-window full-screen host state for [CapCutMediaPickerScreen].
 *
 * Hosting the picker inside the Activity's own edge-to-edge window avoids the
 * separate floating Compose `Dialog` window whose sizing and navigation-bar
 * insets can push the bottom Add bar off-screen on Android 15/16 devices
 * (targetSdk 36, Xiaomi HyperOS).
 */
class MediaPickerHostState {
    internal var entry by mutableStateOf<HostedMediaPickerEntry?>(null)
        private set

    internal fun show(next: HostedMediaPickerEntry) {
        entry = next
    }

    internal fun clear(ownerKey: Any) {
        if (entry?.key === ownerKey) {
            entry = null
        }
    }
}

val LocalMediaPickerHost = staticCompositionLocalOf<MediaPickerHostState?> { null }

/**
 * Provides an in-window overlay layer above [content] (including BottomNavBar)
 * so [CapCutMediaPickerDialog] renders directly inside the host window with
 * reliable edge-to-edge system-bar insets.
 */
@Composable
fun ProvideMediaPickerHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val hostState = remember { MediaPickerHostState() }
    CompositionLocalProvider(LocalMediaPickerHost provides hostState) {
        Box(modifier = modifier.fillMaxSize()) {
            content()
            val active = hostState.entry
            if (active != null) {
                key(active.key) {
                    Surface(
                        color = ApexPalette.BgBase,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("capcut_media_picker_host_overlay")
                    ) {
                        CapCutMediaPickerScreen(
                            request = active.request,
                            onDismiss = active.onDismiss,
                            onConfirm = active.onConfirm,
                            onStockFilePicked = active.onStockFilePicked,
                            initialMediaItems = active.initialMediaItems,
                            loadImages = active.loadImages
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full-screen wrapper so any screen or sheet can open the exact same
 * CapCut-style media picker above existing UI.
 *
 * When a [LocalMediaPickerHost] ancestor is present (ApexRoot for HomeScreen
 * and EditorScreen, and ManualBackgroundReplacePanel's Dialog), the picker is
 * rendered directly inside that window so it shares reliable edge-to-edge
 * status-bar and navigation-bar insets. Otherwise it falls back to a full-screen
 * edge-to-edge [Dialog] with explicit MATCH_PARENT layout.
 */
@Composable
fun CapCutMediaPickerDialog(
    request: MediaPickerRequest?,
    onDismiss: () -> Unit,
    onConfirm: (uris: List<Uri>, originalQuality: Boolean) -> Unit,
    onStockFilePicked: (file: File, title: String, isVideo: Boolean) -> Unit,
    initialMediaItems: List<DeviceMediaItem> = emptyList(),
    loadImages: Boolean = true
) {
    val host = LocalMediaPickerHost.current
    if (host != null) {
        val callerKey = remember { Any() }
        val currentOnDismiss by rememberUpdatedState(onDismiss)
        val currentOnConfirm by rememberUpdatedState(onConfirm)
        val currentOnStockFilePicked by rememberUpdatedState(onStockFilePicked)

        SideEffect {
            if (request != null) {
                val existing = host.entry
                if (existing?.key !== callerKey ||
                    existing.request != request ||
                    existing.initialMediaItems != initialMediaItems ||
                    existing.loadImages != loadImages
                ) {
                    host.show(
                        HostedMediaPickerEntry(
                            key = callerKey,
                            request = request,
                            onDismiss = { currentOnDismiss() },
                            onConfirm = { uris, originalQuality ->
                                currentOnConfirm(uris, originalQuality)
                            },
                            onStockFilePicked = { file, title, isVideo ->
                                currentOnStockFilePicked(file, title, isVideo)
                            },
                            initialMediaItems = initialMediaItems,
                            loadImages = loadImages
                        )
                    )
                }
            } else {
                host.clear(callerKey)
            }
        }
        DisposableEffect(host, callerKey) {
            onDispose {
                host.clear(callerKey)
            }
        }
        return
    }

    if (request == null) return
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { window ->
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                window.setGravity(Gravity.FILL)
            }
        }
        CapCutMediaPickerScreen(
            request = request,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
            onStockFilePicked = onStockFilePicked,
            initialMediaItems = initialMediaItems,
            loadImages = loadImages
        )
    }
}

