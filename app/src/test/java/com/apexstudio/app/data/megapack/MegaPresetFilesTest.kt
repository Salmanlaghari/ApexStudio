package com.apexstudio.app.data.megapack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MegaPresetFilesTest {

    @Test
    fun decodeAcceptsOwnExport() {
        val text = MegaPresetIO.encode(MegaPack.presets.take(4))
        val r = MegaPresetIO.decode(text)
        assertTrue(r is MegaPresetIO.DecodeResult.Ok)
        val ok = r as MegaPresetIO.DecodeResult.Ok
        assertEquals(4, ok.presets.size)
        assertTrue(ok.presets.all { it.isUserImported })
    }

    @Test
    fun decodeRejectsGarbage() {
        assertTrue(MegaPresetIO.decode("not json at all") is MegaPresetIO.DecodeResult.Error)
        assertTrue(MegaPresetIO.decode("") is MegaPresetIO.DecodeResult.Error)
        assertTrue(MegaPresetIO.decode("{}") is MegaPresetIO.DecodeResult.Error)
    }

    @Test
    fun decodeRejectsForeignFormat() {
        val text = """{"format":"something-else","version":1,"presets":[]}"""
        assertTrue(MegaPresetIO.decode(text) is MegaPresetIO.DecodeResult.Error)
    }

    @Test
    fun decodeRejectsNewerVersion() {
        val text = """{"format":"apexpreset","version":99,"presets":[{"id":"x","name":"X","category":"SHAKES","keyframes":[{"timeMs":0}]}]}"""
        val r = MegaPresetIO.decode(text)
        assertTrue(r is MegaPresetIO.DecodeResult.Error)
    }

    @Test
    fun decodeDropsPayloadLessPresets() {
        val text = """{"format":"apexpreset","version":1,"presets":[{"id":"empty","name":"Empty","category":"CCS"}]}"""
        assertTrue(MegaPresetIO.decode(text) is MegaPresetIO.DecodeResult.Error)
    }

    @Test
    fun decodeRejectsMissingEnvelopeFields() {
        val body = """{"version":1,"presets":[{"id":"x","name":"X","category":"SHAKES","keyframes":[{"timeMs":0}]}]}"""
        assertTrue(MegaPresetIO.decode(body) is MegaPresetIO.DecodeResult.Error)
        val noVersion = """{"format":"apexpreset","presets":[{"id":"x","name":"X","category":"SHAKES","keyframes":[{"timeMs":0}]}]}"""
        assertTrue(MegaPresetIO.decode(noVersion) is MegaPresetIO.DecodeResult.Error)
        val zeroVersion = """{"format":"apexpreset","version":0,"presets":[{"id":"x","name":"X","category":"SHAKES","keyframes":[{"timeMs":0}]}]}"""
        assertTrue(MegaPresetIO.decode(zeroVersion) is MegaPresetIO.DecodeResult.Error)
    }

    @Test
    fun decodeDedupesDuplicateIds() {
        val one = """{"id":"dup","name":"One","category":"SHAKES","keyframes":[{"timeMs":0}]}"""
        val text = """{"format":"apexpreset","version":1,"presets":[$one,$one]}"""
        val r = MegaPresetIO.decode(text)
        assertTrue(r is MegaPresetIO.DecodeResult.Ok)
        assertEquals(1, (r as MegaPresetIO.DecodeResult.Ok).presets.size)
    }

    @Test
    fun decodeAcceptsFilterAnimationOnlyPreset() {
        val text = """{"format":"apexpreset","version":1,"presets":[{"id":"anim_only","name":"Anim","category":"EFFECTS","filterAnimationId":"pulse"}]}"""
        val r = MegaPresetIO.decode(text)
        assertTrue(r is MegaPresetIO.DecodeResult.Ok)
        val blankFx = """{"format":"apexpreset","version":1,"presets":[{"id":"blank","name":"Blank","category":"EFFECTS","fxId":""}]}"""
        assertTrue(MegaPresetIO.decode(blankFx) is MegaPresetIO.DecodeResult.Error)
    }

    @Test
    fun mergedKeepsShippedFirstAndSkipsClashes() {
        val clash = MegaPack.presets.first().copy(name = "Impostor")
        val fresh = MegaPreset(id = "user_one", name = "Mine", category = MegaCategory.EFFECTS, fxId = "bloom")
        val merged = UserPresetRepository.merged(listOf(clash, fresh))
        assertEquals(MegaPack.presets.size + 1, merged.size)
        assertEquals(MegaPack.presets.first().name, merged.first { it.id == clash.id }.name)
        assertTrue(merged.any { it.id == "user_one" })
    }
}
