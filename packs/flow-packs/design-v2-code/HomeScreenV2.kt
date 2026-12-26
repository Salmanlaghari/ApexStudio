package com.apex.editor.ui.v2

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class HomeTemplateItemV2(
    val id: String,
    val title: String,
    val duration: String,
    val gradientStart: Color,
    val gradientEnd: Color
)

data class RecentProjectItemV2(
    val id: String,
    val title: String,
    val duration: String,
    val updatedAt: String
)

private val SampleTemplatesV2 = listOf(
    HomeTemplateItemV2("t1", "Golden 25th", "0:15", Color(0xFF1D4ED8), Color(0xFF00F0FF)),
    HomeTemplateItemV2("t2", "Neon 21st", "0:12", Color(0xFF7C3AED), Color(0xFFEC4899)),
    HomeTemplateItemV2("t3", "Santorini", "0:18", Color(0xFF0284C7), Color(0xFF38BDF8)),
    HomeTemplateItemV2("t4", "DnB Tunnel", "0:10", Color(0xFF059669), Color(0xFF14B8A6))
)

private val SampleRecentProjectsV2 = listOf(
    RecentProjectItemV2("p1", "Anniversary 002", "0:12", "2m ago"),
    RecentProjectItemV2("p2", "Travel Reel", "0:24", "1h ago"),
    RecentProjectItemV2("p3", "Birthday Edit", "0:15", "Yesterday"),
    RecentProjectItemV2("p4", "Product Drop", "0:10", "3d ago")
)

private data class BottomNavTabV2(
    val id: String,
    val label: String,
    val icon: ImageVector
)

private val HomeBottomTabsV2 = listOf(
    BottomNavTabV2("home", "Home", Icons.Default.Home),
    BottomNavTabV2("templates", "Templates", Icons.Default.VideoLibrary),
    BottomNavTabV2("studio", "Studio", Icons.Default.Movie),
    BottomNavTabV2("profile", "Profile", Icons.Default.Person)
)

@Composable
fun HomeScreenV2(
    onNewProjectClick: () -> Unit = {},
    onTemplateClick: (String) -> Unit = {},
    onProjectClick: (String) -> Unit = {},
    onTabSelected: (String) -> Unit = {}
) {
    var selectedTabId by remember { mutableStateOf("home") }
    val scrollState = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ApexColorsV2.ScreenBackgroundBrush)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = 12.dp, bottom = 96.dp)
        ) {
            // 1. Glass Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .padding(horizontal = ApexDimensV2.ScreenHorizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Apex Studio",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ApexColorsV2.TextPrimary
                    )
                    Text(
                        text = "Obsidian Glass V2",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = ApexColorsV2.CyanAccent
                    )
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ApexColorsV2.GlassSurface)
                        .border(1.5.dp, ApexColorsV2.CyanAccent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = "Profile",
                        tint = ApexColorsV2.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // 2. Search Bar
            ApexGlassPanelV2(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .padding(horizontal = ApexDimensV2.ScreenHorizontalPadding),
                cornerRadius = 14.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = ApexColorsV2.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Search projects, templates...",
                        fontSize = 13.sp,
                        color = ApexColorsV2.TextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 3. Hero Gradient New Project Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .padding(horizontal = ApexDimensV2.ScreenHorizontalPadding)
                    .shadow(
                        elevation = 20.dp,
                        shape = RoundedCornerShape(22.dp),
                        ambientColor = ApexColorsV2.CyanAccent,
                        spotColor = ApexColorsV2.CyanAccent
                    )
                    .clip(RoundedCornerShape(22.dp))
                    .background(ApexColorsV2.PrimaryAccentBrush)
                    .clickable { onNewProjectClick() }
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "New Project",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ApexColorsV2.TextOnAccent
                        )
                        Text(
                            text = "Start a 9:16 or 16:9 edit",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xCC05060A)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0x2805060A)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "New Project",
                            tint = ApexColorsV2.TextOnAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 4. Templates Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ApexDimensV2.ScreenHorizontalPadding),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Featured Templates",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = ApexColorsV2.TextPrimary
                )
                Text(
                    text = "See All",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ApexColorsV2.CyanAccent
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(
                contentPadding = PaddingValues(horizontal = ApexDimensV2.ScreenHorizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(SampleTemplatesV2) { template ->
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .height(214.dp)
                            .shadow(
                                elevation = 14.dp,
                                shape = RoundedCornerShape(18.dp),
                                ambientColor = ApexColorsV2.AmbientGlowCyan,
                                spotColor = ApexColorsV2.AmbientGlowCyan
                            )
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(template.gradientStart, template.gradientEnd)
                                )
                            )
                            .border(
                                BorderStroke(1.dp, ApexColorsV2.GlassBorderBright),
                                RoundedCornerShape(18.dp)
                            )
                            .clickable { onTemplateClick(template.id) }
                            .padding(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xCCFFFFFF),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(16.dp)
                        )
                        Column(modifier = Modifier.align(Alignment.BottomStart)) {
                            Text(
                                text = template.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = ApexColorsV2.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = template.duration,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = ApexColorsV2.TextSecondary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 5. Recent Projects 2-Column Grid
            Text(
                text = "Recent Projects",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = ApexColorsV2.TextPrimary,
                modifier = Modifier.padding(horizontal = ApexDimensV2.ScreenHorizontalPadding)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier.padding(horizontal = ApexDimensV2.ScreenHorizontalPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SampleRecentProjectsV2.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { project ->
                            ApexGlassPanelV2(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onProjectClick(project.id) },
                                cornerRadius = ApexDimensV2.CardRadius
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(96.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(Color(0xFF1E293B), Color(0xFF0F172A))
                                                )
                                            )
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = project.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ApexColorsV2.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${project.duration} • ${project.updatedAt}",
                                        fontSize = 11.sp,
                                        color = ApexColorsV2.TextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Floating Glass Bottom Navigation
        ApexGlassPanelV2(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .height(ApexDimensV2.BottomNavHeight),
            cornerRadius = 24.dp,
            backgroundColor = ApexColorsV2.GlassSurfaceDense
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                HomeBottomTabsV2.forEach { tab ->
                    val isSelected = tab.id == selectedTabId
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                selectedTabId = tab.id
                                onTabSelected(tab.id)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (isSelected) ApexColorsV2.CyanAccent else ApexColorsV2.TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) ApexColorsV2.CyanAccent else ApexColorsV2.TextMuted
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF04050A, widthDp = 390, heightDp = 844)
@Composable
private fun HomeScreenV2Preview() {
    ApexThemeV2 {
        HomeScreenV2()
    }
}
