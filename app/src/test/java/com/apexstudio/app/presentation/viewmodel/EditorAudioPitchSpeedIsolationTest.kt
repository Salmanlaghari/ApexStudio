package com.apexstudio.app.presentation.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Test

class EditorAudioPitchSpeedIsolationTest {

    @Test
    fun `changing pitch preserves active playback speed`() {
        val params = computePlaybackParametersWithPitch(currentSpeed = 2.0f, semitones = -12f)
        assertEquals(2.0f, params.speed, 0.0001f)
        assertEquals(0.5f, params.pitch, 0.0001f)

        val slowParams = computePlaybackParametersWithPitch(currentSpeed = 0.5f, semitones = 12f)
        assertEquals(0.5f, slowParams.speed, 0.0001f)
        assertEquals(2.0f, slowParams.pitch, 0.0001f)
    }

    @Test
    fun `invalid speed and extreme semitones are sanitized`() {
        val params = computePlaybackParametersWithPitch(currentSpeed = Float.NaN, semitones = 99f)
        assertEquals(1.0f, params.speed, 0.0001f)
        assertEquals(2.0f, params.pitch, 0.0001f)

        val zeroSpeed = computePlaybackParametersWithPitch(currentSpeed = 0f, semitones = -99f)
        assertEquals(1.0f, zeroSpeed.speed, 0.0001f)
        assertEquals(0.5f, zeroSpeed.pitch, 0.0001f)
    }
}
