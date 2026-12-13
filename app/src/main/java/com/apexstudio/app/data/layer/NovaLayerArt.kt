package com.apexstudio.app.data.layer

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class NovaShape(val label: String) {
    CIRCLE("Circle"),
    SQUARE("Square"),
    ROUNDED("Rounded"),
    RECTANGLE("Rectangle"),
    TRIANGLE("Triangle"),
    DIAMOND("Diamond"),
    PENTAGON("Pentagon"),
    HEXAGON("Hexagon")
}

enum class NovaElement(val label: String) {
    SOLID("Solid"),
    LIGHT("Light"),
    NULL_LAYER("Null Layer"),
    CAMERA("Camera")
}

enum class NovaTitleTemplate(val label: String, val description: String) {
    GLITCH_INTRO(
        "Glitch Intro",
        "Bold title with digital glitch slices and RGB split that resolves into clean text."
    ),
    NEON_SIGN(
        "Neon Sign",
        "Glowing neon tube title that flickers on like a sign turning on at night."
    ),
    LIGHT_SWEEP(
        "Light Sweep",
        "Elegant title revealed by a soft sweep of light moving across the text."
    )
}

object NovaLayerMath {

    fun polygonPoints(
        sides: Int,
        cx: Float,
        cy: Float,
        radius: Float,
        rotationDeg: Float = -90f
    ): List<Pair<Float, Float>> {
        if (sides <= 0) return emptyList()
        return List(sides) { index ->
            val angleRad = Math.toRadians(rotationDeg.toDouble()) +
                (2.0 * PI * index / sides)
            val x = cx + radius * cos(angleRad).toFloat()
            val y = cy + radius * sin(angleRad).toFloat()
            x to y
        }
    }

    fun diamondPoints(
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float
    ): List<Pair<Float, Float>> {
        return listOf(
            cx to (cy - ry),
            (cx + rx) to cy,
            cx to (cy + ry),
            (cx - rx) to cy
        )
    }

    fun trianglePoints(
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float
    ): List<Pair<Float, Float>> {
        return listOf(
            cx to (cy - ry),
            (cx + rx) to (cy + ry),
            (cx - rx) to (cy + ry)
        )
    }

    fun cameraKeyframes(kind: String): List<Triple<Long, Float, Float>> {
        return when (kind) {
            "zoom-out" -> listOf(
                Triple(0L, 1.35f, 0f),
                Triple(4000L, 1f, 0f)
            )
            "pan-left" -> listOf(
                Triple(0L, 1.2f, 0.08f),
                Triple(4000L, 1.2f, -0.08f)
            )
            "pan-right" -> listOf(
                Triple(0L, 1.2f, -0.08f),
                Triple(4000L, 1.2f, 0.08f)
            )
            "zoom-in" -> listOf(
                Triple(0L, 1f, 0f),
                Triple(4000L, 1.35f, 0f)
            )
            else -> listOf(
                Triple(0L, 1f, 0f),
                Triple(4000L, 1.35f, 0f)
            )
        }
    }

    fun shapeSides(shape: NovaShape): Int {
        return when (shape) {
            NovaShape.PENTAGON -> 5
            NovaShape.HEXAGON -> 6
            NovaShape.TRIANGLE -> 3
            NovaShape.DIAMOND -> 4
            else -> 0
        }
    }
}
