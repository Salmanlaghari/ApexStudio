package com.apexstudio.app.data.effect

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import com.apexstudio.app.domain.model.WorkspaceFilterPresetAdditions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkspaceFilterThumbnailGeneratorTest {
    @Test
    fun `filter thumbnail applies the same look at the requested strength`() {
        val source = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply {
            setPixel(0, 0, Color.rgb(88, 112, 138))
            setPixel(1, 0, Color.rgb(194, 116, 76))
            setPixel(0, 1, Color.rgb(50, 150, 95))
            setPixel(1, 1, Color.rgb(220, 205, 174))
        }

        val original = source.getPixel(0, 0)
        val fullStrength = WorkspaceFilterThumbnailGenerator.applyPreset(source, "filter_amber", 1f)
        val halfStrength = WorkspaceFilterThumbnailGenerator.applyPreset(source, "filter_amber", 0.5f)

        assertNotEquals("The filter preview must not be just the source image", original, fullStrength.getPixel(0, 0))
        assertNotEquals("Strength should change the preview result", fullStrength.getPixel(0, 0), halfStrength.getPixel(0, 0))
        assertEquals(source.width, fullStrength.width)
        assertEquals(source.height, fullStrength.height)
    }

    @Test
    fun `all filter gallery ids have deterministic previews`() {
        val ids = listOf(
            "filter_soft_warm", "filter_cool", "filter_faded", "filter_amber", "filter_rose",
            "filter_mint", "filter_teal_orange", "filter_crisp", "filter_matte", "filter_bw_contrast",
            "filter_sepia", "filter_lavender",
        ) + WorkspaceFilterPresetAdditions.ids
        val source = Bitmap.createBitmap(3, 2, Bitmap.Config.ARGB_8888).apply {
            setPixel(0, 0, Color.rgb(35, 78, 122))
            setPixel(1, 0, Color.rgb(198, 92, 66))
            setPixel(2, 0, Color.rgb(174, 184, 98))
            setPixel(0, 1, Color.rgb(196, 148, 180))
            setPixel(1, 1, Color.rgb(68, 146, 112))
            setPixel(2, 1, Color.rgb(215, 202, 170))
        }

        val outputs = ids.map { id ->
            val first = WorkspaceFilterThumbnailGenerator.applyPreset(source, id)
            val second = WorkspaceFilterThumbnailGenerator.applyPreset(source, id)
            assertEquals("$id changed size", source.width, first.width)
            assertEquals("$id is nondeterministic", first.getPixel(1, 0), second.getPixel(1, 0))
            first.getPixel(1, 0)
        }
        assertEquals("All ids are unique", ids.size, ids.toSet().size)
        assertTrue("The gallery should contain the original and 50+ added looks", ids.size >= 62)
        assertTrue("The sample catalog should produce a range of distinct looks", outputs.toSet().size > 20)
    }
    @Test
    fun `every non-filter effect has deterministic non-identity preview`() {
        val source = Bitmap.createBitmap(88, 88, Bitmap.Config.ARGB_8888).apply {
            for (y in 0 until height) for (x in 0 until width) {
                setPixel(x, y, Color.rgb((24 + x * 17) % 256, (48 + y * 23) % 256, (90 + x * 11 + y * 7) % 256))
            }
        }
        val ids = listOf(
            "mono", "warm", "pixelate", "cartoon", "bubble", "hearts", "heartbeat", "ice",
            "split2", "split3", "vfx_chromatic_split", "vfx_scan_glitch", "vfx_light_leak",
            "vfx_vignette", "vfx_edge_glow", WorkspaceEffectPresets.FX_1994,
            WorkspaceEffectPresets.FX_3D_GLASSES, WorkspaceEffectPresets.FX_ACID_BLOTTER,
            WorkspaceEffectPresets.FX_APP_WINDOW, WorkspaceEffectPresets.FX_AURA,
            WorkspaceEffectPresets.FX_BLURRED, WorkspaceEffectPresets.FX_CAMERA_SHAKE
        )
        ids.forEach { id ->
            val first = WorkspaceFilterThumbnailGenerator.applyPreset(source, id)
            val second = WorkspaceFilterThumbnailGenerator.applyPreset(source, id)
            assertEquals("$id is nondeterministic", first.getPixel(5, 3), second.getPixel(5, 3))
            assertTrue("$id silently produced identity", (0 until source.width * source.height).any { i ->
                first.getPixel(i % source.width, i / source.width) != source.getPixel(i % source.width, i / source.width)
            })
        }
    }

    @Test
    fun `hearts thumbnail renders the shader heart at its sample position`() {
        val source = Bitmap.createBitmap(88, 88, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(30, 30, 30))
        }
        val hearts = WorkspaceFilterThumbnailGenerator.applyPreset(source, "hearts")
        val heartCenter = hearts.getPixel(19, 63)

        assertTrue(Color.red(heartCenter) > Color.blue(heartCenter))
        assertNotEquals(source.getPixel(19, 63), heartCenter)
    }

    @Test
    fun `dash magnifier thumbnail renders the lens instead of identity`() {
        val source = Bitmap.createBitmap(88, 88, Bitmap.Config.ARGB_8888).apply {
            for (y in 0 until height) for (x in 0 until width) {
                setPixel(x, y, Color.rgb((30 + x * 2) % 256, (60 + y * 2) % 256, 120))
            }
        }
        val out = WorkspaceFilterThumbnailGenerator.applyPreset(source, "dash_magnifier", 1f)
        val again = WorkspaceFilterThumbnailGenerator.applyPreset(source, "dash_magnifier", 1f)
        assertEquals("dash magnifier is nondeterministic", out.getPixel(44, 44), again.getPixel(44, 44))
        assertTrue("dash magnifier thumbnail silently produced identity",
            (0 until source.width * source.height).any { i ->
                out.getPixel(i % source.width, i / source.width) !=
                    source.getPixel(i % source.width, i / source.width)
            })
    }

    @Test
    fun `studio featured and smart looks have deterministic non-identity thumbnails`() {
        val source = Bitmap.createBitmap(88, 88, Bitmap.Config.ARGB_8888).apply {
            for (y in 0 until height) for (x in 0 until width) {
                setPixel(x, y, Color.rgb((24 + x * 17) % 256, (48 + y * 23) % 256, (90 + x * 11 + y * 7) % 256))
            }
        }
        val studioIds = listOf(
            "studio_neon_glow", "studio_cinematic_film", "studio_soft_bokeh",
            "studio_cyberpunk_glow", "studio_smoke_fog", "studio_portrait_enhance",
            "studio_background_blur", "studio_dramatic_lighting", "dash_magnifier"
        )
        val outputs = studioIds.map { id ->
            val first = WorkspaceFilterThumbnailGenerator.applyPreset(source, id)
            val second = WorkspaceFilterThumbnailGenerator.applyPreset(source, id)
            assertEquals("$id is nondeterministic", first.getPixel(40, 30), second.getPixel(40, 30))
            assertTrue("$id silently produced identity",
                (0 until source.width * source.height).any { i ->
                    first.getPixel(i % source.width, i / source.width) !=
                        source.getPixel(i % source.width, i / source.width)
                })
            first.getPixel(40, 30)
        }
        assertTrue("Studio looks should not all look the same", outputs.toSet().size >= 5)
    }

    @Test
    fun `every stack catalog entry has a renderable thumbnail preview`() {
        val source = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply {
            for (y in 0 until height) for (x in 0 until width) {
                setPixel(x, y, Color.rgb(35 + x * 21, 48 + y * 19, 122 + (x + y) * 7))
            }
        }
        val catalogIds = com.apexstudio.app.domain.model.EffectStack.catalog.map { it.id }
        catalogIds.filter { it != "colour_adjust" }.forEach { id ->
            val first = WorkspaceFilterThumbnailGenerator.applyPreset(source, id)
            val second = WorkspaceFilterThumbnailGenerator.applyPreset(source, id)
            assertEquals("$id changed size", source.width, first.width)
            assertEquals("$id is nondeterministic", first.getPixel(3, 3), second.getPixel(3, 3))
        }
    }

    @Test
    fun `unknown effect preview is rejected instead of returning identity`() {
        val source = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        assertThrows(IllegalArgumentException::class.java) {
            WorkspaceFilterThumbnailGenerator.applyPreset(source, "unknown-effect")
        }
    }

    @Test
    fun `generate fallback thumbnails are not recycled with their base`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val result = WorkspaceFilterThumbnailGenerator.generate(
            context = context,
            source = null,
            presetIds = listOf("unknown-effect-id"),
        )
        assertEquals(1, result.size)
        val bitmap = result.values.first().asAndroidBitmap()
        assertFalse("Fallback thumbnail must stay usable after base is recycled", bitmap.isRecycled)
        bitmap.getPixel(0, 0)
        Unit
    }

}
