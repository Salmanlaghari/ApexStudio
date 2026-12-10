package com.apexstudio.app.data.segmentation

import com.apexstudio.app.domain.model.BodyEffectMode
import com.apexstudio.app.domain.model.BodyEffectSettings
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.sanitized
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Body-effect compositing: every mode must produce an opaque frame,
 * keep the person pixels, change the background as promised, and
 * never mutate its inputs (preview and export share the inputs).
 */
class BodyEffectCompositorTest {

    private val w = 40
    private val h = 30

    private fun source(): IntArray = IntArray(w * h) { i ->
        val x = i % w
        // Left half dark blue, right half bright yellow: blur/echo
        // have something visible to mix.
        if (x < w / 2) 0xFF102040.toInt() else 0xFFF0D020.toInt()
    }

    /** Person = centre block, fully opaque matte there, 0 elsewhere. */
    private fun cutout(src: IntArray): IntArray = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        val inside = x in 16..23 && y in 8..21
        (if (inside) 0xFF000000.toInt() else 0) or (src[i] and 0x00FFFFFF)
    }

    private fun compose(mode: BodyEffectMode, intensity: Float = 0.8f): IntArray {
        val src = source()
        return BodyEffectCompositor.compose(
            src, cutout(src), w, h,
            BodyEffectSettings(mode = mode, intensity = intensity, colourArgb = 0xFFFF4081L)
        )
    }

    @Test
    fun `every mode is opaque and keeps person pixels`() {
        val src = source()
        val personIndex = 15 * w + 20
        for (mode in BodyEffectMode.values()) {
            val out = compose(mode)
            assertTrue("$mode not opaque", out.all { (it ushr 24) == 0xFF })
            assertEquals("$mode changed person pixel", src[personIndex], out[personIndex])
        }
    }

    @Test
    fun `none returns the source unchanged`() {
        val src = source()
        val out = BodyEffectCompositor.compose(
            src, cutout(src), w, h, BodyEffectSettings()
        )
        assertTrue(src.contentEquals(out))
    }

    @Test
    fun `colour background replaces background only`() {
        val out = compose(BodyEffectMode.BG_COLOUR)
        assertEquals(0xFFFF4081.toInt(), out[0])
        assertEquals(0xFFFF4081.toInt(), out[w * h - 1])
    }

    @Test
    fun `gradient background varies top to bottom`() {
        val out = compose(BodyEffectMode.BG_GRADIENT)
        assertEquals(0xFFFF4081.toInt(), out[0])
        assertNotEquals(out[0], out[(h - 1) * w])
    }

    @Test
    fun `background blur mixes across the colour boundary`() {
        val src = source()
        val out = compose(BodyEffectMode.BG_BLUR, intensity = 1f)
        // Just left of the boundary the blurred background must have
        // picked up yellow from the right half.
        val boundary = 2 * w + (w / 2 - 2)
        assertNotEquals(src[boundary], out[boundary])
        assertTrue(((out[boundary] ushr 16) and 0xFF) > ((src[boundary] ushr 16) and 0xFF))
    }

    @Test
    fun `outline glow paints a halo next to the silhouette`() {
        val src = source()
        val out = compose(BodyEffectMode.OUTLINE_GLOW, intensity = 1f)
        // Two pixels left of the person block: glow colour mixed in.
        val haloIndex = 15 * w + 14
        assertNotEquals(src[haloIndex], out[haloIndex])
        // Far corner stays the original background.
        assertEquals(src[0], out[0])
    }

    @Test
    fun `clone echo stamps offset copies`() {
        val src = source()
        val out = compose(BodyEffectMode.CLONE_ECHO, intensity = 1f)
        // Echo offset at intensity 1 is ~12% of width = 4-5px, so a
        // pixel just outside the person block must differ.
        val echoIndex = 15 * w + 12
        assertNotEquals(src[echoIndex], out[echoIndex])
    }

    @Test
    fun `inputs are never mutated`() {
        val src = source()
        val cut = cutout(src)
        val srcCopy = src.copyOf()
        val cutCopy = cut.copyOf()
        for (mode in BodyEffectMode.values()) {
            BodyEffectCompositor.compose(
                src, cut, w, h,
                BodyEffectSettings(mode = mode, intensity = 1f)
            )
        }
        assertTrue(src.contentEquals(srcCopy))
        assertTrue(cut.contentEquals(cutCopy))
    }

    @Test
    fun `settings sanitized clamps intensity and forces opaque colour`() {
        val s = BodyEffectSettings(
            mode = BodyEffectMode.BG_COLOUR, intensity = Float.NaN, colourArgb = 0x00FF4081L
        ).sanitized()
        assertEquals(0.8f, s.intensity, 0f)
        assertEquals(0xFFFF4081L, s.colourArgb)
        assertEquals(
            1f,
            BodyEffectSettings(intensity = 4f).sanitized().intensity, 0f
        )
    }

    @Test
    fun `bake planner includes body-effect clips in the same scope`() {
        fun clip(id: String, mode: BodyEffectMode, type: ClipType = ClipType.VIDEO, track: Int = 0) =
            MediaClip(
                id = id, name = id, uri = "file:///$id.mp4",
                durationMs = 1000L, trimEndMs = 1000L, type = type, trackIndex = track,
                bodyEffect = BodyEffectSettings(mode = mode)
            )
        val body = clip("body", BodyEffectMode.BG_BLUR)
        val none = clip("none", BodyEffectMode.NONE)
        val image = clip("img", BodyEffectMode.BG_BLUR, type = ClipType.IMAGE)
        val overlay = clip("ov", BodyEffectMode.BG_BLUR, type = ClipType.OVERLAY, track = 1)
        assertEquals(
            listOf(body),
            MatteBakePlanner.clipsToBakeForProject(listOf(body, none, image, overlay))
        )
        assertEquals(body, MatteBakePlanner.clipToBakeForSelected(body))
    }
}
