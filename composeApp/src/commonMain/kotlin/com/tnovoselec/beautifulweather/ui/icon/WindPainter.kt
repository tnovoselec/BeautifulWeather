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
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class WindStreamline(
    val points: List<Offset>,
    val alpha: Float,
)

data class WindFrame(
    val streamlines: List<WindStreamline>,
    val strokeWidth: Float,
)

/**
 * Pure Kotlin geometry for the Wind icon: 3 sweeping horizontal streamlines with curled
 * spiral tips (top upward, middle upward, bottom downward) animating smoothly across the canvas.
 *
 * Satisfies REQ-401, REQ-403, and REQ-409 (fixes legacy defect D1).
 */
object WindGeometry {
    private data class StreamSpec(
        val yOffsetFactor: Float,
        val startXFactor: Float,
        val endXFactor: Float,
        val curlRadiusFactor: Float,
        val curlUpward: Boolean,
        val phaseOffset: Float,
    )

    private val SPECS = listOf(
        StreamSpec(
            yOffsetFactor = -0.14f,
            startXFactor = -0.30f,
            endXFactor = 0.14f,
            curlRadiusFactor = 0.060f,
            curlUpward = true,
            phaseOffset = 0.0f,
        ),
        StreamSpec(
            yOffsetFactor = 0.0f,
            startXFactor = -0.34f,
            endXFactor = 0.24f,
            curlRadiusFactor = 0.072f,
            curlUpward = true,
            phaseOffset = 0.33f,
        ),
        StreamSpec(
            yOffsetFactor = 0.14f,
            startXFactor = -0.26f,
            endXFactor = 0.16f,
            curlRadiusFactor = 0.060f,
            curlUpward = false,
            phaseOffset = 0.66f,
        ),
    )

    private const val LINE_SAMPLES = 16
    private const val CURL_SAMPLES = 14

    fun compute(size: Size, state: WeatherIconState.Wind): WindFrame? {
        if (!size.width.isFinite() || !size.height.isFinite() || size.width <= 0f || size.height <= 0f) {
            return null
        }

        val dimension = min(size.width, size.height)
        val center = Offset(size.width / 2f, size.height / 2f)
        val phaseRad = state.phase.toDouble() * 2.0 * PI

        val streamlines = SPECS.mapIndexed { index, spec ->
            val gustShift = (sin(phaseRad + spec.phaseOffset * 2.0 * PI) * 0.032f * dimension).toFloat()
            val yBase = center.y + spec.yOffsetFactor * dimension
            val startX = center.x + spec.startXFactor * dimension + gustShift
            val endX = center.x + spec.endXFactor * dimension + gustShift
            val curlRadius = spec.curlRadiusFactor * dimension
            val rippleAmp = 0.012f * dimension

            val fullPath = ArrayList<Offset>(LINE_SAMPLES + CURL_SAMPLES)

            // Horizontal rippled shaft leading cleanly into the bottom/top of the spiral curl.
            for (i in 0 until LINE_SAMPLES) {
                val u = i.toFloat() / (LINE_SAMPLES - 1).toFloat()
                val x = startX + (endX - startX) * u
                val taper = 1f - u // Taper ripple to 0 at curl tangent so join is smooth.
                val ripple = sin(u.toDouble() * 2.0 * PI - phaseRad + index).toFloat() * rippleAmp * taper
                fullPath.add(Offset(x, yBase + ripple))
            }

            // 255-degree spiral curl at the right tip (upward or downward).
            val curlCenterY = if (spec.curlUpward) yBase - curlRadius else yBase + curlRadius
            val curlCenterX = endX
            val startDeg = if (spec.curlUpward) 90.0 else -90.0
            val sweepDeg = if (spec.curlUpward) -255.0 else 255.0

            for (i in 1..CURL_SAMPLES) {
                val u = i.toFloat() / CURL_SAMPLES.toFloat()
                val angleRad = degreesToRadians(startDeg + sweepDeg * u)
                val r = curlRadius * (1f - 0.14f * u)
                val x = curlCenterX + (cos(angleRad) * r).toFloat()
                val y = curlCenterY + (sin(angleRad) * r).toFloat()
                fullPath.add(Offset(x, y))
            }

            // Gentle breathing/gust alpha modulation so all 3 streamlines remain visible while flowing.
            val localPhase = WeatherIconState.wrapMod(state.phase + spec.phaseOffset, 1f)
            val alpha = 0.65f + 0.35f * ((1f + sin(localPhase.toDouble() * 2.0 * PI).toFloat()) / 2f)

            WindStreamline(
                points = fullPath,
                alpha = alpha.coerceIn(0f, 1f),
            )
        }

        return WindFrame(
            streamlines = streamlines,
            strokeWidth = ICON_STROKE_WIDTH_FACTOR * dimension,
        )
    }
}

fun DrawScope.drawWind(
    state: WeatherIconState.Wind,
    strokeColor: Color,
) {
    val frame = WindGeometry.compute(size, state) ?: return
    val stroke = Stroke(
        width = frame.strokeWidth,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
    )

    frame.streamlines.forEach { streamline ->
        if (streamline.points.size >= 2) {
            val path = Path().apply {
                val first = streamline.points.first()
                moveTo(first.x, first.y)
                for (i in 1 until streamline.points.size) {
                    val pt = streamline.points[i]
                    lineTo(pt.x, pt.y)
                }
            }
            drawPath(
                path = path,
                color = strokeColor.copy(alpha = strokeColor.alpha * streamline.alpha),
                style = stroke,
            )
        }
    }
}
