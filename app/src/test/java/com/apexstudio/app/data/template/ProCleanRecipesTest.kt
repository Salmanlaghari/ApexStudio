package com.apexstudio.app.data.template

import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.StylisticEffectType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

/**
 * Pro Clean colour-combo pack (10 Dec 2026): every variant must
 * resolve through the shared ProjectVideoPresets.effect lookup (the
 * exact resolver preview + export use), carry a sane matrix, keep its
 * detail layer inside the shader's safe ranges, and apply/reset
 * without disturbing the rest of the clip's GPU config.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProCleanRecipesTest {

    /** Apply a recipe matrix to an RGB sample on the 0..255 scale. */
    private fun apply(id: String, r: Float, g: Float, b: Float): FloatArray {
        val m = ProjectVideoPresets.effect(id)!!.colorMatrix().array
        return floatArrayOf(
            m[0] * r + m[1] * g + m[2] * b + m[4],
            m[5] * r + m[6] * g + m[7] * b + m[9],
            m[10] * r + m[11] * g + m[12] * b + m[14],
        )
    }

    @Test
    fun `every variant resolves to a registered effect distinct from clean hd`() {
        val cleanHdIds = CleanHdRecipes.recipes.map { it.id }.toSet()
        ProCleanRecipes.recipes.forEach { recipe ->
            val effect = ProjectVideoPresets.effect(recipe.effectId)
            assertNotNull("recipe ${recipe.id} must resolve via ProjectVideoPresets.effect", effect)
            assertEquals(recipe.effectId, effect!!.id)
            assertFalse("Pro Clean must not reuse a Clean HD id", recipe.id in cleanHdIds)
            assertTrue(ProCleanRecipes.isProCleanEffect(recipe.effectId))
        }
        assertFalse(ProCleanRecipes.isProCleanEffect(CleanHdRecipes.NATURAL))
        assertFalse(ProCleanRecipes.isProCleanEffect(null))
        val ids = ProCleanRecipes.recipes.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(5, ids.size)
        assertTrue(ProCleanRecipes.byId(ProCleanRecipes.SHORTS)!!.label.contains("9:16"))
    }

    @Test
    fun `combo matrices are valid sane and non identity`() {
        val identity = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
        ProCleanRecipes.effects.forEach { effect ->
            val array = effect.colorMatrix().array
            assertEquals(20, array.size)
            assertTrue(array.all { it.isFinite() })
            assertTrue("recipe ${effect.id} must change the picture", !array.contentEquals(identity))
            // Alpha row must stay identity: recipes never touch alpha.
            assertEquals(1f, array[18], 0f)
            assertEquals(0f, array[19], 0f)
            // Gains stay in a pro-grade range (no channel inversion or
            // runaway amplification); offsets stay modest.
            listOf(0, 6, 12).forEach { diag ->
                assertTrue("${effect.id} gain $diag", array[diag] in 0.8f..1.45f)
            }
            listOf(4, 9, 14).forEach { offset ->
                assertTrue("${effect.id} offset $offset", abs(array[offset]) <= 40f)
            }
        }
    }

    @Test
    fun `blacks stay clean and whites are held below clip`() {
        ProCleanRecipes.recipes.forEach { recipe ->
            // Hazy near-black (25) is pulled down toward true black,
            // never lifted into milky grey.
            val black = apply(recipe.id, 25f, 25f, 25f)
            assertTrue("${recipe.id} black ${black.toList()}",
                black.all { it < 25f })
            // Near-white (245) must not blow far past 255: the held
            // white point compresses highlights (detail layer pulls
            // them down further on main-track clips).
            val white = apply(recipe.id, 245f, 245f, 245f)
            assertTrue("${recipe.id} white ${white.toList()}",
                white.all { it <= 262f })
        }
    }

    @Test
    fun `skin variant protects a skin tone better than vivid`() {
        // Typical skin sample: vivid pushes red hard; the interview
        // variant's red pull-back + gentle saturation must keep red
        // clearly lower while staying warm (R > G > B).
        val vividSkin = apply(ProCleanRecipes.VIVID, 200f, 150f, 120f)
        val skinSkin = apply(ProCleanRecipes.SKIN, 200f, 150f, 120f)
        assertTrue(skinSkin[0] < vividSkin[0] - 8f)
        assertTrue(skinSkin[0] > skinSkin[1] && skinSkin[1] > skinSkin[2])
        // Skin variant is also the gentlest detail layer.
        val skin = ProCleanRecipes.byId(ProCleanRecipes.SKIN)!!
        val vivid = ProCleanRecipes.byId(ProCleanRecipes.VIVID)!!
        assertTrue(skin.detail.vibrance < vivid.detail.vibrance)
        assertTrue(skin.detail.sharpness < vivid.detail.sharpness)
        assertTrue(skin.detail.highlights < vivid.detail.highlights)
    }

    @Test
    fun `low light lifts shadows most and is the only denoise variant`() {
        val low = ProCleanRecipes.byId(ProCleanRecipes.LOW_LIGHT)!!
        ProCleanRecipes.recipes.filter { it.id != ProCleanRecipes.LOW_LIGHT }.forEach {
            assertTrue(low.detail.shadows > it.detail.shadows)
            assertEquals(0f, it.detail.denoise, 0f)
        }
        assertTrue(low.detail.denoise > 0f)
        // Its matrix also keeps hazy blacks highest (lift, not crush).
        val lowBlack = apply(ProCleanRecipes.LOW_LIGHT, 25f, 25f, 25f)[1]
        val shortsBlack = apply(ProCleanRecipes.SHORTS, 25f, 25f, 25f)[1]
        assertTrue(lowBlack > shortsBlack + 8f)
    }

    @Test
    fun `detail layers stay inside shader safe ranges`() {
        ProCleanRecipes.recipes.forEach { recipe ->
            val d = recipe.detail
            assertTrue(recipe.id, d.shadows in 0f..0.2f)
            assertTrue(recipe.id, d.highlights in -0.15f..0f)
            assertTrue(recipe.id, d.vibrance in 0f..0.3f)
            assertTrue(recipe.id, d.clarity in 0f..0.25f)
            assertTrue(recipe.id, d.sharpness in 0f..0.25f)
            assertTrue(recipe.id, d.blacks in -0.1f..0.1f)
            assertTrue(recipe.id, d.whites in -0.1f..0.1f)
            assertTrue(recipe.id, d.denoise in 0f..0.25f)
        }
    }

    @Test
    fun `apply detail preserves other config and clear resets only detail`() {
        val base = GpuFilterConfig(
            filterPresetId = "some-lut",
            filterIntensity = 0.7f,
            stylisticEffect = StylisticEffectType.VIGNETTE,
            brightness = 0.05f,
        )
        val recipe = ProCleanRecipes.byId(ProCleanRecipes.VIVID)!!
        val applied = ProCleanRecipes.applyDetail(base, recipe)
        assertEquals("some-lut", applied.filterPresetId)
        assertEquals(0.7f, applied.filterIntensity, 0f)
        assertEquals(StylisticEffectType.VIGNETTE, applied.stylisticEffect)
        assertEquals(0.05f, applied.brightness, 0f)
        assertEquals(recipe.detail.shadows, applied.shadows, 0f)
        assertEquals(1f + recipe.detail.highlights, applied.highlights, 0f)
        assertEquals(recipe.detail.sharpness, applied.sharpness, 0f)
        assertTrue(ProCleanRecipes.detailMatches(applied, recipe))
        assertFalse(ProCleanRecipes.detailMatches(base, recipe))

        val cleared = ProCleanRecipes.clearDetail(applied)
        assertEquals(base, cleared)
        // Switching variants fully replaces the detail layer.
        val skin = ProCleanRecipes.byId(ProCleanRecipes.SKIN)!!
        val switched = ProCleanRecipes.applyDetail(applied, skin)
        assertTrue(ProCleanRecipes.detailMatches(switched, skin))
        assertFalse(ProCleanRecipes.detailMatches(switched, recipe))
    }
}
