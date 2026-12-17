package com.apexstudio.app.data.ar

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * AI/AR 644 pack: registry parse, search, motion mapping, and the
 * render mapping that turns every spec into real preview/export
 * parameters. Adapted from the pack's own test file to the slim
 * bundled manifest (theme byte-range instead of a bundled PNG).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArEffectsLogicTest {

    private fun sampleJson() = JSONObject(
        """
    {
      "schema":"ar_effect_v1","version":1,"count":1,
      "items":[{
        "id":"ar_glasses_001","name":"Aviator Classic","category":"glasses",
        "categoryLabel":"Glasses","pack":"All Packs","intensity":0.85,"glow":0.4,
        "face":{"anchor":"EYES","mesh":true},
        "motion":{"control":"BLINK","sensitivity":0.7,"trigger":"ON_EVENT"},
        "render":{"layer":"FRONT","blend":"NORMAL"},
        "theme":{"offset":1234,"length":56789,"sha256":"abc"},
        "tags":["glasses","classic"],"accent":[80,160,255]
      }]
    }
    """.trimIndent()
    )

    @Test
    fun parseSchema() {
        val list = AiArEffectsRegistry.parse(sampleJson())
        assertEquals(1, list.size)
        val e = list[0]
        assertEquals("ar_glasses_001", e.id)
        assertEquals(ArAnchor.EYES, e.anchor)
        assertEquals(MotionControl.BLINK, e.motion)
        assertEquals("ON_EVENT", e.trigger)
        assertEquals(1234L, e.themeOffset)
        assertEquals(56789L, e.themeLength)
        assertEquals(0.4f, e.glow, 0.001f)
    }

    @Test
    fun rejectForeignSchema() {
        val bad = sampleJson().put("schema", "foreign_lens")
        try {
            AiArEffectsRegistry.parse(bad)
            fail("expected exception")
        } catch (e: Exception) {
            // expected
        }
    }

    @Test
    fun searchAndCategories() {
        val list = AiArEffectsRegistry.parse(sampleJson())
        assertEquals(listOf("Glasses"), AiArEffectsRegistry.categories(list))
        assertEquals(1, AiArEffectsRegistry.search(list, "aviator").size)
        assertEquals(1, AiArEffectsRegistry.search(list, "", "Glasses").size)
        assertEquals(0, AiArEffectsRegistry.search(list, "big eyes").size)
        assertEquals(0, AiArEffectsRegistry.search(list, "", "Festival").size)
    }

    @Test
    fun motionSignal() {
        assertEquals(1f, MotionControlMapper.signal(MotionControl.BLINK, MotionFrame(blink = 0f)), .001f)
        assertEquals(0f, MotionControlMapper.signal(MotionControl.BLINK, MotionFrame(blink = 1f)), .001f)
        assertEquals(.8f, MotionControlMapper.signal(MotionControl.SMILE, MotionFrame(smile = .8f)), .001f)
    }

    @Test
    fun resolveParams() {
        val e = AiArEffectsRegistry.parse(sampleJson())[0]
        val open = MotionControlMapper.resolve(e, MotionFrame(blink = 0f), .95f)
        val shut = MotionControlMapper.resolve(e, MotionFrame(blink = 1f), .95f)
        assertTrue(open.getValue("uOpacity") > shut.getValue("uOpacity"))
        assertTrue(open.getValue("uScale") >= 1f)
        assertTrue(open.getValue("uGlow") <= 1f)
        assertTrue(MotionControlMapper.requiresFaceMesh(e))
    }

    @Test
    fun packIdDetection() {
        assertTrue(AiArEffectsRegistry.isPackEffectId("ar_glasses_001"))
        assertTrue(AiArEffectsRegistry.isPackEffectId("ar_ar_overlay_052"))
        assertTrue(AiArEffectsRegistry.isPackEffectId("ar_depth_3d_044"))
        // Built-in Studio presets are not pack effects.
        assertFalse(AiArEffectsRegistry.isPackEffectId("ar_sunglasses"))
        assertFalse(AiArEffectsRegistry.isPackEffectId("ar_beauty_smooth"))
        assertFalse(AiArEffectsRegistry.isPackEffectId(null))
    }

    @Test
    fun renderMapper_coversEveryCategoryWithRealMode() {
        val expected = mapOf(
            "glasses" to AiArRenderMode.GLASSES,
            "natural" to AiArRenderMode.BEAUTY,
            "beauty_glow" to AiArRenderMode.BEAUTY,
            "big_eyes" to AiArRenderMode.BIG_EYES,
            "face_eyes" to AiArRenderMode.FACE_EYES,
            "festival" to AiArRenderMode.FESTIVAL,
            "masks_morph" to AiArRenderMode.MASKS,
            "hair_makeup" to AiArRenderMode.HAIR_MAKEUP,
            "depth_3d" to AiArRenderMode.DEPTH,
            "distortion_fun" to AiArRenderMode.DISTORTION,
            "ar_overlay" to AiArRenderMode.OVERLAY,
            "motion_control" to AiArRenderMode.MOTION
        )
        expected.forEach { (category, mode) ->
            val spec = AiArEffectsRegistry.parse(sampleJson())[0]
                .copy(category = category, id = "ar_${category}_001")
            val params = AiArRenderMapper.paramsFor(spec)
            assertEquals(category, mode, params.mode)
            assertTrue(params.variant in 0..7)
            assertTrue(params.accentR in 0f..1f)
        }
        // Keyword variants: distortion families differ.
        val base = AiArEffectsRegistry.parse(sampleJson())[0]
        val bulge = AiArRenderMapper.paramsFor(
            base.copy(category = "distortion_fun", name = "Bulge Mini", id = "ar_distortion_fun_001")
        )
        val twist = AiArRenderMapper.paramsFor(
            base.copy(category = "distortion_fun", name = "Twist Mini", id = "ar_distortion_fun_003")
        )
        assertEquals(0, bulge.variant)
        assertEquals(2, twist.variant)
    }
}
