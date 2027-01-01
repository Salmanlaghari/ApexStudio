package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * The four grouped tool buttons (Prince, 28 Dec 2026): Music / Text /
 * Effects / Edit. Tapping one opens a sub-panel that lists that group's
 * options in the exact approved order; tapping an option opens the real
 * existing feature/panel (no placeholders). Options removed from the
 * persistent More bar so nothing duplicates the sub-panel.
 */
enum class GroupToolsKind(val label: String) {
    MUSIC("Music"),
    TEXT("Text"),
    EFFECTS("Effects"),
    EDIT("Edit")
}

/** Handlers for one group's options, wired to the real existing routes. */
data class GroupToolActions(
    val onAudioMix: () -> Unit,
    val onTtsVoiceover: () -> Unit,
    val onRecord: () -> Unit,
    val onSfxLibrary: () -> Unit,
    val onDeviceMusic: () -> Unit,
    val onVoiceIsolate: () -> Unit,
    val onCaptions: () -> Unit,
    val onBanners: () -> Unit,
    val onDraw: () -> Unit,
    val onChallenge: () -> Unit,
    val onArFace: () -> Unit,
    val onScopes: () -> Unit,
    val onBgRemover: () -> Unit,
    val onNovaLayers: () -> Unit,
    val onAeScripts: () -> Unit,
    val onNovaTools: () -> Unit,
    val onCanvas: () -> Unit,
    val onPinSway: () -> Unit,
    val onLayoutPicker: () -> Unit,
    val onEditPack: () -> Unit,
    val onAutoClip: () -> Unit,
    val onNext: () -> Unit
)

data class GroupToolOption(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

/** Exact Prince order per group. This list is the single source of truth. */
val GROUP_TOOL_OPTIONS: Map<GroupToolsKind, List<String>> = mapOf(
    GroupToolsKind.MUSIC to listOf(
        "Audio Mix", "TTS Voice", "Voiceover", "SFX", "Device Music", "Isolate Voice"
    ),
    GroupToolsKind.TEXT to listOf("Captions", "Banners", "Draw", "Challenges"),
    GroupToolsKind.EFFECTS to listOf("AR Face", "Scopes"),
    GroupToolsKind.EDIT to listOf(
        "BG Remove", "Layers", "AE Scripts", "Colourize", "Canvas",
        "Pin & Sway", "Layout", "Edit Pack", "Auto Clip", "Next"
    )
)

private val GROUP_OPTION_ICONS: Map<String, ImageVector> = mapOf(
    "Audio Mix" to Icons.Default.GraphicEq,
    "TTS Voice" to Icons.Default.RecordVoiceOver,
    "Voiceover" to Icons.Default.Mic,
    "SFX" to Icons.Default.GraphicEq,
    "Device Music" to Icons.Default.MusicNote,
    "Isolate Voice" to Icons.Default.RecordVoiceOver,
    "Captions" to Icons.Default.Subtitles,
    "Banners" to Icons.Default.Celebration,
    "Draw" to Icons.Default.Brush,
    "Challenges" to Icons.Default.LocalFireDepartment,
    "AR Face" to Icons.Default.Insights,
    "Scopes" to Icons.Default.Insights,
    "BG Remove" to Icons.Default.AutoFixHigh,
    "Layers" to Icons.Default.Layers,
    "AE Scripts" to Icons.Default.Code,
    "Colourize" to Icons.Default.Palette,
    "Canvas" to Icons.Default.Crop,
    "Pin & Sway" to Icons.Default.PushPin,
    "Layout" to Icons.Default.Dashboard,
    "Edit Pack" to Icons.Default.ContentCut,
    "Auto Clip" to Icons.Default.Bolt,
    "Next" to Icons.Default.Share
)

/**
 * Builds the sub-panel options for [kind] with their real handlers.
 * The `when` is exhaustive over [GROUP_TOOL_OPTIONS]; a new option must
 * be wired here (or the build fails).
 */
fun buildGroupToolOptions(kind: GroupToolsKind, actions: GroupToolActions): List<GroupToolOption> =
    GROUP_TOOL_OPTIONS.getValue(kind).map { label ->
        GroupToolOption(
            label = label,
            icon = GROUP_OPTION_ICONS.getValue(label),
            onClick = when (label) {
                "Audio Mix" -> actions.onAudioMix
                "TTS Voice" -> actions.onTtsVoiceover
                "Voiceover" -> actions.onRecord
                "SFX" -> actions.onSfxLibrary
                "Device Music" -> actions.onDeviceMusic
                "Isolate Voice" -> actions.onVoiceIsolate
                "Captions" -> actions.onCaptions
                "Banners" -> actions.onBanners
                "Draw" -> actions.onDraw
                "Challenges" -> actions.onChallenge
                "AR Face" -> actions.onArFace
                "Scopes" -> actions.onScopes
                "BG Remove" -> actions.onBgRemover
                "Layers" -> actions.onNovaLayers
                "AE Scripts" -> actions.onAeScripts
                "Colourize" -> actions.onNovaTools
                "Canvas" -> actions.onCanvas
                "Pin & Sway" -> actions.onPinSway
                "Layout" -> actions.onLayoutPicker
                "Edit Pack" -> actions.onEditPack
                "Auto Clip" -> actions.onAutoClip
                "Next" -> actions.onNext
                else -> error("Unknown group option: $label")
            }
        )
    }

/**
 * More-bar entries that duplicate a grouped option. The legacy
 * "Colorize/Depth" and "Challenge" labels are the same features as the
 * group's "Colourize" / "Challenges".
 */
internal val GROUP_OPTION_LABELS: Set<String> =
    (GROUP_TOOL_OPTIONS.values.flatten() + "Colorize/Depth" + "Challenge").toSet()

internal fun List<CtxToolItem>.withoutGroupToolEntries(): List<CtxToolItem> =
    filterNot { it.label in GROUP_OPTION_LABELS }

/** Bottom-sheet sub-panel for one grouped tool button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupToolsSheet(
    kind: GroupToolsKind,
    options: List<GroupToolOption>,
    onOptionClick: (GroupToolOption) -> Unit,
    onDismiss: () -> Unit,
    onAddText: (() -> Unit)? = null
) {
    Popup(alignment = Alignment.BottomCenter, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .testTag("group-tools-sheet")
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Prominent action at the very top of the grouped Text panel,
            // before Captions / Banners / Draw / Challenges.
            if (kind == GroupToolsKind.TEXT && onAddText != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ApexPalette.NeonCyan)
                        .clickable { onAddText() }
                        .testTag("grouped-text-add-top")
                        .semantics { contentDescription = "Add Text" }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = Color(0xFF07151B),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Add Text",
                        color = Color(0xFF07151B),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
            Text(
                text = kind.label,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Tap an option to open its panel",
                style = MaterialTheme.typography.bodyMedium,
                color = ApexPalette.TextSecondary
            )
            Spacer(Modifier.height(8.dp))
            options.forEach { option ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOptionClick(option) }
                        .padding(vertical = 14.dp)
                        .testTag("group-option-${option.label}"),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = option.icon,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = ApexPalette.NeonCyan
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = option.label,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = ApexPalette.TextSecondary
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(ApexPalette.BorderGlass)
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
