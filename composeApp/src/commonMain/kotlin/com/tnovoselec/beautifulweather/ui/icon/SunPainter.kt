package com.tnovoselec.beautifulweather.ui.icon

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class SunRay(
    val start: Offset,
    val end: Offset,
)

data class SunFrame(
    val center: Offset,
    val circleRadius: Float,
    val strokeWidth: Float,
    val rays: List<SunRay>,
)

/**
 * Pure Kotlin geometry for the rotating 8-ray sun icon.
 * Satisfies REQ-403 and REQ-404.
 */
object SunGeometry {
    const val CIRCLE_RADIUS_FACTOR: Float = 0.20f
    const val RAY_INNER_FACTOR: Float = 0.2858f
    const val RAY_OUTER_FACTOR: Float = 0.3875f
    const val RAY_COUNT: Int = 8

    fun compute(size: Size, state: WeatherIconState.Sun): SunFrame? {
        if (!size.width.isFinite() || !size.height.isFinite() || size.width <= 0f || size.height <= 0f) {
            return null
        }

        val dimension = min(size.width, size.height)
        val center = Offset(size.width / 2f, size.height / 2f)
        val circleRadius = CIRCLE_RADIUS_FACTOR * dimension
        val innerRadius = RAY_INNER_FACTOR * dimension
        val outerRadius = RAY_OUTER_FACTOR * dimension
        val strokeWidth = ICON_STROKE_WIDTH_FACTOR * dimension

        val rays = List(RAY_COUNT) { index ->
            val angleRad = degreesToRadians(index * 45.0 + state.angleDeg.toDouble())
            val cosA = cos(angleRad).toFloat()
            val sinA = sin(angleRad).toFloat()
            SunRay(
                start = Offset(center.x + innerRadius * cosA, center.y + innerRadius * sinA),
                end = Offset(center.x + outerRadius * cosA, center.y + outerRadius * sinA),
            )
        }

        return SunFrame(
            center = center,
            circleRadius = circleRadius,
            strokeWidth = strokeWidth,
            rays = rays,
        )
    }
}

fun DrawScope.drawSun(
    state: WeatherIconState.Sun,
    strokeColor: Color,
) {
    val frame = SunGeometry.compute(size, state) ?: return
    drawCircle(
        color = strokeColor,
        radius = frame.circleRadius,
        center = frame.center,
        style = Stroke(width = frame.strokeWidth, cap = StrokeCap.Round),
    )
    frame.rays.forEach { ray ->
        drawLine(
            color = strokeColor,
            start = ray.start,
            end = ray.end,
            strokeWidth = frame.strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}
