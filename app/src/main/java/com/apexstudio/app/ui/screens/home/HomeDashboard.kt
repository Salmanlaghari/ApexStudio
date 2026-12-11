package com.apexstudio.app.ui.screens.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Light dashboard palette for Home/Library. The editor stays dark; Home is a
 * bright, scannable dashboard (the clarity Prince asked for) while keeping
 * ApexStudio's violet/cyan identity. Every text colour below is chosen for
 * at least 4.5:1 contrast on [background]/[surface].
 */
internal object HomeLightPalette {
    val background = Color(0xFFF6F7FB)
    val surface = Color(0xFFFFFFFF)
    val surfaceMuted = Color(0xFFEEF0F7)
    val ink = Color(0xFF14161F)
    val inkSecondary = Color(0xFF4B5565)
    val inkTertiary = Color(0xFF5F6B7A)
    val border = Color(0xFFE2E6F0)
    val violet = Color(0xFF5B2EE5)
    val violetDeep = Color(0xFF3B1478)
    val cyanDeep = Color(0xFF0E6E8C)
    val onAccent = Color(0xFFFFFFFF)
}

/** Where a Home quick-tool tile actually goes. No tile is decorative. */
internal enum class HomeToolAction {
    /** Opens the Shorts templates browser overlay. */
    TEMPLATES,

    /** Opens the downloadable content-packs screen. */
    PACKS,

    /** Opens the .apexproj file importer. */
    IMPORT_PROJECT,

    /** Opens the importer for project files from another editor (.alight / .xml). */
    IMPORT_AM_PROJECT,

    /**
     * Opens the editor on the latest saved video project (or a freshly
     * picked video when none exists) with [HomeTool.entryWorkspace] active,
     * which lands directly in that tool's real panel.
     */
    EDITOR_TOOL
}

internal data class HomeTool(
    val id: String,
    val label: String,
    val action: HomeToolAction,
    /** Editor entry workspace for [HomeToolAction.EDITOR_TOOL]; null otherwise. */
    val entryWorkspace: String? = null
) {
    val testTag: String get() = "home-tool-$id"
}

/**
 * Editor entry workspaces the Home dashboard may request. EditorScreen must
 * handle every one of these; the wiring test pins the two sides together.
 */
internal val HOME_EDITOR_ENTRY_WORKSPACES: Set<String> = setOf(
    "captions",
    "music",
    "bg-removal",
    "mega-pack",
    "clean-hd",
    "hd-enhance",
    "voiceover",
    "beauty",
    "text-styles",
    "photo-edit"
)

/**
 * The quick-tools grid. Every tile opens a real, already-shipped feature;
 * deterministic tools only — there is no generative-AI entry on Home.
 */
internal val HOME_TOOLS: List<HomeTool> = listOf(
    HomeTool("templates", "Templates", HomeToolAction.TEMPLATES),
    HomeTool("mega-pack", "Mega Pack", HomeToolAction.EDITOR_TOOL, "mega-pack"),
    HomeTool("clean-hd", "Clean HD", HomeToolAction.EDITOR_TOOL, "clean-hd"),
    HomeTool("auto-captions", "Auto Captions", HomeToolAction.EDITOR_TOOL, "captions"),
    HomeTool("music", "Music", HomeToolAction.EDITOR_TOOL, "music"),
    HomeTool("bg-removal", "Background Removal", HomeToolAction.EDITOR_TOOL, "bg-removal"),
    HomeTool("hd-enhance", "HD Enhance", HomeToolAction.EDITOR_TOOL, "hd-enhance"),
    HomeTool("voiceover", "Voiceover", HomeToolAction.EDITOR_TOOL, "voiceover"),
    HomeTool("beauty", "Beauty", HomeToolAction.EDITOR_TOOL, "beauty"),
    HomeTool("text-styles", "Text Styles", HomeToolAction.EDITOR_TOOL, "text-styles"),
    HomeTool("import", "Import Project", HomeToolAction.IMPORT_PROJECT),
    HomeTool("import-am", "Import Alight Project", HomeToolAction.IMPORT_AM_PROJECT),
    HomeTool("packs", "Content Packs", HomeToolAction.PACKS)
)

private fun homeToolIcon(toolId: String): ImageVector = when (toolId) {
    "templates" -> Icons.Default.PlayArrow
    "mega-pack" -> Icons.Default.Collections
    "clean-hd" -> Icons.Default.Tune
    "auto-captions" -> Icons.Default.Subtitles
    "music" -> Icons.Default.MusicNote
    "bg-removal" -> Icons.Default.AutoFixHigh
    "hd-enhance" -> Icons.Default.HighQuality
    "voiceover" -> Icons.Default.RecordVoiceOver
    "beauty" -> Icons.Default.FaceRetouchingNatural
    "text-styles" -> Icons.Default.TextFields
    "import", "import-am" -> Icons.Default.UploadFile
    else -> Icons.Default.Extension
}

/** Pastel chip + saturated icon pairs; icon colours stay dark enough on white. */
private fun homeToolColors(toolId: String): Pair<Color, Color> = when (toolId) {
    "templates" -> Color(0xFFEDE7FF) to Color(0xFF5B2EE5)
    "mega-pack" -> Color(0xFFFFE9F3) to Color(0xFFC2185B)
    "clean-hd" -> Color(0xFFE0F2F7) to Color(0xFF0E6E8C)
    "auto-captions" -> Color(0xFFE6F4EA) to Color(0xFF1E7A34)
    "music" -> Color(0xFFE8EEFD) to Color(0xFF2F4BC6)
    "bg-removal" -> Color(0xFFFFF1DE) to Color(0xFFB25E00)
    "hd-enhance" -> Color(0xFFE0F7F4) to Color(0xFF00796B)
    "voiceover" -> Color(0xFFF3E8FD) to Color(0xFF7B1FA2)
    "beauty" -> Color(0xFFFFE4EC) to Color(0xFFAD1457)
    "text-styles" -> Color(0xFFECEFF7) to Color(0xFF37474F)
    "import" -> Color(0xFFE3F2FD) to Color(0xFF1565C0)
    "import-am" -> Color(0xFFE0F2F1) to Color(0xFF00695C)
    else -> Color(0xFFF1EAFE) to Color(0xFF512DA8)
}

/**
 * Original ApexStudio hero banner: brand gradient + the app's own mountain
 * artwork, with a real shortcut chip into the Clean HD looks.
 */
@Composable
internal fun HomeHeroBanner(onOpenCleanHd: () -> Unit, compactPhone: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compactPhone) 132.dp else 168.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(HomeLightPalette.violetDeep, HomeLightPalette.violet, HomeLightPalette.cyanDeep)
                )
            )
            .testTag("home-hero-banner")
    ) {
        Image(
            painter = painterResource(com.apexstudio.app.R.drawable.apex_home_mountain_hero),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(if (compactPhone) 128.dp else 190.dp)
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            HomeLightPalette.violetDeep.copy(alpha = 0.94f),
                            HomeLightPalette.violetDeep.copy(alpha = 0.62f),
                            Color.Transparent
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                "APEXSTUDIO",
                color = Color(0xFFB9E7F5),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Create something\nworth watching",
                color = HomeLightPalette.onAccent,
                fontSize = if (compactPhone) 21.sp else 26.sp,
                lineHeight = if (compactPhone) 24.sp else 30.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(9.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClick = onOpenCleanHd)
                    .testTag("home-hero-clean-hd")
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("Try Clean HD looks", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** The two big start cards: New Video (primary) and Edit Photo. */
@Composable
internal fun HomeStartCards(
    onCreateVideo: () -> Unit,
    onCreatePhoto: () -> Unit,
    compactPhone: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1.15f)
                .height(if (compactPhone) 108.dp else 124.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.linearGradient(listOf(HomeLightPalette.violet, HomeLightPalette.cyanDeep))
                )
                .clickable(role = Role.Button, onClick = onCreateVideo)
                .testTag("home-new-video")
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Movie, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New video", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                }
                Text(
                    "Pick clips and start editing",
                    color = Color(0xFFE3E8FF),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .height(if (compactPhone) 108.dp else 124.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(HomeLightPalette.surface)
                .border(1.dp, HomeLightPalette.border, RoundedCornerShape(20.dp))
                .clickable(role = Role.Button, onClick = onCreatePhoto)
                .testTag("home-edit-photo")
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEDE7FF)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = HomeLightPalette.violet, modifier = Modifier.size(21.dp))
            }
            Column {
                Text("Edit photo", color = HomeLightPalette.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "Crop, adjust and filters",
                    color = HomeLightPalette.inkSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Four-column quick-tools grid; every tile resolves to a real destination. */
@Composable
internal fun HomeToolsGrid(onTool: (HomeTool) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(HomeLightPalette.surface)
            .border(1.dp, HomeLightPalette.border, RoundedCornerShape(20.dp))
            .testTag("home-tools-grid")
            .padding(horizontal = 8.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        HOME_TOOLS.chunked(4).forEach { rowTools ->
            Row(modifier = Modifier.fillMaxWidth()) {
                rowTools.forEach { tool ->
                    HomeToolTile(tool = tool, onClick = { onTool(tool) }, modifier = Modifier.weight(1f))
                }
                repeat(4 - rowTools.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun HomeToolTile(tool: HomeTool, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val (chipBg, iconTint) = homeToolColors(tool.id)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tool.testTag)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(chipBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(homeToolIcon(tool.id), contentDescription = null, tint = iconTint, modifier = Modifier.size(26.dp))
        }
        Text(
            tool.label,
            color = HomeLightPalette.ink,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}
