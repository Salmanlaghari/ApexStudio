package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.SentimentSatisfiedAlt
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.ui.theme.ApexThemeTokens

/**
 * The consolidated Text sheet (round-2 device feedback, Prince
 * 10 Dec 2026, photo of a competitor's Text menu: "Text
 * section/feature aise kyun nahi hai?").
 *
 * One clean bottom sheet behind the bottom toolbar's Text entry,
 * grouping every text tool that used to be scattered across the
 * toolbar: Text FX · Add text · Auto Captions · Stickers · Draw.
 * Every entry routes to a real, existing flow — see
 * [TextHubEntry.destination]; EditorScreen owns the routing so this
 * sheet stays a pure, testable menu.
 *
 * Integration surface for concurrent lanes: the timeline lane's
 * bottom-toolbar-as-single-entry only needs to call
 * `vm.openTextHub()` from its Text entry; the animated-banner pack
 * plugs into the Text FX destination (Templates tab) when it lands.
 */
enum class TextHubEntry(
    val label: String,
    val description: String,
    /** Human-readable exact flow this entry opens (audit + tests). */
    val destination: String
) {
    TEXT_FX(
        "Text FX",
        "Styles, templates & bubbles",
        "Text editor panel, Templates tab (preset grid; Effects/Animations/Bubbles/Presets tabs beside it)"
    ),
    BANNERS(
        "Animated Banners",
        "204 festival, birthday, name-bar & sale banners",
        "Animated Banners browser (editable animated title banners)"
    ),
    ADD_TEXT(
        "Add text",
        "New editable title",
        "Adds a text overlay at the playhead clip and opens the text editor panel, Fonts tab"
    ),
    AUTO_CAPTIONS(
        "Auto Captions",
        "Speech to captions, on device",
        "Text editor panel, Captions tab (on-device Whisper + caption translation)"
    ),
    STICKERS(
        "Stickers",
        "Sticker & animated sticker library",
        "Sticker panel (existing sticker library + animated stickers)"
    ),
    DRAW(
        "Draw",
        "Freehand drawing on video",
        "Video drawing tools (brush colour/size, undo/clear; preview + export)"
    )
}

private fun TextHubEntry.icon(): ImageVector = when (this) {
    TextHubEntry.TEXT_FX -> Icons.Outlined.AutoAwesome
    TextHubEntry.BANNERS -> Icons.Default.Celebration
    TextHubEntry.ADD_TEXT -> Icons.Outlined.Title
    TextHubEntry.AUTO_CAPTIONS -> Icons.Default.Subtitles
    TextHubEntry.STICKERS -> Icons.Outlined.SentimentSatisfiedAlt
    TextHubEntry.DRAW -> Icons.Default.Brush
}

@Composable
fun TextHubSheet(
    onEntry: (TextHubEntry) -> Unit,
    onClose: () -> Unit
) {
    val tokens = ApexThemeTokens.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(role = Role.Button, onClick = onClose)
            .semantics { contentDescription = "Close text menu" },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(tokens.bgSurface)
                .border(1.dp, tokens.border, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .clickable(enabled = false) {}
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("text-hub-sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Text",
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close text menu",
                    tint = tokens.primary,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onClose)
                        .padding(3.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            // Two rows: 3 + 2, slim icon+label tiles in the same
            // language as the rest of the editor sheets.
            val rows = listOf(
                listOf(TextHubEntry.TEXT_FX, TextHubEntry.ADD_TEXT, TextHubEntry.AUTO_CAPTIONS),
                listOf(TextHubEntry.STICKERS, TextHubEntry.DRAW)
            )
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { entry ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.bgElevated)
                                .border(1.dp, tokens.border, RoundedCornerShape(12.dp))
                                .clickable(role = Role.Button) { onEntry(entry) }
                                .testTag("text-hub-${entry.name.lowercase()}")
                                .semantics {
                                    contentDescription = "${entry.label}. ${entry.description}"
                                }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                entry.icon(),
                                contentDescription = null,
                                tint = tokens.primary,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                entry.label,
                                color = tokens.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                entry.description,
                                color = tokens.textSecondary,
                                fontSize = 9.sp,
                                maxLines = 2
                            )
                        }
                    }
                    // Keep tile widths even on the short second row.
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) } // pad row to 3 columns for even tile widths
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
