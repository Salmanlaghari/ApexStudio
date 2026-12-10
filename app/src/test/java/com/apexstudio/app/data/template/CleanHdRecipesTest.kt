package com.apexstudio.app.data.template

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Clean HD recipes (10 Dec 2026): every recipe must resolve through
 * the shared ProjectVideoPresets.effect lookup (the exact resolver
 * preview + export use), carry a valid 20-value matrix, and include
 * the 9:16 Shorts variant.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CleanHdRecipesTest {

    @Test
    fun `every recipe resolves to a registered effect`() {
        CleanHdRecipes.recipes.forEach { recipe ->
            val effect = ProjectVideoPresets.effect(recipe.effectId)
            assertNotNull("recipe ${recipe.id} must resolve via ProjectVideoPresets.effect", effect)
            assertEquals(recipe.effectId, effect!!.id)
        }
    }

    @Test
    fun `recipe ids are unique and include a shorts variant`() {
        val ids = CleanHdRecipes.recipes.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.contains(CleanHdRecipes.SHORTS))
        assertTrue(CleanHdRecipes.byId(CleanHdRecipes.SHORTS)!!.label.contains("9:16"))
    }

    @Test
    fun `recipe matrices are valid and non identity`() {
        val identity = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
        CleanHdRecipes.effects.forEach { effect ->
            val array = effect.colorMatrix().array
            assertEquals(20, array.size)
            assertTrue(array.all { it.isFinite() })
            assertTrue("recipe ${effect.id} must change the picture", !array.contentEquals(identity))
            // Alpha row must stay identity: recipes never touch alpha.
            assertEquals(1f, array[18], 0f)
            assertEquals(0f, array[19], 0f)
        }
    }

    @Test
    fun `soft recipe is warmer than natural`() {
        fun redOffset(id: String) = ProjectVideoPresets.effect(id)!!.colorMatrix().array[4]
        assertTrue(redOffset(CleanHdRecipes.SOFT) > redOffset(CleanHdRecipes.NATURAL))
    }
}
