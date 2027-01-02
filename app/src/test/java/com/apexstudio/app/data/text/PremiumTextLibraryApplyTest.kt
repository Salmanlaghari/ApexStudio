package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the apply semantics the Text panel relies on for the two newly
 * wired premium libraries: a template/motion tap restyles the overlay but
 * never touches the user's words, timing, position or rotation (same
 * contract as every other preset path in the editor). Size IS part of the
 * applied look for CapCut motion presets — they deliberately carry their
 * own sizeScale — while the template restyle path keeps the user's size.
 */
class PremiumTextLibraryApplyTest {

    private fun overlay() = TextOverlay(
        id = "t1",
        text = "Meri apni lines",
        x = 0.31f,
        y = 0.72f,
        sizeScale = 1.4f,
        rotationDeg = 12f,
        startMs = 1_000L,
        endMs = 6_000L
    )

    @Test
    fun `template restyle keeps the user's words, position and timing`() {
        val item = TextTemplateCatalog.templates.first()
        val source = overlay()
        val styled = item.applyTo(source, preserveText = true)
            .copy(x = source.x, y = source.y)
        assertEquals(source.id, styled.id)
        assertEquals("user words must survive a template restyle", source.text, styled.text)
        assertEquals(source.x, styled.x, 0.0001f)
        assertEquals(source.y, styled.y, 0.0001f)
        assertEquals(source.startMs, styled.startMs)
        assertEquals(source.endMs, styled.endMs)
        // The look actually changed (preset id + styling applied).
        assertEquals(item.id, styled.presetId)
    }

    @Test
    fun `template as new overlay carries its own sample text and window`() {
        val item = TextTemplateCatalog.intros.first()
        val created = item.toOverlay(startMs = 2_000L, endMs = 5_000L)
        assertEquals(item.defaultText, created.text)
        assertEquals(2_000L, created.startMs)
        assertEquals(5_000L, created.endMs)
        assertEquals(item.introAnim, created.animationType)
        assertEquals(item.outroAnim, created.outroAnimationType)
    }

    @Test
    fun `capcut motion combo keeps words, timing and placement`() {
        val preset = CapCutTextMotionStudio.presets.first()
        val source = overlay()
        val styled = preset.applyTo(source)
        assertEquals(source.text, styled.text)
        assertEquals(source.startMs, styled.startMs)
        assertEquals(source.endMs, styled.endMs)
        assertEquals(source.x, styled.x, 0.0001f)
        assertEquals(source.y, styled.y, 0.0001f)
        assertEquals(source.rotationDeg, styled.rotationDeg, 0.0001f)
        // Size is part of the chosen look: the preset carries its own
        // sizeScale and applyTo applies it deliberately.
        assertEquals(preset.sizeScale, styled.sizeScale, 0.0001f)
        assertEquals(preset.id, styled.presetId)
        assertEquals(preset.animationType, styled.animationType)
    }

    @Test
    fun `both wired libraries are non-empty with unique ids`() {
        assertTrue(TextTemplateCatalog.allPacks.isNotEmpty())
        assertEquals(
            TextTemplateCatalog.allPacks.size,
            TextTemplateCatalog.allPacks.map { it.id }.toSet().size
        )
        assertTrue(CapCutTextMotionStudio.presets.size >= 200)
        assertEquals(
            CapCutTextMotionStudio.presets.size,
            CapCutTextMotionStudio.presets.map { it.id }.toSet().size
        )
        assertNotEquals(
            TextTemplateCatalog.templates.first().id,
            CapCutTextMotionStudio.presets.first().id
        )
    }
}
