package com.tnovoselec.beautifulweather.ui.icon

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

data class MoonFrame(
    val center: Offset,
    val radius: Float,
    val strokeWidth: Float,
    val startAngleDeg: Float,
    val sweepAngleDeg: Float,
    val endAngleDeg: Float,
    val arcStart: Offset,
    val arcEnd: Offset,
    val innerControl1: Offset,
    val innerControl2: Offset,
)

/**
 * Pure Kotlin oscillating crescent moon geometry with analytical arc endpoint sampling
 * (replacing Android `PathMeasure`).
 * Satisfies REQ-403 and REQ-405.
 */
object MoonGeometry {
    const val RADIUS_FACTOR: Float = 0.2458f
    const val SWEEP_ANGLE_DEG: Float = 275f

    fun compute(size: Size, state: WeatherIconState.Moon): MoonFrame? {
        if (!size.width.isFinite() || !size.height.isFinite() || size.width <= 0f || size.height <= 0f) {
            return null
        }

        val dimension = min(size.width, size.height)
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = RADIUS_FACTOR * dimension
        val strokeWidth = ICON_STROKE_WIDTH_FACTOR * dimension

        val startAngleDeg = state.startAngleDeg
        val endAngleDeg = startAngleDeg + SWEEP_ANGLE_DEG

        val startRad = degreesToRadians(startAngleDeg.toDouble())
        val endRad = degreesToRadians(endAngleDeg.toDouble())

        // Matches legacy MoonPainter: (c, d) is arc start, (a, b) is arc end.
        val arcStart = Offset(
            x = (center.x + radius * cos(startRad)).toFloat(),
            y = (center.y + radius * sin(startRad)).toFloat(),
        )
        val arcEnd = Offset(
            x = (center.x + radius * cos(endRad)).toFloat(),
            y = (center.y + radius * sin(endRad)).toFloat(),
        )

        val dx = (arcStart.x - arcEnd.x).toDouble()
        val dy = (arcStart.y - arcEnd.y).toDouble()
        val dangle = atan2(dy, dx) - PI / 2.0
        val sideDist = -0.6 * hypot(dx, dy)

        val offsetX = (cos(dangle) * sideDist).toFloat()
        val offsetY = (sin(dangle) * sideDist).toFloat()

        val innerControl1 = Offset(arcEnd.x + offsetX, arcEnd.y + offsetY)
        val innerControl2 = Offset(arcStart.x + offsetX, arcStart.y + offsetY)

        return MoonFrame(
            center = center,
            radius = radius,
            strokeWidth = strokeWidth,
            startAngleDeg = startAngleDeg,
            sweepAngleDeg = SWEEP_ANGLE_DEG,
            endAngleDeg = endAngleDeg,
            arcStart = arcStart,
            arcEnd = arcEnd,
            innerControl1 = innerControl1,
            innerControl2 = innerControl2,
        )
    }
}

fun DrawScope.drawMoon(
    state: WeatherIconState.Moon,
    strokeColor: Color,
) {
    val frame = MoonGeometry.compute(size, state) ?: return
    val stroke = Stroke(
        width = frame.strokeWidth,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
    )

    drawArc(
        color = strokeColor,
        startAngle = frame.startAngleDeg,
        sweepAngle = frame.sweepAngleDeg,
        useCenter = false,
        topLeft = Offset(frame.center.x - frame.radius, frame.center.y - frame.radius),
        size = Size(frame.radius * 2f, frame.radius * 2f),
        style = stroke,
    )

    val innerCurve = Path().apply {
        moveTo(frame.arcEnd.x, frame.arcEnd.y)
        cubicTo(
            frame.innerControl1.x,
            frame.innerControl1.y,
            frame.innerControl2.x,
            frame.innerControl2.y,
            frame.arcStart.x,
            frame.arcStart.y,
        )
    }
    drawPath(
        path = innerCurve,
        color = strokeColor,
        style = stroke,
    )
}
