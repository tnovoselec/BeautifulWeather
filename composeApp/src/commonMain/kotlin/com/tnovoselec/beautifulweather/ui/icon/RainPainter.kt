package com.tnovoselec.beautifulweather.ui.icon

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.min
import kotlin.math.sin

data class RainDropAnchors(
    val drop1: Offset,
    val drop2: Offset,
    val drop3: Offset,
    val usedP1c1: Offset,
    val usedP1c2: Offset,
    val usedP2c1: Offset,
    val usedP2c2: Offset,
)

data class RainFrame(
    val cloudShape: CloudShape,
    val anchors: RainDropAnchors,
    val activeDropIndex: Int,
    val dropCenter: Offset,
    val dropTip: Offset,
    val dropRadius: Float,
    val cloudStrokeWidth: Float,
    val dropStrokeWidth: Float,
)

/**
 * Pure Kotlin geometry for the Rain icon.
 *
 * Fixes legacy defect D6:
 * 1. Uses distinct `p1c1`/`p1c2` and `p2c1`/`p2c2` control points for drop anchor math.
 * 2. Derives drop anchors, travel distance, and teardrop radius strictly from current [Size]
 *    so resizing scales proportionally with zero stale cached coordinates.
 *
 * Satisfies REQ-403 and REQ-407.
 */
object RainGeometry {
    const val DROP_RADIUS_FACTOR: Float = 0.025f
    const val DROP_STROKE_FACTOR: Float = 0.015f
    const val DROP_FALL_TRAVEL_FACTOR: Float = 0.24f
    private const val INNER_Y_RADIUS_FACTOR: Float = 0.1041667f

    fun computeDropAnchors(
        cloud: CloudShape,
        center: Offset,
        dimension: Float,
        count: Float,
    ): RainDropAnchors {
        val c = count.toDouble()
        val innerR = INNER_Y_RADIUS_FACTOR * dimension
        val offset = CloudGeometry.OFFSET_DEFAULT * dimension

        val p1y = (innerR * sin(degreesToRadians(80.0 + 0.111 * c)) + center.y).toFloat()
        val p2y = ((innerR + offset * c) * sin(degreesToRadians(120.0 + 0.222 * c)) + center.y).toFloat()

        val p1c1 = cloud.p1c1
        val p1c2 = cloud.p1c2
        val value1 = p1c2.y - ((p1c1.y + p1y) / 2f)
        val drop1 = Offset(
            x = p1c2.x,
            y = p1c2.y - value1 / 2f,
        )

        val p2c1 = cloud.p2c1
        val p2c2 = cloud.p2c2
        val value2 = p2c2.y - ((p2c1.y + p2y) / 2f)
        val drop2 = Offset(
            x = p2c2.x,
            y = p2c2.y - value2 / 2f,
        )

        val drop3 = Offset(
            x = (drop1.x + drop2.x) / 2f,
            y = (drop1.y + drop2.y) / 2f,
        )

        return RainDropAnchors(
            drop1 = drop1,
            drop2 = drop2,
            drop3 = drop3,
            usedP1c1 = p1c1,
            usedP1c2 = p1c2,
            usedP2c1 = p2c1,
            usedP2c2 = p2c2,
        )
    }

    fun compute(size: Size, state: WeatherIconState.Rain): RainFrame? {
        if (!size.width.isFinite() || !size.height.isFinite() || size.width <= 0f || size.height <= 0f) {
            return null
        }

        val dimension = min(size.width, size.height)
        val center = Offset(size.width / 2f, size.height / 2f)
        val cloudShape = CloudGeometry.compute(center, dimension, state.cloudCount)

        // Compute drop anchors freshly from current Size using reference phase 0f so drops
        // always originate beneath the cloud and scale linearly on any resize.
        val referenceCloud = CloudGeometry.compute(center, dimension, count = 0f)
        val anchors = computeDropAnchors(referenceCloud, center, dimension, count = 0f)

        val origin = when (state.activeDropIndex) {
            0 -> anchors.drop1
            1 -> anchors.drop2
            else -> anchors.drop3
        }
        val dropRadius = DROP_RADIUS_FACTOR * dimension
        val fallOffset = DROP_FALL_TRAVEL_FACTOR * dimension * state.fallProgress
        val dropCenter = Offset(origin.x, origin.y + fallOffset)
        val dropTip = Offset(origin.x, dropCenter.y - 2f * dropRadius)

        return RainFrame(
            cloudShape = cloudShape,
            anchors = anchors,
            activeDropIndex = state.activeDropIndex,
            dropCenter = dropCenter,
            dropTip = dropTip,
            dropRadius = dropRadius,
            cloudStrokeWidth = ICON_STROKE_WIDTH_FACTOR * dimension,
            dropStrokeWidth = DROP_STROKE_FACTOR * dimension,
        )
    }
}

fun DrawScope.drawRain(
    state: WeatherIconState.Rain,
    strokeColor: Color,
) {
    val frame = RainGeometry.compute(size, state) ?: return
    val r = frame.dropRadius
    val cx = frame.dropCenter.x
    val cy = frame.dropCenter.y

    val dropPath = Path().apply {
        arcTo(
            rect = Rect(cx - r, cy - r, cx + r, cy + r),
            startAngleDegrees = 180f,
            sweepAngleDegrees = -180f,
            forceMoveTo = true,
        )
        lineTo(frame.dropTip.x, frame.dropTip.y)
        close()
    }

    drawPath(path = dropPath, color = strokeColor, style = Fill)
    drawPath(
        path = dropPath,
        color = strokeColor,
        style = Stroke(
            width = frame.dropStrokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )

    drawPath(
        path = frame.cloudShape.toPath(),
        color = strokeColor,
        style = Stroke(
            width = frame.cloudStrokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )
}
