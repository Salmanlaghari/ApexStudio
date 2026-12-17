package com.apexstudio.app.data.lens

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LensLogicTest {
    private fun sample(): JSONObject = JSONObject(
        """
        {"schema":"apex_lens_v1","version":1,"count":1,"items":[{
          "id":"lens_0001","name":"Golden Hour Subtle","engine":"Brightness Contrast",
          "variant":"Subtle","category":"Color","tabs":["Appearance","New"],
          "badge":"none","star":true,"counter":"0/15","intensity":0.5,
          "accent":[48,110,244],
          "params":[{"name":"uAmount","default":0.1,"min":0.0,"max":1.6}],
          "render":{"layer":"FRONT","blend":"NORMAL"},
          "face":{"anchor":"EYES","mesh":true,"motion":"SMILE","trigger":"ON_EVENT"},
          "tags":["color"],
          "glsl":"#version 300 es\nprecision highp float;\nin vec2 vTexCoord;\nout vec4 fragColor;\nuniform sampler2D uTexture;\nvoid main(){ fragColor = texture(uTexture, vTexCoord); }",
          "theme":{"offset":50,"length":12026,"sha256":"abc"}
        }]}
        """.trimIndent()
    )

    @Test fun parseAndSearch() {
        val items = LensRegistry.parse(sample())
        assertEquals(1, items.size)
        assertEquals("lens_0001", items[0].id)
        assertTrue(items[0].star)
        assertEquals("0/15", items[0].counter)
        assertEquals(1, LensRegistry.search(items, "golden", "New").size)
        assertEquals(0, LensRegistry.search(items, "golden", "Games").size)
    }

    @Test fun glslConversion() {
        val out = LensGlsl.toEs100(LensRegistry.parse(sample())[0].glsl)
        assertFalse(out.contains("#version"))
        assertFalse(out.contains("fragColor"))
        assertTrue(out.contains("gl_FragColor"))
        assertTrue(out.contains("texture2D(uTexSampler, vTextureCoord)"))
    }

    @Test fun lensIdCheck() {
        assertTrue(LensRegistry.isLensId("lens_1632"))
        assertFalse(LensRegistry.isLensId("ar_beauty_smooth"))
        assertFalse(LensRegistry.isLensId(null))
    }
}
