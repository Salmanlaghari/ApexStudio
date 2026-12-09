package com.apexstudio.app.data.segmentation

import android.graphics.Bitmap

/**
 * A single segmentation result: per-pixel person confidence.
 *
 * [confidence] is row-major, length == [maskWidth] * [maskHeight],
 * values in 0f..1f (1 = definitely person). The mask resolution is
 * the model's own output resolution and generally differs from the
 * source frame's — consumers must map it with
 * [MattePostProcessor] instead of assuming matching dimensions.
 *
 * [sourceTimestampMs] echoes the timeline/source position the frame
 * was grabbed at, so the preview can discard results that arrive too
 * late to be useful (see the staleness rule in
 * EditorBackgroundRemovalController).
 */
data class MatteResult(
    val confidence: FloatArray,
    val maskWidth: Int,
    val maskHeight: Int,
    val sourceTimestampMs: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MatteResult) return false
        return maskWidth == other.maskWidth &&
            maskHeight == other.maskHeight &&
            sourceTimestampMs == other.sourceTimestampMs &&
            confidence.contentEquals(other.confidence)
    }

    override fun hashCode(): Int {
        var result = confidence.contentHashCode()
        result = 31 * result + maskWidth
        result = 31 * result + maskHeight
        result = 31 * result + sourceTimestampMs.hashCode()
        return result
    }
}

/**
 * On-device person-segmentation seam for background removal.
 *
 * PR-A ships [MediaPipeMatteProvider] and uses it from the preview
 * only. PR-B (export matte) is expected to call this same interface
 * from the export frame loop, and tests substitute a fake — no
 * implementation detail of MediaPipe may leak through this contract.
 *
 * Contract:
 * - [segment] runs inference for exactly one frame. Implementations
 *   must be safe to call from a background dispatcher; they may block.
 * - Inference failures are reported as [Result.failure], never as a
 *   partially-filled mask. Callers fall back to the unprocessed frame.
 * - [close] releases native resources; calls after [close] fail.
 */
interface MatteProvider {
    suspend fun segment(frame: Bitmap, sourceTimestampMs: Long): Result<MatteResult>
    fun close()
}
