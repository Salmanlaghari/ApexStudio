package com.apexstudio.app.data.export

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import android.view.Display
import androidx.media3.common.MimeTypes
import com.apexstudio.app.data.effect.AspectCropTransformation
import com.apexstudio.app.domain.model.ExportResolution
import com.apexstudio.app.domain.model.HdrOutputMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

internal const val DOLBY_VISION_MIME = "video/dolby-vision"
internal const val HEVC_MIME = "video/hevc"
internal const val AVC_MIME = "video/avc"

// Standard Android MediaCodecInfo.CodecProfileLevel / MediaFormat integer constants
// kept explicit so pure JVM unit tests never depend on Android stub classes.
internal object DvConstants {
    const val DV_PROFILE_DVAV_PER = 0x01  // Profile 0
    const val DV_PROFILE_DVAV_PEN = 0x02  // Profile 1
    const val DV_PROFILE_DVHE_DER = 0x04  // Profile 2
    const val DV_PROFILE_DVHE_DEN = 0x08  // Profile 3
    const val DV_PROFILE_DVHE_DTR = 0x10  // Profile 4
    const val DV_PROFILE_DVHE_STN = 0x20  // Profile 5
    const val DV_PROFILE_DVHE_DTH = 0x40  // Profile 6
    const val DV_PROFILE_DVHE_DTB = 0x80  // Profile 7
    const val DV_PROFILE_DVHE_ST = 0x100  // Profile 8 (8.1/8.4)
    const val DV_PROFILE_DVAV_SE = 0x200  // Profile 9

    const val HEVC_PROFILE_MAIN_10 = 0x02
    const val HEVC_PROFILE_MAIN_10_HDR10 = 0x1000
    const val HEVC_PROFILE_MAIN_10_HDR10_PLUS = 0x2000

    const val COLOR_FORMAT_SURFACE = 0x7F000789
    const val COLOR_FORMAT_YUV_P010 = 0x36 // MediaCodecInfo.CodecCapabilities.COLOR_FormatYUVP010 (API 33)

    const val COLOR_STANDARD_BT709 = 1
    const val COLOR_STANDARD_BT2020 = 6
    const val COLOR_TRANSFER_SDR_VIDEO = 3
    const val COLOR_TRANSFER_ST2084 = 6 // PQ
    const val COLOR_TRANSFER_HLG = 7
    const val COLOR_RANGE_LIMITED = 2

    const val DISPLAY_HDR_TYPE_DOLBY_VISION = 1
    const val DISPLAY_HDR_TYPE_HDR10 = 2
    const val DISPLAY_HDR_TYPE_HLG = 3
    const val DISPLAY_HDR_TYPE_HDR10_PLUS = 4

    /** Priority order: Profile 8 (cross-compatible HDR10 base layer), Profile 5, Profile 9, then others. */
    val PREFERRED_DV_PROFILES = listOf(
        DV_PROFILE_DVHE_ST,
        DV_PROFILE_DVHE_STN,
        DV_PROFILE_DVAV_SE,
        DV_PROFILE_DVHE_DTB,
        DV_PROFILE_DVHE_DTH,
        DV_PROFILE_DVHE_DTR,
        DV_PROFILE_DVHE_DEN,
        DV_PROFILE_DVHE_DER,
        DV_PROFILE_DVAV_PEN,
        DV_PROFILE_DVAV_PER
    )
}

internal fun dolbyVisionProfileLabel(profile: Int?): String = when (profile) {
    DvConstants.DV_PROFILE_DVHE_ST -> "Profile 8 (dvhe.08)"
    DvConstants.DV_PROFILE_DVHE_STN -> "Profile 5 (dvhe.05)"
    DvConstants.DV_PROFILE_DVAV_SE -> "Profile 9 (dvav.09)"
    DvConstants.DV_PROFILE_DVHE_DTB -> "Profile 7 (dvhe.07)"
    DvConstants.DV_PROFILE_DVHE_DTH -> "Profile 6 (dvhe.06)"
    DvConstants.DV_PROFILE_DVHE_DTR -> "Profile 4 (dvhe.04)"
    DvConstants.DV_PROFILE_DVHE_DEN -> "Profile 3 (dvhe.03)"
    DvConstants.DV_PROFILE_DVHE_DER -> "Profile 2 (dvhe.02)"
    DvConstants.DV_PROFILE_DVAV_PEN -> "Profile 1 (dvav.01)"
    DvConstants.DV_PROFILE_DVAV_PER -> "Profile 0 (dvav.00)"
    null -> "Unknown profile"
    else -> "Profile 0x${profile.toString(16).uppercase(Locale.US)}"
}

/** Snapshot of one MediaCodec encoder queried from [MediaCodecList]. */
internal data class HdrEncoderCandidate(
    val mimeType: String,
    val codecName: String,
    val hardwareAccelerated: Boolean,
    val profiles: Set<Int>,
    val colorFormats: Set<Int>,
    val supportsSizeAndRate: Boolean,
    val bitrateMin: Int,
    val bitrateMax: Int
) {
    val supportsTenBitPipeline: Boolean
        get() = colorFormats.isEmpty() ||
            DvConstants.COLOR_FORMAT_YUV_P010 in colorFormats ||
            DvConstants.COLOR_FORMAT_SURFACE in colorFormats
}

/** Real HDR capabilities reported by the device's default display. */
internal data class DisplayHdrSnapshot(
    val isHdrDisplay: Boolean = false,
    val supportedTypes: Set<Int> = emptySet()
) {
    val supportsDolbyVision: Boolean
        get() = isHdrDisplay && DvConstants.DISPLAY_HDR_TYPE_DOLBY_VISION in supportedTypes
    val supportsHdr10: Boolean
        get() = isHdrDisplay && (
            DvConstants.DISPLAY_HDR_TYPE_HDR10 in supportedTypes ||
                DvConstants.DISPLAY_HDR_TYPE_HDR10_PLUS in supportedTypes
            )
    val supportsHlg: Boolean
        get() = isHdrDisplay && DvConstants.DISPLAY_HDR_TYPE_HLG in supportedTypes

    fun describeDisplay(): String = when {
        supportsDolbyVision -> "Dolby Vision HDR display"
        supportsHdr10 -> "HDR10 display (no Dolby Vision)"
        supportsHlg -> "HLG display (no Dolby Vision / HDR10)"
        else -> "SDR display (HDR tone-mapped on preview)"
    }
}

internal data class HdrCapabilityRequest(
    val resolution: String,
    val aspectRatio: String,
    val fps: Int,
    val bitrateBps: Int
)

internal fun hdrCapabilityRequestForSettings(
    resolution: String,
    aspectRatio: String,
    fps: Int,
    quality: String,
    bitrateMbps: Int
): HdrCapabilityRequest {
    val canonical = ExportResolution.canonical(resolution)
    val config = ExportEngine.ExportConfig(
        resolution = canonical,
        fps = fps,
        quality = quality,
        aspectRatio = aspectRatio,
        bitrateMbps = bitrateMbps
    )
    return HdrCapabilityRequest(canonical, aspectRatio, fps, exportTargetBitrate(config))
}

internal sealed interface DolbyVisionAvailability {
    data object Checking : DolbyVisionAvailability
    data class Supported(
        val plan: ExportVideoEncoderPlan,
        val profile: Int,
        val hardwareAccelerated: Boolean,
        val colorStandard: Int = DvConstants.COLOR_STANDARD_BT2020,
        val colorTransfer: Int = DvConstants.COLOR_TRANSFER_ST2084,
        val colorRange: Int = DvConstants.COLOR_RANGE_LIMITED
    ) : DolbyVisionAvailability {
        val profileLabel: String get() = dolbyVisionProfileLabel(profile)
    }
    data class Unsupported(val reason: String) : DolbyVisionAvailability
}

internal data class HdrExportCapabilitySnapshot(
    val dolbyVision: DolbyVisionAvailability,
    val hdr10Encoder: ExportVideoEncoderPlan? = null,
    val hdr10Reason: String? = null,
    val hlgEncoder: ExportVideoEncoderPlan? = null,
    val hlgReason: String? = null,
    val displayHdr: DisplayHdrSnapshot = DisplayHdrSnapshot()
) {
    /** Honest fallback options sorted highest-to-lowest among truly supported modes. */
    val availableFallbacks: List<HdrOutputMode>
        get() = buildList {
            if (hdr10Encoder != null) add(HdrOutputMode.HDR10)
            if (hlgEncoder != null) add(HdrOutputMode.HLG)
            add(HdrOutputMode.SDR)
        }

    fun isModeSupported(mode: HdrOutputMode): Boolean = when (mode) {
        HdrOutputMode.SDR -> true
        HdrOutputMode.HLG -> hlgEncoder != null
        HdrOutputMode.HDR10 -> hdr10Encoder != null
        HdrOutputMode.DOLBY_VISION -> dolbyVision is DolbyVisionAvailability.Supported
    }

    fun planFor(mode: HdrOutputMode): ExportVideoEncoderPlan? = when (mode) {
        HdrOutputMode.SDR -> null
        HdrOutputMode.HLG -> hlgEncoder
        HdrOutputMode.HDR10 -> hdr10Encoder
        HdrOutputMode.DOLBY_VISION -> (dolbyVision as? DolbyVisionAvailability.Supported)?.plan
    }
}

/** Truthful metadata read back from the actual encoded MP4 file (never from UI toggles). */
data class ActualExportSummary(
    val formatMode: HdrOutputMode,
    val formatLabel: String,
    val mimeType: String,
    val profile: Int?,
    val width: Int,
    val height: Int,
    val fps: Int?,
    val bitrateBps: Long?,
    val colorStandard: Int?,
    val colorTransfer: Int?,
    val matchedRequestedMode: Boolean = true
) {
    fun formattedSummary(): String = buildList {
        add(formatLabel)
        if (width > 0 && height > 0) add("${width}×${height}")
        if (fps != null && fps > 0) add("$fps fps")
        if (bitrateBps != null && bitrateBps > 0L) {
            val mbps = bitrateBps / 1_000_000.0
            add(String.format(Locale.US, "%.1f Mbps", mbps))
        }
    }.joinToString(" · ")
}

/**
 * Pure policy evaluating whether a real Dolby Vision encoder supports [request].
 * Never falls back silently and never accepts HEVC/HDR10 as Dolby Vision.
 */
internal fun evaluateDolbyVisionCapability(
    request: HdrCapabilityRequest,
    candidates: List<HdrEncoderCandidate>,
    isPhotoExport: Boolean = false
): DolbyVisionAvailability {
    if (isPhotoExport) {
        return DolbyVisionAvailability.Unsupported(
            "Dolby Vision video encoding is unavailable for still-photo export. Choose SDR."
        )
    }
    if (request.fps !in 24..120 || request.bitrateBps <= 0) {
        return DolbyVisionAvailability.Unsupported(
            "Choose a valid frame rate (24–120 fps) and bitrate before checking Dolby Vision support."
        )
    }
    val (width, height) = AspectCropTransformation.targetSizeFor(request.resolution, request.aspectRatio)
    val dvCandidates = candidates.filter {
        it.mimeType.equals(DOLBY_VISION_MIME, ignoreCase = true)
    }
    if (dvCandidates.isEmpty()) {
        return DolbyVisionAvailability.Unsupported(
            "This device has no video/dolby-vision encoder. Dolby Vision is unavailable."
        )
    }
    val withSupportedProfile = dvCandidates.filter { candidate ->
        candidate.profiles.any { it in DvConstants.PREFERRED_DV_PROFILES }
    }
    if (withSupportedProfile.isEmpty()) {
        return DolbyVisionAvailability.Unsupported(
            "Device exposes video/dolby-vision, but no supported Dolby Vision encoder profile was reported."
        )
    }
    val withTenBit = withSupportedProfile.filter { it.supportsTenBitPipeline }
    if (withTenBit.isEmpty()) {
        return DolbyVisionAvailability.Unsupported(
            "Dolby Vision encoder does not expose a 10-bit surface or P010 input pipeline."
        )
    }
    val matchingSizeAndRate = withTenBit.filter { it.supportsSizeAndRate }
    if (matchingSizeAndRate.isEmpty()) {
        return DolbyVisionAvailability.Unsupported(
            "No Dolby Vision encoder supports ${width}×${height} at ${request.fps} fps. Choose a lower resolution or frame rate."
        )
    }
    val matchingBitrate = matchingSizeAndRate.filter {
        request.bitrateBps in it.bitrateMin..it.bitrateMax
    }
    if (matchingBitrate.isEmpty()) {
        val sample = matchingSizeAndRate.first()
        val minMbps = (sample.bitrateMin / 1_000_000).coerceAtLeast(1)
        val maxMbps = (sample.bitrateMax / 1_000_000).coerceAtLeast(minMbps)
        val reqMbps = request.bitrateBps / 1_000_000
        return DolbyVisionAvailability.Unsupported(
            "Requested ${reqMbps} Mbps is outside the Dolby Vision encoder range (${minMbps}–${maxMbps} Mbps). Adjust bitrate or switch to SDR/HDR10."
        )
    }
    // Prefer hardware-accelerated encoders, then preferred Dolby Vision profiles (Profile 8 first).
    val chosen = matchingBitrate.sortedWith(
        compareBy<HdrEncoderCandidate> { if (it.hardwareAccelerated) 0 else 1 }
            .thenBy { candidate ->
                DvConstants.PREFERRED_DV_PROFILES.indexOfFirst { it in candidate.profiles }
                    .let { if (it >= 0) it else Int.MAX_VALUE }
            }
    ).first()
    val chosenProfile = DvConstants.PREFERRED_DV_PROFILES.first { it in chosen.profiles }
    return DolbyVisionAvailability.Supported(
        plan = ExportVideoEncoderPlan(DOLBY_VISION_MIME, chosen.codecName),
        profile = chosenProfile,
        hardwareAccelerated = chosen.hardwareAccelerated
    )
}

/** Pure policy evaluating genuine Dolby Vision, HDR10, and HLG encoder support. */
internal fun evaluateHdrExportCapabilities(
    request: HdrCapabilityRequest,
    candidates: List<HdrEncoderCandidate>,
    displayHdr: DisplayHdrSnapshot,
    isPhotoExport: Boolean = false
): HdrExportCapabilitySnapshot {
    val dv = evaluateDolbyVisionCapability(request, candidates, isPhotoExport)
    val hevcTenBitCandidates = candidates.filter {
        it.mimeType.equals(HEVC_MIME, ignoreCase = true) &&
            it.supportsTenBitPipeline &&
            it.supportsSizeAndRate &&
            request.bitrateBps in it.bitrateMin..it.bitrateMax
    }
    val hdr10Candidate = if (isPhotoExport) null else hevcTenBitCandidates
        .filter {
            DvConstants.HEVC_PROFILE_MAIN_10_HDR10 in it.profiles ||
                DvConstants.HEVC_PROFILE_MAIN_10_HDR10_PLUS in it.profiles
        }
        .sortedBy { if (it.hardwareAccelerated) 0 else 1 }
        .firstOrNull()
    val hlgCandidate = if (isPhotoExport) null else hevcTenBitCandidates
        .filter { DvConstants.HEVC_PROFILE_MAIN_10 in it.profiles }
        .sortedBy { if (it.hardwareAccelerated) 0 else 1 }
        .firstOrNull()
    return HdrExportCapabilitySnapshot(
        dolbyVision = dv,
        hdr10Encoder = hdr10Candidate?.let { ExportVideoEncoderPlan(HEVC_MIME, it.codecName) },
        hdr10Reason = if (hdr10Candidate == null) {
            "No HEVC 10-bit HDR10 encoder supports these settings on this device."
        } else null,
        hlgEncoder = hlgCandidate?.let { ExportVideoEncoderPlan(HEVC_MIME, it.codecName) },
        hlgReason = if (hlgCandidate == null) {
            "No HEVC 10-bit HLG encoder supports these settings on this device."
        } else null,
        displayHdr = displayHdr
    )
}

/** Returns the best genuinely supported fallback when Dolby Vision is unavailable (never Dolby Vision itself). */
internal fun selectHonestHdrFallback(snapshot: HdrExportCapabilitySnapshot): HdrOutputMode = when {
    snapshot.hdr10Encoder != null -> HdrOutputMode.HDR10
    snapshot.hlgEncoder != null -> HdrOutputMode.HLG
    else -> HdrOutputMode.SDR
}

/** Honest preview-vs-export notice comparing display capability against the chosen export format. */
internal fun previewVsExportHdrNotice(
    targetMode: HdrOutputMode,
    displayHdr: DisplayHdrSnapshot,
    dvAvailability: DolbyVisionAvailability? = null
): String? = when (targetMode) {
    HdrOutputMode.SDR -> null
    HdrOutputMode.DOLBY_VISION -> {
        val profileText = (dvAvailability as? DolbyVisionAvailability.Supported)
            ?.let { " (${it.profileLabel}, 10-bit BT.2020 PQ)" }
            ?: " (10-bit BT.2020 PQ)"
        if (displayHdr.supportsDolbyVision) {
            "Preview & export: Dolby Vision$profileText on this Dolby Vision display."
        } else {
            "Preview is shown as ${displayHdr.describeDisplay()} — exported file will be Dolby Vision$profileText."
        }
    }
    HdrOutputMode.HDR10 -> {
        if (displayHdr.supportsHdr10 || displayHdr.supportsDolbyVision) {
            "Preview & export: HDR10 (10-bit BT.2020 PQ) on this HDR display."
        } else {
            "Preview is tone-mapped for your ${displayHdr.describeDisplay()} — exported file will be HDR10 (10-bit BT.2020 PQ)."
        }
    }
    HdrOutputMode.HLG -> {
        if (displayHdr.supportsHlg || displayHdr.supportsHdr10 || displayHdr.supportsDolbyVision) {
            "Preview & export: HLG (10-bit BT.2020 HLG) on this HDR display."
        } else {
            "Preview is tone-mapped for your ${displayHdr.describeDisplay()} — exported file will be HLG (10-bit BT.2020 HLG)."
        }
    }
}

/**
 * Classifies the **actual** written video track strictly from container/track metadata.
 * NEVER reports Dolby Vision unless the track MIME is genuinely `video/dolby-vision`.
 */
internal fun classifyActualVideoHdrFormat(
    mimeType: String,
    profile: Int?,
    colorStandard: Int?,
    colorTransfer: Int?
): Pair<HdrOutputMode, String> = when {
    mimeType.equals(DOLBY_VISION_MIME, ignoreCase = true) ->
        HdrOutputMode.DOLBY_VISION to "Dolby Vision ${dolbyVisionProfileLabel(profile)}"
    mimeType.equals(HEVC_MIME, ignoreCase = true) &&
        colorStandard == DvConstants.COLOR_STANDARD_BT2020 &&
        colorTransfer == DvConstants.COLOR_TRANSFER_ST2084 ->
        HdrOutputMode.HDR10 to "HDR10 (HEVC BT.2020 PQ)"
    mimeType.equals(HEVC_MIME, ignoreCase = true) &&
        colorStandard == DvConstants.COLOR_STANDARD_BT2020 &&
        colorTransfer == DvConstants.COLOR_TRANSFER_HLG ->
        HdrOutputMode.HLG to "HLG (HEVC BT.2020 HLG)"
    else ->
        HdrOutputMode.SDR to when {
            mimeType.equals(HEVC_MIME, ignoreCase = true) -> "SDR (HEVC)"
            mimeType.equals(AVC_MIME, ignoreCase = true) -> "SDR (H.264)"
            else -> "SDR ($mimeType)"
        }
}

/** Validates HDR / Dolby Vision mode against the verified capability snapshot (never silently downgrades). */
internal fun hdrModeUnsupportedReason(
    requestedMode: HdrOutputMode,
    snapshot: HdrExportCapabilitySnapshot?
): String? = when (requestedMode) {
    HdrOutputMode.SDR -> null
    HdrOutputMode.DOLBY_VISION -> when (val dv = snapshot?.dolbyVision) {
        is DolbyVisionAvailability.Supported -> null
        is DolbyVisionAvailability.Unsupported -> dv.reason
        DolbyVisionAvailability.Checking -> "Checking device Dolby Vision encoder support. Wait for the check to finish."
        null -> "Dolby Vision support has not been verified for these settings. Reopen Export and wait for the check."
    }
    HdrOutputMode.HDR10 -> when {
        snapshot == null -> "HDR10 support has not been verified for these settings."
        snapshot.hdr10Encoder != null -> null
        else -> snapshot.hdr10Reason ?: "HDR10 is unavailable on this device for these settings."
    }
    HdrOutputMode.HLG -> when {
        snapshot == null -> "HLG support has not been verified for these settings."
        snapshot.hlgEncoder != null -> null
        else -> snapshot.hlgReason ?: "HLG is unavailable on this device for these settings."
    }
}

/** Reads actual encoded video format from the finished MP4 using MediaExtractor. */
internal fun inspectActualExportSummary(
    file: File,
    requestedMode: HdrOutputMode
): ActualExportSummary? = runCatching {
    if (!file.isFile || file.length() <= 0L) return@runCatching null
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(file.absolutePath)
        var videoFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("video/")) {
                videoFormat = fmt
                break
            }
        }
        val fmt = videoFormat ?: return@runCatching null
        val mime = fmt.getString(MediaFormat.KEY_MIME) ?: return@runCatching null
        val profile = if (fmt.containsKey(MediaFormat.KEY_PROFILE)) fmt.getInteger(MediaFormat.KEY_PROFILE) else null
        val colorStandard = if (fmt.containsKey(MediaFormat.KEY_COLOR_STANDARD)) fmt.getInteger(MediaFormat.KEY_COLOR_STANDARD) else null
        val colorTransfer = if (fmt.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) fmt.getInteger(MediaFormat.KEY_COLOR_TRANSFER) else null
        val width = if (fmt.containsKey(MediaFormat.KEY_WIDTH)) fmt.getInteger(MediaFormat.KEY_WIDTH) else 0
        val height = if (fmt.containsKey(MediaFormat.KEY_HEIGHT)) fmt.getInteger(MediaFormat.KEY_HEIGHT) else 0
        val fps = if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) fmt.getInteger(MediaFormat.KEY_FRAME_RATE) else null
        val durationUs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else 0L
        val computedBitrateBps = when {
            fmt.containsKey(MediaFormat.KEY_BIT_RATE) -> fmt.getInteger(MediaFormat.KEY_BIT_RATE).toLong()
            durationUs > 0L -> (file.length() * 8L * 1_000_000L) / durationUs
            else -> null
        }
        val (actualMode, label) = classifyActualVideoHdrFormat(mime, profile, colorStandard, colorTransfer)
        ActualExportSummary(
            formatMode = actualMode,
            formatLabel = label,
            mimeType = mime,
            profile = profile,
            width = width,
            height = height,
            fps = fps,
            bitrateBps = computedBitrateBps,
            colorStandard = colorStandard,
            colorTransfer = colorTransfer,
            matchedRequestedMode = actualMode == requestedMode
        )
    } finally {
        runCatching { extractor.release() }
    }
}.getOrNull()

/** Device-backed probe for Dolby Vision, HDR10, HLG, and display HDR capabilities. */
internal object DolbyVisionCapability {
    private val cache = ConcurrentHashMap<HdrCapabilityRequest, HdrExportCapabilitySnapshot>()

    suspend fun probeAndCache(
        context: Context,
        request: HdrCapabilityRequest,
        isPhotoExport: Boolean = false
    ): HdrExportCapabilitySnapshot = withContext(Dispatchers.IO) {
        probe(context.applicationContext, request, isPhotoExport).also { cache[request] = it }
    }

    fun cached(request: HdrCapabilityRequest): HdrExportCapabilitySnapshot? = cache[request]

    /** Recheck at the renderer boundary so direct engine callers cannot bypass encoder gating. */
    fun configFailure(config: ExportEngine.ExportConfig): String? {
        if (config.hdrOutputMode == HdrOutputMode.SDR) return null
        if (config.isPhotoExport) {
            return "${config.hdrOutputMode.label} encoding is unavailable for still-photo export. Choose SDR."
        }
        val request = hdrCapabilityRequestForSettings(
            config.resolution, config.aspectRatio, config.fps, config.quality, config.bitrateMbps
        )
        val snapshot = cache[request]
            ?: return "${config.hdrOutputMode.label} support has not been verified for these exact export settings. Reopen Export and wait for the capability check."
        val reason = hdrModeUnsupportedReason(config.hdrOutputMode, snapshot)
        if (reason != null) return reason
        val plan = snapshot.planFor(config.hdrOutputMode)
            ?: return "${config.hdrOutputMode.label} encoder plan is missing. Reopen Export and retry."
        if (config.videoMimeType != plan.mimeType || config.videoEncoderName != plan.codecName) {
            return "The verified ${config.hdrOutputMode.label} encoder plan changed. Reopen Export and retry."
        }
        return null
    }

    internal fun clearCacheForTests() = cache.clear()
    internal fun cacheForTests(request: HdrCapabilityRequest, snapshot: HdrExportCapabilitySnapshot) {
        cache[request] = snapshot
    }

    private fun probe(
        context: Context,
        request: HdrCapabilityRequest,
        isPhotoExport: Boolean
    ): HdrExportCapabilitySnapshot {
        val (width, height) = AspectCropTransformation.targetSizeFor(request.resolution, request.aspectRatio)
        val candidates = runCatching {
            queryEncoderCandidates(width, height, request.fps)
        }.getOrDefault(emptyList())
        val displayHdr = runCatching {
            queryDisplayHdr(context)
        }.getOrDefault(DisplayHdrSnapshot())
        return evaluateHdrExportCapabilities(request, candidates, displayHdr, isPhotoExport)
    }

    private fun queryEncoderCandidates(width: Int, height: Int, fps: Int): List<HdrEncoderCandidate> {
        val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        val targetMimes = setOf(DOLBY_VISION_MIME, HEVC_MIME)
        return buildList {
            for (info in codecs) {
                if (!info.isEncoder) continue
                val hardwareAccelerated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    !info.name.startsWith("OMX.google.", ignoreCase = true) &&
                        !info.name.startsWith("c2.android.", ignoreCase = true)
                }
                for (type in info.supportedTypes) {
                    val mime = type.lowercase(Locale.US)
                    if (mime !in targetMimes) continue
                    val caps = runCatching { info.getCapabilitiesForType(type) }.getOrNull() ?: continue
                    val videoCaps = caps.videoCapabilities ?: continue
                    val supportsSizeAndRate = runCatching {
                        videoCaps.areSizeAndRateSupported(width, height, fps.toDouble())
                    }.getOrDefault(false)
                    val bitrateRange = videoCaps.bitrateRange
                    val profiles = caps.profileLevels?.mapTo(mutableSetOf()) { it.profile }.orEmpty()
                    val colorFormats = caps.colorFormats?.toSet().orEmpty()
                    add(
                        HdrEncoderCandidate(
                            mimeType = mime,
                            codecName = info.name,
                            hardwareAccelerated = hardwareAccelerated,
                            profiles = profiles,
                            colorFormats = colorFormats,
                            supportsSizeAndRate = supportsSizeAndRate,
                            bitrateMin = bitrateRange?.lower ?: 0,
                            bitrateMax = bitrateRange?.upper ?: Int.MAX_VALUE
                        )
                    )
                }
            }
        }
    }

    private fun queryDisplayHdr(context: Context): DisplayHdrSnapshot {
        val displayManager = context.getSystemService(DisplayManager::class.java)
            ?: return DisplayHdrSnapshot()
        val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return DisplayHdrSnapshot()
        val isHdr = display.isHdr
        val hdrTypes = display.hdrCapabilities?.supportedHdrTypes?.toSet().orEmpty()
        return DisplayHdrSnapshot(isHdrDisplay = isHdr, supportedTypes = hdrTypes)
    }
}
