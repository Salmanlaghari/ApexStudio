package com.apexstudio.app.data.tts

import android.content.Context

/**
 * Persists the user's chosen narrator voice character across videos and app
 * restarts so every Script-to-Video and TTS voiceover uses the same voice
 * unless the user explicitly switches it.
 */
object NarratorVoicePrefs {
    private const val PREFS_NAME = "apex_narrator_voice"
    private const val KEY_VOICE_ID = "default_narrator_voice_id"

    fun getSavedVoiceId(context: Context): String? =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_VOICE_ID, null)
            ?.takeIf { it.isNotBlank() }

    fun saveVoiceId(context: Context, voiceId: String) {
        val trimmed = voiceId.trim()
        if (trimmed.isEmpty()) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_VOICE_ID, trimmed)
            .apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_VOICE_ID)
            .apply()
    }
}
