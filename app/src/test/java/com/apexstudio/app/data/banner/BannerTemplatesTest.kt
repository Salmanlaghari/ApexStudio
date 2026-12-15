package com.apexstudio.app.data.banner

import android.os.Looper
import com.apexstudio.app.data.text.TextAnimEngine
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.applyBannerTemplate
import com.apexstudio.app.presentation.viewmodel.reorderTextOverlay
import com.apexstudio.app.presentation.viewmodel.undo
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BannerTemplatesTest {

    @Test
    fun catalogueCountAndCategoryCountsAreExact() {
        val templates = BannerTemplates.templates
        // Prince asked for 100-200+; the shipped pack is 204.
        assertTrue("at least 200 banners", templates.size >= 200)
        assertEquals(204, templates.size)
        val counts = BannerTemplates.counts()
        assertEquals(36, counts[BannerCategory.FESTIVAL])
        assertEquals(30, counts[BannerCategory.CELEBRATIONS])
        assertEquals(24, counts[BannerCategory.LOWER_THIRDS])
        assertEquals(24, counts[BannerCategory.TITLE_STRIPS])
        assertEquals(24, counts[BannerCategory.CTA_BARS])
        assertEquals(24, counts[BannerCategory.SALE_BARS])
        assertEquals(18, counts[BannerCategory.NEWS_TICKERS])
        assertEquals(24, counts[BannerCategory.QUOTE_BARS])
        assertEquals(templates.size, counts.values.sum())
    }

    @Test
    fun idsAndNamesAreUnique() {
        val templates = BannerTemplates.templates
        assertEquals(templates.size, templates.map { it.id }.toSet().size)
        assertEquals(templates.size, templates.map { it.name }.toSet().size)
    }

    /**
     * Distinctness, modelled on the Mega Pack / design-motion payload
     * tests: serialise the exact overlay each template would place on
     * the timeline (fixed id, no preset id) — every payload must differ.
     * Stronger still, inside each category the DESIGN payload (words
     * blanked out) must also differ, so no category pads its count with
     * the same design reworded.
     */
    @Test
    fun everyTemplatePayloadIsDistinct() {
        val json = Json { encodeDefaults = true }
        fun payload(t: BannerTemplate, blankWords: Boolean): String {
            val overlay = t.toOverlay(startMs = 10_000L).copy(
                id = "sample",
                presetId = null,
                text = if (blankWords) "Sample" else t.defaultText
            )
            return json.encodeToString(TextOverlay.serializer(), overlay)
        }
        val templates = BannerTemplates.templates
        assertEquals(templates.size, templates.map { payload(it, blankWords = false) }.toSet().size)
        for (category in BannerCategory.entries) {
            val inCategory = BannerTemplates.byCategory(category)
            assertEquals(
                "design payloads distinct in $category",
                inCategory.size,
                inCategory.map { payload(it, blankWords = true) }.toSet().size
            )
        }
    }

    @Test
    fun everyTemplateIsRendererBackedAndInRange() {
        // Bundled OFL font keys: core registry + assets/fonts/fonts.json
        // manifest keys. A typo here would silently fall back to sans.
        val knownFonts = setOf(
            "sans", "serif", "monospace", "cursive", "poppins", "montserrat",
            "bebas", "anton", "script",
            "archivoblack", "righteous", "bungee", "titanone", "alfaslabone",
            "russoone", "orbitron", "audiowide", "monoton", "pacifico",
            "dancingscript", "caveat", "shadowsintolight", "kalam",
            "indieflower", "gochihand", "amaticsc", "playfairdisplay",
            "merriweather", "lora", "dmserifdisplay", "abrilfatface",
            "cinzel", "cormorantgaramond", "zillaslab", "inter", "opensans",
            "lato", "nunito", "quicksand", "rubik", "worksans", "dmsans",
            "fredoka", "baloo2", "sigmarone"
        )
        // Intro/outro ids TextAnimEngine actually implements.
        val knownIntros = setOf(
            "FADE_IN", "SLIDE_UP", "TYPEWRITER", "POP_SPRING", "BLUR_IN",
            "SLIDE_LEFT", "SLIDE_RIGHT", "ZOOM_IN", "DROP_IN",
            "SLIDE_BOUNCE", "PULSE", "BOUNCE"
        )
        val knownOutros = setOf(
            "FADE_OUT", "SLIDE_DOWN", "SHRINK", "SLIDE_UP",
            "SLIDE_LEFT_OUT", "ZOOM_OUT", "BLUR_OUT"
        )
        for (t in BannerTemplates.templates) {
            assertTrue("${t.id} font ${t.fontFamily}", t.fontFamily in knownFonts)
            assertTrue("${t.id} intro ${t.animationType}", t.animationType in knownIntros)
            assertTrue("${t.id} outro ${t.outroAnimationType}", t.outroAnimationType in knownOutros)
            assertTrue("${t.id} words", t.defaultText.isNotBlank())
            assertTrue("${t.id} x", t.x in 0f..1f)
            assertTrue("${t.id} y", t.y in 0f..1f)
            assertTrue("${t.id} size", t.sizeScale in 0.5f..1.6f)
            assertTrue("${t.id} align", t.textAlign in setOf("LEFT", "CENTER", "RIGHT"))
            assertTrue("${t.id} display", t.displayDurationMs in 3_000L..6_000L)
            assertTrue(
                "${t.id} intro+outro fit display window",
                t.animationDurationMs + t.outroAnimationDurationMs < t.displayDurationMs
            )
            // The entrance must visibly move/fade through the shared
            // engine (same math preview and export sample).
            val overlay = t.toOverlay(startMs = 0L)
            assertTrue("${t.id} animated", TextAnimEngine.isAnimated(overlay))
            assertTrue(
                "${t.id} intro is not identity throughout",
                listOf(120L, 300L, 520L).any {
                    TextAnimEngine.compute(overlay, it) != TextAnimEngine.State.Identity
                }
            )
            // Outro must bite before the window ends.
            val nearEnd = TextAnimEngine.compute(overlay, overlay.endMs - 60L)
            assertTrue("${t.id} outro fades/shrinks", nearEnd.alpha < 1f || nearEnd.scaleX != 1f)
        }
    }

    @Test
    fun noBrandedOrPlatformContent() {
        val banned = listOf("youtube", "instagram", "facebook", "tiktok", "whatsapp", "twitter")
        for (t in BannerTemplates.templates) {
            val haystack = "${t.name} ${t.defaultText}".lowercase()
            for (word in banned) {
                assertTrue("${t.id} must not mention $word", word !in haystack)
            }
        }
    }

    @Test
    fun searchFindsBannersByOccasionAndAction() {
        assertTrue(BannerTemplates.search("eid").isNotEmpty())
        assertTrue(BannerTemplates.search("ganesh").isNotEmpty())
        assertTrue(BannerTemplates.search("birthday").isNotEmpty())
        assertTrue(BannerTemplates.search("subscribe").isNotEmpty())
        assertTrue(BannerTemplates.search("breaking news").isNotEmpty())
        assertEquals(BannerTemplates.templates.size, BannerTemplates.search("").size)
        assertTrue(BannerTemplates.search("zzzznope").isEmpty())
    }

    @Test
    fun applyingBannerAddsEditableAnimatedOverlayAndUndoRestores() {
        val clip = MediaClip(
            id = "clip-id", name = "Video", uri = "file:///video.mp4",
            durationMs = 20_000L, trimEndMs = 20_000L
        )
        val vm = EditorViewModel()
        vm._state.value = EditorState(
            project = Project(id = "project", name = "Test", durationMs = 20_000L, clips = listOf(clip)),
            selectedClipId = clip.id
        )
        val template = BannerTemplates.byCategory(BannerCategory.FESTIVAL)
            .first { it.defaultText.contains("Ganesh") }

        assertNull(vm.applyBannerTemplate(template))

        val overlays = vm.state.value.project!!.clips.single().textOverlays
        assertEquals(1, overlays.size)
        val added = overlays.single()
        assertEquals(template.defaultText, added.text)
        assertEquals(template.id, added.presetId)
        assertEquals(template.animationType, added.animationType)
        assertEquals(template.outroAnimationType, added.outroAnimationType)
        assertEquals(template.displayDurationMs, added.endMs - added.startMs)
        assertEquals(added.id, vm.state.value.selectedTextOverlayId)
        assertEquals(1, vm.undoStack.size)

        vm.undo()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(vm.state.value.project!!.clips.single().textOverlays.isEmpty())
    }

    @Test
    fun applyingNearClipEndClampsWindowInsideClip() {
        val clip = MediaClip(
            id = "clip-id", name = "Video", uri = "file:///video.mp4",
            durationMs = 6_000L, trimEndMs = 6_000L
        )
        val vm = EditorViewModel()
        vm._state.value = EditorState(
            project = Project(id = "project", name = "Test", durationMs = 6_000L, clips = listOf(clip)),
            selectedClipId = clip.id
        )
        vm._playerPosition.value = 5_500L
        val template = BannerTemplates.templates.first()
        assertNull(vm.applyBannerTemplate(template))
        val added = vm.state.value.project!!.clips.single().textOverlays.single()
        assertTrue("window starts inside clip", added.startMs >= 0L)
        assertTrue("window ends inside clip", added.endMs <= 6_000L)
        assertEquals(template.displayDurationMs, added.endMs - added.startMs)
    }

    @Test
    fun applyingWithPlayheadOffClipReportsError() {
        val clip = MediaClip(
            id = "clip-id", name = "Video", uri = "file:///video.mp4",
            durationMs = 6_000L, trimEndMs = 6_000L
        )
        val vm = EditorViewModel()
        vm._state.value = EditorState(
            project = Project(id = "project", name = "Test", durationMs = 6_000L, clips = listOf(clip)),
            selectedClipId = clip.id
        )
        vm._playerPosition.value = 60_000L
        assertNotNull(vm.applyBannerTemplate(BannerTemplates.templates.first()))
        assertTrue(vm.state.value.project!!.clips.single().textOverlays.isEmpty())
        assertTrue(vm.undoStack.isEmpty())
    }

    @Test
    fun applyingBannerWithoutProjectOrClipReportsError() {
        val vm = EditorViewModel()
        val template = BannerTemplates.templates.first()
        assertNotNull(vm.applyBannerTemplate(template))

        vm._state.value = EditorState(
            project = Project(id = "project", name = "Empty", durationMs = 0L)
        )
        assertNotNull(vm.applyBannerTemplate(template))
        assertTrue(vm.undoStack.isEmpty())
    }

    @Test
    fun bannerRestylesSelectedWrittenTextInPlace() {
        // Prince, 14 Dec 2026: "Interview Call" likha, banner choose
        // kiya to banner alag aaya. Likha text banner ke andar aaye.
        val written = TextOverlay(
            id = "written", text = "Interview Call",
            x = 0.5f, y = 0.4f, startMs = 1_000L, endMs = 5_000L
        )
        val other = TextOverlay(id = "other", text = "Second", startMs = 0L, endMs = 4_000L)
        val clip = MediaClip(
            id = "clip-id", name = "Video", uri = "file:///video.mp4",
            durationMs = 10_000L, trimEndMs = 10_000L,
            textOverlays = listOf(written, other)
        )
        val vm = EditorViewModel()
        vm._state.value = EditorState(
            project = Project(id = "project", name = "Test", durationMs = 10_000L, clips = listOf(clip)),
            selectedClipId = clip.id,
            selectedTextOverlayId = written.id
        )
        val template = BannerTemplates.templates.first()
        assertNull(vm.applyBannerTemplate(template))
        val overlays = vm.state.value.project!!.clips.single().textOverlays
        assertEquals(2, overlays.size)
        val styled = overlays.first { it.id == written.id }
        assertEquals("Interview Call", styled.text)
        assertEquals(1_000L, styled.startMs)
        assertEquals(5_000L, styled.endMs)
        assertEquals(template.bgArgb, styled.bgArgb)
        assertEquals(template.id, styled.presetId)
        assertEquals(template.animationType, styled.animationType)

        // Vertical drag reorder: upar = forward, neeche = backward.
        vm.reorderTextOverlay(clip.id, written.id, +1)
        assertEquals(
            listOf("other", "written"),
            vm.state.value.project!!.clips.single().textOverlays.map { it.id }
        )
        vm.reorderTextOverlay(clip.id, written.id, -1)
        assertEquals(
            listOf("written", "other"),
            vm.state.value.project!!.clips.single().textOverlays.map { it.id }
        )
    }
}
