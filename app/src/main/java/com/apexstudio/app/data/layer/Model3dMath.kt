package com.apexstudio.app.data.layer

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class Vec3(val x: Float, val y: Float, val z: Float)

data class Face(val indices: List<Int>, val shade: Float)

enum class Model3dKind(val label: String) {
    CUBE("Cube"),
    PYRAMID("Pyramid"),
    DIAMOND("Diamond"),
    PRISM("Prism")
}

object Model3dMath {

    fun vertices(kind: Model3dKind): List<Vec3> = when (kind) {
        Model3dKind.CUBE -> listOf(
            Vec3(-1f, -1f, -1f), // 0
            Vec3(1f, -1f, -1f),  // 1
            Vec3(1f, 1f, -1f),   // 2
            Vec3(-1f, 1f, -1f),  // 3
            Vec3(-1f, -1f, 1f),  // 4
            Vec3(1f, -1f, 1f),   // 5
            Vec3(1f, 1f, 1f),    // 6
            Vec3(-1f, 1f, 1f)    // 7
        )

        Model3dKind.PYRAMID -> listOf(
            Vec3(0f, 1f, 0f),    // 0 apex
            Vec3(-1f, -1f, -1f), // 1
            Vec3(1f, -1f, -1f),  // 2
            Vec3(1f, -1f, 1f),   // 3
            Vec3(-1f, -1f, 1f)   // 4
        )

        Model3dKind.DIAMOND -> listOf(
            Vec3(0f, 1.2f, 0f),  // 0 top
            Vec3(0f, -1.2f, 0f), // 1 bottom
            Vec3(0f, 0f, 1f),    // 2 equator
            Vec3(1f, 0f, 0f),    // 3 equator
            Vec3(0f, 0f, -1f),   // 4 equator
            Vec3(-1f, 0f, 0f)    // 5 equator
        )

        Model3dKind.PRISM -> listOf(
            Vec3(-1f, -1f, 1f),  // 0 front triangle
            Vec3(1f, -1f, 1f),   // 1 front triangle
            Vec3(0f, 1f, 1f),    // 2 front triangle
            Vec3(-1f, -1f, -1f), // 3 back triangle
            Vec3(1f, -1f, -1f),  // 4 back triangle
            Vec3(0f, 1f, -1f)    // 5 back triangle
        )
    }

    fun faces(kind: Model3dKind): List<Face> = when (kind) {
        Model3dKind.CUBE -> listOf(
            Face(listOf(4, 5, 6, 7), 1.0f),   // front
            Face(listOf(1, 0, 3, 2), 0.45f),  // back
            Face(listOf(5, 1, 2, 6), 0.75f),  // right
            Face(listOf(0, 4, 7, 3), 0.60f),  // left
            Face(listOf(3, 7, 6, 2), 0.85f),  // top
            Face(listOf(0, 1, 5, 4), 0.55f)   // bottom
        )

        Model3dKind.PYRAMID -> listOf(
            Face(listOf(0, 1, 2), 0.70f),
            Face(listOf(0, 2, 3), 0.90f),
            Face(listOf(0, 3, 4), 1.0f),
            Face(listOf(0, 4, 1), 0.55f),
            Face(listOf(1, 4, 3, 2), 0.45f) // base
        )

        Model3dKind.DIAMOND -> listOf(
            Face(listOf(0, 2, 3), 0.95f),
            Face(listOf(0, 3, 4), 0.75f),
            Face(listOf(0, 4, 5), 0.65f),
            Face(listOf(0, 5, 2), 0.85f),
            Face(listOf(1, 3, 2), 0.55f),
            Face(listOf(1, 4, 3), 0.45f),
            Face(listOf(1, 5, 4), 0.60f),
            Face(listOf(1, 2, 5), 0.70f)
        )

        Model3dKind.PRISM -> listOf(
            Face(listOf(0, 1, 2), 0.95f), // front triangle
            Face(listOf(4, 3, 5), 0.50f), // back triangle
            Face(listOf(0, 3, 4, 1), 0.45f), // bottom
            Face(listOf(1, 4, 5, 2), 0.75f), // right slope
            Face(listOf(2, 5, 3, 0), 0.65f)  // left slope
        )
    }

    fun rotate(v: Vec3, yawDeg: Float, pitchDeg: Float): Vec3 {
        val yawRad = (yawDeg.toDouble() * PI / 180.0).toFloat()
        val pitchRad = (pitchDeg.toDouble() * PI / 180.0).toFloat()
        val cosYaw = cos(yawRad)
        val sinYaw = sin(yawRad)
        val cosPitch = cos(pitchRad)
        val sinPitch = sin(pitchRad)

        // Yaw around Y axis
        val x1 = v.x * cosYaw + v.z * sinYaw
        val z1 = -v.x * sinYaw + v.z * cosYaw
        val y1 = v.y

        // Pitch around X axis
        val y2 = y1 * cosPitch - z1 * sinPitch
        val z2 = y1 * sinPitch + z1 * cosPitch

        return Vec3(x1, y2, z2)
    }

    fun project(v: Vec3, cx: Float, cy: Float, scale: Float): Pair<Float, Float> {
        val denom = 3.2f + v.z
        val f = if (denom == 0f) 1f else 3.2f / denom
        return Pair(cx + v.x * scale * f, cy + v.y * scale * f)
    }

    fun faceDepth(face: Face, rotated: List<Vec3>): Float {
        if (face.indices.isEmpty()) return 0f
        var sum = 0f
        for (index in face.indices) {
            sum += rotated.getOrNull(index)?.z ?: 0f
        }
        return sum / face.indices.size.toFloat()
    }

    fun boneChain(
        count: Int,
        baseX: Float,
        baseY: Float,
        length: Float,
        angleDeg: Float
    ): List<Pair<Float, Float>> {
        val safeCount = count.coerceAtLeast(0)
        if (safeCount == 0) return listOf(Pair(baseX, baseY))

        val segment = length / safeCount.toFloat()
        val rad = (angleDeg.toDouble() * PI / 180.0).toFloat()
        val dx = cos(rad) * segment
        val dy = sin(rad) * segment

        // count segments produce count + 1 joints (base through tip)
        return (0..safeCount).map { i ->
            Pair(baseX + dx * i.toFloat(), baseY + dy * i.toFloat())
        }
    }

    fun boneWaveSpots(
        jointIndex: Int,
        count: Int
    ): List<Triple<Long, Float, Float>> {
        val safeJoint = jointIndex.coerceAtLeast(0)
        val safeCount = count.coerceAtLeast(1)
        // Amplitude grows with jointIndex; count is retained for API
        // compatibility / normalisation context but growth is monotonic
        // in jointIndex for a fixed count.
        val amplitude = (safeJoint + 1).toFloat() * 5f + safeCount.toFloat() * 0f

        return (0L..2000L step 400L).map { timeMs ->
            val phase = timeMs.toFloat() * (2f * PI.toFloat() / 1000f)
            val dx = amplitude * sin(phase)
            val dy = amplitude * cos(phase) * 0.75f
            Triple(timeMs, dx, dy)
        }
    }
}
