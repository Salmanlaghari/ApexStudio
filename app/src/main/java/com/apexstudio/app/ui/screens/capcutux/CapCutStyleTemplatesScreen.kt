package com.apexstudio.app.ui.screens.capcutux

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.capcutux.ApexCapCutNav
import com.apexstudio.app.data.capcutux.ApexTemplateFeed
import com.apexstudio.app.data.capcutux.TemplateFeedCard
import com.apexstudio.app.data.capcutux.TemplateFeedSort
import com.apexstudio.app.ui.theme.ApexPalette

/**
 * CapCut-style Templates marketplace screen with search, category chips,
 * AutoCut shortcut, sort toggle, and 2-column offline palette template cards.
 * All badges and counts are deterministic local display data (100% free).
 */
@Composable
fun CapCutStyleTemplatesScreen(
    cards: List<TemplateFeedCard> = remember { ApexTemplateFeed.defaultStarterCards() },
    selectedTab: String = ApexCapCutNav.TAB_TEMPLATES,
    onSelectTab: (String) -> Unit = {},
    onUseTemplate: (String) -> Unit = {},
    onAutoCut: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var selectedChip by remember { mutableStateOf("For you") }
    var sortMode by remember { mutableStateOf(TemplateFeedSort.POPULAR) }

    val filteredCards = remember(cards, selectedChip, query, sortMode) {
        ApexTemplateFeed.filter(cards = cards, chip = selectedChip, query = query, sort = sortMode)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("capcut_templates_screen")
    ) {
        // Search + sort bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(ApexPalette.BgElevated)
                    .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = "Search templates",
                    tint = ApexPalette.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search velocity, lyrics, cinema...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ApexPalette.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(ApexPalette.NeonCyan),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("capcut_templates_search")
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { query = "" },
                        modifier = Modifier.testTag("capcut_templates_clear_search")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear search",
                            tint = ApexPalette.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Cycle sort pill
            Surface(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable {
                        val all = TemplateFeedSort.entries
                        sortMode = all[(all.indexOf(sortMode) + 1) % all.size]
                    }
                    .testTag("capcut_templates_sort"),
                shape = RoundedCornerShape(999.dp),
                color = ApexPalette.BgElevated,
                border = BorderStroke(1.dp, ApexPalette.BorderGlass)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Sort,
                        contentDescription = "Sort templates",
                        tint = ApexPalette.NeonCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = sortMode.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Category chips row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            items(ApexTemplateFeed.categoryChips) { chip ->
                val active = chip == selectedChip
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (active) ApexPalette.NeonCyan else ApexPalette.BgSurface
                        )
                        .border(
                            width = 1.dp,
                            color = if (active) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                            shape = RoundedCornerShape(999.dp)
                        )
                        .clickable { selectedChip = chip }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("capcut_tpl_chip_${chip.lowercase().replace(" ", "_")}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = chip,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (active) ApexPalette.BgDeep else ApexPalette.TextSecondary
                    )
                }
            }
        }

        // 2-column feed grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // AutoCut shortcut banner
            item(span = { GridItemSpan(2) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    ApexPalette.NeonPurple.copy(alpha = 0.28f),
                                    ApexPalette.NeonCyan.copy(alpha = 0.18f)
                                )
                            )
                        )
                        .border(1.dp, ApexPalette.NeonCyan.copy(alpha = 0.32f), RoundedCornerShape(18.dp))
                        .clickable(onClick = onAutoCut)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("capcut_autocut_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(ApexPalette.NeonCyan.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoFixHigh,
                                contentDescription = null,
                                tint = ApexPalette.NeonCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "AutoCut",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Pick clips and auto-match beats offline",
                                style = MaterialTheme.typography.labelSmall,
                                color = ApexPalette.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ApexPalette.NeonCyan
                    ) {
                        Text(
                            text = "Try",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = ApexPalette.BgDeep,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            if (filteredCards.isEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No matching templates",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Try another search or tap For you.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ApexPalette.TextSecondary
                        )
                    }
                }
            } else {
                items(filteredCards, key = { it.id }) { card ->
                    TemplateFeedCardTile(
                        card = card,
                        onClick = { onUseTemplate(card.id) }
                    )
                }
            }
        }

        CapCutStyleBottomNavBar(
            selectedTab = selectedTab,
            onSelectTab = onSelectTab
        )
    }
}

@Composable
private fun TemplateFeedCardTile(
    card: TemplateFeedCard,
    onClick: () -> Unit
) {
    val startColor = Color(card.startColorArgb)
    val endColor = Color(card.endColorArgb)
    val accentColor = Color(card.accentColorArgb)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ApexPalette.BgSurface)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("capcut_tpl_card_${card.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.78f)
                .background(Brush.verticalGradient(listOf(startColor, endColor)))
                .padding(10.dp)
        ) {
            // Badge pill
            Surface(
                modifier = Modifier.align(Alignment.TopStart),
                shape = RoundedCornerShape(999.dp),
                color = ApexPalette.BgDeep.copy(alpha = 0.72f)
            ) {
                Text(
                    text = card.badgeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            // Duration pill
            Surface(
                modifier = Modifier.align(Alignment.TopEnd),
                shape = RoundedCornerShape(999.dp),
                color = ApexPalette.BgDeep.copy(alpha = 0.65f)
            ) {
                Text(
                    text = "${card.durationSec}s · ${card.aspectLabel}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = ApexPalette.TextPrimary,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }

            // Center play motif
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(ApexPalette.BgDeep.copy(alpha = 0.42f))
                    .border(1.dp, accentColor.copy(alpha = 0.6f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Use template ${card.title}",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Usage pill bottom-left
            Text(
                text = "${card.usageLabel} uses",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.align(Alignment.BottomStart)
            )
        }

        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = card.title,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${card.creatorName} · ${card.category}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = ApexPalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
