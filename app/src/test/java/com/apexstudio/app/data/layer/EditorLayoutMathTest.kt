package com.apexstudio.app.data.layer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorLayoutMathTest {

    private data class ToolItem(val label: String, val id: Int)

    private val shuffledLabels = listOf(
        "Music",
        "AE Scripts",
        "Mask",
        "Free Stock",
        "Stickers",
        "Canvas",
        "Layers",
        "Filters",
        "Transition",
        "Mega Pack",
        "SFX"
    )

    @Test
    fun `apex pro orders headline tools first`() {
        val result = EditorLayoutMath.orderByPriority(
            items = shuffledLabels,
            layoutId = EditorLayoutKind.APEX_PRO.id,
            label = { it }
        )

        assertEquals(
            listOf(
                "Mega Pack",
                "Layers",
                "AE Scripts",
                "Free Stock",
                "Mask",
                "Canvas",
                "Transition",
                "Stickers",
                "Filters",
                "Music",
                "SFX"
            ),
            result
        )
    }

    @Test
    fun `apex cut orders stickers and filters first`() {
        val result = EditorLayoutMath.orderByPriority(
            items = shuffledLabels,
            layoutId = EditorLayoutKind.APEX_CUT.id,
            label = { it }
        )

        assertEquals(
            listOf(
                "Stickers",
                "Filters",
                "Music",
                "SFX",
                "Canvas",
                "Transition",
                "Mega Pack",
                "Layers",
                "Mask",
                "Free Stock",
                "AE Scripts"
            ),
            result
        )
    }

    @Test
    fun `apex motion orders layer tools first`() {
        val result = EditorLayoutMath.orderByPriority(
            items = shuffledLabels,
            layoutId = EditorLayoutKind.APEX_MOTION.id,
            label = { it }
        )

        assertEquals(
            listOf(
                "Layers",
                "AE Scripts",
                "Mask",
                "Mega Pack",
                "Free Stock",
                "Canvas",
                "Transition",
                "Stickers",
                "Filters",
                "Music",
                "SFX"
            ),
            result
        )
    }

    @Test
    fun `apex timeline orders canvas and transition first`() {
        val result = EditorLayoutMath.orderByPriority(
            items = shuffledLabels,
            layoutId = EditorLayoutKind.APEX_TIMELINE.id,
            label = { it }
        )

        assertEquals(
            listOf(
                "Canvas",
                "Transition",
                "Layers",
                "Mask",
                "Music",
                "SFX",
                "Stickers",
                "Filters",
                "Mega Pack",
                "Free Stock",
                "AE Scripts"
            ),
            result
        )
    }

    @Test
    fun `priority labels start with layout headline tools`() {
        assertEquals(
            "Mega Pack",
            EditorLayoutMath.priorityLabels(EditorLayoutKind.APEX_PRO.id).first()
        )
        assertEquals(
            listOf("Stickers", "Filters"),
            EditorLayoutMath.priorityLabels(EditorLayoutKind.APEX_CUT.id).take(2)
        )
        assertEquals(
            listOf("Layers", "AE Scripts"),
            EditorLayoutMath.priorityLabels(EditorLayoutKind.APEX_MOTION.id).take(2)
        )
        assertEquals(
            listOf("Canvas", "Transition"),
            EditorLayoutMath.priorityLabels(EditorLayoutKind.APEX_TIMELINE.id).take(2)
        )
    }

    @Test
    fun `unknown labels keep original relative order after priorities`() {
        val items = listOf(
            ToolItem("Custom A", 1),
            ToolItem("Filters", 2),
            ToolItem("Custom B", 3),
            ToolItem("Layers", 4),
            ToolItem("Custom C", 5)
        )

        val result = EditorLayoutMath.orderByPriority(
            items = items,
            layoutId = EditorLayoutKind.APEX_PRO.id
        ) { it.label }

        assertEquals(
            listOf(
                ToolItem("Layers", 4),
                ToolItem("Filters", 2),
                ToolItem("Custom A", 1),
                ToolItem("Custom B", 3),
                ToolItem("Custom C", 5)
            ),
            result
        )
    }

    @Test
    fun `duplicate priority labels keep stable original order`() {
        val items = listOf(
            ToolItem("Filters", 1),
            ToolItem("Custom", 2),
            ToolItem("Filters", 3),
            ToolItem("Layers", 4),
            ToolItem("Filters", 5)
        )

        val result = EditorLayoutMath.orderByPriority(
            items = items,
            layoutId = EditorLayoutKind.APEX_PRO.id
        ) { it.label }

        assertEquals(
            listOf(
                ToolItem("Layers", 4),
                ToolItem("Filters", 1),
                ToolItem("Filters", 3),
                ToolItem("Filters", 5),
                ToolItem("Custom", 2)
            ),
            result
        )
    }

    @Test
    fun `unknown layout returns items unchanged`() {
        val result = EditorLayoutMath.orderByPriority(
            items = shuffledLabels,
            layoutId = "UNKNOWN_LAYOUT",
            label = { it }
        )

        assertEquals(shuffledLabels, result)
        assertTrue(EditorLayoutMath.priorityLabels("UNKNOWN_LAYOUT").isEmpty())
        assertTrue(EditorLayoutMath.priorityLabels("").isEmpty())
    }

    @Test
    fun `empty input returns empty output`() {
        val result = EditorLayoutMath.orderByPriority(
            items = emptyList<String>(),
            layoutId = EditorLayoutKind.APEX_PRO.id,
            label = { it }
        )

        assertTrue(result.isEmpty())
    }

    @Test
    fun `layout kinds have expected ids labels and descriptions`() {
        assertEquals("APEX_PRO", EditorLayoutKind.APEX_PRO.id)
        assertEquals("Apex Pro", EditorLayoutKind.APEX_PRO.label)
        assertEquals("Sab tools, headline pehle", EditorLayoutKind.APEX_PRO.description)

        assertEquals("APEX_CUT", EditorLayoutKind.APEX_CUT.id)
        assertEquals("Apex Cut", EditorLayoutKind.APEX_CUT.label)
        assertEquals(
            "Simple bar — Text, Stickers, Filters pehle",
            EditorLayoutKind.APEX_CUT.description
        )

        assertEquals("APEX_MOTION", EditorLayoutKind.APEX_MOTION.id)
        assertEquals("Apex Motion", EditorLayoutKind.APEX_MOTION.label)
        assertEquals(
            "Layer tools pehle — Layers, AE Scripts, 3D/Bones",
            EditorLayoutKind.APEX_MOTION.description
        )

        assertEquals("APEX_TIMELINE", EditorLayoutKind.APEX_TIMELINE.id)
        assertEquals("Apex Timeline", EditorLayoutKind.APEX_TIMELINE.label)
        assertEquals(
            "Timeline kaam pehle — Split tools, Canvas, Transition",
            EditorLayoutKind.APEX_TIMELINE.description
        )
    }

    @Test
    fun `labels use own brand without forbidden competitor names`() {
        val allText = buildString {
            EditorLayoutKind.entries.forEach { kind ->
                append(kind.id).append(' ')
                append(kind.label).append(' ')
                append(kind.description).append(' ')
                append(EditorLayoutMath.priorityLabels(kind.id).joinToString(" "))
                append(' ')
            }
        }.lowercase()

        assertFalse(allText.contains("nova"))
        assertFalse(allText.contains("after effects"))
        assertFalse(allText.contains("premiere"))
        assertFalse(allText.contains("capcut"))
    }
}
