package com.tnovoselec.beautifulweather.ui.icon

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class ThunderFrame(
    val cloudShape: CloudShape,
    val baseBoltVertices: List<Offset>,
    val activeBoltVertices: List<Offset>,
    val strokeWidth: Float,
)

/**
 * Pure Kotlin geometry and analytical polyline sub-path sampler for the Thunderstorm icon.
 *
 * Fixes legacy defect D3:
 * 1. Computes fresh 4-vertex lightning polyline per frame (zero path accumulation leak).
 * 2. Derives bolt anchor height freshly from current [Size] (resize-safe).
 * 3. Analytically samples `[tStart, tEnd]` along Euclidean arc length without Android `PathMeasure`.
 *
 * Satisfies REQ-403 and REQ-408.
 */
object ThunderGeometry {
    fun compute(size: Size, state: WeatherIconState.Thunder): ThunderFrame? {
        if (!size.width.isFinite() || !size.height.isFinite() || size.width <= 0f || size.height <= 0f) {
            return null
        }

        val dimension = min(size.width, size.height)
        val halfDim = dimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        val cloudShape = CloudGeometry.compute(center, dimension, state.cloudCount)

        val referenceP2c1Y = CloudGeometry.p2c1(center, dimension, count = 0f).y
        val boxTop = center.y - halfDim
        val localThHeight = referenceP2c1Y - boxTop
        val localStartY = localThHeight * 0.9f
        val startY = boxTop + localStartY

        val baseBoltVertices = listOf(
            Offset(center.x + halfDim * 0.04f, startY),
            Offset(center.x - halfDim * 0.10f, startY + localStartY * 0.20f),
            Offset(center.x + halfDim * 0.03f, startY + localStartY * 0.15f),
            Offset(center.x - halfDim * 0.08f, startY + localStartY * 0.30f),
        )

        val activeBoltVertices = samplePolyline(
            vertices = baseBoltVertices,
            tStart = state.tStart,
            tEnd = state.tEnd,
        )

        return ThunderFrame(
            cloudShape = cloudShape,
            baseBoltVertices = baseBoltVertices,
            activeBoltVertices = activeBoltVertices,
            strokeWidth = ICON_STROKE_WIDTH_FACTOR * dimension,
        )
    }

    /**
     * Analytically extracts the sub-polyline covering normalized arc-length interval `[tStart, tEnd]`
     * along [vertices]. Returns an empty list if `[tStart, tEnd]` is empty or polyline length is zero.
     */
    fun samplePolyline(
        vertices: List<Offset>,
        tStart: Float,
        tEnd: Float,
    ): List<Offset> {
        if (vertices.size < 2) return emptyList()
        val s = tStart.coerceIn(0f, 1f)
        val e = tEnd.coerceIn(0f, 1f)
        if (!s.isFinite() || !e.isFinite() || s >= e) return emptyList()

        val cumulative = FloatArray(vertices.size)
        for (i in 1 until vertices.size) {
            val prev = vertices[i - 1]
            val curr = vertices[i]
            val segLen = hypot((curr.x - prev.x).toDouble(), (curr.y - prev.y).toDouble()).toFloat()
            cumulative[i] = cumulative[i - 1] + segLen
        }

        val totalLength = cumulative.last()
        if (!totalLength.isFinite() || totalLength <= 0f) return emptyList()

        val startDist = s * totalLength
        val endDist = e * totalLength
        val sampled = ArrayList<Offset>(vertices.size + 1)

        for (i in 0 until vertices.lastIndex) {
            val d0 = cumulative[i]
            val d1 = cumulative[i + 1]
            val segLen = d1 - d0
            if (segLen <= 0f) continue

            val segStart = max(d0, startDist)
            val segEnd = min(d1, endDist)
            if (segEnd <= segStart) continue

            val a = vertices[i]
            val b = vertices[i + 1]
            val fStart = ((segStart - d0) / segLen).coerceIn(0f, 1f)
            val fEnd = ((segEnd - d0) / segLen).coerceIn(0f, 1f)

            val pStart = lerpOffset(a, b, fStart)
            val pEnd = lerpOffset(a, b, fEnd)

            if (sampled.isEmpty()) {
                sampled.add(pStart)
            }
            sampled.add(pEnd)
        }

        return sampled
    }

    private fun lerpOffset(a: Offset, b: Offset, t: Float): Offset = Offset(
        x = a.x + (b.x - a.x) * t,
        y = a.y + (b.y - a.y) * t,
    )
}

fun DrawScope.drawThunder(
    state: WeatherIconState.Thunder,
    strokeColor: Color,
) {
    val frame = ThunderGeometry.compute(size, state) ?: return
    val stroke = Stroke(
        width = frame.strokeWidth,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
    )

    if (frame.activeBoltVertices.size >= 2) {
        val boltPath = Path().apply {
            val first = frame.activeBoltVertices.first()
            moveTo(first.x, first.y)
            for (i in 1 until frame.activeBoltVertices.size) {
                val pt = frame.activeBoltVertices[i]
                lineTo(pt.x, pt.y)
            }
        }
        drawPath(path = boltPath, color = strokeColor, style = stroke)
    }

    drawPath(
        path = frame.cloudShape.toPath(),
        color = strokeColor,
        style = stroke,
    )
}
