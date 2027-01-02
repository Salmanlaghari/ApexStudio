package com.apexstudio.app.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import com.apexstudio.app.domain.model.WatermarkPngDesign
import java.io.File
import java.io.FileOutputStream

/**
 * Renders each built-in PNG-style watermark design to an app-private PNG bitmap, in-app,
 * with no external assets or network. The bitmap is written to the cache dir so the
 * export engine can reference it via a file URI. Regenerated on demand (cheap, small).
 *
 * Styles: badge | gradient | outline | glass | neon | gold | mono | minimal | rounded | shadow.
 * Every design renders only the text "ApexStudio".
 */
object WatermarkPngBitmapStore {
    private const val CACHE_NAME = "apex_watermark_design_%s.png"

    private val memoryCache = android.util.LruCache<String, Bitmap>(8)

    /**
     * Returns the rendered PNG bitmap of [design] for the live preview.
     * Cached per design id; the preview and export both draw this same bitmap.
     */
    fun bitmap(context: Context, design: WatermarkPngDesign): Bitmap? {
        memoryCache.get(design.id)?.let { cached ->
            if (!cached.isRecycled) return cached
            memoryCache.remove(design.id)
        }
        return try {
            renderBitmap(design).also { memoryCache.put(design.id, it) }
        } catch (t: Throwable) {
            null
        }
    }

    /** Returns a file:// URI for the rendered PNG of [design], generating it if needed. */
    fun renderedUri(context: Context, design: WatermarkPngDesign): String {
        val file = File(context.cacheDir, CACHE_NAME.format(design.id))
        if (!file.exists() || file.length() == 0L) {
            renderToFile(design, file)
        }
        return Uri.fromFile(file).toString()
    }

    private fun renderToFile(design: WatermarkPngDesign, file: File) {
        val bitmap = renderBitmap(design)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
        }
        bitmap.recycle()
    }

    private fun renderBitmap(design: WatermarkPngDesign): Bitmap {
        val width = 512
        val height = 128
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

        val cx = width.toFloat() / 2f
        val cy = height.toFloat() / 2f
        val rect = RectF(16f, 16f, (width - 16).toFloat(), (height - 16).toFloat())

        val base = when (design.style) {
            "badge" -> Color.parseColor("#7F52FF")
            "gradient" -> Color.parseColor("#BC6C25")
            "outline" -> Color.TRANSPARENT
            "glass" -> Color.parseColor("#7F52FF")
            "neon" -> Color.parseColor("#00F0FF")
            "gold" -> Color.parseColor("#FFD700")
            "mono" -> Color.WHITE
            "minimal" -> Color.parseColor("#7F52FF")
            "rounded" -> Color.parseColor("#7F52FF")
            "shadow" -> Color.parseColor("#7F52FF")
            else -> Color.parseColor("#7F52FF")
        }

        // Drop shadow for shadow style.
        if (design.style == "shadow") {
            paint.color = Color.parseColor("#66000000")
            canvas.drawRoundRect(
                RectF(20f, 20f, (width - 12).toFloat(), (height - 12).toFloat()),
                16f, 16f, paint
            )
        }

        // Fill / stroke.
        if (design.style == "outline") {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 6f
            paint.color = base
            canvas.drawRoundRect(rect, 20f, 20f, paint)
        } else if (design.style == "glass") {
            paint.style = Paint.Style.FILL
            paint.color = base
            paint.alpha = 115
            canvas.drawRoundRect(rect, 24f, 24f, paint)
            // subtle border
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f
            paint.color = Color.WHITE
            paint.alpha = 90
            canvas.drawRoundRect(rect, 24f, 24f, paint)
        } else if (design.style == "minimal") {
            paint.style = Paint.Style.FILL
            paint.color = base
            paint.alpha = 64
            canvas.drawRoundRect(rect, 14f, 14f, paint)
        } else if (design.style == "gradient") {
            paint.style = Paint.Style.FILL
            paint.shader = android.graphics.LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                Color.parseColor("#7F52FF"), Color.parseColor("#00C2FF"),
                android.graphics.Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, 20f, 20f, paint)
            paint.shader = null
        } else if (design.style == "neon") {
            paint.style = Paint.Style.FILL
            paint.color = Color.TRANSPARENT
            canvas.drawRoundRect(rect, 20f, 20f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4f
            paint.color = base
            paint.alpha = 255
            canvas.drawRoundRect(rect, 20f, 20f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f
            paint.color = base
            paint.alpha = 120
            canvas.drawRoundRect(rect, 20f, 20f, paint)
        } else if (design.style == "rounded") {
            paint.style = Paint.Style.FILL
            paint.color = base
            canvas.drawRoundRect(rect, 44f, 44f, paint)
        } else {
            // badge / gradient / gold / mono / default: solid fill
            paint.style = Paint.Style.FILL
            paint.color = base
            paint.alpha = 255
            val radius = if (design.style == "rounded") 44f else 20f
            canvas.drawRoundRect(rect, radius, radius, paint)
        }

        // Text "ApexStudio" centred.
        paint.style = Paint.Style.FILL
        val textColor = when {
            design.style == "mono" -> Color.BLACK
            else -> Color.WHITE
        }
        paint.color = textColor
        paint.textSize = 44f
        paint.textAlign = Paint.Align.CENTER
        val bounds = android.graphics.Rect()
        paint.getTextBounds("ApexStudio", 0, "ApexStudio".length, bounds)
        canvas.drawText(
            "ApexStudio",
            cx,
            cy + (bounds.height() / 2f).toFloat(),
            paint
        )
        return bitmap
    }

    // Keep file small; cache dir files are cleared by the OS when low on storage.
}
