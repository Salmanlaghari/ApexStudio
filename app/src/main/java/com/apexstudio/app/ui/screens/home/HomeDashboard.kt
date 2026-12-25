package com.apexstudio.app.ui.screens.home

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Approved Home/Library dark palette matching the Google AI Studio preview:
 * pure black canvas, near-black cards with hairline borders, cyan accent.
 * The editor keeps its own theme and approved bottom toolbar unchanged.
 */
internal object HomePalette {
    val background = Color(0xFF000000)
    val surface = Color(0xFF121216)
    val surfaceMuted = Color(0xFF19191F)
    val ink = Color(0xFFFFFFFF)
    val inkSecondary = Color(0xFF8E95A2)
    val inkTertiary = Color(0xFF6B7280)
    val border = Color(0xFF23252C)
    val violet = Color(0xFF00E5FF)
    val violetDeep = Color(0xFF121216)
    val cyanDeep = Color(0xFF00CBE6)
    val onAccent = Color(0xFF000000)
    val newBadge = Color(0xFFFF3366)
    val onlineDot = Color(0xFF34D399)
}

/** Where a Home or Library tool tile actually goes. No tile is decorative. */
internal enum class HomeToolAction {
    /** Opens the Templates browser overlay. */
    TEMPLATES,

    /** Opens the downloadable content-packs screen. */
    PACKS,

    /** Opens the .apexproj / .alight file importer. */
    IMPORT_PROJECT,

    /** Opens the photo picker and lands in the editor's photo-edit panel. */
    PHOTO_EDITOR,

    /** Opens the Presets destination. */
    PRESETS,

    /** Opens the Community destination. */
    COMMUNITY,

    /**
     * Opens the editor on a freshly picked video (or empty stock project for
     * `stock`) with [HomeTool.entryWorkspace] active.
     */
    EDITOR_TOOL
}

internal data class HomeTool(
    val id: String,
    val label: String,
    val action: HomeToolAction,
    /** Editor entry workspace for [HomeToolAction.EDITOR_TOOL]; null otherwise. */
    val entryWorkspace: String? = null,
    val badge: String? = null
) {
    val testTag: String get() = "home-tool-$id"
}

/**
 * Editor entry workspaces Home or Library may request. EditorScreen must
 * handle every one of these; HomeDashboardWiringTest pins both sides together.
 */
internal val HOME_EDITOR_ENTRY_WORKSPACES: Set<String> = setOf(
    "auto-cut",
    "magic",
    "captions",
    "music",
    "bg-removal",
    "mega-pack",
    "clean-hd",
    "hd-enhance",
    "voiceover",
    "beauty",
    "text-styles",
    "photo-edit",
    "stock"
)

/**
 * The 4x2 Home quick-tools grid matching the approved preview. Every tile
 * maps to a real, already-shipped screen or editor panel in ApexStudio.
 */
internal val HOME_TOOLS: List<HomeTool> = listOf(
    HomeTool("auto-cut", "AutoCut", HomeToolAction.EDITOR_TOOL, "auto-cut"),
    HomeTool("beauty", "Retouch", HomeToolAction.EDITOR_TOOL, "beauty"),
    HomeTool("auto-captions", "Captions", HomeToolAction.EDITOR_TOOL, "captions"),
    HomeTool("hd-enhance", "AI UHD", HomeToolAction.EDITOR_TOOL, "hd-enhance"),
    HomeTool("bg-removal", "Remove BG", HomeToolAction.EDITOR_TOOL, "bg-removal"),
    HomeTool("photo-editor", "Photo editor", HomeToolAction.PHOTO_EDITOR),
    HomeTool("magic", "Magic", HomeToolAction.EDITOR_TOOL, "magic", badge = "NEW"),
    HomeTool("templates", "Templates", HomeToolAction.TEMPLATES)
)

/**
 * Secondary real destinations moved to Library so Home stays exact to the
 * approved preview while zero existing features disappear.
 */
internal val HOME_LIBRARY_TOOLS: List<HomeTool> = listOf(
    HomeTool("free-stock", "Free Stock / Store", HomeToolAction.EDITOR_TOOL, "stock"),
    HomeTool("presets", "Presets", HomeToolAction.PRESETS),
    HomeTool("community", "Community", HomeToolAction.COMMUNITY),
    HomeTool("mega-pack", "Mega Pack", HomeToolAction.EDITOR_TOOL, "mega-pack"),
    HomeTool("clean-hd", "Clean HD", HomeToolAction.EDITOR_TOOL, "clean-hd"),
    HomeTool("music", "Music", HomeToolAction.EDITOR_TOOL, "music"),
    HomeTool("voiceover", "Voiceover", HomeToolAction.EDITOR_TOOL, "voiceover"),
    HomeTool("text-styles", "Text Styles", HomeToolAction.EDITOR_TOOL, "text-styles"),
    HomeTool("import", "Import Project", HomeToolAction.IMPORT_PROJECT),
    HomeTool("packs", "Content Packs", HomeToolAction.PACKS)
)

/**
 * Pure connectivity helper: returns true only when active capabilities report
 * a validated internet connection. Never hardcodes or fakes offline status.
 */
internal fun isDeviceOnline(capabilities: NetworkCapabilities?): Boolean =
    capabilities != null &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

/** Pure label formatter for the header status badge. */
internal fun homeStatusBadgeLabel(isOnline: Boolean): String =
    if (isOnline) "FREE · ONLINE" else "FREE · OFFLINE"

@Composable
internal fun rememberIsOnline(): Boolean {
    val context = LocalContext.current
    val cm = remember(context) {
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    }
    fun currentOnline(): Boolean =
        runCatching { isDeviceOnline(cm?.getNetworkCapabilities(cm.activeNetwork)) }
            .getOrDefault(false)

    var online by remember(cm) { mutableStateOf(currentOnline()) }
    DisposableEffect(cm) {
        if (cm == null) return@DisposableEffect onDispose {}
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                online = currentOnline()
            }

            override fun onLost(network: Network) {
                online = currentOnline()
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                online = isDeviceOnline(caps)
            }
        }
        val registered = runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
            true
        }.getOrDefault(false)
        online = currentOnline()
        onDispose {
            if (registered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }
    return online
}

private fun homeToolIcon(toolId: String): ImageVector = when (toolId) {
    "auto-cut" -> Icons.Default.ContentCut
    "beauty" -> Icons.Default.FaceRetouchingNatural
    "auto-captions" -> Icons.Default.ClosedCaption
    "hd-enhance" -> Icons.Default.Hd
    "bg-removal" -> Icons.Default.Layers
    "photo-editor" -> Icons.Default.Brush
    "magic" -> Icons.Default.AutoFixHigh
    "templates" -> Icons.Default.GridView
    "free-stock" -> Icons.Default.Collections
    "presets" -> Icons.Default.Storefront
    "community" -> Icons.Default.Groups
    "mega-pack" -> Icons.Default.Collections
    "clean-hd" -> Icons.Default.Tune
    "music" -> Icons.Default.MusicNote
    "voiceover" -> Icons.Default.RecordVoiceOver
    "text-styles" -> Icons.Default.TextFields
    "import" -> Icons.Default.UploadFile
    else -> Icons.Default.Extension
}

private fun homeToolIconTint(toolId: String): Color = when (toolId) {
    "hd-enhance", "magic", "free-stock", "presets", "community", "clean-hd", "music", "import" ->
        HomePalette.violet
    else -> HomePalette.ink
}

/** 4-column dark rounded-card tools grid matching the approved preview. */
@Composable
internal fun HomeToolsGrid(
    onTool: (HomeTool) -> Unit,
    tools: List<HomeTool> = HOME_TOOLS
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home-tools-grid"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        tools.chunked(4).forEach { rowTools ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowTools.forEach { tool ->
                    HomeToolTile(
                        tool = tool,
                        onClick = { onTool(tool) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(4 - rowTools.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun HomeToolTile(
    tool: HomeTool,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tool.testTag)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(HomePalette.surface)
                    .border(1.dp, HomePalette.border, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    homeToolIcon(tool.id),
                    contentDescription = null,
                    tint = homeToolIconTint(tool.id),
                    modifier = Modifier.size(24.dp)
                )
            }
            if (tool.badge != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 8.dp, y = (-6).dp)
                        .clip(RoundedCornerShape(50))
                        .background(HomePalette.newBadge)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                        .testTag("${tool.testTag}-badge")
                ) {
                    Text(
                        tool.badge,
                        color = Color.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 10.sp,
                        maxLines = 1
                    )
                }
            }
        }
        Text(
            tool.label,
            color = HomePalette.inkSecondary,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .testTag("${tool.testTag}-label")
                .padding(horizontal = 1.dp)
        )
    }
}

/**
 * Approved Home CTA block: full-width cyan "New project" button above two
 * side-by-side dark buttons ("Edit photo" and "AutoCut").
 */
@Composable
internal fun HomeHeroBanner(
    onCreateVideo: () -> Unit,
    compactPhone: Boolean,
    onEditPhoto: () -> Unit = {},
    onAutoCut: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home-hero-banner"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compactPhone) 104.dp else 116.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF7CEEFF), Color(0xFF1CE4FF))
                    )
                )
                .clickable(role = Role.Button, onClick = onCreateVideo)
                .testTag("home-hero-new-video"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    "New project",
                    color = HomePalette.onAccent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HomeSecondaryActionButton(
                label = "Edit photo",
                icon = Icons.Default.Image,
                iconTint = HomePalette.ink,
                testTag = "home-action-edit-photo",
                modifier = Modifier.weight(1f),
                onClick = onEditPhoto
            )
            HomeSecondaryActionButton(
                label = "AutoCut",
                icon = Icons.Default.AutoFixHigh,
                iconTint = HomePalette.violet,
                testTag = "home-action-auto-cut",
                modifier = Modifier.weight(1f),
                onClick = onAutoCut
            )
        }
    }
}

@Composable
private fun HomeSecondaryActionButton(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(HomePalette.surface)
            .border(1.dp, HomePalette.border, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            color = HomePalette.ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
