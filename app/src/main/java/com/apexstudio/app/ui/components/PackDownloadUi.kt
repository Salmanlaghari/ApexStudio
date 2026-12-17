package com.apexstudio.app.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.ui.theme.EditorPalette

/**
 * One easy download logic for every on-demand pack (Prince, 17 Dec 2026):
 * sab items dikhen, preview blur type jab tak download na ho, click par
 * circle progress ke saath download, phir saaf usable look.
 */

/** Circle progress with % in the middle — used for every pack download. */
@Composable
fun CircleDownloadProgress(
    percent: Int?,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    testTag: String? = null
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (percent == null) {
            CircularProgressIndicator(
                modifier = Modifier.fillMaxSize().padding(3.dp),
                color = EditorPalette.NeonCyan,
                trackColor = Color.White.copy(alpha = 0.25f),
                strokeWidth = 3.dp
            )
        } else {
            CircularProgressIndicator(
                progress = { percent.coerceIn(0, 100) / 100f },
                modifier = Modifier.fillMaxSize().padding(3.dp),
                color = EditorPalette.NeonCyan,
                trackColor = Color.White.copy(alpha = 0.25f),
                strokeWidth = 3.dp
            )
            Text(
                text = "${percent.coerceIn(0, 100)}%",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** Small download badge shown on a locked (blurred) preview tile. */
@Composable
fun DownloadBadge(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Download,
            contentDescription = "Download",
            tint = EditorPalette.NeonCyan,
            modifier = Modifier.size(size * 0.58f)
        )
    }
}

/**
 * Blur the preview while the item is not downloaded. Modifier.blur needs
 * API 31+ (no-op below); the thumbnail itself is low-res and the scrim in
 * [BlurLockOverlay] keeps the locked look on older phones too.
 */
fun Modifier.blurWhenLocked(locked: Boolean): Modifier =
    if (locked) this.blur(9.dp) else this

/** Scrim + badge/circle over a locked preview; nothing once downloaded. */
@Composable
fun BlurLockOverlay(
    downloaded: Boolean,
    progressPercent: Int?,
    downloading: Boolean,
    modifier: Modifier = Modifier
) {
    if (downloaded) return
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f)),
        contentAlignment = Alignment.Center
    ) {
        if (downloading) {
            CircleDownloadProgress(percent = progressPercent)
        } else {
            DownloadBadge()
        }
    }
}

private val sheetCache = LruCache<String, ImageBitmap>(8)

/** Decode one bundled preview sprite sheet (assets/pack-previews). Disk IO. */
fun loadPreviewSheet(context: Context, sheetName: String): ImageBitmap? {
    sheetCache.get(sheetName)?.let { return it }
    return try {
        val bitmap = context.assets.open("pack-previews/$sheetName").use {
            BitmapFactory.decodeStream(it)
        } ?: return null
        bitmap.asImageBitmap().also { sheetCache.put(sheetName, it) }
    } catch (_: Exception) {
        null
    }
}

/** Sheet file for a global catalog index (16 cols x 16 rows per sheet). */
fun previewSheetIndex(index: Int, cols: Int = 16): Int {
    val safeCols = if (cols > 0) cols else 16
    return index / (safeCols * 16)
}

/**
 * Draw one real thumbnail cell from a preview sprite sheet.
 * [index] is the global catalog index; [sheetBitmap] must be the sheet
 * returned by [previewSheetIndex] for that index.
 */
@Composable
fun PackPreviewSprite(
    sheetBitmap: ImageBitmap?,
    index: Int,
    cell: Int = 96,
    cols: Int = 16,
    modifier: Modifier = Modifier
) {
    val elevated = EditorPalette.BgElevated
    Canvas(modifier = modifier.background(elevated)) {
        val bitmap = sheetBitmap ?: return@Canvas
        val safeCols = if (cols > 0) cols else 16
        val safeCell = if (cell > 0) cell else 96
        val local = index % (safeCols * 16)
        val col = local % safeCols
        val row = local / safeCols
        drawImage(
            image = bitmap,
            srcOffset = IntOffset(col * safeCell, row * safeCell),
            srcSize = IntSize(safeCell, safeCell),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
        )
    }
}
