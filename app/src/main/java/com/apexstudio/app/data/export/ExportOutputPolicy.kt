package com.apexstudio.app.data.export

import androidx.media3.common.Effect
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.transformer.VideoEncoderSettings
import androidx.media3.effect.GlMatrixTransformation
import com.apexstudio.app.data.effect.AspectCropTransformation
import com.apexstudio.app.domain.model.SpeedCurveMath
import com.apexstudio.app.domain.model.SpeedPoint

/** Output settings expose 24–120 fps; clamp stale or programmatic values to that range. */
internal fun effectiveExportFrameRate(requestedFps: Int): Int = requestedFps.coerceIn(24, 120)

/** Requested output settings, shared by selected-clip and sequential-project exports. */
internal fun exportTargetBitrate(config: ExportEngine.ExportConfig): Int {
    val base = if (config.bitrateMbps > 0) {
        config.bitrateMbps.coerceAtMost(100) * 1_000_000
    } else when (config.resolution.lowercase()) {
        "8k", "4320p" -> 100_000_000
        "4k", "2160p" -> 50_000_000
        "1440p" -> 24_000_000
        "720p" -> 6_000_000
        "480p" -> 3_000_000
        else -> 18_000_000
    }
    // An explicit bitrate is authoritative; quality only adjusts the automatic preset.
    if (config.bitrateMbps > 0) return base
    val qualityFactor = when (config.quality.lowercase()) {
        "low" -> 0.5f
        "medium" -> 0.75f
        else -> 1f
    }
    // The preset values are calibrated around 60 fps. Keep more bits per second
    // for high-rate exports so bits per encoded frame do not collapse at 90/120 fps.
    // Lowering FPS must not silently downgrade the chosen quality preset.
    val frameRateFactor = (effectiveExportFrameRate(config.fps) / 60f).coerceIn(1f, 2f)
    return (base * qualityFactor * frameRateFactor).toInt().coerceIn(1_000_000, 100_000_000)
}

/**
 * Media3 1.11.x can stall muxing when continuous audio crosses a long video-sample gap.
 * Below 60 fps keep the existing long-gap fill unless the full source PTS audit proves
 * constant cadence at the requested rate; then repeat just after the longest observed source
 * interval, so a repeat event does not collide with a natural source PTS.
 * At 60 fps and above, ask the codec to repeat at the target interval. VFR and unknown sources
 * keep the existing behavior; final PTS assertions remain the cadence contract.
 */
internal const val EXPORT_REPEAT_PREVIOUS_FRAME_INTERVAL_US = 100_000L

internal fun exportRepeatPreviousFrameIntervalUs(requestedFps: Int): Long {
    val fps = effectiveExportFrameRate(requestedFps)
    return if (fps >= 60) (1_000_000L + fps / 2L) / fps else EXPORT_REPEAT_PREVIOUS_FRAME_INTERVAL_US
}

/**
 * Ultra Smooth HDR at 60 fps must NOT repeat-fill to 60 in the encoder:
 * blending an already-repeated A A B B sequence creates nothing new.
 * Keeping the long stall-fill interval preserves the distinct source
 * frames (a 30 fps source has 33 ms gaps, well under the 100 ms fill,
 * which still covers stills/stalls), so the CFR normalizer's
 * minterpolate blend can build real in-between frames. A native-60
 * source is unaffected: its frames already arrive at 60 fps.
 */
internal fun exportRepeatPreviousFrameIntervalUs(
    config: ExportEngine.ExportConfig,
    verifiedCfrSourceRepeatIntervalUs: Long? = null
): Long = when {
    // Only where the CFR normalizer can actually run afterwards
    // (H.264, not 8K); elsewhere repeat-fill stays so the 60 fps
    // cadence contract still holds without blending.
    config.ultraSmooth && effectiveExportFrameRate(config.fps) == 60 &&
        config.videoMimeType == androidx.media3.common.MimeTypes.VIDEO_H264 &&
        com.apexstudio.app.domain.model.ExportResolution
            .canonical(config.resolution) != "8K" ->
        EXPORT_REPEAT_PREVIOUS_FRAME_INTERVAL_US
    else -> verifiedCfrSourceRepeatIntervalUs
        ?: exportRepeatPreviousFrameIntervalUs(config.fps)
}

/** Encoder settings shared by selected-video and sequential project exports. */
internal fun exportVideoEncoderSettings(
    config: ExportEngine.ExportConfig,
    verifiedCfrSourceRepeatIntervalUs: Long? = null
): VideoEncoderSettings =
    VideoEncoderSettings.Builder()
        .setBitrate(exportTargetBitrate(config))
        .setRepeatPreviousFrameIntervalUs(
            exportRepeatPreviousFrameIntervalUs(config, verifiedCfrSourceRepeatIntervalUs)
        )
        .build()

/** A 0.5-fps metadata tolerance avoids changing cadence for nominal/rounded source rates. */
private const val SOURCE_FRAME_RATE_TOLERANCE_FPS = 0.5f
/** Avoid scheduling a repeated frame on the same PTS as a verified source frame. */
private const val VERIFIED_CFR_REPEAT_PHASE_GUARD_US = 1_000L

internal data class SourceFrameRateAdjustment(
    val dropSourceFrames: Boolean
)

/**
 * Compare the reported source rate after its fastest playback segment with the requested output.
 * This policy only decides whether to drop frames from a known faster video source. A peak speed
 * enables an item-wide rate limiter, but FrameDropEffect drops only samples arriving above its
 * target cadence; slower/equal sections are not forced to a different rate. Unknown, equal, and
 * lower-rate sources keep their timestamps. A post-export CFR repair is considered separately and
 * only when the full source PTS sequence proves an integer-multiple constant cadence; VFR, unknown,
 * and speed-changed sources are never normalized this way. Do not use EditedMediaItem.setFrameRate
 * as a video conversion. Still-photo exports retain their separate image-to-video frame-rate setting.
 */
internal fun sourceFrameRateAdjustment(
    sourceFrameRate: Float?,
    requestedFps: Int,
    constantSpeed: Float = 1f,
    speedPoints: List<SpeedPoint> = emptyList(),
    speedEffectApplied: Boolean = true
): SourceFrameRateAdjustment {
    val sourceFps = sourceFrameRate?.takeIf { it.isFinite() && it > 0f }
        ?: return SourceFrameRateAdjustment(dropSourceFrames = false)
    if (!speedEffectApplied) {
        return SourceFrameRateAdjustment(
            dropSourceFrames = sourceFps > effectiveExportFrameRate(requestedFps) + SOURCE_FRAME_RATE_TOLERANCE_FPS
        )
    }
    val curve = SpeedCurveMath.sanitize(speedPoints)
    val peakSpeed = if (curve.size >= 2) curve.maxOf { it.speed }
        else SpeedCurveMath.sanitizeConstantSpeed(constantSpeed)
    val effectiveSourceFps = sourceFps * peakSpeed
    if (!effectiveSourceFps.isFinite()) return SourceFrameRateAdjustment(dropSourceFrames = false)
    val difference = effectiveSourceFps - effectiveExportFrameRate(requestedFps)
    return SourceFrameRateAdjustment(
        dropSourceFrames = difference > SOURCE_FRAME_RATE_TOLERANCE_FPS
    )
}

/** Scan only sources that can be safely resampled onto the requested interval without fractional drift. */
internal fun shouldInspectSourceCadenceForCfrNormalization(
    sourceFrameRate: Float?,
    requestedFps: Int,
    speedEffectApplied: Boolean
): Boolean {
    if (speedEffectApplied) return false
    val sourceFps = sourceFrameRate?.takeIf { it.isFinite() && it > 0f } ?: return false
    val targetFps = effectiveExportFrameRate(requestedFps)
    if (targetFps >= 60 || sourceFps <= targetFps + SOURCE_FRAME_RATE_TOLERANCE_FPS) return false
    val ratio = sourceFps / targetFps
    return ratio >= 1.5f && kotlin.math.abs(ratio - kotlin.math.round(ratio)) <= 0.02f
}

/** Same-rate sources below 60 fps need PTS proof before using the shorter encoder repeat interval. */
internal fun shouldInspectSourceCadenceForRepeatInterval(
    sourceFrameRate: Float?,
    requestedFps: Int,
    speedEffectApplied: Boolean
): Boolean {
    if (speedEffectApplied) return false
    val sourceFps = sourceFrameRate?.takeIf { it.isFinite() && it > 0f } ?: return false
    val targetFps = effectiveExportFrameRate(requestedFps)
    return targetFps < 60 && kotlin.math.abs(sourceFps - targetFps) <= SOURCE_FRAME_RATE_TOLERANCE_FPS
}

/** Use a shorter repeat interval only when metadata and full PTS prove target-rate CFR. */
internal fun verifiedCfrSourceRepeatIntervalUs(
    sourceFrameRate: Float?,
    sourceCadence: SourceFrameCadenceAudit?,
    requestedFps: Int,
    speedEffectApplied: Boolean
): Long? {
    if (!shouldInspectSourceCadenceForRepeatInterval(sourceFrameRate, requestedFps, speedEffectApplied)) {
        return null
    }
    val targetFps = effectiveExportFrameRate(requestedFps)
    val reportedFps = sourceFrameRate?.takeIf { it.isFinite() && it > 0f } ?: return null
    val cadence = sourceCadence ?: return null
    val measuredFps = cadence.constantFrameRateFps ?: return null
    val maximumObservedIntervalUs = cadence.maxIntervalUs ?: return null
    val tolerance = maxOf(SOURCE_FRAME_RATE_TOLERANCE_FPS, targetFps * 0.02f)
    if (kotlin.math.abs(reportedFps - targetFps) > tolerance ||
        kotlin.math.abs(measuredFps - reportedFps) > maxOf(SOURCE_FRAME_RATE_TOLERANCE_FPS, reportedFps * 0.02f)
    ) return null
    return (maximumObservedIntervalUs + VERIFIED_CFR_REPEAT_PHASE_GUARD_US).takeIf { it > 0L }
}

/** True only when metadata and the complete source PTS sequence prove an integer-multiple CFR input. */
internal fun isVerifiedFasterCfrSource(
    sourceFrameRate: Float?,
    sourceCadence: SourceFrameCadenceAudit?,
    requestedFps: Int,
    speedEffectApplied: Boolean
): Boolean {
    if (!shouldInspectSourceCadenceForCfrNormalization(sourceFrameRate, requestedFps, speedEffectApplied)) {
        return false
    }
    val reportedFps = sourceFrameRate?.takeIf { it.isFinite() && it > 0f } ?: return false
    val measuredFps = sourceCadence?.constantFrameRateFps ?: return false
    return kotlin.math.abs(measuredFps - reportedFps) <= maxOf(0.5f, reportedFps * 0.02f)
}

/**
 * Selected and project exports must not drop samples solely because metadata reports an
 * integer-multiple CFR source; use its full PTS audit when available. Preserve speed-effect and
 * ordinary rate-cap behavior.
 */
internal fun shouldDropSourceFramesWithCadenceProof(
    adjustment: SourceFrameRateAdjustment,
    sourceFrameRate: Float?,
    sourceCadence: SourceFrameCadenceAudit?,
    requestedFps: Int,
    speedEffectApplied: Boolean
): Boolean = adjustment.dropSourceFrames && (
    speedEffectApplied ||
        !shouldInspectSourceCadenceForCfrNormalization(sourceFrameRate, requestedFps, speedEffectApplied) ||
        isVerifiedFasterCfrSource(sourceFrameRate, sourceCadence, requestedFps, speedEffectApplied)
    )

/**
 * Run after source geometry/speed/animation but before PiP and foreground overlays.
 * A fixed output size avoids accidentally encoding a 4K source for a 720p request.
 * Only a known source cadence above the target gets FrameDropEffect; equal/lower/unknown sources
 * retain their presentation timestamps. The effect reduces average rate, not every VFR gap.
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun selectedVideoOutputEffects(
    config: ExportEngine.ExportConfig,
    sourceFrameRate: Float? = null,
    speedEffectApplied: Boolean = true,
    sourceCadenceAudit: SourceFrameCadenceAudit? = null
): List<Effect> {
    val (width, height) = AspectCropTransformation.targetSizeFor(config.resolution, config.aspectRatio)
    val cadence = sourceFrameRateAdjustment(
        sourceFrameRate,
        config.fps,
        config.clipSpeed,
        config.speedPoints,
        speedEffectApplied
    )
    return buildList {
        add(if (config.preserveInputAspectRatio || config.faceCropConfig != null)
            PreservingOutputSizeTransformation(maxOf(width, height))
        else ProjectOutputSizeTransformation(width, height, config.videoFitMode))
        if (shouldDropSourceFramesWithCadenceProof(
                cadence, sourceFrameRate, sourceCadenceAudit, config.fps, speedEffectApplied
            )
        ) {
            add(FrameDropEffect.createDefaultFrameDropEffect(effectiveExportFrameRate(config.fps).toFloat()))
        }
    }
}

/** Drawing pixels share the post-crop viewport, including preserve-input and face-crop exports. */
internal fun selectedDrawingCanvasSize(
    config: ExportEngine.ExportConfig,
    sourceAspectRatio: Float?
): Pair<Int, Int> {
    val (targetWidth, targetHeight) = AspectCropTransformation.targetSizeFor(
        config.resolution, config.aspectRatio
    )
    val targetAspect = targetWidth.toFloat() / targetHeight
    val aspect = (config.faceCropConfig?.track?.outputAspectRatio
        ?: if (config.preserveInputAspectRatio) sourceAspectRatio else targetAspect)
        ?.takeIf { it.isFinite() && it > 0f } ?: targetAspect
    if (!config.preserveInputAspectRatio && config.faceCropConfig == null) {
        return targetWidth to targetHeight
    }
    val longEdge = maxOf(targetWidth, targetHeight)
    val shortEdge = ((longEdge / maxOf(aspect, 1f / aspect) / 2f).toInt() * 2).coerceAtLeast(2)
    return if (aspect >= 1f) longEdge to shortEdge else shortEdge to longEdge
}

/** Resize an already-framed canvas/reframe without removing its boundaries/background. */
@androidx.annotation.OptIn(UnstableApi::class)
internal class PreservingOutputSizeTransformation(private val longEdge: Int) : GlMatrixTransformation {
    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        require(inputWidth > 0 && inputHeight > 0 && longEdge >= 2)
        val scale = longEdge.toDouble() / maxOf(inputWidth, inputHeight)
        fun even(value: Int) = ((value * scale / 2).toInt() * 2).coerceAtLeast(2)
        return Size(even(inputWidth), even(inputHeight))
    }

    override fun getGlMatrixArray(presentationTimeUs: Long): FloatArray = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f
    )
}
