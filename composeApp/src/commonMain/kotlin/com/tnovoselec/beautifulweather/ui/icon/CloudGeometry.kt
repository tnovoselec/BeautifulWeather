package com.tnovoselec.beautifulweather.ui.icon

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal const val ICON_STROKE_WIDTH_FACTOR: Float = 0.02083f

internal fun degreesToRadians(degrees: Double): Double = degrees * PI / 180.0

/**
 * Immutable 5-lobe cloud Bezier geometry computed at a single frame.
 * Exposes vertices and all 10 cubic control points (`p1c1..p5c2`) for reuse across
 * Cloud, Rain, Thunder, and Snow painters.
 *
 * Satisfies REQ-406.
 */
data class CloudShape(
    val v0: Offset,
    val v1: Offset,
    val v2: Offset,
    val v3: Offset,
    val v4: Offset,
    val p1c1: Offset,
    val p1c2: Offset,
    val p2c1: Offset,
    val p2c2: Offset,
    val p3c1: Offset,
    val p3c2: Offset,
    val p4c1: Offset,
    val p4c2: Offset,
    val p5c1: Offset,
    val p5c2: Offset,
) {
    val vertices: List<Offset>
        get() = listOf(v0, v1, v2, v3, v4)

    val controlPoints: List<Offset>
        get() = listOf(p1c1, p1c2, p2c1, p2c2, p3c1, p3c2, p4c1, p4c2, p5c1, p5c2)

    fun toPath(target: Path = Path()): Path {
        target.reset()
        target.moveTo(v0.x, v0.y)
        target.cubicTo(p1c1.x, p1c1.y, p1c2.x, p1c2.y, v1.x, v1.y)
        target.cubicTo(p2c1.x, p2c1.y, p2c2.x, p2c2.y, v2.x, v2.y)
        target.cubicTo(p3c1.x, p3c1.y, p3c2.x, p3c2.y, v3.x, v3.y)
        target.cubicTo(p4c1.x, p4c1.y, p4c2.x, p4c2.y, v4.x, v4.y)
        target.cubicTo(p5c1.x, p5c1.y, p5c2.x, p5c2.y, v0.x, v0.y)
        return target
    }
}

/**
 * Pure Kotlin port of legacy `Cloud.java` with floating-point precision and zero Android imports.
 * Satisfies REQ-406.
 */
object CloudGeometry {
    const val R1_DEFAULT: Float = 0.2875f
    const val R2_DEFAULT: Float = 0.2041667f
    const val OFFSET_DEFAULT: Float = 0.00023125f

    fun compute(
        center: Offset,
        dimension: Float,
        count: Float,
    ): CloudShape {
        if (!dimension.isFinite() || dimension <= 0f) {
            return CloudShape(
                v0 = center, v1 = center, v2 = center, v3 = center, v4 = center,
                p1c1 = center, p1c2 = center,
                p2c1 = center, p2c2 = center,
                p3c1 = center, p3c2 = center,
                p4c1 = center, p4c2 = center,
                p5c1 = center, p5c2 = center,
            )
        }

        val c = count.toDouble()
        val r1 = (R1_DEFAULT * dimension).toDouble()
        val r2 = (R2_DEFAULT * dimension).toDouble()
        val offset = (OFFSET_DEFAULT * dimension).toDouble()

        val a0 = degreesToRadians(0.0 + 0.222 * c)
        val a1 = degreesToRadians(80.0 + 0.111 * c)
        val a2 = degreesToRadians(120.0 + 0.222 * c)
        val a3 = degreesToRadians(200.0 + 0.222 * c)
        val a4 = degreesToRadians(280.0 + 0.222 * c)

        val v0 = Offset(
            x = (r1 * cos(a0) + center.x).toFloat(),
            y = (r2 * sin(a0) + center.y).toFloat(),
        )
        val v1 = Offset(
            x = (r1 * cos(a1) + center.x).toFloat(),
            y = (r2 * sin(a1) + center.y).toFloat(),
        )
        val v2 = Offset(
            x = (r1 * cos(a2) + center.x).toFloat(),
            y = ((r2 + offset * c) * sin(a2) + center.y).toFloat(),
        )
        val v3 = Offset(
            x = (r1 * cos(a3) + center.x).toFloat(),
            y = (r1 * sin(a3) + center.y).toFloat(),
        )
        val v4 = Offset(
            x = (r1 * cos(a4) + center.x).toFloat(),
            y = (r1 * sin(a4) + center.y).toFloat(),
        )

        val p1c1 = calculateTriangle(v0, v1, left = true)
        val p1c2 = calculateTriangle(v0, v1, left = false)
        val p2c1 = calculateTriangle(v1, v2, left = true)
        val p2c2 = calculateTriangle(v1, v2, left = false)
        val p3c1 = calculateTriangle(v2, v3, left = true)
        val p3c2 = calculateTriangle(v2, v3, left = false)
        val p4c1 = calculateTriangle(v3, v4, left = true)
        val p4c2 = calculateTriangle(v3, v4, left = false)
        val p5c1 = calculateTriangle(v4, v0, left = true)
        val p5c2 = calculateTriangle(v4, v0, left = false)

        return CloudShape(
            v0 = v0,
            v1 = v1,
            v2 = v2,
            v3 = v3,
            v4 = v4,
            p1c1 = p1c1,
            p1c2 = p1c2,
            p2c1 = p2c1,
            p2c2 = p2c2,
            p3c1 = p3c1,
            p3c2 = p3c2,
            p4c1 = p4c1,
            p4c2 = p4c2,
            p5c1 = p5c1,
            p5c2 = p5c2,
        )
    }

    fun calculateTriangle(
        a: Offset,
        b: Offset,
        left: Boolean,
    ): Offset {
        val dx = (b.x - a.x).toDouble()
        val dy = (b.y - a.y).toDouble()
        val baseAngle = atan2(dy, dx)
        val angle = if (left) baseAngle - PI / 3.0 else baseAngle - PI / 1.5
        val sideDist = 0.45 * hypot(dx, dy)
        val anchor = if (left) a else b
        return Offset(
            x = (cos(angle) * sideDist + anchor.x).toFloat(),
            y = (sin(angle) * sideDist + anchor.y).toFloat(),
        )
    }

    fun p1c1(center: Offset, dimension: Float, count: Float): Offset =
        compute(center, dimension, count).p1c1

    fun p1c2(center: Offset, dimension: Float, count: Float): Offset =
        compute(center, dimension, count).p1c2

    fun p2c1(center: Offset, dimension: Float, count: Float): Offset =
        compute(center, dimension, count).p2c1

    fun p2c2(center: Offset, dimension: Float, count: Float): Offset =
        compute(center, dimension, count).p2c2

    fun p5c1(center: Offset, dimension: Float, count: Float): Offset =
        compute(center, dimension, count).p5c1
}
