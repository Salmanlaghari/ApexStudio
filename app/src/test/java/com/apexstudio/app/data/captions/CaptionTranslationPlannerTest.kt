package com.apexstudio.app.data.captions

import com.apexstudio.app.data.captions.CaptionTranslationPlanner.PlanDecision
import com.apexstudio.app.data.captions.CaptionTranslationPlanner.SourceDecision
import com.apexstudio.app.domain.model.TextOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptionTranslationPlannerTest {

    private fun overlay(
        id: String,
        text: String,
        start: Long,
        end: Long,
        exclusive: Boolean = false,
        groupId: String? = null
    ) = TextOverlay.of(text = text).copy(
        id = id,
        presetId = "caption_auto",
        startMs = start,
        endMs = end,
        rangeEndExclusive = exclusive,
        karaokePhraseGroupId = groupId
    )

    // ---- source resolution -------------------------------------------------

    @Test
    fun `auto source defaults to English and is flagged as assumed`() {
        val decision = CaptionTranslationPlanner.resolveSource("auto")
        assertEquals(SourceDecision.Resolved("en", assumed = true), decision)
    }

    @Test
    fun `explicit supported sources resolve without assumption`() {
        assertEquals(
            SourceDecision.Resolved("ur", assumed = false),
            CaptionTranslationPlanner.resolveSource("ur")
        )
        assertEquals(
            SourceDecision.Resolved("hi", assumed = false),
            CaptionTranslationPlanner.resolveSource("hi")
        )
    }

    @Test
    fun `unsupported source is rejected`() {
        assertEquals(
            SourceDecision.Unsupported,
            CaptionTranslationPlanner.resolveSource("xx")
        )
    }

    // ---- plan decisions ----------------------------------------------------

    @Test
    fun `plan matrix`() {
        assertEquals(
            PlanDecision.READY,
            CaptionTranslationPlanner.plan("en", "ur", alreadyDownloaded = true)
        )
        assertEquals(
            PlanDecision.NEEDS_DOWNLOAD_CONFIRM,
            CaptionTranslationPlanner.plan("en", "ur", alreadyDownloaded = false)
        )
        assertEquals(
            PlanDecision.SAME_LANGUAGE,
            CaptionTranslationPlanner.plan("ur", "ur", alreadyDownloaded = true)
        )
        assertEquals(
            PlanDecision.UNSUPPORTED_SOURCE,
            CaptionTranslationPlanner.plan("xx", "ur", alreadyDownloaded = true)
        )
        assertEquals(
            PlanDecision.UNSUPPORTED_TARGET,
            CaptionTranslationPlanner.plan("en", "xx", alreadyDownloaded = true)
        )
    }

    // ---- phrase grouping ---------------------------------------------------

    @Test
    fun `phrase overlays map one to one with timings preserved`() {
        val overlays = listOf(
            overlay("a", "Hello there", 0L, 999L),
            overlay("b", "General Kenobi", 1500L, 2600L)
        )
        val groups = CaptionTranslationPlanner.buildGroups(overlays)
        assertEquals(2, groups.size)
        // Inclusive end 999 -> half-open end 1000.
        assertEquals(0L, groups[0].startMs)
        assertEquals(1000L, groups[0].endMsExclusive)
        assertEquals("Hello there", groups[0].sourceText)
        assertEquals(1500L, groups[1].startMs)
        assertEquals(2601L, groups[1].endMsExclusive)
    }

    @Test
    fun `blank and non-positive overlays are dropped`() {
        val overlays = listOf(
            overlay("a", "  ", 0L, 100L),
            overlay("b", "Same start end", 500L, 499L),
            overlay("c", "Real", 0L, 100L)
        )
        val groups = CaptionTranslationPlanner.buildGroups(overlays)
        assertEquals(1, groups.size)
        assertEquals("Real", groups.single().sourceText)
    }

    @Test
    fun `unsorted input produces deterministic sorted groups`() {
        val overlays = listOf(
            overlay("b", "Second phrase", 1500L, 2600L),
            overlay("a", "First phrase", 0L, 999L)
        )
        val groups = CaptionTranslationPlanner.buildGroups(overlays)
        assertEquals(listOf("First phrase", "Second phrase"), groups.map { it.sourceText })
    }

    // ---- karaoke grouping --------------------------------------------------

    @Test
    fun `karaoke slices collapse into one group spanning the phrase`() {
        val slices = (0 until 3).map { i ->
            overlay(
                id = "k$i",
                text = "Hello brave world",
                start = i * 500L,
                end = (i + 1) * 500L,
                exclusive = true,
                groupId = "g1"
            ).copy(
                highlightStartUtf16 = 0,
                highlightEndUtf16 = 5,
                highlightSourceFingerprint = "fp"
            )
        }
        val groups = CaptionTranslationPlanner.buildGroups(slices)
        assertEquals(1, groups.size)
        assertEquals(0L, groups.single().startMs)
        assertEquals(1500L, groups.single().endMsExclusive)
        assertEquals("Hello brave world", groups.single().sourceText)
    }

    // ---- word-mode grouping ------------------------------------------------

    @Test
    fun `word overlays merge across small gaps and split at pauses`() {
        val words = listOf(
            overlay("w1", "one", 0L, 100L, exclusive = true),
            overlay("w2", "two", 150L, 250L, exclusive = true),
            overlay("w3", "three", 2000L, 2100L, exclusive = true)
        )
        val groups = CaptionTranslationPlanner.buildGroups(words)
        assertEquals(2, groups.size)
        assertEquals("one two", groups[0].sourceText)
        assertEquals(0L, groups[0].startMs)
        assertEquals(250L, groups[0].endMsExclusive)
        assertEquals("three", groups[1].sourceText)
    }

    @Test
    fun `word merge boundary - gap of exactly 1200 merges, 1201 splits`() {
        val merged = CaptionTranslationPlanner.buildGroups(
            listOf(
                overlay("a", "one", 0L, 100L, exclusive = true),
                overlay("b", "two", 1300L, 1400L, exclusive = true)
            )
        )
        assertEquals(1, merged.size)

        val split = CaptionTranslationPlanner.buildGroups(
            listOf(
                overlay("a", "one", 0L, 100L, exclusive = true),
                overlay("b", "two", 1301L, 1400L, exclusive = true)
            )
        )
        assertEquals(2, split.size)
    }

    @Test
    fun `word merge splits at sentence end even with a small gap`() {
        val groups = CaptionTranslationPlanner.buildGroups(
            listOf(
                overlay("a", "Hello.", 0L, 100L, exclusive = true),
                overlay("b", "World", 150L, 250L, exclusive = true)
            )
        )
        assertEquals(2, groups.size)
    }

    @Test
    fun `word merge respects the character cap in dense speech`() {
        // 30 five-letter words back to back: gap-only merging would build
        // one giant caption; the char cap must split it.
        val words = (0 until 30).map { i ->
            overlay("w$i", "abcde", i * 110L, i * 110L + 100L, exclusive = true)
        }
        val groups = CaptionTranslationPlanner.buildGroups(words)
        assertTrue(groups.size > 1)
        assertTrue(groups.all { it.sourceText.length <= 84 })
    }

    @Test
    fun `mostly multi-word overlays are not word-merged`() {
        val overlays = listOf(
            overlay("a", "Hello there", 0L, 100L, exclusive = true),
            overlay("b", "General Kenobi", 150L, 250L, exclusive = true),
            overlay("c", "You are", 300L, 400L, exclusive = true),
            overlay("d", "a bold one", 450L, 550L, exclusive = true)
        )
        val groups = CaptionTranslationPlanner.buildGroups(overlays)
        assertEquals(4, groups.size)
    }

    // ---- mapping -----------------------------------------------------------

    @Test
    fun `mapping preserves style and timing, clears alignment, sets language`() {
        val template = overlay("a", "Hello there", 100L, 999L).copy(
            captionStyleId = "bounce",
            sizeScale = 1.3f,
            x = 0.4f,
            y = 0.7f,
            highlightStartUtf16 = 0,
            highlightEndUtf16 = 5,
            highlightSourceFingerprint = "fp",
            animationWindowStartMs = 0L,
            animationWindowEndMs = 2000L
        )
        val group = CaptionTranslationPlanner.buildGroups(listOf(template)).single()
        val mapped = CaptionTranslationPlanner.mapGroup(group, "  ہیلو وہاں  ", "ur")!!

        assertEquals("ہیلو وہاں", mapped.text)
        assertEquals(CaptionTranslationPlanner.TRANSLATED_PRESET_ID, mapped.presetId)
        assertEquals("ur", mapped.captionLanguage)
        assertNotEquals(template.id, mapped.id)
        assertEquals(100L, mapped.startMs)
        assertEquals(1000L, mapped.endMs)
        assertTrue(mapped.rangeEndExclusive)
        assertEquals("bounce", mapped.captionStyleId)
        assertEquals(1.3f, mapped.sizeScale)
        assertEquals(0.4f, mapped.x)
        assertEquals(0.7f, mapped.y)
        assertNull(mapped.highlightStartUtf16)
        assertNull(mapped.highlightEndUtf16)
        assertNull(mapped.highlightSourceFingerprint)
        assertNull(mapped.karaokePhraseGroupId)
        assertNull(mapped.animationWindowStartMs)
        assertNull(mapped.animationWindowEndMs)
    }

    @Test
    fun `failed or blank translations map to null`() {
        val group = CaptionTranslationPlanner.buildGroups(
            listOf(overlay("a", "Hello", 0L, 100L))
        ).single()
        assertNull(CaptionTranslationPlanner.mapGroup(group, null, "ur"))
        assertNull(CaptionTranslationPlanner.mapGroup(group, "   ", "ur"))
    }

    @Test
    fun `planning and mapping never mutate the input overlays`() {
        val overlays = listOf(
            overlay("a", "Hello there", 0L, 999L),
            overlay("b", "General Kenobi", 1500L, 2600L)
        )
        val before = overlays.toList()
        val groups = CaptionTranslationPlanner.buildGroups(overlays)
        groups.forEach { CaptionTranslationPlanner.mapGroup(it, "x", "ur") }
        assertEquals(before, overlays)
    }
}
