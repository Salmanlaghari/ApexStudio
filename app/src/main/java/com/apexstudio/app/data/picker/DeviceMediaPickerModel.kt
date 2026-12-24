package com.apexstudio.app.data.picker

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.MediaStore
import android.util.Log
import android.util.LruCache
import android.util.Size
import com.apexstudio.app.data.media.TimelineThumbnailCache
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Top-level tab of the CapCut-style media picker. */
enum class PickerTopTab {
    RECENT,
    STOCK
}

/** Sub-tab inside Recent. */
enum class PickerMediaTab {
    VIDEOS,
    PHOTOS
}

/** Caller constraint specifying which media types may be picked. */
enum class PickerMediaFilter {
    ALL,
    VIDEO_ONLY,
    PHOTO_ONLY;

    fun allows(tab: PickerMediaTab): Boolean = when (this) {
        ALL -> true
        VIDEO_ONLY -> tab == PickerMediaTab.VIDEOS
        PHOTO_ONLY -> tab == PickerMediaTab.PHOTOS
    }

    fun allows(type: ClipType): Boolean = when (this) {
        ALL -> type == ClipType.VIDEO || type == ClipType.IMAGE
        VIDEO_ONLY -> type == ClipType.VIDEO
        PHOTO_ONLY -> type == ClipType.IMAGE
    }

    fun defaultTab(): PickerMediaTab = when (this) {
        PHOTO_ONLY -> PickerMediaTab.PHOTOS
        ALL, VIDEO_ONLY -> PickerMediaTab.VIDEOS
    }
}

/** Launch parameters shared by every entry point that opens the media picker. */
data class MediaPickerRequest(
    val filter: PickerMediaFilter = PickerMediaFilter.ALL,
    val initialTab: PickerMediaTab = filter.defaultTab(),
    val maxSelection: Int = Int.MAX_VALUE,
    val allowStock: Boolean = true,
    val confirmLabel: String = "Add"
)

/** Real device item returned from MediaStore. */
data class DeviceMediaItem(
    val id: Long,
    val uri: String,
    val name: String,
    val mimeType: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val dateAddedSec: Long,
    val type: ClipType,
    val dateModifiedSec: Long = 0L
)

/**
 * Tap-ordered multi-select state. Deselecting any item automatically
 * renumbers subsequent badges (1..N) while preserving relative tap order.
 */
data class MediaPickerSelectionState(
    val selectedUris: List<String> = emptyList(),
    val maxSelection: Int = Int.MAX_VALUE
) {
    val count: Int get() = selectedUris.size
    val canAdd: Boolean get() = selectedUris.isNotEmpty()

    fun badgeNumber(uri: String): Int? {
        val index = selectedUris.indexOf(uri)
        return if (index >= 0) index + 1 else null
    }

    fun isSelected(uri: String): Boolean = uri in selectedUris

    fun toggle(uri: String): MediaPickerSelectionState {
        if (uri in selectedUris) {
            return copy(selectedUris = selectedUris.filterNot { it == uri })
        }
        val limit = maxSelection.coerceAtLeast(1)
        if (limit == 1) {
            return copy(selectedUris = listOf(uri))
        }
        if (selectedUris.size >= limit) {
            return this
        }
        return copy(selectedUris = selectedUris + uri)
    }

    fun clear(): MediaPickerSelectionState = copy(selectedUris = emptyList())

    fun orderedUris(): List<String> = selectedUris.toList()

    fun <T> orderSelected(itemsByUri: Map<String, T>): List<T> =
        selectedUris.mapNotNull { itemsByUri[it] }
}

/** Format video duration strictly as `m:ss` (e.g. `0:07`, `1:23`, `12:04`). */
fun formatVideoDurationMs(durationMs: Long): String {
    val totalSec = durationMs.coerceAtLeast(0L) / 1000L
    val minutes = totalSec / 60L
    val seconds = totalSec % 60L
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}

/** Longest edge cap used when the picker's HD (original quality) toggle is OFF. */
const val STANDARD_IMPORT_MAX_LONG_EDGE_PX = 1920

data class OptimizedMediaSize(
    val width: Int,
    val height: Int,
    val needsDownscale: Boolean
)

/**
 * Compute target even dimensions for standard (non-HD) import.
 * Media already within [maxLongEdge] is untouched (`needsDownscale = false`).
 */
fun computeStandardImportSize(
    width: Int,
    height: Int,
    maxLongEdge: Int = STANDARD_IMPORT_MAX_LONG_EDGE_PX
): OptimizedMediaSize {
    if (width <= 0 || height <= 0 || maxLongEdge <= 0) {
        return OptimizedMediaSize(width.coerceAtLeast(0), height.coerceAtLeast(0), needsDownscale = false)
    }
    val longEdge = maxOf(width, height)
    if (longEdge <= maxLongEdge) {
        return OptimizedMediaSize(width, height, needsDownscale = false)
    }
    val scale = maxLongEdge.toDouble() / longEdge.toDouble()
    val rawW = (width * scale).toInt().coerceAtLeast(2)
    val rawH = (height * scale).toInt().coerceAtLeast(2)
    // Hardware video encoders require even dimensions.
    val evenW = (rawW and 1.inv()).coerceAtLeast(2)
    val evenH = (rawH and 1.inv()).coerceAtLeast(2)
    return OptimizedMediaSize(evenW, evenH, needsDownscale = true)
}

/** Runtime permission state for querying device MediaStore. */
enum class MediaPermissionLevel {
    GRANTED,
    PARTIAL,
    DENIED
}

fun requiredMediaPermissions(
    filter: PickerMediaFilter = PickerMediaFilter.ALL,
    sdkInt: Int = Build.VERSION.SDK_INT
): Array<String> = when {
    sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
        buildList {
            if (filter != PickerMediaFilter.PHOTO_ONLY) add(Manifest.permission.READ_MEDIA_VIDEO)
            if (filter != PickerMediaFilter.VIDEO_ONLY) add(Manifest.permission.READ_MEDIA_IMAGES)
            add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        }.toTypedArray()
    }
    sdkInt >= Build.VERSION_CODES.TIRAMISU -> {
        buildList {
            if (filter != PickerMediaFilter.PHOTO_ONLY) add(Manifest.permission.READ_MEDIA_VIDEO)
            if (filter != PickerMediaFilter.VIDEO_ONLY) add(Manifest.permission.READ_MEDIA_IMAGES)
        }.toTypedArray()
    }
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

fun mediaPermissionLevel(
    context: Context,
    tab: PickerMediaTab,
    sdkInt: Int = Build.VERSION.SDK_INT
): MediaPermissionLevel {
    fun granted(permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    return when {
        sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
            val full = if (tab == PickerMediaTab.VIDEOS) {
                Manifest.permission.READ_MEDIA_VIDEO
            } else {
                Manifest.permission.READ_MEDIA_IMAGES
            }
            when {
                granted(full) -> MediaPermissionLevel.GRANTED
                granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> MediaPermissionLevel.PARTIAL
                else -> MediaPermissionLevel.DENIED
            }
        }
        sdkInt >= Build.VERSION_CODES.TIRAMISU -> {
            val full = if (tab == PickerMediaTab.VIDEOS) {
                Manifest.permission.READ_MEDIA_VIDEO
            } else {
                Manifest.permission.READ_MEDIA_IMAGES
            }
            if (granted(full)) MediaPermissionLevel.GRANTED else MediaPermissionLevel.DENIED
        }
        else -> {
            if (granted(Manifest.permission.READ_EXTERNAL_STORAGE)) {
                MediaPermissionLevel.GRANTED
            } else {
                MediaPermissionLevel.DENIED
            }
        }
    }
}

/**
 * MediaStore sort order for the picker grids: newest added/modified first,
 * ties broken by the highest row id. Shared by [queryDeviceMedia] and
 * [sortDeviceMediaNewestFirst] so the database clause and the in-memory
 * safety net cannot drift apart.
 */
internal fun deviceMediaSortOrder(): String =
    "${MediaStore.MediaColumns.DATE_ADDED} DESC, " +
        "${MediaStore.MediaColumns.DATE_MODIFIED} DESC, " +
        "${MediaStore.MediaColumns._ID} DESC"

/**
 * Newest-first ordering for the picker grids, mirroring [deviceMediaSortOrder].
 *
 * [queryDeviceMedia] already asks MediaStore for `DATE_ADDED DESC, ...`, but the
 * grid also sorts the loaded list here so a provider that ignores the sort
 * clause (or a future source) still renders newest first, oldest last. The
 * sort is stable, so equal timestamps keep their previous relative order
 * until the id tie-break is applied.
 */
internal fun sortDeviceMediaNewestFirst(
    items: List<DeviceMediaItem>
): List<DeviceMediaItem> = items.sortedWith(
    compareByDescending<DeviceMediaItem> { it.dateAddedSec }
        .thenByDescending { it.dateModifiedSec }
        .thenByDescending { it.id }
)

/** Seconds in one day; used by the picker's "New" window. */
private const val SECONDS_PER_DAY = 86_400L

/** Age (in days) within which a picker item gets the "New" badge. */
const val PICKER_NEW_BADGE_DAYS = 7L

/**
 * True when [dateAddedSec] is inside the last [windowDays] days relative to
 * [nowSec], inclusive of both ends (an item added exactly 7 days ago is new).
 * Unknown timestamps (0) and future timestamps are not "new".
 */
fun isNewItem(
    dateAddedSec: Long,
    nowSec: Long,
    windowDays: Long = PICKER_NEW_BADGE_DAYS
): Boolean {
    if (dateAddedSec <= 0L) return false
    val ageSec = nowSec - dateAddedSec
    val windowSec = windowDays.coerceAtLeast(0L) * SECONDS_PER_DAY
    return ageSec in 0L..windowSec
}

/**
 * Query real device videos or photos from MediaStore, newest first.
 * Never returns synthetic or hardcoded entries; returns empty on error.
 */
suspend fun queryDeviceMedia(
    context: Context,
    tab: PickerMediaTab
): List<DeviceMediaItem> = withContext(Dispatchers.IO) {
    val collectionUri = if (tab == PickerMediaTab.VIDEOS) {
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    } else {
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }
    val projection = if (tab == PickerMediaTab.VIDEOS) {
        arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.ORIENTATION,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DATE_MODIFIED
        )
    } else {
        arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.ORIENTATION,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_MODIFIED
        )
    }
    val sortOrder = deviceMediaSortOrder()
    val results = mutableListOf<DeviceMediaItem>()
    try {
        context.contentResolver.query(
            collectionUri,
            projection,
            null,
            null,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
            val durCol = cursor.getColumnIndex(MediaStore.MediaColumns.DURATION)
            val widthCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
            val heightCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
            val orientationCol = cursor.getColumnIndex(MediaStore.MediaColumns.ORIENTATION)
            val dateCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
            val dateModifiedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(collectionUri, id).toString()
                val rawName = if (nameCol >= 0) cursor.getString(nameCol) else null
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                val duration = if (tab == PickerMediaTab.VIDEOS && durCol >= 0) {
                    cursor.getLong(durCol).coerceAtLeast(0L)
                } else {
                    MediaPickerHelper.DEFAULT_IMAGE_DURATION_MS
                }
                val width = if (widthCol >= 0) cursor.getInt(widthCol).coerceAtLeast(0) else 0
                val height = if (heightCol >= 0) cursor.getInt(heightCol).coerceAtLeast(0) else 0
                val rotation = if (orientationCol >= 0) cursor.getInt(orientationCol) else 0
                val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                val dateModified = if (dateModifiedCol >= 0) cursor.getLong(dateModifiedCol) else 0L
                val clipType = if (tab == PickerMediaTab.VIDEOS) ClipType.VIDEO else ClipType.IMAGE
                results.add(
                    DeviceMediaItem(
                        id = id,
                        uri = uri,
                        name = rawName?.takeIf { it.isNotBlank() } ?: "media_$id",
                        mimeType = mime,
                        durationMs = duration,
                        width = width,
                        height = height,
                        rotationDegrees = rotation,
                        dateAddedSec = dateAdded,
                        dateModifiedSec = dateModified,
                        type = clipType
                    )
                )
            }
        }
    } catch (e: SecurityException) {
        Log.w("DeviceMediaPicker", "Permission denied while querying $tab: ${e.message}")
    } catch (e: Exception) {
        Log.w("DeviceMediaPicker", "MediaStore query failed for $tab: ${e.message}")
    }
    // Newest first even if a provider ignored the sort clause.
    // No `return` here: this lambda is not inline, so a non-local return
    // would not compile. The last expression is the function result.
    sortDeviceMediaNewestFirst(results)
}

/**
 * In-memory cache + OS thumbnail loader for picker video cells.
 * Prefers Android's hardware-cached [android.content.ContentResolver.loadThumbnail]
 * on API 29+, falling back to the app's existing [TimelineThumbnailCache] /
 * [MediaMetadataRetriever] on older versions or provider failures.
 */
object PickerVideoThumbnailLoader {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }

    suspend fun load(
        context: Context,
        item: DeviceMediaItem,
        sizePx: Int = 256
    ): Bitmap? = withContext(Dispatchers.IO) {
        val key = "${item.uri}@$sizePx"
        synchronized(cache) { cache.get(key) }?.let { return@withContext it }

        val parsed = Uri.parse(item.uri)
        val bmp: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                context.contentResolver.loadThumbnail(
                    parsed,
                    Size(sizePx, sizePx),
                    CancellationSignal()
                )
            } catch (_: Exception) {
                null
            }
        } else {
            @Suppress("DEPRECATION")
            try {
                MediaStore.Video.Thumbnails.getThumbnail(
                    context.contentResolver,
                    item.id,
                    MediaStore.Video.Thumbnails.MINI_KIND,
                    null
                )
            } catch (_: Exception) {
                null
            }
        } ?: try {
            val clip = MediaClip(
                id = "picker_${item.id}",
                name = item.name,
                uri = item.uri,
                durationMs = item.durationMs.coerceAtLeast(1L),
                trimStartMs = 0L,
                trimEndMs = item.durationMs.coerceAtLeast(1L),
                trackIndex = 0,
                type = ClipType.VIDEO
            )
            TimelineThumbnailCache.frameFor(context, clip, 0L, sizePx, sizePx)
        } catch (_: Exception) {
            null
        }

        if (bmp != null) {
            synchronized(cache) { cache.put(key, bmp) }
        }
        bmp
    }
}
