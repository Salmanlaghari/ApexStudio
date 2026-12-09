package com.apexstudio.app.data.tts

/** Pure validation of a TTS voiceover line. No Android dependencies. */
object TtsTextValidator {

    /**
     * Hard cap for one voiceover line. Well under the platform speech
     * input limit (~4000 chars) and keeps one utterance = one clip.
     */
    const val MAX_TEXT_LENGTH = 1000

    enum class InvalidReason { Empty, TooLong }

    sealed interface Result {
        data class Valid(val text: String) : Result
        data class Invalid(val reason: InvalidReason) : Result
    }

    fun validate(raw: String): Result {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return Result.Invalid(InvalidReason.Empty)
        if (trimmed.length > MAX_TEXT_LENGTH) return Result.Invalid(InvalidReason.TooLong)
        return Result.Valid(trimmed)
    }
}
