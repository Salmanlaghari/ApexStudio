package com.apexstudio.app.ui.screens.presets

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.community.OfficialCommunitySeeds
import com.apexstudio.app.data.megapack.MegaCategory
import com.apexstudio.app.data.megapack.MegaPreset
import com.apexstudio.app.data.megapack.UserPresetRepository
import com.apexstudio.app.ui.theme.ApexPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale

/**
 * Presets home (Prince, 15 Dec 2026 — Nova-style layout, ApexStudio
 * original content and logic).
 *
 * Everything here is real: counts come from the shipped Mega Pack
 * catalogue merged with the user's own saved presets, search runs over
 * that same catalogue, Saved is the on-device user preset store,
 * Community opens the real Community screen, and tapping any preset
 * opens it in the editor with live preview (the same focus flow a
 * Community download uses). No sign-in gate: presets run offline.
 */

/** One category card on the Presets home. [category] null = Saved. */
internal data class PresetHomeCard(
    val id: String,
    val label: String,
    val count: Int,
    val category: MegaCategory?
)

/** Real counts for every card, in screenshot order. */
internal fun presetHomeCards(
    presets: List<MegaPreset>,
    savedCount: Int,
    communityCount: Int
): List<PresetHomeCard> {
    val counts = presets.groupingBy { it.category }.eachCount()
    fun card(category: MegaCategory, label: String = category.label) =
        PresetHomeCard(category.name, label, counts[category] ?: 0, category)
    return listOf(
        card(MegaCategory.SHAKES),
        card(MegaCategory.TRANSITIONS),
        card(MegaCategory.EFFECTS),
        card(MegaCategory.FRAMES),
        card(MegaCategory.CCS),
        // Screenshot says "Text"; catalogue label is "Texts".
        card(MegaCategory.TEXTS, label = "Text"),
        PresetHomeCard("saved", "Saved", savedCount, null),
        PresetHomeCard("community", "Community", communityCount, null)
    )
}

/** Search over name, description, group and category — plain words. */
internal fun searchPresetsHome(presets: List<MegaPreset>, query: String): List<MegaPreset> {
    val q = query.trim().lowercase(Locale.ROOT)
    if (q.isEmpty()) return presets
    return presets.filter { p ->
        p.name.lowercase(Locale.ROOT).contains(q) ||
            p.description.lowercase(Locale.ROOT).contains(q) ||
            p.group.lowercase(Locale.ROOT).contains(q) ||
            p.category.label.lowercase(Locale.ROOT).contains(q)
    }
}

/** Deterministic daily pick from the real catalogue (no fake trending). */
internal fun todaysPick(presets: List<MegaPreset>, dayOfYear: Int): MegaPreset? {
    if (presets.isEmpty()) return null
    return presets[Math.floorMod(dayOfYear, presets.size)]
}

/** Starter items the Community screen can really show today. */
internal fun communityStarterCount(): Int =
    OfficialCommunitySeeds.arLenses().size + 5 // beauty + 4 official looks

private fun cardIcon(id: String): ImageVector = when (id) {
    MegaCategory.SHAKES.name -> Icons.Default.GraphicEq
    MegaCategory.TRANSITIONS.name -> Icons.Default.SwapHoriz
    MegaCategory.EFFECTS.name -> Icons.Default.AutoAwesome
    MegaCategory.FRAMES.name -> Icons.Default.Crop
    MegaCategory.CCS.name -> Icons.Default.Palette
    MegaCategory.TEXTS.name -> Icons.Default.TextFields
    "saved" -> Icons.Default.Bookmark
    else -> Icons.Default.Groups
}

private fun cardColors(id: String): Pair<Color, Color> = when (id) {
    MegaCategory.SHAKES.name -> Color(0xFF1D4ED8) to Color(0xFF2563EB)
    MegaCategory.TRANSITIONS.name -> Color(0xFF9A3412) to Color(0xFFEA580C)
    MegaCategory.EFFECTS.name -> Color(0xFF1E293B) to Color(0xFF334155)
    MegaCategory.FRAMES.name -> Color(0xFF9F1239) to Color(0xFFE11D48)
    MegaCategory.CCS.name -> Color(0xFF6D28D9) to Color(0xFF9333EA)
    MegaCategory.TEXTS.name -> Color(0xFF047857) to Color(0xFF059669)
    "saved" -> Color(0xFF171724) to Color(0xFF212133)
    else -> Color(0xFF171724) to Color(0xFF212133)
}

@Composable
fun PresetsScreen(
    onUsePreset: (String) -> Unit,
    onOpenCommunity: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenCommunitySignIn: () -> Unit = {}
) {
    // Community account halat card par saaf dikhe (sign-in visible).
    // Firebase init na ho (test/preview) to card signed-out dikhe,
    // crash kabhi nahi.
    val signedIn = remember {
        runCatching {
            com.apexstudio.app.data.auth.AuthRepository().currentUser()
                ?.takeIf { it.isSignedIn }
        }.getOrNull()
    }
    val context = LocalContext.current
    var userPresets by remember { mutableStateOf<List<MegaPreset>>(emptyList()) }
    LaunchedEffect(Unit) {
        // Corrupt store / IO error must degrade to an empty Saved
        // list, never crash the Presets home (Kilo, PR #494).
        userPresets = withContext(Dispatchers.IO) {
            runCatching {
                UserPresetRepository(context.applicationContext).load()
            }.getOrDefault(emptyList())
        }
    }
    val presets = remember(userPresets) { UserPresetRepository.merged(userPresets) }
    val saved = remember(userPresets) {
        val shippedIds = com.apexstudio.app.data.megapack.MegaPack.presets.mapTo(HashSet()) { it.id }
        userPresets.filter { it.id !in shippedIds }
    }
    val cards = remember(presets, saved.size) {
        presetHomeCards(presets, saved.size, communityStarterCount())
    }
    var query by remember { mutableStateOf("") }
    // null = home grid; "saved" or a MegaCategory name = that list.
    var openList by remember { mutableStateOf<String?>(null) }
    val pick = remember(presets) { todaysPick(presets, LocalDate.now().dayOfYear) }

    val listPresets: List<MegaPreset>? = when {
        query.isNotBlank() -> searchPresetsHome(presets, query)
        openList == "saved" -> saved
        openList != null -> presets.filter { it.category.name == openList }
        else -> null
    }
    val listTitle = when {
        query.isNotBlank() -> "\"$query\" — ${listPresets?.size ?: 0} mile"
        openList == "saved" -> "Saved — tumhare apne presets"
        openList != null -> cards.firstOrNull { it.id == openList }?.label ?: ""
        else -> ""
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding().testTag("presets-home"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "ApexStudio", color = ApexPalette.TextPrimary,
                    fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(50))
                        .background(ApexPalette.BgElevated)
                        .clickable { onOpenProfile() }
                        .testTag("presets-profile")
                ) {
                    Icon(Icons.Default.Person, "Profile", tint = ApexPalette.TextPrimary, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.size(8.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(50))
                        .background(Brush.linearGradient(listOf(ApexPalette.NeonPurple, Color(0xFF5B2EE5))))
                        .clickable { onOpenCommunity() }
                        .testTag("presets-share")
                ) {
                    Icon(Icons.Default.CloudUpload, "Community mein share karo", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Presets", color = ApexPalette.TextPrimary, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text(
                "${presets.size} presets, sab asal chalte hain. Tap karo, video par lagao.",
                color = ApexPalette.TextSecondary, fontSize = 13.sp
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null, tint = ApexPalette.TextSecondary) },
                placeholder = {
                    Text(
                        "Naam ya effect likho (glow, blur, zoom…)",
                        color = ApexPalette.TextTertiary, fontSize = 13.sp, maxLines = 1
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = ApexPalette.TextPrimary,
                    unfocusedTextColor = ApexPalette.TextPrimary,
                    focusedBorderColor = ApexPalette.NeonCyan,
                    unfocusedBorderColor = ApexPalette.BorderGlass,
                    focusedContainerColor = ApexPalette.BgSurface,
                    unfocusedContainerColor = ApexPalette.BgSurface
                ),
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().testTag("presets-search")
            )
        }

        if (listPresets == null) {
            // Category grid: 3 + 3, then Saved + Community wide row.
            items(cards.chunked(3).take(2)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { card ->
                        PresetCard(card, Modifier.weight(1f)) {
                            openList = card.id
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    cards.drop(6).forEach { card ->
                        PresetCard(card, Modifier.weight(1f)) {
                            if (card.id == "community") onOpenCommunity() else openList = card.id
                        }
                    }
                }
            }
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(ApexPalette.BgSurface)
                        .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(18.dp))
                        .padding(16.dp)
                ) {
                    Text(
                        if (signedIn != null) "Community — sign in ho" else "Community sign in",
                        color = ApexPalette.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (signedIn != null)
                            "${signedIn.displayName} — Community se presets download aur apne share kar sakte ho. Offline presets bhi chalte hain."
                        else
                            "Google se sign in karke Community presets download karo aur apne share karo. Offline presets bina sign-in bhi chalte hain.",
                        color = ApexPalette.TextSecondary, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (signedIn == null) {
                            Text(
                                "Sign in with Google",
                                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(50))
                                    .background(ApexPalette.NeonCyan.copy(alpha = 0.85f))
                                    .clickable { onOpenCommunitySignIn() }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .testTag("presets-community-signin")
                            )
                        }
                        Text(
                            "Community kholo",
                            color = ApexPalette.NeonCyan, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(50))
                                .clickable { onOpenCommunity() }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("presets-open-community")
                        )
                    }
                }
            }
            if (pick != null) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF123B4F), ApexPalette.BgSurface)
                                )
                            )
                            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(18.dp))
                            .clickable { onUsePreset(pick.id) }
                            .padding(16.dp)
                            .testTag("presets-todays-pick")
                    ) {
                        Text(
                            "TODAY'S PICK", color = ApexPalette.NeonCyan,
                            fontSize = 11.sp, fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            pick.name, color = ApexPalette.TextPrimary,
                            fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            pick.description.ifBlank { pick.category.label },
                            color = ApexPalette.TextSecondary, fontSize = 13.sp, maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Tap karo — editor mein live preview ke saath khulega",
                            color = ApexPalette.NeonCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        } else {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        listTitle, color = ApexPalette.TextPrimary, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                    )
                    if (query.isBlank()) {
                        Text(
                            "Wapas", color = ApexPalette.NeonCyan, fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(50))
                                .clickable { openList = null }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("presets-list-back")
                        )
                    }
                }
                if (listPresets.isEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (openList == "saved" && query.isBlank())
                            "Abhi koi saved preset nahi. Community se download karo ya editor ke Mega Pack se apna preset add karo — yahan aa jayega."
                        else "Kuch nahi mila. Doosra lafz likh kar dekho.",
                        color = ApexPalette.TextSecondary, fontSize = 13.sp
                    )
                }
            }
            items(listPresets, key = { it.id }) { preset ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(ApexPalette.BgSurface)
                        .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp))
                        .clickable { onUsePreset(preset.id) }
                        .padding(12.dp)
                        .testTag("preset-row-${preset.id}")
                ) {
                    val (c1, c2) = cardColors(preset.category.name)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(c1, c2)))
                    ) {
                        Icon(
                            cardIcon(preset.category.name), null,
                            tint = Color.White, modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            preset.name, color = ApexPalette.TextPrimary, fontSize = 15.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            preset.description.ifBlank { preset.category.label },
                            color = ApexPalette.TextSecondary, fontSize = 12.sp, maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        preset.category.label, color = ApexPalette.NeonCyan,
                        fontSize = 11.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetCard(card: PresetHomeCard, modifier: Modifier, onClick: () -> Unit) {
    val (c1, c2) = cardColors(card.id)
    Column(
        modifier = modifier.height(92.dp).clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(c1, c2)))
            .clickable { onClick() }
            .padding(12.dp)
            .testTag("preset-card-${card.id}")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(cardIcon(card.id), null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.weight(1f))
            Text(
                "${card.count}", color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            card.label, color = Color.White, fontSize = 16.sp,
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}
