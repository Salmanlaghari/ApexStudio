package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay

/**
 * Right-to-left script support shared by the editor preview and the export
 * sprite renderer, so Urdu/Arabic captions keep the same direction and word
 * order on screen and in the exported video.
 */
object CaptionRtl {
    private val RTL_LANGUAGES = setOf(
        "ur", "ar", "fa", "he", "sd", "ps", "ug", "yi", "dv", "ckb"
    )

    private val RTL_RANGES = listOf(
        0x0590..0x05FF, // Hebrew
        0x0600..0x06FF, // Arabic (including Urdu)
        0x0750..0x077F, // Arabic Supplement
        0x08A0..0x08FF, // Arabic Extended-A
        0xFB1D..0xFDFF, // Arabic Presentation Forms-A
        0xFE70..0xFEFF, // Arabic Presentation Forms-B
    )

    /**
     * True when the BCP-47 language tag is written right-to-left (for example
     * "ur" or "ur-PK"). Romanised Latin-script tags such as "ur-Latn" (Roman
     * Urdu) explicitly return false so they render left-to-right.
     */
    fun isRtlLanguage(code: String?): Boolean {
        val tag = code?.trim()?.lowercase() ?: return false
        val parts = tag.split('-', '_')
        if (parts.any { it == "latn" }) return false
        val base = parts.firstOrNull() ?: return false
        return base in RTL_LANGUAGES
    }

    /** True when the text contains at least one right-to-left script character. */
    fun containsRtlScript(text: String): Boolean =
        text.any { ch -> RTL_RANGES.any { ch.code in it } }

    /** True when this overlay must render right-to-left in preview and export. */
    fun isRtl(overlay: TextOverlay): Boolean =
        isRtlLanguage(overlay.captionLanguage) || containsRtlScript(overlay.text)

    /** BCP-47 locale hint used by the Android Paint text shaper. */
    fun localeTag(overlay: TextOverlay): String {
        val code = overlay.captionLanguage?.trim()?.lowercase()
        return if (!code.isNullOrEmpty() && isRtlLanguage(code)) code else "ur"
    }
}
