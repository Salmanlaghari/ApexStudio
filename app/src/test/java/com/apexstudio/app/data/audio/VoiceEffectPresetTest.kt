package com.apexstudio.app.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceEffectPresetTest {
    @Test
    fun `every preset matches its own tuple`() {
        VoiceEffectPreset.values().forEach { preset ->
            assertEquals(
                preset,
                VoiceEffectPreset.findMatching(
                    pitchSemitones = preset.pitchSemitones,
                    reverbEnabled = preset.reverbEnabled,
                    reverbPreset = preset.reverbPreset,
                    echoEnabled = preset.echoEnabled,
                    bassBoostEnabled = preset.bassBoostEnabled,
                    bassBoostStrength = preset.bassBoostStrength
                )
            )
        }
    }

    @Test
    fun `hand tuned values match no preset`() {
        assertNull(
            VoiceEffectPreset.findMatching(
                pitchSemitones = 3.5f,
                reverbEnabled = false,
                reverbPreset = 0,
                echoEnabled = false,
                bassBoostEnabled = false,
                bassBoostStrength = 0
            )
        )
    }

    @Test
    fun `stale reverb preset is ignored while reverb is off`() {
        // Disabling reverb leaves the last preset id in state; Original
        // must still match so its chip stays selected.
        assertEquals(
            VoiceEffectPreset.ORIGINAL,
            VoiceEffectPreset.findMatching(
                pitchSemitones = 0f,
                reverbEnabled = false,
                reverbPreset = 6,
                echoEnabled = false,
                bassBoostEnabled = false,
                bassBoostStrength = 0
            )
        )
    }

    @Test
    fun `preset values stay inside the engine ranges`() {
        VoiceEffectPreset.values().forEach { preset ->
            assertTrue(preset.pitchSemitones in -12f..12f)
            assertTrue(preset.reverbPreset in 0..6)
            assertTrue(preset.bassBoostStrength in 0..1000)
        }
    }
}
