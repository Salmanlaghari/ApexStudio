package com.apexstudio.app.data.effects

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PackEffectsTest {

    private fun sampleRoot(): JSONObject = JSONObject(
        """
        {"schema":"apex_effect_v1","version":1,"count":1,"items":[
          {"id":"fx_0001_color","name":"Brightness Contrast Subtle",
           "category":"Color","categoryLabel":"Color",
           "engine":"Brightness Contrast","variant":"Subtle",
           "intensity":0.5,"accent":[48,110,244],
           "params":[{"name":"uAmount","type":"float","default":0.5,"min":0,"max":1.6}],
           "tags":["color"],
           "glsl":"#version 300 es\nprecision highp float;\nin vec2 vTexCoord;\nout vec4 fragColor;\nuniform sampler2D uTexture;\nvoid main(){ fragColor = texture(uTexture, vTexCoord); }",
           "themeOffset":100,"themeLength":1234,"themeSha256":"abc"}
        ]}
        """.trimIndent()
    )

    @Test
    fun `parse reads spec with theme range`() {
        val items = PackEffectsRegistry.parse(sampleRoot())
        assertEquals(1, items.size)
        assertEquals("fx_0001_color", items[0].id)
        assertEquals(100L, items[0].themeOffset)
        assertEquals(0.5f, items[0].paramDefault("uAmount"))
        assertTrue(PackEffectsRegistry.isPackEffectId(items[0].id))
        assertFalse(PackEffectsRegistry.isPackEffectId("vignette"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `foreign schema rejected`() {
        PackEffectsRegistry.parse(JSONObject("""{"schema":"other","version":1,"items":[]}"""))
    }

    @Test
    fun `transpile to gles2 is exact`() {
        val out = PackEffectShader.toGles2(
            PackEffectsRegistry.parse(sampleRoot())[0].glsl
        )
        assertFalse(out.contains("#version"))
        assertTrue(out.contains("varying vec2 vTextureCoord;"))
        assertTrue(out.contains("gl_FragColor = texture2D(uTexture, vTextureCoord);"))
        assertFalse(out.contains("fragColor ="))
    }

    @Test
    fun `progress loops and clamps`() {
        assertEquals(0f, PackEffectShader.progressFor(0L, 1f), 0.001f)
        assertEquals(0.5f, PackEffectShader.progressFor(2_000_000L, 1f), 0.001f)
        assertEquals(0f, PackEffectShader.progressFor(4_000_000L, 1f), 0.001f)
        assertEquals(0f, PackEffectShader.progressFor(-5L, 1f), 0.001f)
    }

    @Test
    fun `search and categories`() {
        val items = PackEffectsRegistry.parse(sampleRoot())
        assertEquals(1, PackEffectsRegistry.search(items, "brightness").size)
        assertEquals(0, PackEffectsRegistry.search(items, "zzz").size)
        assertEquals(
            listOf(PackEffectCategory("Color", 1)),
            PackEffectsRegistry.categories(items)
        )
    }
}
