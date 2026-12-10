package com.apexstudio.app.data.filter

import kotlin.math.roundToInt

/**
 * Pure CPU application of a 4x5 colour matrix (row-major, offsets on
 * the 0..255 scale — the [FilterColorMatrix] / [OverlayGrade]
 * convention) to ARGB pixels.
 *
 * Exists for the still-image overlay preview: video overlays get the
 * grade through Media3 GL effects and the export bakes it in
 * PipOverlayGlEffect, but a still overlay is a Compose bitmap with
 * no GL hook, so its grade used to apply in export only. The
 * preview now runs the identical matrix over the decoded bitmap.
 */
object GradeMatrixPixels {

    fun apply(pixels: IntArray, matrix: FloatArray): IntArray {
        require(matrix.size == 20) { "Colour matrix must have 20 values" }
        val out = IntArray(pixels.size)
        for (i in pixels.indices) {
            val px = pixels[i]
            val r = ((px ushr 16) and 0xFF).toFloat()
            val g = ((px ushr 8) and 0xFF).toFloat()
            val b = (px and 0xFF).toFloat()
            val a = ((px ushr 24) and 0xFF).toFloat()
            fun channel(row: Int): Int {
                val o = row * 5
                val v = matrix[o] * r + matrix[o + 1] * g + matrix[o + 2] * b +
                    matrix[o + 3] * a + matrix[o + 4]
                return v.roundToInt().coerceIn(0, 255)
            }
            out[i] = (channel(3) shl 24) or (channel(0) shl 16) or
                (channel(1) shl 8) or channel(2)
        }
        return out
    }
}
