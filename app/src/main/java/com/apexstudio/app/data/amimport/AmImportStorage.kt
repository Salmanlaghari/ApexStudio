package com.apexstudio.app.data.amimport

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

/**
 * App-private storage for one import: embedded media files are copied
 * into `filesDir/imported-projects/<import-id>/` and solid shapes /
 * the scene background are drawn to PNG pictures there, so the
 * imported project is fully self-contained and works offline.
 * File names arriving here are already reduced to a sanitised
 * basename by [AmProjectImporter]; they are re-checked against the
 * target directory before any write, so a crafted entry name can
 * never escape the import folder.
 *
 * All methods block on IO — call off the main thread (the importer
 * already requires that).
 */
class AmImportStorage(context: Context) : AmProjectImporter.AmImportSink {

    private val dir: File = File(
        context.applicationContext.filesDir,
        "imported-projects/${UUID.randomUUID()}"
    )

    /** Delete everything this import stored (failed/abandoned import). */
    fun cleanup() {
        runCatching { dir.deleteRecursively() }
    }

    override fun storeMedia(fileName: String, input: InputStream): String? {
        val safeName = AmProjectImporter.sanitisedBasename(fileName) ?: return null
        var targetFile: File? = null
        return runCatching {
            if (!dir.exists()) dir.mkdirs()
            var target = File(dir, safeName)
            targetFile = target
            var counter = 1
            while (target.exists()) {
                val stem = safeName.substringBeforeLast('.', safeName)
                val ext = safeName.substringAfterLast('.', "")
                target = File(dir, if (ext.isBlank()) "$stem-$counter" else "$stem-$counter.$ext")
                targetFile = target
                counter++
            }
            // Defence in depth: the final path must stay inside dir.
            check(target.canonicalPath.startsWith(dir.canonicalPath + File.separator))
            FileOutputStream(target).use { out -> input.copyTo(out, 64 * 1024) }
            Uri.fromFile(target).toString()
        }.getOrElse { e ->
            // Never leave a partial file behind.
            runCatching { targetFile?.delete() }
            // Size-cap failures must abort the whole import, not be
            // swallowed as one missing file.
            if (e is AmProjectImporter.TooLargeException) throw e
            null
        }
    }

    override fun storeShapeImage(spec: AmProjectImporter.AmShapeImageSpec): String? {
        return runCatching {
            if (!dir.exists()) dir.mkdirs()
            val aspect = spec.aspect.coerceIn(0.05f, 20f)
            val width: Int
            val height: Int
            if (aspect >= 1f) {
                width = 640
                height = (640f / aspect).toInt().coerceIn(16, 640)
            } else {
                height = 640
                width = (640f * aspect).toInt().coerceIn(16, 640)
            }
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(bitmap)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = spec.fillArgb.toInt()
                    style = Paint.Style.FILL
                    val start = spec.gradientStartArgb
                    val end = spec.gradientEndArgb
                    if (start != null && end != null) {
                        shader = LinearGradient(
                            0f, 0f, 0f, height.toFloat(),
                            start.toInt(), end.toInt(), Shader.TileMode.CLAMP
                        )
                    }
                }
                val rect = RectF(0f, 0f, width.toFloat(), height.toFloat())
                when (spec.kind) {
                    "circle" -> canvas.drawOval(rect, paint)
                    "roundrect" -> {
                        val radius = spec.cornerRadiusFraction.coerceIn(0f, 0.5f) * width
                        canvas.drawRoundRect(rect, radius, radius, paint)
                    }
                    "triangle" -> {
                        val path = Path().apply {
                            moveTo(width / 2f, 0f)
                            lineTo(width.toFloat(), height.toFloat())
                            lineTo(0f, height.toFloat())
                            close()
                        }
                        canvas.drawPath(path, paint)
                    }
                    "line" -> {
                        val barHeight = (height * 0.08f).coerceAtLeast(4f)
                        canvas.drawRect(
                            0f, (height - barHeight) / 2f,
                            width.toFloat(), (height + barHeight) / 2f, paint
                        )
                    }
                    else -> canvas.drawRect(rect, paint)
                }
                val target = File(dir, "shape-${UUID.randomUUID()}.png")
                val encoded = FileOutputStream(target).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                if (!encoded || target.length() == 0L) {
                    target.delete()
                    null
                } else {
                    Uri.fromFile(target).toString()
                }
            } finally {
                bitmap.recycle()
            }
        }.getOrNull()
    }
}
