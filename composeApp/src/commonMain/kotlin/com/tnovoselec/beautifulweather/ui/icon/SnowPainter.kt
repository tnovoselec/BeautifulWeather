package com.tnovoselec.beautifulweather.ui.icon

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class SnowflakeSpoke(
    val start: Offset,
    val end: Offset,
)

data class SnowflakeGlyph(
    val center: Offset,
    val alpha: Float,
    val spokes: List<SnowflakeSpoke>,
)

data class SnowFrame(
    val cloudShape: CloudShape,
    val snowflakes: List<SnowflakeGlyph>,
    val cloudStrokeWidth: Float,
    val flakeStrokeWidth: Float,
)

/**
 * Pure Kotlin geometry for the Snow icon: morphing cloud with 3 staggered falling,
 * gently swaying, slowly rotating 6-spoke crystalline snowflakes.
 *
 * Satisfies REQ-401, REQ-403, and REQ-409 (fixes legacy defect D1).
 */
object SnowGeometry {
    private val HORIZONTAL_OFFSETS = floatArrayOf(-0.16f, 0.0f, 0.16f)
    private val PHASE_OFFSETS = floatArrayOf(0f, 1f / 3f, 2f / 3f)

    fun compute(size: Size, state: WeatherIconState.Snow): SnowFrame? {
        if (!size.width.isFinite() || !size.height.isFinite() || size.width <= 0f || size.height <= 0f) {
            return null
        }

        val dimension = min(size.width, size.height)
        val center = Offset(size.width / 2f, size.height / 2f)
        val cloudCenter = Offset(center.x, center.y - 0.05f * dimension)
        val cloudShape = CloudGeometry.compute(cloudCenter, dimension * 0.94f, state.cloudCount)

        val startY = center.y + 0.16f * dimension
        val travelY = 0.24f * dimension
        val swayAmp = 0.032f * dimension
        val spokeRadius = 0.042f * dimension

        val snowflakes = List(3) { index ->
            val localPhase = WeatherIconState.wrapMod(state.fallPhase + PHASE_OFFSETS[index], 1f)
            val sway = sin(localPhase.toDouble() * 2.0 * PI + index * 1.4).toFloat() * swayAmp
            val flakeCenter = Offset(
                x = center.x + HORIZONTAL_OFFSETS[index] * dimension + sway,
                y = startY + localPhase * travelY,
            )
            val alpha = sin(localPhase.toDouble() * PI).toFloat().coerceIn(0f, 1f)

            val baseRotation = state.rotationDeg.toDouble() + index * 30.0
            val spokes = List(3) { spokeIdx ->
                val angleRad = degreesToRadians(baseRotation + spokeIdx * 60.0)
                val dx = (cos(angleRad) * spokeRadius).toFloat()
                val dy = (sin(angleRad) * spokeRadius).toFloat()
                SnowflakeSpoke(
                    start = Offset(flakeCenter.x - dx, flakeCenter.y - dy),
                    end = Offset(flakeCenter.x + dx, flakeCenter.y + dy),
                )
            }

            SnowflakeGlyph(
                center = flakeCenter,
                alpha = alpha,
                spokes = spokes,
            )
        }

        return SnowFrame(
            cloudShape = cloudShape,
            snowflakes = snowflakes,
            cloudStrokeWidth = ICON_STROKE_WIDTH_FACTOR * dimension,
            flakeStrokeWidth = 0.015f * dimension,
        )
    }
}

fun DrawScope.drawSnow(
    state: WeatherIconState.Snow,
    strokeColor: Color,
) {
    val frame = SnowGeometry.compute(size, state) ?: return

    frame.snowflakes.forEach { flake ->
        if (flake.alpha > 0.01f) {
            val color = strokeColor.copy(alpha = strokeColor.alpha * flake.alpha)
            flake.spokes.forEach { spoke ->
                drawLine(
                    color = color,
                    start = spoke.start,
                    end = spoke.end,
                    strokeWidth = frame.flakeStrokeWidth,
                    cap = StrokeCap.Round,
                )
            }
        }
    }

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
