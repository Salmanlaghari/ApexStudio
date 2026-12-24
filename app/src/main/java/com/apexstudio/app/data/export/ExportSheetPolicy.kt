package com.apexstudio.app.data.export

import kotlin.math.abs
import kotlin.math.floor

/** One resolution row in the export settings sheet. */
internal data class ExportResolutionChoice(
    val label: String,
    val canonical: String,
    val dimensions: String
)

/** Resolutions offered by the editor export sheet, low to high. */
internal val EXPORT_SHEET_RESOLUTIONS: List<ExportResolutionChoice> = listOf(
    ExportResolutionChoice("480p", "480P", "854 × 480"),
    ExportResolutionChoice("720p", "720P", "1280 × 720"),
    ExportResolutionChoice("1080p", "1080P", "1920 × 1080"),
    ExportResolutionChoice("2K", "1440P", "2560 × 1440"),
    ExportResolutionChoice("4K", "4K", "3840 × 2160")
)

/** Bitrate choices (Mbps) offered by the export sheet. */
internal val EXPORT_SHEET_BITRATES: List<Int> = listOf(5, 10, 20, 50, 100)

/** Frame rates always listed; the device encoder decides whether each one is selectable. */
internal val EXPORT_BASE_FRAME_RATES: List<Int> = listOf(24, 25, 30, 50, 60)

/** High frame rates shown only when the device encoder reports support. */
internal val EXPORT_HIGH_FRAME_RATES: List<Int> = listOf(90, 120)

/** Conservative resolutions allowed when the encoder probe could not run. */
internal val EXPORT_UNVERIFIED_RESOLUTIONS: Set<String> = setOf("480P", "720P", "1080P")

/** Encoder result for the exact aspect ratio requested by the sheet. */
internal data class EncoderCapabilitySnapshot(
    val verified: Boolean,
    val supportedResolutions: Set<String>,
    val supportedFpsByResolution: Map<String, Set<Int>>
)

internal data class ResolutionFallback(
    val effective: String?,
    val message: String?
)

internal fun sheetResolutionLabel(canonical: String): String =
    EXPORT_SHEET_RESOLUTIONS.firstOrNull { it.canonical == canonical }?.label ?: canonical

/** Resolutions the sheet may offer for this capability probe. Never invents 4K. */
internal fun sheetSupportedResolutions(capability: EncoderCapabilitySnapshot?): Set<String> = when {
    capability == null -> emptySet()
    !capability.verified -> EXPORT_UNVERIFIED_RESOLUTIONS
    else -> capability.supportedResolutions.filterTo(linkedSetOf()) { canonical ->
        EXPORT_SHEET_RESOLUTIONS.any { it.canonical == canonical }
    }
}

/**
 * Pick the nearest supported resolution when the requested one is not available.
 * Prefers a lower resolution so the device encoder is not asked for more pixels
 * than it reported; falls back to the next higher one only when nothing lower exists.
 */
internal fun nearestSupportedResolution(requested: String, supported: Set<String>): ResolutionFallback {
    val requestedChoice = EXPORT_SHEET_RESOLUTIONS.firstOrNull { it.canonical == requested }
    val requestedLabel = requestedChoice?.label ?: requested
    if (requested in supported) return ResolutionFallback(requested, null)
    val supportedChoices = EXPORT_SHEET_RESOLUTIONS.filter { it.canonical in supported }
    if (supportedChoices.isEmpty()) {
        return ResolutionFallback(
            effective = null,
            message = "$requestedLabel is not supported by this device video encoder, and no listed resolution could be verified. Export is unavailable."
        )
    }
    val requestedIndex = EXPORT_SHEET_RESOLUTIONS.indexOfFirst { it.canonical == requested }
    if (requestedIndex < 0) {
        // Stored value outside the sheet list (for example 8K): use the highest
        // verified sheet resolution instead of silently dropping to the lowest.
        val highest = supportedChoices.last()
        return ResolutionFallback(
            effective = highest.canonical,
            message = "$requestedLabel is not offered by the export sheet. Using ${highest.label} instead."
        )
    }
    val fallback = supportedChoices.minWithOrNull(
        compareBy<ExportResolutionChoice> { choice ->
            val index = EXPORT_SHEET_RESOLUTIONS.indexOfFirst { it.canonical == choice.canonical }
            if (requestedIndex >= 0 && index > requestedIndex) {
                // Prefer lower resolutions over higher ones at the same distance.
                abs(index - requestedIndex) * 2 + 1
            } else {
                abs(index - requestedIndex) * 2
            }
        }
    ) ?: supportedChoices.first()
    return ResolutionFallback(
        effective = fallback.canonical,
        message = "$requestedLabel is not supported by this device video encoder. Using ${fallback.label} instead."
    )
}

internal data class ExportFpsChoices(
    val base: List<Int>,
    val high: List<Int>,
    val unsupported: List<Int>
)

/** 90/120 fps are offered only when the encoder reported them for this resolution. */
internal fun exportFpsChoices(
    capability: EncoderCapabilitySnapshot?,
    canonicalResolution: String
): ExportFpsChoices {
    if (capability == null || !capability.verified) {
        return ExportFpsChoices(EXPORT_BASE_FRAME_RATES, emptyList(), emptyList())
    }
    val supported = capability.supportedFpsByResolution[canonicalResolution].orEmpty()
    return ExportFpsChoices(
        base = EXPORT_BASE_FRAME_RATES,
        high = EXPORT_HIGH_FRAME_RATES.filter { it in supported },
        unsupported = (EXPORT_BASE_FRAME_RATES + EXPORT_HIGH_FRAME_RATES).filter { it !in supported }
    )
}

internal fun isExportFpsSupported(
    capability: EncoderCapabilitySnapshot?,
    canonicalResolution: String,
    fps: Int
): Boolean {
    if (capability == null || !capability.verified) return fps in EXPORT_BASE_FRAME_RATES
    return fps in capability.supportedFpsByResolution[canonicalResolution].orEmpty()
}

/** Recommended bitrate (Mbps) for the selected resolution and frame rate. */
internal fun recommendedBitrateMbps(canonicalResolution: String, fps: Int): Int = when (canonicalResolution) {
    "480P" -> 5
    "720P" -> 10
    "1080P" -> if (fps > 60) 50 else if (fps >= 50) 20 else 10
    "1440P" -> 50
    "4K" -> 100
    else -> 20
}

/** Estimated size from real duration x bitrate: bits = seconds x Mbps, bytes = bits / 8. */
internal fun estimateExportFileSizeBytes(durationMs: Long, bitrateMbps: Int): Long? {
    if (durationMs <= 0L || bitrateMbps <= 0) return null
    val bytes = (durationMs.toDouble() / 1000.0) * (bitrateMbps.toDouble() * 1_000_000.0) / 8.0
    if (!bytes.isFinite() || bytes > Long.MAX_VALUE.toDouble()) return null
    return floor(bytes).toLong().coerceAtLeast(0L)
}

/** What the export does with frames above the source rate: repeat, or blend at 60 fps. */
internal fun exportFrameCadenceDisclosure(frameRate: Int, ultraSmooth: Boolean = false): String = when {
    ultraSmooth && frameRate == 60 ->
        "60 fps: extra frames are blended (frame blending, not optical flow)."
    else ->
        "$frameRate fps: frames repeat the previous frame where the source is slower. No interpolation or optical flow."
}

/** Watermark policy state for one export. ON by default. */
internal data class WatermarkState(val enabled: Boolean = true)

/**
 * Watermark is removed only when Android reports a completed share (RESULT_OK).
 * Cancelled or unconfirmed shares leave it ON. There is no local/fake unlock.
 */
internal fun watermarkAfterShareResult(current: WatermarkState, shareResultOk: Boolean): WatermarkState =
    if (shareResultOk) current.copy(enabled = false) else current

/** mm:ss clock used for elapsed export time and the remaining-time estimate. */
internal fun formatExportClock(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
}
