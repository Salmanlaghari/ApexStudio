package com.apexstudio.app.data.export

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import androidx.media3.common.MimeTypes
import com.apexstudio.app.data.effect.AspectCropTransformation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Real MediaCodec encoder probe for the export sheet.
 *
 * It asks each H.264 encoder on this device whether it supports the exact
 * width x height and frame rate for every resolution and frame rate listed in
 * the sheet. No codec list or no readable video capabilities -> verified=false,
 * and the sheet then hides 2K/4K and 90/120 fps instead of claiming support.
 */
internal object ExportEncoderCapabilityProbe {
    suspend fun probe(aspectRatio: String): EncoderCapabilitySnapshot = withContext(Dispatchers.Default) {
        val encoders: List<MediaCodecInfo> = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { info ->
                info.isEncoder && info.supportedTypes.any { type ->
                    type.equals(MimeTypes.VIDEO_H264, ignoreCase = true)
                }
            }
        }.getOrDefault(emptyList())
        if (encoders.isEmpty()) {
            return@withContext EncoderCapabilitySnapshot(
                verified = false,
                supportedResolutions = emptySet(),
                supportedFpsByResolution = emptyMap()
            )
        }
        var anyReadableVideoCapabilities = false
        val supportedResolutions = linkedSetOf<String>()
        val supportedFpsByResolution = linkedMapOf<String, Set<Int>>()
        for (choice in EXPORT_SHEET_RESOLUTIONS) {
            val (width, height) = AspectCropTransformation.targetSizeFor(choice.canonical, aspectRatio)
            val supportedFps = linkedSetOf<Int>()
            for (encoder in encoders) {
                val video = runCatching {
                    encoder.getCapabilitiesForType(MimeTypes.VIDEO_H264).videoCapabilities
                }.getOrNull() ?: continue
                anyReadableVideoCapabilities = true
                for (fps in EXPORT_BASE_FRAME_RATES + EXPORT_HIGH_FRAME_RATES) {
                    val supported = runCatching {
                        video.areSizeAndRateSupported(width, height, fps.toDouble())
                    }.getOrDefault(false)
                    if (supported) supportedFps.add(fps)
                }
            }
            if (supportedFps.isNotEmpty()) {
                supportedResolutions.add(choice.canonical)
                supportedFpsByResolution[choice.canonical] = supportedFps
            }
        }
        EncoderCapabilitySnapshot(
            verified = anyReadableVideoCapabilities,
            supportedResolutions = supportedResolutions,
            supportedFpsByResolution = supportedFpsByResolution
        )
    }
}
