package com.apexstudio.app.data.segmentation

/**
 * Pure pixel compositing for matte export (PR-B).
 *
 * The export encoder path (H.264 in MP4) cannot carry an alpha
 * channel, so the cutout produced by
 * [MattePostProcessor.applyMatteToPixels] is flattened onto an
 * opaque backdrop before encoding. The default backdrop is solid
 * black: the preview's checkerboard is an editor affordance meaning
 * "transparent here", and baking that pattern into a finished video
 * would be wrong; black is the conventional neutral backdrop for a
 * cutout and the limitation is stated in the panel copy.
 *
 * Pure Kotlin — no Android types — so the blend is JVM-tested.
 */
object MatteCompositor {

    /** Default export backdrop: opaque black (ARGB). */
    const val DEFAULT_BACKDROP_ARGB: Int = 0xFF000000.toInt()

    /**
     * Blends [argbPixels] (ARGB with matte alpha, row-major, length
     * == width*height) over the solid [backdropArgb] colour and
     * returns a NEW fully-opaque pixel array:
     * out = fg * a + bg * (1 - a) per channel, alpha forced to 0xFF.
     */
    fun compositeOverSolid(argbPixels: IntArray, backdropArgb: Int): IntArray {
        val bgR = (backdropArgb ushr 16) and 0xFF
        val bgG = (backdropArgb ushr 8) and 0xFF
        val bgB = backdropArgb and 0xFF
        val out = IntArray(argbPixels.size)
        for (i in argbPixels.indices) {
            val px = argbPixels[i]
            val a = (px ushr 24) and 0xFF
            if (a == 0xFF) {
                out[i] = px or 0xFF000000.toInt()
            } else if (a == 0) {
                out[i] = 0xFF000000.toInt() or (bgR shl 16) or (bgG shl 8) or bgB
            } else {
                val inv = 0xFF - a
                val r = (((px ushr 16) and 0xFF) * a + bgR * inv) / 0xFF
                val g = (((px ushr 8) and 0xFF) * a + bgG * inv) / 0xFF
                val b = ((px and 0xFF) * a + bgB * inv) / 0xFF
                out[i] = 0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }
}
