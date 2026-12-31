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
import kotlin.math.min
import kotlin.math.sin

data class MistRibbon(
    val points: List<Offset>,
    val alpha: Float,
)

data class MistFrame(
    val ribbons: List<MistRibbon>,
    val strokeWidth: Float,
)

/**
 * Pure Kotlin geometry for the Mist icon: 4 layered undulating horizontal fog ribbons
 * drifting continuously with staggered lateral sway and wave phases.
 *
 * Satisfies REQ-401, REQ-403, and REQ-409 (fixes legacy defect D1).
 */
object MistGeometry {
    private val Y_OFFSETS = floatArrayOf(-0.18f, -0.06f, 0.06f, 0.18f)
    private val WIDTH_FACTORS = floatArrayOf(0.54f, 0.66f, 0.60f, 0.48f)
    private val ALPHAS = floatArrayOf(0.75f, 1.0f, 0.90f, 0.70f)
    private const val SAMPLE_COUNT = 24

    fun compute(size: Size, state: WeatherIconState.Mist): MistFrame? {
        if (!size.width.isFinite() || !size.height.isFinite() || size.width <= 0f || size.height <= 0f) {
            return null
        }

        val dimension = min(size.width, size.height)
        val center = Offset(size.width / 2f, size.height / 2f)
        val waveAmplitude = 0.022f * dimension
        val swayAmplitude = 0.045f * dimension
        val phaseRad = state.phase.toDouble() * 2.0 * PI

        val ribbons = List(Y_OFFSETS.size) { index ->
            val ribbonWidth = WIDTH_FACTORS[index] * dimension
            val lateralSway = (sin(phaseRad + index * 1.25) * swayAmplitude).toFloat()
            val startX = center.x - ribbonWidth / 2f + lateralSway
            val baseY = center.y + Y_OFFSETS[index] * dimension

            val points = List(SAMPLE_COUNT) { step ->
                val u = step.toFloat() / (SAMPLE_COUNT - 1).toFloat()
                val x = startX + u * ribbonWidth
                val wave = sin(u.toDouble() * 2.0 * PI * 1.5 - phaseRad + index * 0.85).toFloat()
                val y = baseY + wave * waveAmplitude
                Offset(x, y)
            }

            MistRibbon(
                points = points,
                alpha = ALPHAS[index],
            )
        }

        return MistFrame(
            ribbons = ribbons,
            strokeWidth = ICON_STROKE_WIDTH_FACTOR * dimension,
        )
    }
}

fun DrawScope.drawMist(
    state: WeatherIconState.Mist,
    strokeColor: Color,
) {
    val frame = MistGeometry.compute(size, state) ?: return
    val stroke = Stroke(
        width = frame.strokeWidth,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
    )

    frame.ribbons.forEach { ribbon ->
        if (ribbon.points.size >= 2) {
            val path = Path().apply {
                val first = ribbon.points.first()
                moveTo(first.x, first.y)
                for (i in 1 until ribbon.points.size) {
                    val pt = ribbon.points[i]
                    lineTo(pt.x, pt.y)
                }
            }
            drawPath(
                path = path,
                color = strokeColor.copy(alpha = strokeColor.alpha * ribbon.alpha),
                style = stroke,
            )
        }
    }
}
