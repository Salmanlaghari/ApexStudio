package com.apexstudio.app.data.audio

/**
 * One-tap voice-changer presets, CapCut-style.
 *
 * Each preset is a fixed, deterministic tuple over the existing
 * Phase E voice controls (pitch semitones, PresetReverb preset,
 * echo, bass boost) — no new DSP is introduced. Applying a preset
 * writes the same [com.apexstudio.app.presentation.state.AudioState]
 * fields the manual sliders/toggles write, so preview (AudioEngine /
 * ExoPlayer pitch) and export pick presets up unchanged, and any
 * manual adjustment afterwards simply diverges from the preset
 * ([findMatching] then returns null and no chip stays selected).
 *
 * ROBOT is an approximation: true robot voice needs a ring modulator,
 * which the current DSP chain does not have. A slight pitch drop into
 * a small-room reverb gives the familiar metallic colour without
 * pretending to be a ring modulator.
 */
enum class VoiceEffectPreset(
    val label: String,
    val pitchSemitones: Float,
    val reverbEnabled: Boolean,
    /** android.media.audiofx.PresetReverb.PRESET_* value (0 = NONE, 1 = SMALLROOM, 2 = MEDIUMROOM, 3 = LARGEROOM, 4 = MEDIUMHALL, 5 = LARGEHALL, 6 = PLATE). */
    val reverbPreset: Short,
    val echoEnabled: Boolean,
    val bassBoostEnabled: Boolean,
    val bassBoostStrength: Short
) {
    ORIGINAL("Original", 0f, false, 0, false, false, 0),
    CHIPMUNK("Chipmunk", 8f, false, 0, false, false, 0),
    DEEP("Deep", -6f, false, 0, false, true, 600),
    ROBOT("Robot", -2f, true, 1, false, false, 0),
    ECHO_HALL("Echo Hall", 0f, true, 5, true, false, 0),
    TELEPHONE("Telephone", 2f, true, 2, false, false, 0);

    companion object {
        /**
         * The preset whose tuple exactly matches the given control
         * values, or null when the user has hand-tuned the controls.
         * Pitch is compared with a small epsilon because the slider
         * emits floats.
         */
        fun findMatching(
            pitchSemitones: Float,
            reverbEnabled: Boolean,
            reverbPreset: Short,
            echoEnabled: Boolean,
            bassBoostEnabled: Boolean,
            bassBoostStrength: Short
        ): VoiceEffectPreset? = values().firstOrNull { preset ->
            kotlin.math.abs(preset.pitchSemitones - pitchSemitones) < 0.01f &&
                preset.reverbEnabled == reverbEnabled &&
                (!reverbEnabled || preset.reverbPreset == reverbPreset) &&
                preset.echoEnabled == echoEnabled &&
                preset.bassBoostEnabled == bassBoostEnabled &&
                (!bassBoostEnabled || preset.bassBoostStrength == bassBoostStrength)
        }
    }
}
