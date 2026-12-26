package com.apexstudio.app.ui.screens.export

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/** Only completed app-owned exports can leave the app; never expose a file:// URI. */
internal fun completedExportShareIntent(context: Context, output: String, caption: String? = null): Intent {
    val original = Uri.parse(output)
    val root = File(context.getExternalFilesDir(null), "ApexStudio_Exports").canonicalFile
    require(original.scheme == "file") { "This output is not a local completed export." }
    val file = File(requireNotNull(original.path)).canonicalFile
    require(file.parentFile == root && file.isFile && file.length() > 0L) {
        "The completed export is missing or outside the export folder. Export again before sharing."
    }
    val mime = when (file.extension.lowercase(java.util.Locale.ROOT)) {
        "mp4" -> "video/mp4"
        "m4a" -> "audio/mp4"
        else -> throw IllegalArgumentException("Only completed MP4 video or M4A audio can be shared.")
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    return Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        if (!caption.isNullOrBlank()) putExtra(Intent.EXTRA_TEXT, caption)
        clipData = ClipData.newUri(context.contentResolver, file.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

internal fun shareCompletedExport(context: Context, output: String) {
    context.startActivity(Intent.createChooser(completedExportShareIntent(context, output), "Share exported media"))
}

/** ACTION_VIEW intent that actually plays the completed export. */
internal fun completedExportPlayIntent(context: Context, output: String): Intent {
    val send = completedExportShareIntent(context, output)
    val uri = send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        ?: throw IllegalStateException("The completed export is missing. Export again before playing.")
    return Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, send.type)
        clipData = ClipData.newUri(context.contentResolver, "exported video", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

internal fun playCompletedExport(context: Context, output: String) {
    context.startActivity(completedExportPlayIntent(context, output))
}

/** One real share target: an installed app that resolves ACTION_SEND video. */
internal data class ExportShareTarget(val label: String, val packageName: String)

/**
 * Sharing platform cards shown after export. Only platforms that are
 * actually installed AND resolve an ACTION_SEND intent for this video
 * are returned — never a fake/dead card (Prince, 16 Dec 2026).
 */
internal fun completedExportShareTargets(context: Context, output: String): List<ExportShareTarget> {
    val intent = runCatching { completedExportShareIntent(context, output) }.getOrNull()
        ?: return emptyList()
    val resolved = runCatching {
        context.packageManager.queryIntentActivities(intent, 0)
    }.getOrDefault(emptyList())
    val resolvedPackages = resolved.mapNotNull { it.activityInfo?.packageName }.toSet()
    return KNOWN_SHARE_PLATFORMS.filter { it.packageName in resolvedPackages }
}

internal fun shareCompletedExportTo(context: Context, output: String, packageName: String) {
    val intent = completedExportShareIntent(context, output).apply {
        setPackage(packageName)
    }
    context.startActivity(intent)
}

/** Official ApexStudio identity used by the watermark-removal share sheet. */
internal const val APEXSTUDIO_PACKAGE = "com.apexstudio.app"
internal const val APEXSTUDIO_PLAY_URL =
    "https://play.google.com/store/apps/details?id=$APEXSTUDIO_PACKAGE"

internal fun apexStudioLinkSharePayload(): String =
    "ApexStudio – AI Video Editor ($APEXSTUDIO_PACKAGE) on Google Play: $APEXSTUDIO_PLAY_URL"

/** Real Android share-sheet intent for the official ApexStudio link. */
internal fun apexStudioLinkShareIntent(): Intent = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    putExtra(Intent.EXTRA_SUBJECT, "ApexStudio")
    putExtra(Intent.EXTRA_TEXT, apexStudioLinkSharePayload())
}

/**
 * Copy a completed export into the shared Gallery (Movies/ApexStudio or
 * Music/ApexStudio). Android 10+ uses MediaStore without storage permission.
 * Older versions keep the app-folder copy and return a clear message.
 */
internal fun saveCompletedExportToGallery(context: Context, output: String): Result<String> =
    runCatching {
        val share = completedExportShareIntent(context, output)
        val sourceUri = share.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            ?: throw IllegalStateException("The completed export is missing. Export again before saving.")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            throw IllegalStateException(
                "Gallery save needs Android 10 or newer. The export is already saved in ApexStudio's export folder."
            )
        }
        val mime = share.type ?: "video/mp4"
        val isAudio = mime.startsWith("audio/", ignoreCase = true)
        val extension = if (isAudio) "m4a" else "mp4"
        val values = ContentValues().apply {
            put(
                MediaStore.MediaColumns.DISPLAY_NAME,
                "ApexStudio_${System.currentTimeMillis()}.$extension"
            )
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                (if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES) +
                    "/ApexStudio"
            )
        }
        val collection = if (isAudio) {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val destination = context.contentResolver.insert(collection, values)
            ?: throw IllegalStateException("Could not create a gallery file. The export stays in ApexStudio's export folder.")
        try {
            context.contentResolver.openOutputStream(destination)?.use { out ->
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    input.copyTo(out)
                } ?: throw IllegalStateException("Could not read the completed export.")
            } ?: throw IllegalStateException("Could not open the gallery file.")
            "Saved to Gallery (${if (isAudio) "Music" else "Movies"}/ApexStudio)."
        } catch (failure: Exception) {
            runCatching { context.contentResolver.delete(destination, null, null) }
            throw failure
        }
    }

private val KNOWN_SHARE_PLATFORMS = listOf(
    ExportShareTarget("YouTube", "com.google.android.youtube"),
    ExportShareTarget("Facebook", "com.facebook.katana"),
    ExportShareTarget("Instagram", "com.instagram.android"),
    ExportShareTarget("WhatsApp", "com.whatsapp"),
    ExportShareTarget("TikTok", "com.zhiliaoapp.musically"),
    ExportShareTarget("Telegram", "org.telegram.messenger"),
    ExportShareTarget("X", "com.twitter.android"),
)
