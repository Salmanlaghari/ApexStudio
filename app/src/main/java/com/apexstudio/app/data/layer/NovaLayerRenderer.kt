package com.apexstudio.app.data.layer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Original shape / solid / light / null artwork, rendered to a PNG in
 * app storage and added as a normal overlay clip — so the existing
 * preview, timeline lane, tap-to-edit and export PiP path all apply
 * unchanged (preview = export by construction).
 */
object NovaLayerRenderer {

    fun renderShape(context: Context, shape: NovaShape, colorArgb: Int): File {
        val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorArgb; style = Paint.Style.FILL }
        val cx = 256f; val cy = 256f; val r = 220f
        when (shape) {
            NovaShape.CIRCLE -> canvas.drawCircle(cx, cy, r, paint)
            NovaShape.SQUARE -> canvas.drawRect(cx - r, cy - r, cx + r, cy + r, paint)
            NovaShape.ROUNDED -> canvas.drawRoundRect(RectF(cx - r, cy - r, cx + r, cy + r), 72f, 72f, paint)
            NovaShape.RECTANGLE -> canvas.drawRect(cx - r, cy - r * 0.55f, cx + r, cy + r * 0.55f, paint)
            NovaShape.TRIANGLE -> canvas.drawPath(pathOf(NovaLayerMath.trianglePoints(cx, cy, r, r)), paint)
            NovaShape.DIAMOND -> canvas.drawPath(pathOf(NovaLayerMath.diamondPoints(cx, cy, r, r)), paint)
            NovaShape.PENTAGON, NovaShape.HEXAGON ->
                canvas.drawPath(pathOf(NovaLayerMath.polygonPoints(NovaLayerMath.shapeSides(shape), cx, cy, r)), paint)
        }
        return save(context, bmp, "shape-${shape.name.lowercase()}")
    }

    fun renderSolid(context: Context, colorArgb: Int): File {
        val bmp = Bitmap.createBitmap(512, 288, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawColor(colorArgb)
        return save(context, bmp, "solid")
    }

    /** Soft radial glow; composited with Screen blend by the caller. */
    fun renderLight(context: Context, colorArgb: Int): File {
        val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                256f, 256f, 256f,
                intArrayOf(colorArgb, colorArgb and 0x00FFFFFF),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(256f, 256f, 256f, paint)
        return save(context, bmp, "light")
    }

    /** Invisible null layer artwork (fully transparent). */
    fun renderNull(context: Context): File {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        return save(context, bmp, "null")
    }

    private fun pathOf(points: List<Pair<Float, Float>>): Path {
        val path = Path()
        points.forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        path.close()
        return path
    }

    private fun save(context: Context, bmp: Bitmap, kind: String): File {
        val dir = File(context.filesDir, "nova_layers").apply { mkdirs() }
        val file = File(dir, "$kind-${UUID.randomUUID()}.png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }
}
