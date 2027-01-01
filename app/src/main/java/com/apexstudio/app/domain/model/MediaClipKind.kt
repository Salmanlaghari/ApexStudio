package com.apexstudio.app.domain.model

import android.net.Uri

/**
 * Media-kind classification shared by the Photo Properties open path (VM)
 * and its render (EditorScreen) so the two can never disagree.
 *
 * A clip is a "photo" when it is an IMAGE clip, or an OVERLAY whose
 * resolved kind is a still image (either the caller's video-hint map says
 * not-video, or — when no hint is supplied — its URI/name carries a
 * still-image extension and not a video extension).
 */

private val STILL_IMAGE_EXTENSIONS = setOf(
    "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "tif", "tiff"
)
private val VIDEO_FILE_EXTENSIONS = setOf(
    "mp4", "m4v", "mov", "webm", "mkv", "avi", "3gp", "ts", "mpeg", "mpg", "ogv", "m2ts", "mts"
)

/** Filename fallback only; opaque content URIs are never inferred from path/query. */
private fun uriFilenameForKind(uri: String): String? =
    runCatching { Uri.parse(uri) }.getOrNull()?.let { parsed ->
        if (parsed.scheme?.lowercase() in setOf("file", "http", "https")) parsed.lastPathSegment else null
    }

private fun extensionOf(filename: String?): String? = filename
    ?.substringBefore('?')
    ?.substringBefore('#')
    ?.substringAfterLast('.', "")
    ?.lowercase()

/** True when the URI or clip name carries an unambiguous video extension. */
fun MediaClip.videoExtension(): String? {
    val uriExtension = extensionOf(uriFilenameForKind(uri)).orEmpty()
    val nameExtension = extensionOf(name).orEmpty()
    return when {
        uriExtension in VIDEO_FILE_EXTENSIONS -> uriExtension
        nameExtension in VIDEO_FILE_EXTENSIONS -> nameExtension
        else -> null
    }
}

/** True when the URI or clip name carries an unambiguous still-image extension. */
fun MediaClip.imageExtension(): String? {
    // A video extension wins over a stray image segment; never let a
    // video-only name look like a photo.
    if (videoExtension() != null) return null
    val uriExtension = extensionOf(uriFilenameForKind(uri)).orEmpty()
    val nameExtension = extensionOf(name).orEmpty()
    return when {
        uriExtension in STILL_IMAGE_EXTENSIONS -> uriExtension
        nameExtension in STILL_IMAGE_EXTENSIONS -> nameExtension
        else -> null
    }
}

/**
 * Single shared "is this a photo/still" predicate (see [MediaClip.isPhotoClip]).
 * True for IMAGE clips; for OVERLAY clips true when the resolved video hint
 * is false, or (no hint) the media is a still image by extension.
 */
fun MediaClip.isPhotoClip(overlayIsVideo: Map<String, Boolean> = emptyMap()): Boolean {
    if (type == ClipType.IMAGE) return true
    if (type != ClipType.OVERLAY) return false
    return when (overlayIsVideo[id]) {
        false -> true
        true -> false
        null -> imageExtension() != null
    }
}
