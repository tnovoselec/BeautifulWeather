package com.tnovoselec.beautifulweather.ui.icon

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.min

data class CloudFrame(
    val shape: CloudShape,
    val strokeWidth: Float,
)

/**
 * Pure Kotlin cloud frame builder delegating to [CloudGeometry].
 * Satisfies REQ-403 and REQ-406.
 */
object CloudFrameBuilder {
    fun compute(size: Size, state: WeatherIconState.Cloud): CloudFrame? {
        if (!size.width.isFinite() || !size.height.isFinite() || size.width <= 0f || size.height <= 0f) {
            return null
        }

        val dimension = min(size.width, size.height)
        val center = Offset(size.width / 2f, size.height / 2f)
        return CloudFrame(
            shape = CloudGeometry.compute(center, dimension, state.count),
            strokeWidth = ICON_STROKE_WIDTH_FACTOR * dimension,
        )
    }
}

fun DrawScope.drawCloud(
    state: WeatherIconState.Cloud,
    strokeColor: Color,
) {
    val frame = CloudFrameBuilder.compute(size, state) ?: return
    drawPath(
        path = frame.shape.toPath(),
        color = strokeColor,
        style = Stroke(
            width = frame.strokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )
}
