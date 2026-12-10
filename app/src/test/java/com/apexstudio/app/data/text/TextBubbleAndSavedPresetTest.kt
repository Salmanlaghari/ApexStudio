package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Round-2 text sheet: bubble catalogue/geometry + saved presets. */
class TextBubbleAndSavedPresetTest {

    @Test
    fun `bubble catalogue is every shape in every theme with unique ids`() {
        assertEquals(
            TextBubble.Shape.entries.size * TextBubble.themes.size,
            TextBubble.catalogue.size
        )
        assertEquals(
            TextBubble.catalogue.size,
            TextBubble.catalogue.map { it.id }.toSet().size
        )
        assertTrue(TextBubble.catalogue.size >= 40)
    }

    @Test
    fun `every shape produces primitives and tail adds geometry`() {
        for (shape in TextBubble.Shape.entries) {
            val withTail = TextBubble.primitives(
                shape, TextBubble.Tail.BOTTOM_LEFT,
                100f, 100f, 300f, 160f, padX = 20f, padY = 14f
            )
            assertTrue("$shape must draw something", withTail.isNotEmpty())
        }
        val roundTail = TextBubble.primitives(
            TextBubble.Shape.ROUND, TextBubble.Tail.BOTTOM_LEFT,
            100f, 100f, 300f, 160f, 20f, 14f
        )
        val roundNoTail = TextBubble.primitives(
            TextBubble.Shape.ROUND, TextBubble.Tail.NONE,
            100f, 100f, 300f, 160f, 20f, 14f
        )
        assertTrue(roundTail.size > roundNoTail.size)
        // Thought dots trail below the bubble for a bottom tail.
        val thought = TextBubble.primitives(
            TextBubble.Shape.THOUGHT, TextBubble.Tail.BOTTOM_RIGHT,
            100f, 100f, 300f, 160f, 20f, 14f
        )
        val dots = thought.filterIsInstance<TextBubble.Primitive.Circle>()
        assertEquals(2, dots.size)
        assertTrue(dots.all { it.cy > 160f })
        // Cloud is a speech shape: pointed tail polygon, no thought dots
        // trailing below it (dots belong to THOUGHT only).
        val cloud = TextBubble.primitives(
            TextBubble.Shape.CLOUD, TextBubble.Tail.BOTTOM_LEFT,
            100f, 100f, 300f, 160f, 20f, 14f
        )
        assertTrue(cloud.any { it is TextBubble.Primitive.Polygon })
        val cloudNoTail = TextBubble.primitives(
            TextBubble.Shape.CLOUD, TextBubble.Tail.NONE,
            100f, 100f, 300f, 160f, 20f, 14f
        )
        assertEquals(cloudNoTail.size + 1, cloud.size)
    }

    @Test
    fun `wrapLines wraps words and honours newlines`() {
        val measure = { s: String -> s.length * 10f }
        assertEquals(
            listOf("hello", "world", "again"),
            TextBubble.wrapLines("hello world again", 60f, measure)
        )
        assertEquals(
            listOf("one", "two three"),
            TextBubble.wrapLines("one\ntwo three", 100f, measure)
        )
        // Tabs and repeated spaces split like single spaces.
        assertEquals(
            listOf("hello", "world", "again"),
            TextBubble.wrapLines("hello\tworld   again", 60f, measure)
        )
        // A single long word is kept whole (renderer shrink-to-fit).
        assertEquals(
            listOf("extraordinary"),
            TextBubble.wrapLines("extraordinary", 50f, measure)
        )
    }

    @Test
    fun `saved preset captures and reapplies the full look, keeping words`() {
        val source = TextOverlay.of(text = "Source", x = 0.3f, y = 0.4f).copy(
            fontFamily = "poppins",
            colorArgb = 0xFF112233L,
            strokeColorArgb = 0xFF445566L,
            glowColorArgb = 0xFF778899L,
            animationType = "POP_SPRING",
            outroAnimationType = "FADE_OUT",
            bubbleShape = TextBubble.Shape.CLOUD.id,
            bubbleColorArgb = 0xFFFFFFFFL,
            bubbleOutlineArgb = 0xFF14181FL,
            bubbleTail = TextBubble.Tail.TOP_RIGHT.id
        )
        val preset = SavedTextPreset.capture("user_1", "  My Look  ", source)
        assertEquals("My Look", preset.name)

        val target = TextOverlay.of(text = "Keep me", x = 0.8f, y = 0.2f)
        val applied = preset.applyTo(target)
        assertEquals("Keep me", applied.text)
        assertEquals(0.8f, applied.x, 0.0001f)
        assertEquals("poppins", applied.fontFamily)
        assertEquals(0xFF112233L, applied.colorArgb)
        assertEquals(0xFF445566L, applied.strokeColorArgb)
        assertEquals(0xFF778899L, applied.glowColorArgb)
        assertEquals("POP_SPRING", applied.animationType)
        assertEquals("FADE_OUT", applied.outroAnimationType)
        assertEquals(TextBubble.Shape.CLOUD.id, applied.bubbleShape)
        assertEquals(TextBubble.Tail.TOP_RIGHT.id, applied.bubbleTail)
    }

    @Test
    fun `preset store codec validates, dedupes and rejects junk`() {
        val good = SavedTextPreset(id = "user_1", name = "Look", colorArgb = 0xFF000000L)
        val roundTrip = SavedTextPresetStore.decode(SavedTextPresetStore.encode(listOf(good, good)))
        assertEquals(1, roundTrip.size)
        assertEquals("Look", roundTrip.first().name)

        assertTrue(SavedTextPresetStore.decode("not json").isEmpty())
        // Corrupt store is distinguishable from an empty one, so the
        // store can refuse to overwrite it (no silent preset loss).
        assertNull(SavedTextPresetStore.decodeOrNull("not json"))
        assertEquals(emptyList<SavedTextPreset>(), SavedTextPresetStore.decodeOrNull(""))
        assertTrue(SavedTextPresetStore.decode("").isEmpty())
        assertNull(SavedTextPresetStore.validated(SavedTextPreset(id = "", name = "x")))
        assertNull(SavedTextPresetStore.validated(SavedTextPreset(id = "x", name = "  ")))
        // Unknown bubble shape is dropped, not crashed on.
        val cleaned = SavedTextPresetStore.validated(
            SavedTextPreset(id = "x", name = "y", bubbleShape = "licensed_pack_42")
        )
        assertNotNull(cleaned)
        assertNull(cleaned!!.bubbleShape)
    }

    @Test
    fun `starters ship and user presets never shadow them`() {
        assertTrue(SavedTextPreset.starters.size >= 6)
        assertTrue(SavedTextPreset.starters.all { it.isStarter })
        val merged = SavedTextPresetStore.merged(
            listOf(
                SavedTextPreset(id = SavedTextPreset.starters.first().id, name = "Shadow"),
                SavedTextPreset(id = "user_9", name = "Mine")
            )
        )
        assertEquals(SavedTextPreset.starters.size + 1, merged.size)
        assertEquals("Mine", merged.last().name)
    }
}
