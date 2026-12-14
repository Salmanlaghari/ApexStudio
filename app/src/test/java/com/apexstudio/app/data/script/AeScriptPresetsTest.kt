package com.apexstudio.app.data.script

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AeScriptPresetsTest {

    @Test
    fun `preset count is at least 10 and labels expressions descriptions are non-blank`() {
        val presets = AeScriptPreset.entries

        assertTrue("Expected at least 10 presets", presets.size >= 10)

        presets.forEach { preset ->
            assertTrue(
                "Label blank for ${preset.name}",
                preset.label.isNotBlank()
            )
            assertTrue(
                "Description blank for ${preset.name}",
                preset.description.isNotBlank()
            )
            assertTrue(
                "Expression blank for ${preset.name}",
                preset.expression.isNotBlank()
            )
        }
    }

    @Test
    fun `preset count is 18 including six new presets with expected labels`() {
        assertEquals(18, AeScriptPreset.entries.size)
        assertEquals("Ken Burns", AeScriptPreset.KEN_BURNS.label)
        assertEquals("Slideshow Zoom", AeScriptPreset.SLIDESHOW_ZOOM.label)
        assertEquals("Title Reveal", AeScriptPreset.TITLE_REVEAL.label)
        assertEquals("Glitch Shake", AeScriptPreset.GLITCH_SHAKE.label)
        assertEquals("Heartbeat Zoom", AeScriptPreset.HEARTBEAT_ZOOM.label)
        assertEquals("Slow Push", AeScriptPreset.SLOW_PUSH.label)
        listOf(
            AeScriptPreset.KEN_BURNS,
            AeScriptPreset.SLIDESHOW_ZOOM,
            AeScriptPreset.TITLE_REVEAL,
            AeScriptPreset.GLITCH_SHAKE,
            AeScriptPreset.HEARTBEAT_ZOOM,
            AeScriptPreset.SLOW_PUSH
        ).forEach { preset ->
            assertTrue("${preset.name} description blank", preset.description.isNotBlank())
            assertTrue("${preset.name} expression blank", preset.expression.isNotBlank())
        }
    }

    @Test
    fun `wiggle preset has expected values`() {
        assertEquals("Wiggle", AeScriptPreset.WIGGLE.label)
        assertEquals("Natural shake", AeScriptPreset.WIGGLE.description)
        assertEquals("wiggle(2, 30)", AeScriptPreset.WIGGLE.expression)
    }

    @Test
    fun `preset labels are unique`() {
        val labels = AeScriptPreset.entries.map { it.label }
        assertEquals(labels.size, labels.toSet().size)
    }

    @Test
    fun `review converts wiggle and loopOut`() {
        val review = AeScriptParser.review(
            "wiggle(2, 30); loopOut(\"cycle\"); return value;"
        )

        assertTrue(review.converted.contains("wiggle"))
        assertTrue(review.converted.contains("loopOut"))
    }

    @Test
    fun `review leaves out app and File`() {
        val review = AeScriptParser.review(
            "app.project.file = new File(\"~/test.aep\");"
        )

        assertTrue(review.leftOut.contains("app."))
        assertTrue(review.leftOut.contains("File("))
    }

    @Test
    fun `review marks Math sin cos random and time as approximately`() {
        val review = AeScriptParser.review(
            "Math.sin(time); Math.cos(time); random(0, 100);"
        )

        assertTrue(review.approximately.contains("Math.sin"))
        assertTrue(review.approximately.contains("Math.cos"))
        assertTrue(review.approximately.contains("random"))
        assertTrue(review.approximately.contains("time"))
    }

    @Test
    fun `review is case-insensitive deduplicated and sorted`() {
        val review = AeScriptParser.review(
            "WIGGLE(1, 2); Wiggle(3, 4); OPACITY; SCALE; POSITION;"
        )

        assertTrue(review.converted.contains("wiggle"))
        assertTrue(review.converted.contains("opacity"))
        assertTrue(review.converted.contains("scale"))
        assertTrue(review.converted.contains("position"))
        assertEquals(1, review.converted.count { it == "wiggle" })
        assertEquals(review.converted.sorted(), review.converted)
        assertEquals(review.approximately.sorted(), review.approximately)
        assertEquals(review.leftOut.sorted(), review.leftOut)
    }

    @Test
    fun `review of empty text is empty`() {
        val review = AeScriptParser.review("")

        assertTrue(review.converted.isEmpty())
        assertTrue(review.approximately.isEmpty())
        assertTrue(review.leftOut.isEmpty())
    }

    @Test
    fun `presetFor maps wiggle to WIGGLE`() {
        assertEquals(
            AeScriptPreset.WIGGLE,
            AeScriptParser.presetFor("wiggle(2, 30)")
        )
    }

    @Test
    fun `presetFor maps loopOut to LOOP_OUT`() {
        assertEquals(
            AeScriptPreset.LOOP_OUT,
            AeScriptParser.presetFor("loopOut(\"cycle\")")
        )
    }

    @Test
    fun `presetFor maps sourceText to TYPEWRITER`() {
        assertEquals(
            AeScriptPreset.TYPEWRITER,
            AeScriptParser.presetFor("text.sourceText")
        )
        assertEquals(
            AeScriptPreset.TYPEWRITER,
            AeScriptParser.presetFor("sourceText")
        )
    }

    @Test
    fun `presetFor maps kenBurns and slideshow to KEN_BURNS`() {
        assertEquals(
            AeScriptPreset.KEN_BURNS,
            AeScriptParser.presetFor("kenBurns effect with Math.sin(time)")
        )
        assertEquals(
            AeScriptPreset.KEN_BURNS,
            AeScriptParser.presetFor("slideshow zoom")
        )
        assertEquals(
            AeScriptPreset.KEN_BURNS,
            AeScriptParser.presetFor("KENBURNS")
        )
    }

    @Test
    fun `presetFor maps Math sin to FLOAT`() {
        assertEquals(
            AeScriptPreset.FLOAT,
            AeScriptParser.presetFor("Math.sin(time * 2) * 20")
        )
        assertEquals(
            AeScriptPreset.FLOAT,
            AeScriptParser.presetFor("Math.sin(time)")
        )
    }

    @Test
    fun `presetFor maps rotation with time to SPIN`() {
        assertEquals(
            AeScriptPreset.SPIN,
            AeScriptParser.presetFor("rotation + time * 90")
        )
    }

    @Test
    fun `presetFor returns null for unrecognized or empty text`() {
        assertNull(AeScriptParser.presetFor("opacity"))
        assertNull(AeScriptParser.presetFor(""))
    }

    @Test
    fun `size cap is enforced`() {
        assertEquals(256 * 1024, AeScriptParser.MAX_BYTES)
        assertTrue(AeScriptParser.isSafeSize(0))
        assertTrue(AeScriptParser.isSafeSize(1))
        assertTrue(AeScriptParser.isSafeSize(AeScriptParser.MAX_BYTES))
        assertFalse(AeScriptParser.isSafeSize(AeScriptParser.MAX_BYTES + 1))
        assertFalse(AeScriptParser.isSafeSize(-1))
    }
}
