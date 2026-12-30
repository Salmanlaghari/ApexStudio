package com.apexstudio.app.data.export

import com.apexstudio.app.data.audio.VoiceEffectsAudioProcessor
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.ProjectAudioEffects
import com.apexstudio.app.presentation.state.AudioStudioState
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.ExportSettings
import com.apexstudio.app.presentation.viewmodel.buildProjectExportConfig
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioEffectsExportParityTest {

    @Test
    fun `voiceEffectsProcessorOrNull returns null when all effects are off`() {
        assertNull(ExportEngine.voiceEffectsProcessorOrNull(ExportEngine.ExportConfig()))
        assertNull(
            ExportEngine.voiceEffectsProcessorOrNull(
                ExportEngine.ExportConfig(reverbEnabled = true, reverbPreset = 0)
            )
        )
    }

    @Test
    fun `voiceEffectsProcessorOrNull returns processor when EQ or voice effects enabled`() {
        val eqOnly = ExportEngine.voiceEffectsProcessorOrNull(ExportEngine.ExportConfig(lowEQ = 400))
        assertTrue(eqOnly is VoiceEffectsAudioProcessor)

        val reverbOnly = ExportEngine.voiceEffectsProcessorOrNull(
            ExportEngine.ExportConfig(reverbEnabled = true, reverbPreset = 3)
        )
        assertTrue(reverbOnly is VoiceEffectsAudioProcessor)

        val echoOnly = ExportEngine.voiceEffectsProcessorOrNull(
            ExportEngine.ExportConfig(echoEnabled = true)
        )
        assertTrue(echoOnly is VoiceEffectsAudioProcessor)

        val bassOnly = ExportEngine.voiceEffectsProcessorOrNull(
            ExportEngine.ExportConfig(bassBoostEnabled = true, bassBoostStrength = 650)
        )
        assertTrue(bassOnly is VoiceEffectsAudioProcessor)
    }

    @Test
    fun `buildProjectExportConfig forwards all EQ and voice effects`() {
        val audio = AudioStudioState(
            lowEQ = 300,
            midEQ = -250,
            highEQ = 500,
            pitchSemitones = -3f,
            reverbEnabled = true,
            reverbPreset = 4,
            echoEnabled = true,
            bassBoostEnabled = true,
            bassBoostStrength = 700,
        )
        val state = EditorState(project = Project(id = "p1", name = "Test", durationMs = 5_000L))
        val cfg = buildProjectExportConfig(state, audio, ExportSettings(), filterPreset = null)
        assertEquals(300.toShort(), cfg.lowEQ)
        assertEquals((-250).toShort(), cfg.midEQ)
        assertEquals(500.toShort(), cfg.highEQ)
        assertEquals(-3f, cfg.pitchSemitones, 0f)
        assertEquals(true, cfg.reverbEnabled)
        assertEquals(4.toShort(), cfg.reverbPreset)
        assertEquals(true, cfg.echoEnabled)
        assertEquals(true, cfg.bassBoostEnabled)
        assertEquals(700.toShort(), cfg.bassBoostStrength)
        assertNotNull(ExportEngine.voiceEffectsProcessorOrNull(cfg))
    }

    @Test
    fun `legacy project JSON without audioEffects deserializes cleanly to defaults`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacyJson = """{"id":"legacy","name":"Old","durationMs":3000}"""
        val decoded = json.decodeFromString(Project.serializer(), legacyJson)
        assertEquals(ProjectAudioEffects(), decoded.audioEffects)

        val modified = decoded.copy(
            audioEffects = ProjectAudioEffects(
                volume = 0.6f,
                lowEQ = 200,
                midEQ = -100,
                highEQ = 350,
                pitchSemitones = 4f,
                reverbEnabled = true,
                reverbPreset = 5,
                echoEnabled = true,
                bassBoostEnabled = true,
                bassBoostStrength = 600,
            )
        )
        val encoded = json.encodeToString(Project.serializer(), modified)
        val roundTripped = json.decodeFromString(Project.serializer(), encoded)
        assertEquals(modified.audioEffects, roundTripped.audioEffects)
    }
}
