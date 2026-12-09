package com.apexstudio.app.data.media

import com.apexstudio.app.domain.model.ClipTimeMapping
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.PhotoEditSettings
import com.apexstudio.app.domain.model.VideoCropSettings
import kotlin.math.roundToInt

/**
 * Stable identity for a decoded timeline frame. Photo edits change still-image pixels even
 * when the source URI and timestamp do not, so IMAGE and image-backed OVERLAY keys include
 * the persisted photo-edit settings.
 *
 * Wave 3 (gap report §3): the key also carries the clip ID (so a single
 * clip's tiles can be invalidated on trim/split without touching the
 * rest of the timeline), a 500ms timestamp bucket (neighbouring
 * filmstrip requests share one decode instead of racing on near-equal
 * timestamps), the effective rotation, and the preview crop — a frame
 * decoded for one rotation/crop must never be served for another.
 */
internal data class TimelineThumbnailCacheKey(
    val clipId: String,
    val uri: String,
    val type: ClipType,
    val sourceTimeMs: Long,
    val width: Int,
    val height: Int,
    val photoEdit: PhotoEditSettings?,
    val rotationDegrees: Int,
    val videoCrop: VideoCropSettings,
) {
    companion object {
        /** Filmstrip timestamp bucket: one decode per 500ms of source time. */
        const val TIMESTAMP_BUCKET_MS = 500L

        fun bucketMs(sourceTimeMs: Long): Long {
            if (sourceTimeMs == Long.MAX_VALUE) return Long.MAX_VALUE
            val clamped = sourceTimeMs.coerceAtLeast(0L)
            return clamped - clamped % TIMESTAMP_BUCKET_MS
        }

        fun from(clip: MediaClip, clipRelativeTimeMs: Long, width: Int, height: Int): TimelineThumbnailCacheKey {
            val relative = clipRelativeTimeMs.coerceAtLeast(0L)
            // Filmstrip positions are output/project time. Convert them back to
            // source time before indexing and decoding; adding output ms directly
            // selected the wrong source frame for retimed clips.
            val sourceOffset = when {
                clip.type == ClipType.VIDEO && clip.trackIndex == 0 ->
                    ClipTimeMapping.mainSourceOffsetAtOutputMs(clip, relative)
                clip.type == ClipType.OVERLAY -> clip.overlaySourceOffsetMs(relative)
                clip.speedPoints.size >= 2 -> com.apexstudio.app.domain.model.SpeedCurveMath
                    .outputToSourceMs(relative, (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(0L), clip.speedPoints)
                else -> relative
            }
            val absolute = if (clip.trimStartMs > Long.MAX_VALUE - sourceOffset) {
                Long.MAX_VALUE
            } else {
                (clip.trimStartMs + sourceOffset).coerceAtLeast(0L)
            }
            // Effective rotation: stills rotate via photo-edit steps
            // (90° each); overlays via their PiP rotation. Video
            // container rotation is applied by the retriever at decode
            // time and is not known at this call site yet (follow-up) —
            // the field is in the key now so wiring it later does not
            // change the key format.
            val rotation = when (clip.type) {
                ClipType.OVERLAY -> clip.pipRotationDeg.roundToInt()
                else -> clip.photoEdit.rotationSteps * 90
            }
            return TimelineThumbnailCacheKey(
                clipId = clip.id,
                uri = clip.uri,
                type = clip.type,
                sourceTimeMs = bucketMs(absolute),
                width = width.coerceAtLeast(1),
                height = height.coerceAtLeast(1),
                // OVERLAY also represents still photos; their edits change
                // the decoded pixels just like edits on ordinary IMAGE clips.
                photoEdit = clip.photoEdit.takeIf {
                    clip.type == ClipType.IMAGE || clip.type == ClipType.OVERLAY
                },
                rotationDegrees = rotation,
                videoCrop = clip.videoCrop.sanitized(),
            )
        }
    }
}
