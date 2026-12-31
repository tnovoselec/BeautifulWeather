package com.tnovoselec.beautifulweather.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.tnovoselec.beautifulweather.domain.model.WeatherIcon
import com.tnovoselec.beautifulweather.ui.icon.CloudFrameBuilder
import com.tnovoselec.beautifulweather.ui.icon.CloudGeometry
import com.tnovoselec.beautifulweather.ui.icon.MistGeometry
import com.tnovoselec.beautifulweather.ui.icon.MoonGeometry
import com.tnovoselec.beautifulweather.ui.icon.RainGeometry
import com.tnovoselec.beautifulweather.ui.icon.SnowGeometry
import com.tnovoselec.beautifulweather.ui.icon.SunGeometry
import com.tnovoselec.beautifulweather.ui.icon.ThunderGeometry
import com.tnovoselec.beautifulweather.ui.icon.WeatherIconState
import com.tnovoselec.beautifulweather.ui.icon.WindGeometry
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Pure Kotlin geometry and state-progression tests for all 8 animated weather icons.
 *
 * Verifies REQ-401, REQ-402, REQ-403, REQ-404, REQ-405, REQ-406, REQ-407, REQ-408, and REQ-409
 * (regression coverage for legacy defects D1, D3, D5, and D6).
 */
class WeatherIconGeometryTest {

    private val standardSize = Size(240f, 240f)

    /** Verifies REQ-401 (D1): All 8 WeatherIcon variants initialize and emit finite non-empty geometry. */
    @Test
    fun allEightWeatherIcons_produceFiniteGeometryWithoutErrors() {
        assertEquals(8, WeatherIcon.entries.size)
        WeatherIcon.entries.forEach { icon ->
            val state = WeatherIconState.initialFor(icon).advance(0.016f)
            val points = extractAllPoints(icon, state, standardSize)
            assertTrue(points.isNotEmpty(), "Expected geometry points for $icon")
            points.forEach { pt ->
                assertTrue(pt.x.isFinite() && pt.y.isFinite(), "Non-finite point $pt for $icon")
            }
        }
    }

    /** Verifies REQ-402 (D5): Two half-steps equal one double-step across all 8 states, plus dt clamping. */
    @Test
    fun deltaTimeProgression_isFrameRateIndependent_andClampsOutliers() {
        val pairs = listOf(
            0.016f to 0.032f,
            (1f / 120f) to (1f / 60f),
        )

        WeatherIcon.entries.forEach { icon ->
            pairs.forEach { (halfDt, fullDt) ->
                val initial = WeatherIconState.initialFor(icon)
                val twoSteps = initial.advance(halfDt).advance(halfDt)
                val oneStep = initial.advance(fullDt)
                assertStatesClose(twoSteps, oneStep, 1e-4f, "dt invariance failed for $icon ($halfDt vs $fullDt)")
            }

            // Large dt spike (5.0s) clamps to MAX_ADVANCE_DT_SECONDS (0.1f).
            val initial = WeatherIconState.initialFor(icon)
            val clamped = initial.advance(5.0f)
            val atMax = initial.advance(WeatherIconState.MAX_ADVANCE_DT_SECONDS)
            assertStatesClose(clamped, atMax, 1e-5f, "dt clamp failed for $icon")

            // Zero, negative, and NaN deltas do not advance or corrupt state.
            assertEquals(initial, initial.advance(0f))
            assertEquals(initial, initial.advance(-0.5f))
            assertEquals(initial, initial.advance(Float.NaN))
        }

        // Turnaround boundary invariance for Moon (crossing cyclePos = 100f).
        val moonNearTurn = WeatherIconState.Moon(cyclePos = 99.0f)
        val moonTwoSteps = moonNearTurn.advance(0.016f).advance(0.016f)
        val moonOneStep = moonNearTurn.advance(0.032f)
        assertStatesClose(moonTwoSteps, moonOneStep, 1e-4f, "Moon turnaround invariance failed")
        assertTrue(!moonOneStep.clockwise)
    }

    /** Verifies REQ-403: Zero/invalid sizes return null safely and 100,000 frames remain bounded and finite. */
    @Test
    fun zeroSizeGuard_andLongRunningBoundedCounters() {
        val invalidSizes = listOf(
            Size.Zero,
            Size(0f, 100f),
            Size(100f, 0f),
            Size(-50f, 100f),
            Size(Float.NaN, 100f),
        )
        invalidSizes.forEach { size ->
            assertNull(SunGeometry.compute(size, WeatherIconState.Sun()))
            assertNull(MoonGeometry.compute(size, WeatherIconState.Moon()))
            assertNull(CloudFrameBuilder.compute(size, WeatherIconState.Cloud()))
            assertNull(RainGeometry.compute(size, WeatherIconState.Rain()))
            assertNull(ThunderGeometry.compute(size, WeatherIconState.Thunder()))
            assertNull(SnowGeometry.compute(size, WeatherIconState.Snow()))
            assertNull(MistGeometry.compute(size, WeatherIconState.Mist()))
            assertNull(WindGeometry.compute(size, WeatherIconState.Wind()))
        }

        // Step all 8 icon states for 100,000 frames (~27 minutes at 60fps).
        val dt = 1f / 60f
        WeatherIcon.entries.forEach { icon ->
            var state = WeatherIconState.initialFor(icon)
            repeat(100_000) {
                state = state.advance(dt)
            }
            when (val s = state) {
                is WeatherIconState.Sun -> assertInRange(s.angleDeg, 0f, 360f)
                is WeatherIconState.Moon -> {
                    assertInRange(s.cyclePos, 0f, 200f)
                    assertInRange(s.m, 0f, 100f)
                    assertTrue(s.startAngleDeg in 15f..65f)
                }
                is WeatherIconState.Cloud -> assertInRange(s.count, 0f, 360f)
                is WeatherIconState.Rain -> {
                    assertInRange(s.cloudCount, 0f, 360f)
                    assertInRange(s.dropCycle, 0f, 3f)
                    assertTrue(s.activeDropIndex in 0..2)
                }
                is WeatherIconState.Thunder -> {
                    assertInRange(s.cloudCount, 0f, 360f)
                    assertInRange(s.boltCycle, 0f, 2f)
                }
                is WeatherIconState.Snow -> {
                    assertInRange(s.cloudCount, 0f, 360f)
                    assertInRange(s.fallPhase, 0f, 1f)
                    assertInRange(s.rotationDeg, 0f, 360f)
                }
                is WeatherIconState.Mist -> assertInRange(s.phase, 0f, 1f)
                is WeatherIconState.Wind -> assertInRange(s.phase, 0f, 1f)
            }
        }
    }

    /** Verifies REQ-404: Sun geometry dimensions, 8 ray radii, 90 deg/s rotation, and non-square bounds. */
    @Test
    fun sunGeometry_matchesExactRadiiAndRotationRate() {
        val frame = assertNotNull(SunGeometry.compute(standardSize, WeatherIconState.Sun(angleDeg = 0f)))
        assertEquals(Offset(120f, 120f), frame.center)
        assertEquals(48f, frame.circleRadius, 1e-3f)
        assertEquals(0.02083f * 240f, frame.strokeWidth, 1e-3f)
        assertEquals(8, frame.rays.size)

        frame.rays.forEach { ray ->
            val innerDist = hypot(ray.start.x - frame.center.x, ray.start.y - frame.center.y)
            val outerDist = hypot(ray.end.x - frame.center.x, ray.end.y - frame.center.y)
            assertEquals(68.592f, innerDist, 0.05f)
            assertEquals(93.0f, outerDist, 0.05f)
        }

        // Advance 1.0 second via 10 clamped 0.1s steps -> 90 degrees.
        var state = WeatherIconState.Sun()
        repeat(10) { state = state.advance(0.1f) }
        assertEquals(90f, state.angleDeg, 1e-3f)

        // Non-square bounds scale by min(width, height) and stay within bounds.
        val wideFrame = assertNotNull(SunGeometry.compute(Size(300f, 150f), state))
        assertEquals(Offset(150f, 75f), wideFrame.center)
        assertEquals(30f, wideFrame.circleRadius, 1e-3f)
        wideFrame.rays.forEach { ray ->
            assertTrue(ray.end.x in 0f..300f && ray.end.y in 0f..150f)
        }
    }

    /** Verifies REQ-405: Moon crescent analytical arc endpoints and finite cubic control points. */
    @Test
    fun moonGeometry_computesAnalyticalArcEndpointsAndCrescentCurve() {
        val frame = assertNotNull(MoonGeometry.compute(standardSize, WeatherIconState.Moon(cyclePos = 0f)))
        assertEquals(15f, frame.startAngleDeg, 1e-4f)
        assertEquals(290f, frame.endAngleDeg, 1e-4f)

        val expectedRadius = 0.2458f * 240f
        assertEquals(expectedRadius, frame.radius, 1e-3f)

        val startDist = hypot(frame.arcStart.x - frame.center.x, frame.arcStart.y - frame.center.y)
        val endDist = hypot(frame.arcEnd.x - frame.center.x, frame.arcEnd.y - frame.center.y)
        assertEquals(expectedRadius, startDist, 1e-2f)
        assertEquals(expectedRadius, endDist, 1e-2f)

        assertTrue(frame.innerControl1.x.isFinite() && frame.innerControl1.y.isFinite())
        assertTrue(frame.innerControl2.x.isFinite() && frame.innerControl2.y.isFinite())
    }

    /** Verifies REQ-406: CloudGeometry produces 5 vertices, 10 control points, and consistent helpers. */
    @Test
    fun cloudGeometry_emitsFiveVerticesAndTenBoundedControlPoints() {
        val center = Offset(120f, 120f)
        listOf(0f, 90f, 180f, 270f, 355f).forEach { count ->
            val shape = CloudGeometry.compute(center, 240f, count)
            assertEquals(5, shape.vertices.size)
            assertEquals(10, shape.controlPoints.size)

            assertEquals(shape.p1c1, CloudGeometry.p1c1(center, 240f, count))
            assertEquals(shape.p1c2, CloudGeometry.p1c2(center, 240f, count))
            assertEquals(shape.p2c1, CloudGeometry.p2c1(center, 240f, count))
            assertEquals(shape.p2c2, CloudGeometry.p2c2(center, 240f, count))
            assertEquals(shape.p5c1, CloudGeometry.p5c1(center, 240f, count))

            (shape.vertices + shape.controlPoints).forEach { pt ->
                assertTrue(pt.x in 0f..240f && pt.y in 0f..240f, "Cloud point $pt out of bounds at count=$count")
            }
        }
    }

    /** Verifies REQ-407 (D6): Rain uses distinct P1c1/P1c2 & P2c1/P2c2 and scales 2x cleanly on resize. */
    @Test
    fun rainGeometry_fixesControlPointBugAndResizesProportionally() {
        val cloudAt50 = CloudGeometry.compute(Offset(120f, 120f), 240f, count = 50f)
        val anchorsAt50 = RainGeometry.computeDropAnchors(cloudAt50, Offset(120f, 120f), 240f, count = 50f)
        assertNotEquals(anchorsAt50.usedP1c1, anchorsAt50.usedP1c2)
        assertNotEquals(anchorsAt50.usedP2c1, anchorsAt50.usedP2c2)
        assertEquals((anchorsAt50.drop1.x + anchorsAt50.drop2.x) / 2f, anchorsAt50.drop3.x, 1e-4f)
        assertEquals((anchorsAt50.drop1.y + anchorsAt50.drop2.y) / 2f, anchorsAt50.drop3.y, 1e-4f)

        // Render at 150x150 then resize to 300x300 -> exact 2x proportional scaling.
        val state = WeatherIconState.Rain(cloudCount = 35f, dropCycle = 0.5f)
        val small = assertNotNull(RainGeometry.compute(Size(150f, 150f), state))
        val large = assertNotNull(RainGeometry.compute(Size(300f, 300f), state))

        assertEquals(small.dropRadius * 2f, large.dropRadius, 1e-4f)
        assertEquals(small.dropCenter.x * 2f, large.dropCenter.x, 1e-3f)
        assertEquals(small.dropCenter.y * 2f, large.dropCenter.y, 1e-3f)
        assertEquals(small.dropTip.x * 2f, large.dropTip.x, 1e-3f)
        assertEquals(small.dropTip.y * 2f, large.dropTip.y, 1e-3f)
    }

    /** Verifies REQ-408 (D3): Thunder has zero unbounded path growth and analytically samples bolt polyline. */
    @Test
    fun thunderGeometry_hasNoPathAccumulationLeak_andSamplesPolylineAnalytically() {
        var state = WeatherIconState.Thunder()
        val firstFrame = assertNotNull(ThunderGeometry.compute(standardSize, state.advance(0.05f)))
        assertEquals(4, firstFrame.baseBoltVertices.size)

        repeat(1_000) {
            state = state.advance(1f / 60f)
        }
        val frame1000 = assertNotNull(ThunderGeometry.compute(standardSize, state))
        assertEquals(4, frame1000.baseBoltVertices.size)
        assertTrue(frame1000.activeBoltVertices.size <= 5)

        val minX = frame1000.baseBoltVertices.minOf { it.x } - 1e-3f
        val maxX = frame1000.baseBoltVertices.maxOf { it.x } + 1e-3f
        val minY = frame1000.baseBoltVertices.minOf { it.y } - 1e-3f
        val maxY = frame1000.baseBoltVertices.maxOf { it.y } + 1e-3f
        frame1000.activeBoltVertices.forEach { pt ->
            assertTrue(pt.x in minX..maxX && pt.y in minY..maxY, "Sampled bolt point $pt outside bolt bounds")
        }

        // Edge cases: empty interval and zero-length polyline return empty list safely.
        assertTrue(ThunderGeometry.samplePolyline(firstFrame.baseBoltVertices, 0.5f, 0.5f).isEmpty())
        assertTrue(ThunderGeometry.samplePolyline(firstFrame.baseBoltVertices, 0.8f, 0.2f).isEmpty())
        assertTrue(ThunderGeometry.samplePolyline(listOf(Offset(10f, 10f), Offset(10f, 10f)), 0f, 1f).isEmpty())
    }

    /** Verifies REQ-409 (D1): Snow, Mist, and Wind stay strictly inside canvas bounds and advance over time. */
    @Test
    fun snowMistAndWind_stayBoundedAndAdvanceContinuously() {
        var snow = WeatherIconState.Snow()
        var mist = WeatherIconState.Mist()
        var wind = WeatherIconState.Wind()

        val initialSnow = assertNotNull(SnowGeometry.compute(standardSize, snow))
        val initialMist = assertNotNull(MistGeometry.compute(standardSize, mist))
        val initialWind = assertNotNull(WindGeometry.compute(standardSize, wind))

        repeat(20) {
            snow = snow.advance(0.05f)
            mist = mist.advance(0.05f)
            wind = wind.advance(0.05f)

            extractAllPoints(WeatherIcon.SNOW, snow, standardSize).forEach { pt ->
                assertTrue(pt.x in 0f..240f && pt.y in 0f..240f, "Snow point $pt out of bounds")
            }
            extractAllPoints(WeatherIcon.MIST, mist, standardSize).forEach { pt ->
                assertTrue(pt.x in 0f..240f && pt.y in 0f..240f, "Mist point $pt out of bounds")
            }
            extractAllPoints(WeatherIcon.WIND, wind, standardSize).forEach { pt ->
                assertTrue(pt.x in 0f..240f && pt.y in 0f..240f, "Wind point $pt out of bounds")
            }
        }

        val laterSnow = assertNotNull(SnowGeometry.compute(standardSize, snow))
        val laterMist = assertNotNull(MistGeometry.compute(standardSize, mist))
        val laterWind = assertNotNull(WindGeometry.compute(standardSize, wind))

        assertNotEquals(initialSnow.snowflakes.first().center, laterSnow.snowflakes.first().center)
        assertNotEquals(initialMist.ribbons.first().points.first(), laterMist.ribbons.first().points.first())
        assertNotEquals(initialWind.streamlines.first().points.first(), laterWind.streamlines.first().points.first())
    }

    private fun extractAllPoints(icon: WeatherIcon, state: WeatherIconState, size: Size): List<Offset> =
        when (icon) {
            WeatherIcon.SUN -> {
                val frame = assertNotNull(SunGeometry.compute(size, state as WeatherIconState.Sun))
                listOf(frame.center) + frame.rays.flatMap { listOf(it.start, it.end) }
            }
            WeatherIcon.MOON -> {
                val frame = assertNotNull(MoonGeometry.compute(size, state as WeatherIconState.Moon))
                listOf(frame.center, frame.arcStart, frame.arcEnd, frame.innerControl1, frame.innerControl2)
            }
            WeatherIcon.CLOUD -> {
                val frame = assertNotNull(CloudFrameBuilder.compute(size, state as WeatherIconState.Cloud))
                frame.shape.vertices + frame.shape.controlPoints
            }
            WeatherIcon.RAIN -> {
                val frame = assertNotNull(RainGeometry.compute(size, state as WeatherIconState.Rain))
                frame.cloudShape.vertices + listOf(frame.dropCenter, frame.dropTip)
            }
            WeatherIcon.THUNDERSTORM -> {
                val frame = assertNotNull(ThunderGeometry.compute(size, state as WeatherIconState.Thunder))
                frame.cloudShape.vertices + frame.baseBoltVertices + frame.activeBoltVertices
            }
            WeatherIcon.SNOW -> {
                val frame = assertNotNull(SnowGeometry.compute(size, state as WeatherIconState.Snow))
                frame.cloudShape.vertices + frame.snowflakes.flatMap { flake ->
                    listOf(flake.center) + flake.spokes.flatMap { listOf(it.start, it.end) }
                }
            }
            WeatherIcon.MIST -> {
                val frame = assertNotNull(MistGeometry.compute(size, state as WeatherIconState.Mist))
                frame.ribbons.flatMap { it.points }
            }
            WeatherIcon.WIND -> {
                val frame = assertNotNull(WindGeometry.compute(size, state as WeatherIconState.Wind))
                frame.streamlines.flatMap { it.points }
            }
        }

    private fun assertInRange(value: Float, minInclusive: Float, maxExclusive: Float) {
        assertTrue(
            value.isFinite() && value >= minInclusive && value < maxExclusive,
            "Expected $value in [$minInclusive, $maxExclusive)",
        )
    }

    private fun assertStatesClose(a: WeatherIconState, b: WeatherIconState, tol: Float, message: String) {
        when {
            a is WeatherIconState.Sun && b is WeatherIconState.Sun ->
                assertTrue(abs(a.angleDeg - b.angleDeg) <= tol, "$message: ${a.angleDeg} vs ${b.angleDeg}")
            a is WeatherIconState.Moon && b is WeatherIconState.Moon ->
                assertTrue(abs(a.cyclePos - b.cyclePos) <= tol, "$message: ${a.cyclePos} vs ${b.cyclePos}")
            a is WeatherIconState.Cloud && b is WeatherIconState.Cloud ->
                assertTrue(abs(a.count - b.count) <= tol, "$message: ${a.count} vs ${b.count}")
            a is WeatherIconState.Rain && b is WeatherIconState.Rain -> {
                assertTrue(abs(a.cloudCount - b.cloudCount) <= tol, message)
                assertTrue(abs(a.dropCycle - b.dropCycle) <= tol, message)
            }
            a is WeatherIconState.Thunder && b is WeatherIconState.Thunder -> {
                assertTrue(abs(a.cloudCount - b.cloudCount) <= tol, message)
                assertTrue(abs(a.boltCycle - b.boltCycle) <= tol, message)
            }
            a is WeatherIconState.Snow && b is WeatherIconState.Snow -> {
                assertTrue(abs(a.cloudCount - b.cloudCount) <= tol, message)
                assertTrue(abs(a.fallPhase - b.fallPhase) <= tol, message)
                assertTrue(abs(a.rotationDeg - b.rotationDeg) <= tol, message)
            }
            a is WeatherIconState.Mist && b is WeatherIconState.Mist ->
                assertTrue(abs(a.phase - b.phase) <= tol, message)
            a is WeatherIconState.Wind && b is WeatherIconState.Wind ->
                assertTrue(abs(a.phase - b.phase) <= tol, message)
            else -> throw AssertionError("Mismatched state types: $a vs $b")
        }
    }
}
