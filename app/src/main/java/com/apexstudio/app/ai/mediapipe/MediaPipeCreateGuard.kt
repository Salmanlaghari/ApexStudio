package com.apexstudio.app.ai.mediapipe

/**
 * Runs a MediaPipe `createFromOptions` block and converts native/library
 * initialization failures into [IllegalStateException], so existing
 * `catch (Exception)` / `runCatching` error states handle them instead of
 * the app crashing.
 *
 * [LinkageError] covers `ExceptionInInitializerError` (e.g. MediaPipe
 * `Graph.<clinit>` throwing on the 19 Dec 2026 R8 build when Flogger could
 * not find its caller on the stack) and the `NoClassDefFoundError` every
 * later attempt gets once that class is poisoned for the process.
 *
 * Other throwables (OOM, cancellation, programming errors) are intentionally
 * NOT caught and propagate unchanged.
 */
internal object MediaPipeCreateGuard {

    inline fun <T> create(label: String, block: () -> T): T =
        try {
            block()
        } catch (failure: LinkageError) {
            // Keep the linkage failure identifiable in field reports even
            // where callers re-wrap this exception for the UI.
            throw IllegalStateException(
                "$label could not start on this phone. " +
                    "(${failure.javaClass.simpleName}: ${failure.message})",
                failure
            )
        }
}
