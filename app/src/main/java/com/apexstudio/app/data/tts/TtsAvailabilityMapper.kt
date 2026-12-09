package com.apexstudio.app.data.tts

/**
 * Pure mapping from android.speech.tts.TextToSpeech.isLanguageAvailable
 * result codes to the UI-facing [TtsAvailability]. Compares raw Int codes
 * (documented platform values) so the mapping is JVM-testable without
 * depending on Android stub constants:
 *  LANG_AVAILABLE = 0, LANG_COUNTRY_AVAILABLE = 1, LANG_VAR_AVAILABLE = 2,
 *  LANG_COUNTRY_VAR_AVAILABLE = 3, LANG_MISSING_DATA = -1,
 *  LANG_NOT_SUPPORTED = -2.
 */
object TtsAvailabilityMapper {
    fun map(rawCode: Int): TtsAvailability = when (rawCode) {
        0, 1, 2, 3 -> TtsAvailability.Available
        -1 -> TtsAvailability.MissingData
        -2 -> TtsAvailability.NotSupported
        else -> TtsAvailability.Unknown
    }
}
