package com.apexstudio.app.ui.screens.editor

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Prince, 28 Dec 2026: Music / Text / Effects / Edit group buttons and
 * their exact sub-panel orders, handler wiring, and More-bar de-duplication.
 */
class GroupToolsTest {

    private val expected: Map<GroupToolsKind, List<String>> = mapOf(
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

    private fun recordingActions(): Pair<GroupToolActions, MutableMap<String, Int>> {
        val counts = mutableMapOf<String, Int>()
        fun hit(key: String) {
            counts[key] = (counts[key] ?: 0) + 1
        }
        val actions = GroupToolActions(
            onAudioMix = { hit("onAudioMix") },
            onTtsVoiceover = { hit("onTtsVoiceover") },
            onRecord = { hit("onRecord") },
            onSfxLibrary = { hit("onSfxLibrary") },
            onDeviceMusic = { hit("onDeviceMusic") },
            onVoiceIsolate = { hit("onVoiceIsolate") },
            onCaptions = { hit("onCaptions") },
            onBanners = { hit("onBanners") },
            onDraw = { hit("onDraw") },
            onChallenge = { hit("onChallenge") },
            onArFace = { hit("onArFace") },
            onScopes = { hit("onScopes") },
            onBgRemover = { hit("onBgRemover") },
            onNovaLayers = { hit("onNovaLayers") },
            onAeScripts = { hit("onAeScripts") },
            onNovaTools = { hit("onNovaTools") },
            onCanvas = { hit("onCanvas") },
            onPinSway = { hit("onPinSway") },
            onLayoutPicker = { hit("onLayoutPicker") },
            onEditPack = { hit("onEditPack") },
            onAutoClip = { hit("onAutoClip") },
            onNext = { hit("onNext") }
        )
        return actions to counts
    }

    private fun handlerKey(label: String): String = when (label) {
        "Audio Mix" -> "onAudioMix"
        "TTS Voice" -> "onTtsVoiceover"
        "Voiceover" -> "onRecord"
        "SFX" -> "onSfxLibrary"
        "Device Music" -> "onDeviceMusic"
        "Isolate Voice" -> "onVoiceIsolate"
        "Captions" -> "onCaptions"
        "Banners" -> "onBanners"
        "Draw" -> "onDraw"
        "Challenges" -> "onChallenge"
        "AR Face" -> "onArFace"
        "Scopes" -> "onScopes"
        "BG Remove" -> "onBgRemover"
        "Layers" -> "onNovaLayers"
        "AE Scripts" -> "onAeScripts"
        "Colourize" -> "onNovaTools"
        "Canvas" -> "onCanvas"
        "Pin & Sway" -> "onPinSway"
        "Layout" -> "onLayoutPicker"
        "Edit Pack" -> "onEditPack"
        "Auto Clip" -> "onAutoClip"
        "Next" -> "onNext"
        else -> error("Unknown option: $label")
    }

    @Test
    fun `each group lists its options in the exact approved order`() {
        expected.forEach { (kind, labels) ->
            assertEquals(labels, GROUP_TOOL_OPTIONS.getValue(kind))
            assertEquals(
                labels,
                buildGroupToolOptions(kind, recordingActions().first).map { it.label }
            )
        }
    }

    @Test
    fun `no option label repeats inside or across groups`() {
        val all = expected.values.flatten()
        assertEquals(all.size, all.distinct().size)
        expected.values.forEach { labels ->
            assertEquals(labels.size, labels.distinct().size)
        }
    }

    @Test
    fun `every option tap invokes its real handler and only that handler`() {
        expected.forEach { (kind, labels) ->
            labels.forEachIndexed { index, label ->
                val (actions, counts) = recordingActions()
                val options = buildGroupToolOptions(kind, actions)
                assertEquals(label, options[index].label)
                options[index].onClick()
                assertEquals(mapOf(handlerKey(label) to 1), counts)
            }
        }
    }

    @Test
    fun `more bar hides every grouped option but keeps unrelated tools`() {
        val items = listOf(
            CtxToolItem("Magic", icon = Icons.Default.AutoFixHigh, tint = Color.Red, onClick = {}),
            CtxToolItem("Audio Mix", icon = Icons.Default.GraphicEq, tint = Color.Red, onClick = {}),
            CtxToolItem("Music", icon = Icons.Default.MusicNote, tint = Color.Red, onClick = {}),
            CtxToolItem("Colorize/Depth", icon = Icons.Default.Palette, tint = Color.Red, onClick = {}),
            CtxToolItem("Challenge", icon = Icons.Default.LocalFireDepartment, tint = Color.Red, onClick = {}),
            CtxToolItem("Next", icon = Icons.Default.Share, tint = Color.Red, onClick = {})
        )
        assertEquals(
            listOf("Magic", "Music"),
            items.withoutGroupToolEntries().map { it.label }
        )
    }

    @Test
    fun `primary bar exposes each group button exactly once`() {
        val primary = CONTEXTUAL_PRIMARY_TOOL_ORDER
        listOf("Music", "Text", "Effects", "Edit").forEach { label ->
            assertEquals(1, primary.count { it == label })
        }
        assertEquals(primary.size, primary.distinct().size)
    }
}