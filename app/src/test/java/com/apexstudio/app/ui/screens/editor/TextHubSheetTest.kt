package com.apexstudio.app.ui.screens.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round-2 consolidated Text sheet: every entry must resolve to a
 * real destination (no dead rows), in the agreed order.
 */
class TextHubSheetTest {

    @Test
    fun `sheet has the six entries in order, each with a real destination`() {
        assertEquals(
            listOf("Text FX", "Animated Banners", "Add text", "Auto Captions", "Stickers", "Draw"),
            TextHubEntry.entries.map { it.label }
        )
        for (entry in TextHubEntry.entries) {
            assertTrue(entry.label, entry.description.isNotBlank())
            assertTrue(entry.label, entry.destination.isNotBlank())
        }
    }

    @Test
    fun `text editor tab set is templates fonts styles effects animations bubbles presets captions text pack`() {
        assertEquals(
            listOf(
                "PRESETS", "EDIT", "STYLES", "EFFECTS",
                "ANIMATION", "BUBBLES", "SAVED_PRESETS", "CAPTIONS", "PACK"
            ),
            TextPanelTab.entries.map { it.name }
        )
    }
}
