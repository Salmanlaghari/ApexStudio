package com.apexstudio.app.ui.screens.home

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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.HighQuality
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.ui.screens.editor.premium.PremiumTokens

/**
 * Dark premium palette for Home/Library (Prince, 11 Dec 2026: Nova-like
 * structure, our own colours). Pitch-black background with near-black
 * surfaces and a strong electric-cyan accent; text colours keep at least
 * 4.5:1 contrast on [background]/[surface]. The editor keeps its own theme.
 */
internal object HomePalette {
    // V2 'Obsidian Indigo Glass' tokens (PremiumTokens) — design-only,
    // functions unchanged. Mockup images were not visible to the model;
    // values come from apex-editor-premium-v2.ts via PremiumTokens.
    val background = PremiumTokens.Space
    val surface = PremiumTokens.Glass
    val surfaceMuted = PremiumTokens.GlassDeep
    val ink = PremiumTokens.TextPrimary
    val inkSecondary = PremiumTokens.TextSecondary
    val inkTertiary = PremiumTokens.TextTertiary
    val border = PremiumTokens.Hairline
    val violet = PremiumTokens.Cyan
    val violetDeep = PremiumTokens.GlassDeep
    val cyanDeep = PremiumTokens.Cyan
    val onAccent = PremiumTokens.OnGradient
}

/** Where a Home quick-tool tile actually goes. No tile is decorative. */
internal enum class HomeToolAction {
    /** Opens the Shorts templates browser overlay. */
    TEMPLATES,

    /** Opens the downloadable content-packs screen. */
    PACKS,

    /** Opens the .apexproj file importer. */
    IMPORT_PROJECT,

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
    "photo-edit",
    "stock"
)

/**
 * The quick-tools grid. Every tile opens a real, already-shipped feature;
 * deterministic tools only — there is no generative-AI entry on Home.
 */
internal val HOME_TOOLS: List<HomeTool> = listOf(
    HomeTool("free-stock", "Free Stock / Store", HomeToolAction.EDITOR_TOOL, "stock"),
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
    HomeTool("packs", "Content Packs", HomeToolAction.PACKS)
)

private fun homeToolIcon(toolId: String): ImageVector = when (toolId) {
    "free-stock" -> Icons.Default.Collections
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
    "import" -> Icons.Default.UploadFile
    else -> Icons.Default.Extension
}

/** Dark chip + bright icon pairs, readable on the dark surface. */
private fun homeToolColors(toolId: String): Pair<Color, Color> = when (toolId) {
    "templates" -> Color(0xFF121216) to Color(0xFF00E5FF)
    "mega-pack" -> Color(0xFF121216) to Color(0xFFFFFFFF)
    "clean-hd" -> Color(0xFF121216) to Color(0xFF00E5FF)
    "auto-captions" -> Color(0xFF121216) to Color(0xFFFFFFFF)
    "music" -> Color(0xFF121216) to Color(0xFF00E5FF)
    "bg-removal" -> Color(0xFF121216) to Color(0xFFFFFFFF)
    "hd-enhance" -> Color(0xFF121216) to Color(0xFF00E5FF)
    "voiceover" -> Color(0xFF121216) to Color(0xFFFFFFFF)
    "beauty" -> Color(0xFF121216) to Color(0xFF00E5FF)
    "text-styles" -> Color(0xFF121216) to Color(0xFFFFFFFF)
    "import" -> Color(0xFF121216) to Color(0xFF00E5FF)
    else -> Color(0xFF121216) to Color(0xFF00E5FF)
}

/**
 * Pitch-black hero: electric-cyan "+ New project" card above a clean
 * secondary Free Stock / Store action bar — the single obvious way to
 * start on a CapCut-style home.
 */
@Composable
internal fun HomeHeroBanner(onCreateVideo: () -> Unit, compactPhone: Boolean, onFreeStock: () -> Unit = {}) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home-hero-banner"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Signature full-width CapCut electric cyan "New project" card.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compactPhone) 98.dp else 112.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF00E5FF), Color(0xFF3BF0FF))
                    )
                )
                .clickable(role = Role.Button, onClick = onCreateVideo)
                .testTag("home-hero-new-video"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    "New project",
                    color = Color.Black,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        // Clean secondary pitch-black action bar.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(HomePalette.surface)
                .border(1.dp, HomePalette.border, RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClick = onFreeStock)
                .testTag("home-free-stock-store")
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Default.Collections,
                contentDescription = null,
                tint = Color(0xFF00E5FF),
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Free Stock / Store",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/**
 * The two cards under the hero: Smart Tools (our deterministic tools
 * under an honest name — no fake "AI" claims) and Projects.
 */
@Composable
internal fun HomeQuickCards(
    projectCount: Int,
    onSmartTools: () -> Unit,
    onProjects: () -> Unit,
    compactPhone: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HomeQuickCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Default.AutoFixHigh,
            iconTint = Color(0xFF00E5FF),
            chipBg = Color(0xFF1A1A20),
            title = "Smart Tools",
            subtitle = "Background removal, HD enhance, captions and more",
            testTag = "home-smart-tools",
            compactPhone = compactPhone,
            onClick = onSmartTools
        )
        HomeQuickCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Default.Folder,
            iconTint = Color.White,
            chipBg = Color(0xFF1A1A20),
            title = "Projects",
            subtitle = if (projectCount == 1) "1 project on this device"
                else "$projectCount projects on this device",
            testTag = "home-projects-card",
            compactPhone = compactPhone,
            onClick = onProjects
        )
    }
}

@Composable
private fun HomeQuickCard(
    modifier: Modifier,
    icon: ImageVector,
    iconTint: Color,
    chipBg: Color,
    title: String,
    subtitle: String,
    testTag: String,
    compactPhone: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .height(if (compactPhone) 118.dp else 134.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(HomePalette.surface)
            .border(1.dp, HomePalette.border, RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(chipBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.weight(1f))
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = HomePalette.inkTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = HomePalette.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                subtitle,
                color = HomePalette.inkSecondary,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Four-column quick-tools grid; every tile resolves to a real destination. */
@Composable
internal fun HomeToolsGrid(onTool: (HomeTool) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
            .testTag("home-tools-grid")
            .padding(horizontal = 4.dp, vertical = 8.dp),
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
            color = HomePalette.ink,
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

/**
 * Dashing 512-templates banner (Prince, 21 Dec 2026: home CapCut
 * jaisa lekin simple nahi). Real destination: the templates tool.
 */
@Composable
internal fun HomeTemplatesBanner(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(HomePalette.surface)
            .border(1.dp, HomePalette.border, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("home-templates-banner")
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "1000+ Templates",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                "10s · 15s · 30s — music & instant apply",
                color = HomePalette.inkSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color(0xFF00E5FF)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.Black,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
