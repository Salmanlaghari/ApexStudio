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
 * Dark premium palette for Home/Library (Prince, 11 Dec 2026: Nova-like
 * structure, our own colours). Deep near-black violet surfaces with a
 * strong violet accent; text colours keep at least 4.5:1 contrast on
 * [background]/[surface]. The editor keeps its own theme.
 */
internal object HomePalette {
    val background = Color(0xFF0B0B13)
    val surface = Color(0xFF171724)
    val surfaceMuted = Color(0xFF212133)
    val ink = Color(0xFFF5F6FA)
    val inkSecondary = Color(0xFFB9BED1)
    val inkTertiary = Color(0xFF9BA3BA)
    val border = Color(0xFF2A2A3F)
    val violet = Color(0xFF7C4DFF)
    val violetDeep = Color(0xFF2A1458)
    val cyanDeep = Color(0xFF0E7C9C)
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
    "templates" -> Color(0xFF2A2145) to Color(0xFFB79CFF)
    "mega-pack" -> Color(0xFF3A1E30) to Color(0xFFFF8FBE)
    "clean-hd" -> Color(0xFF17303C) to Color(0xFF5FD3F3)
    "auto-captions" -> Color(0xFF17301F) to Color(0xFF6FE39A)
    "music" -> Color(0xFF1E2547) to Color(0xFF93A8FF)
    "bg-removal" -> Color(0xFF3A2A17) to Color(0xFFFFBE6B)
    "hd-enhance" -> Color(0xFF14332E) to Color(0xFF4FE3C1)
    "voiceover" -> Color(0xFF301C45) to Color(0xFFCE93FF)
    "beauty" -> Color(0xFF3A1B2A) to Color(0xFFFF8FB3)
    "text-styles" -> Color(0xFF232936) to Color(0xFFB0BEC5)
    "import" -> Color(0xFF17304A) to Color(0xFF6FC3FF)
    else -> Color(0xFF2A2145) to Color(0xFFB79CFF)
}

/**
 * Original ApexStudio hero: brand gradient + the app's own mountain
 * artwork, welcome line, tagline and one big "+ New video" button —
 * the single obvious way to start.
 */
@Composable
internal fun HomeHeroBanner(onCreateVideo: () -> Unit, compactPhone: Boolean, onFreeStock: () -> Unit = {}) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compactPhone) 252.dp else 288.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                // Prince, 21 Dec 2026: CapCut jaisa lekin simple
                // nahi, dashing — cyan/violet/magenta aurora hero.
                Brush.linearGradient(
                    listOf(Color(0xFF00C2FF), HomePalette.violet, Color(0xFFFF2E9A))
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
                .width(if (compactPhone) 150.dp else 220.dp)
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            HomePalette.violetDeep.copy(alpha = 0.95f),
                            HomePalette.violetDeep.copy(alpha = 0.66f),
                            Color.Transparent
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                "WELCOME",
                color = Color(0xFFC9B8FF),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Create something\nworth watching",
                color = HomePalette.onAccent,
                fontSize = if (compactPhone) 24.sp else 30.sp,
                lineHeight = if (compactPhone) 28.sp else 34.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(5.dp))
            Text(
                "Pro editing, made simple.",
                color = Color(0xFFE3E8FF),
                fontSize = 13.sp
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(HomePalette.violet)
                    .clickable(role = Role.Button, onClick = onCreateVideo)
                    .testTag("home-hero-new-video")
                    .padding(horizontal = 18.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(7.dp))
                Text("New video", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF0E3A45))
                    .border(1.dp, Color(0xFF5FD3F3), RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClick = onFreeStock)
                    .testTag("home-free-stock-store")
                    .padding(horizontal = 18.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Collections, contentDescription = null, tint = Color(0xFF5FD3F3), modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(7.dp))
                Text("Free Stock / Store", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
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
            iconTint = Color(0xFFB79CFF),
            chipBg = Color(0xFF2A2145),
            title = "Smart Tools",
            subtitle = "Background removal, HD enhance, captions and more",
            testTag = "home-smart-tools",
            compactPhone = compactPhone,
            onClick = onSmartTools
        )
        HomeQuickCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Default.Folder,
            iconTint = Color(0xFF5FD3F3),
            chipBg = Color(0xFF17303C),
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
            .clip(RoundedCornerShape(20.dp))
            .background(HomePalette.surface)
            .border(1.dp, HomePalette.border, RoundedCornerShape(20.dp))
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
            .height(104.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFFFF2E9A), HomePalette.violet, Color(0xFF00C2FF))
                )
            )
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("home-templates-banner")
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "1000+ TEMPLATES",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                "10 sec · 15 sec · 30 sec — music + theme background, ek tap Apply",
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}
