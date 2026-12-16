package com.apexstudio.app.data.effect

import com.apexstudio.app.data.export.FramePngExporter
import com.apexstudio.app.domain.model.EffectStack
import com.apexstudio.app.domain.model.WorkspaceEffect
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import com.apexstudio.app.domain.model.hasValidParameters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.CRC32

/** Studio pages (promo screenshots made real): every named look must be a
 * real stackable effect with its own shader branch, and the manual
 * Bloom/Grain/Temperature adjustments must validate. */
class StudioEffectsTest {

    private val studioIds = listOf(
        WorkspaceEffectPresets.NEON_GLOW to "Neon Glow",
        WorkspaceEffectPresets.CINEMATIC_FILM to "Cinematic Film",
        WorkspaceEffectPresets.SOFT_BOKEH to "Soft Bokeh",
        WorkspaceEffectPresets.CYBERPUNK_GLOW to "Cyberpunk Glow",
        WorkspaceEffectPresets.SMOKE_FOG to "Smoke & Fog",
        WorkspaceEffectPresets.PORTRAIT_ENHANCE to "Portrait Enhance",
        WorkspaceEffectPresets.BACKGROUND_BLUR to "Background Blur",
        WorkspaceEffectPresets.DRAMATIC_LIGHTING to "Dramatic Lighting",
        WorkspaceEffectPresets.CINEMATIC_NOIR to "Cinematic Noir",
        WorkspaceEffectPresets.RETRO_35MM to "Retro 35mm",
        WorkspaceEffectPresets.DREAMY_GLOW to "Dreamy Glow",
        WorkspaceEffectPresets.COOL_BLUE to "Cool Blue"
    )

    @Test
    fun everyStudioLookIsRealStackableAndHasShaderBranch() {
        val shader = WorkspaceEffectGlEffect.fragmentShaderSource()
        studioIds.forEachIndexed { index, (id, label) ->
            assertEquals(label, WorkspaceEffectPresets.label(id))
            assertTrue("$id must be renderable", id in WorkspaceEffectPresets.all)
            assertEquals(29 + index, WorkspaceEffectGlEffect.kindFor(id))
            assertTrue("shader branch missing for $id", shader.contains("uKind < ${29 + index}.5"))
            assertTrue(
                "$id must appear in the stack catalog",
                EffectStack.catalog.any { it.id == id }
            )
        }
        // Natural / Vivid are recipe looks (kind 22) in the filter catalog.
        listOf("filter_natural_look" to "Natural", "filter_vivid_look" to "Vivid")
            .forEach { (id, label) ->
                assertEquals(label, WorkspaceEffectPresets.label(id))
                assertEquals(22, WorkspaceEffectGlEffect.kindFor(id))
                assertTrue(EffectStack.catalog.any { it.id == id })
            }
        listOf("uniform float uBloom", "uniform float uGrain", "uniform float uTemperature")
            .forEach { assertTrue("Missing $it", shader.contains(it)) }
    }

    @Test
    fun studioAdjustmentsValidateAndDefaultToLegacy() {
        val legacy = WorkspaceEffect(WorkspaceEffectPresets.NEON_GLOW, 0L, 1_000L)
        assertEquals(0f, legacy.bloom, 0f)
        assertEquals(0f, legacy.grain, 0f)
        assertEquals(0f, legacy.temperature, 0f)
        assertTrue(legacy.hasValidParameters(1_000L))
        val tuned = legacy.copy(bloom = 0.35f, grain = 0.18f, temperature = 0.24f)
        assertTrue(tuned.hasValidParameters(1_000L))
        assertFalse(tuned.copy(bloom = 1.5f).hasValidParameters())
        assertFalse(tuned.copy(grain = Float.NaN).hasValidParameters())
        assertFalse(tuned.copy(temperature = -2f).hasValidParameters())
    }

    @Test
    fun pngMetadataChunksAreWellFormed() {
        // Minimal PNG: signature + IHDR chunk + IEND chunk.
        fun chunk(type: String, data: ByteArray): ByteArray {
            val typeBytes = type.toByteArray(Charsets.US_ASCII)
            val crc = CRC32(); crc.update(typeBytes); crc.update(data)
            val out = java.io.ByteArrayOutputStream()
            out.write(byteArrayOf(
                (data.size ushr 24).toByte(), (data.size ushr 16).toByte(),
                (data.size ushr 8).toByte(), data.size.toByte()
            ))
            out.write(typeBytes); out.write(data)
            val value = crc.value.toInt()
            out.write(byteArrayOf(
                (value ushr 24).toByte(), (value ushr 16).toByte(),
                (value ushr 8).toByte(), value.toByte()
            ))
            return out.toByteArray()
        }
        val signature = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)
        val png = signature + chunk("IHDR", ByteArray(13)) + chunk("IEND", ByteArray(0))
        val withMeta = FramePngExporter.insertTextChunks(
            png, listOf("Title" to "Test", "Software" to "ApexStudio")
        )
        val text = String(withMeta, Charsets.ISO_8859_1)
        assertTrue(text.contains("tEXt"))
        assertTrue(text.contains("Title\u0000Test"))
        assertTrue(text.contains("Software\u0000ApexStudio"))
        // Original chunks survive, metadata sits before IEND.
        assertTrue(text.indexOf("tEXt") < text.indexOf("IEND"))
        assertTrue(withMeta.size > png.size)
    }
}
