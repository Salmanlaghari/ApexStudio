package com.apexstudio.app.data.capcutux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApexCapCutUxLogicTest {

    @Test
    fun navTabsMapFiveTabsToRealDestinations() {
        val tabs = ApexCapCutNav.tabs
        assertEquals(5, tabs.size)
        assertEquals(
            listOf("edit", "templates", "ai_lab", "library", "me"),
            tabs.map { it.id }
        )
        assertEquals("home", ApexCapCutNav.apexDestination("edit"))
        assertEquals("templates", ApexCapCutNav.apexDestination("templates"))
        assertEquals("ai_lab", ApexCapCutNav.apexDestination("ai_lab"))
        assertEquals("library", ApexCapCutNav.apexDestination("library"))
        assertEquals("settings", ApexCapCutNav.apexDestination("me"))
        assertEquals("home", ApexCapCutNav.apexDestination("unknown_tab"))
    }

    @Test
    fun toolListsContainUniqueIdsAndExpectedItems() {
        assertEquals(9, ApexCapCutNav.quickTools.size)
        assertEquals(ApexCapCutNav.quickTools.size, ApexCapCutNav.quickTools.map { it.id }.toSet().size)

        assertTrue(ApexCapCutNav.dockItems.map { it.id }.containsAll(listOf("edit", "audio", "text", "effects", "overlay", "captions", "magic")))
        assertTrue(ApexCapCutNav.clipToolbarItems.map { it.id }.containsAll(listOf("split", "volume", "animations", "effects", "speed", "delete")))
        assertTrue(ApexCapCutNav.textSubmenuItems.map { it.id }.containsAll(listOf("ai_text_fx", "add_text", "auto_captions", "stickers", "draw")))
        assertEquals(6, ApexCapCutNav.textPanelTabs.size)
        assertTrue(ApexCapCutNav.textCategories.contains("Trending"))
        assertTrue(ApexCapCutNav.textCategories.contains("Christmas"))
    }

    @Test
    fun usageCountFormattingMatchesCompactStyle() {
        assertEquals("0", ApexTemplateFeed.formatUsageCount(-5))
        assertEquals("0", ApexTemplateFeed.formatUsageCount(0))
        assertEquals("999", ApexTemplateFeed.formatUsageCount(999))
        assertEquals("1K", ApexTemplateFeed.formatUsageCount(1_000))
        assertEquals("1.2K", ApexTemplateFeed.formatUsageCount(1_240))
        assertEquals("133.6K", ApexTemplateFeed.formatUsageCount(133_600))
        assertEquals("1.2M", ApexTemplateFeed.formatUsageCount(1_200_000))
        assertEquals("2M", ApexTemplateFeed.formatUsageCount(2_000_000))
    }

    @Test
    fun feedChipAndSearchFilteringWorkAccurately() {
        val cards = ApexTemplateFeed.defaultStarterCards()
        assertTrue(cards.isNotEmpty())

        val all = ApexTemplateFeed.filter(cards, chip = "For you", query = "")
        assertEquals(cards.size, all.size)

        val velocity = ApexTemplateFeed.filter(cards, chip = "Velocity", query = "")
        assertTrue(velocity.isNotEmpty())
        assertTrue(velocity.all { it.category == "Velocity" || it.tags.contains("Velocity") })

        val searchNeon = ApexTemplateFeed.filter(cards, chip = "For you", query = "tokyo")
        assertEquals(1, searchNeon.size)
        assertEquals("tpl_neon_01", searchNeon.first().id)
    }

    @Test
    fun feedSortModesAreDeterministic() {
        val cards = ApexTemplateFeed.defaultStarterCards()
        val pop1 = ApexTemplateFeed.filter(cards, sort = TemplateFeedSort.POPULAR)
        val pop2 = ApexTemplateFeed.filter(cards, sort = TemplateFeedSort.POPULAR)
        assertEquals(pop1.map { it.id }, pop2.map { it.id })
        assertTrue(pop1.zipWithNext().all { (a, b) -> a.usageCount >= b.usageCount })

        val az = ApexTemplateFeed.filter(cards, sort = TemplateFeedSort.AZ)
        assertTrue(az.zipWithNext().all { (a, b) -> a.title.lowercase() <= b.title.lowercase() })

        val newest = ApexTemplateFeed.filter(cards, sort = TemplateFeedSort.NEWEST)
        assertEquals(cards.size, newest.size)
        assertTrue(newest.first().isNew)
    }

    @Test
    fun fromSourcesIsDeterministicAndProducesOpaquePalettes() {
        val sources = listOf(
            TemplateFeedSourceItem("s1", "Alpha Reel", "Velocity", 12, "9:16"),
            TemplateFeedSourceItem("s2", "Beta Film", "Cinematic", 18, "16:9", isNew = true)
        )
        val firstRun = ApexTemplateFeed.fromSources(sources)
        val secondRun = ApexTemplateFeed.fromSources(sources)
        assertEquals(firstRun, secondRun)
        firstRun.forEach { card ->
            assertTrue(card.creatorName.startsWith("@"))
            assertTrue(card.usageCount >= 2_400L)
            assertEquals(0xFF000000L, card.startColorArgb and 0xFF000000L)
            assertEquals(0xFF000000L, card.endColorArgb and 0xFF000000L)
            assertEquals(0xFF000000L, card.accentColorArgb and 0xFF000000L)
        }
        assertEquals("New", firstRun[1].badgeLabel)
    }

    @Test
    fun textGalleryHas24UniqueLooksThatApplyToRealTextOverlay() {
        val looks = ApexTextTemplateGallery.looks
        assertEquals(24, looks.size)
        assertEquals(24, looks.map { it.id }.toSet().size)
        assertEquals(24, looks.map { it.label }.toSet().size)

        val smart = ApexTextTemplateGallery.findById("cc_smart")
        assertNotNull(smart)
        val overlay = smart!!.toOverlay(overlayId = "ov_1", text = "Hello")
        assertEquals("ov_1", overlay.id)
        assertEquals("Hello", overlay.text)
        assertEquals(smart.preset.id, overlay.presetId)
        assertEquals(smart.preset.colorArgb, overlay.colorArgb)
        assertEquals(smart.preset.fontFamily, overlay.fontFamily)

        val christmas = ApexTextTemplateGallery.forCategory("Christmas")
        assertTrue(christmas.isNotEmpty())
        assertTrue(christmas.all { it.category == "Christmas" })
    }

    @Test
    fun aiTextFxIsDeterministicAndProducesValidOpaqueColors() {
        val p1 = ApexAiTextFx.compose("glowing neon speed title", styleKey = "neon")
        val p2 = ApexAiTextFx.compose("glowing neon speed title", styleKey = "neon")
        val p3 = ApexAiTextFx.compose("soft clean caption", styleKey = "minimal")

        assertEquals(p1, p2)
        assertNotEquals(p1.id, p3.id)
        assertEquals(0xFF000000L, p1.colorArgb and 0xFF000000L)
        assertEquals(0xFF000000L, (p1.gradientStartArgb ?: 0L) and 0xFF000000L)
        assertEquals(0xFF000000L, (p1.gradientEndArgb ?: 0L) and 0xFF000000L)
        assertTrue(p1.isItalic)
        assertTrue(p1.glowColorArgb != null)

        val seeded = ApexAiTextFx.compose("custom", styleKey = "gold", startArgb = 0x00112233L, endArgb = 0x00445566L)
        assertEquals(0xFF112233L, seeded.colorArgb)
        assertEquals(0xFF445566L, seeded.gradientEndArgb)
    }

    @Test
    fun aiTextFxDefines16UniqueStyleChips() {
        val chips = ApexAiTextFx.styleChips
        assertEquals(16, chips.size)
        assertEquals(16, chips.map { it.key }.toSet().size)
        chips.forEach { chip ->
            val preset = ApexAiTextFx.compose("Apex", styleKey = chip.key)
            assertTrue(preset.id.startsWith("ai_fx_${chip.key}_"))
            assertEquals(0xFF000000L, preset.colorArgb and 0xFF000000L)
            assertTrue(preset.sizeScale in 0.85f..1.30f)
        }
    }
}
