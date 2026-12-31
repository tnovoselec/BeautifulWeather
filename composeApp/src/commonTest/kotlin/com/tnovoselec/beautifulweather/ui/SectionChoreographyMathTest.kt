package com.tnovoselec.beautifulweather.ui

import androidx.compose.ui.graphics.Color
import com.tnovoselec.beautifulweather.domain.model.DaySection
import com.tnovoselec.beautifulweather.ui.choreography.SectionChoreography
import com.tnovoselec.beautifulweather.ui.theme.STATUS_BAR_LUMINANCE_THRESHOLD
import com.tnovoselec.beautifulweather.ui.theme.WeatherColors
import com.tnovoselec.beautifulweather.ui.theme.backgroundColor
import com.tnovoselec.beautifulweather.ui.theme.calculateRelativeLuminance
import com.tnovoselec.beautifulweather.ui.theme.shouldUseDarkStatusBarIcons
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Unit tests for section layout math, choreography timing constants, color palette tokens,
 * and WCAG status bar luminance contrast rules.
 *
 * Verifies REQ-301, REQ-302, REQ-303, REQ-304, REQ-305, REQ-306, and REQ-307.
 */
class SectionChoreographyMathTest {

    /** Verifies REQ-303: All 4x4 (index, selectedIndex) translationY offsets at containerHeight = 600f. */
    @Test
    fun translationY_allFourByFourSelectionStates_matchExactSpecValues() {
        val containerHeight = 600f
        val sectionHeight = SectionChoreography.sectionHeight(containerHeight)
        assertEquals(300f, sectionHeight, 1e-4f)
        assertEquals(100f, SectionChoreography.collapsedStripHeight(sectionHeight), 1e-4f)

        val expectedMatrix = arrayOf(
            floatArrayOf(0f, 300f, 400f, 500f), // selectedIndex = 0
            floatArrayOf(0f, 100f, 400f, 500f), // selectedIndex = 1
            floatArrayOf(0f, 100f, 200f, 500f), // selectedIndex = 2
            floatArrayOf(0f, 100f, 200f, 300f), // selectedIndex = 3
        )

        for (selectedIndex in 0 until SectionChoreography.SECTION_COUNT) {
            for (index in 0 until SectionChoreography.SECTION_COUNT) {
                val actual = SectionChoreography.translationY(
                    index = index,
                    selectedIndex = selectedIndex,
                    sectionHeightPx = sectionHeight,
                )
                assertEquals(
                    expected = expectedMatrix[selectedIndex][index],
                    actual = actual,
                    absoluteTolerance = 1e-4f,
                    message = "Mismatch for index=$index, selectedIndex=$selectedIndex",
                )
                // Also verify container convenience overload matches identically.
                assertEquals(
                    expected = expectedMatrix[selectedIndex][index],
                    actual = SectionChoreography.translationYForContainer(index, selectedIndex, containerHeight),
                    absoluteTolerance = 1e-4f,
                )
            }
        }
    }

    /** Verifies REQ-303 & REQ-305: Container resize recalculates sectionHeight and translations immediately. */
    @Test
    fun containerResize_from600To900_recalculatesAllOffsets() {
        val resizedContainer = 900f
        val sectionHeight = SectionChoreography.sectionHeight(resizedContainer)
        assertEquals(450f, sectionHeight, 1e-4f)

        val actualOffsets = (0..3).map { index ->
            SectionChoreography.translationY(index = index, selectedIndex = 2, sectionHeightPx = sectionHeight)
        }
        assertEquals(listOf(0f, 150f, 300f, 750f), actualOffsets)
    }

    /** Verifies REQ-303 & REQ-306: Non-zero top inset preserves full-bleed band 0 and equal usable heights across all 4 bands. */
    @Test
    fun bandTopY_withTopInset_givesAllFourBandsIdenticalUsableHeights() {
        val scenarios = listOf(
            720f to 120f,   // Spec example (usable = 600, expanded = 300, collapsed = 100)
            2158f to 132f,  // Pixel 8 status bar
            2556f to 186f,  // iPhone Dynamic Island
        )

        for ((containerHeight, topInset) in scenarios) {
            val usableHeight = SectionChoreography.usableHeight(containerHeight, topInset)
            val expectedExpanded = usableHeight / 2f
            val expectedCollapsed = usableHeight / 6f

            for (selected in 0 until SectionChoreography.SECTION_COUNT) {
                val tops = (0 until SectionChoreography.SECTION_COUNT).map { idx ->
                    SectionChoreography.bandTopY(idx, selected, containerHeight, topInset)
                }
                // Band 0 always anchors at y = 0 behind the status bar.
                assertEquals(0f, tops[0], 1e-4f)

                for (idx in 0 until SectionChoreography.SECTION_COUNT) {
                    val bottom = if (idx < SectionChoreography.SECTION_COUNT - 1) tops[idx + 1] else containerHeight
                    val visibleHeight = bottom - tops[idx]
                    val usableBandHeight = if (idx == 0) visibleHeight - topInset else visibleHeight
                    val expected = if (idx == selected) expectedExpanded else expectedCollapsed
                    assertEquals(
                        expected = expected,
                        actual = usableBandHeight,
                        absoluteTolerance = 1e-3f,
                        message = "Usable height mismatch for container=$containerHeight topInset=$topInset selected=$selected band=$idx",
                    )
                }
            }
        }
    }

    /** Verifies REQ-303 & REQ-306: Band 0 always anchors at y=0 and invalid heights never divide by zero or NaN. */
    @Test
    fun bandZeroInvariant_andZeroOrNegativeHeightGuards() {
        for (selected in 0..3) {
            assertEquals(0f, SectionChoreography.translationY(0, selected, 420f), 1e-4f)
            assertEquals(0f, SectionChoreography.bandTopY(0, selected, 720f, 120f), 1e-4f)
        }

        val invalidHeights = listOf(0f, -100f, Float.NaN, Float.POSITIVE_INFINITY)
        for (height in invalidHeights) {
            assertEquals(0f, SectionChoreography.sectionHeight(height))
            assertEquals(0f, SectionChoreography.collapsedStripHeight(height))
            assertEquals(0f, SectionChoreography.translationY(2, 1, height))
            assertEquals(0f, SectionChoreography.bandTopY(2, 1, height, 100f))
        }
        assertEquals(0f, SectionChoreography.sectionHeight(100f, topInsetPx = 150f))
    }

    /** Verifies REQ-304: Exact legacy choreography timing constants. */
    @Test
    fun choreographyConstants_matchLegacyTimings() {
        assertEquals(3, SectionChoreography.COLLAPSED_SECTIONS)
        assertEquals(500, SectionChoreography.SHIFT_DURATION_MS)
        assertEquals(250, SectionChoreography.ICON_DURATION_MS)
        assertEquals(500, SectionChoreography.DATA_REVEAL_DELAY_MS)
        assertEquals(300, SectionChoreography.DATA_REVEAL_DURATION_MS)
    }

    /** Verifies REQ-302: Exact legacy hex palette and DaySection background color mapping. */
    @Test
    fun weatherColors_matchExactLegacyPalette() {
        assertEquals(Color(0xFFE3BB88), WeatherColors.MorningBg)
        assertEquals(Color(0xFFD89864), WeatherColors.DayBg)
        assertEquals(Color(0xFFB1695A), WeatherColors.EveningBg)
        assertEquals(Color(0xFF644749), WeatherColors.NightBg)
        assertEquals(Color(0xFFE3BB88), WeatherColors.LoaderBg)
        assertEquals(
            listOf(
                WeatherColors.MorningBg,
                WeatherColors.DayBg,
                WeatherColors.EveningBg,
                WeatherColors.NightBg,
            ),
            WeatherColors.LoaderGradientStops,
        )
        assertEquals(Color(0xFFEED6B7), WeatherColors.SectionLabelCream)
        assertEquals(Color(0xFF000000), WeatherColors.CityBarBg)
        assertEquals(Color(0xFFFFFFFF), WeatherColors.White)

        assertEquals(WeatherColors.MorningBg, DaySection.MORNING.backgroundColor())
        assertEquals(WeatherColors.DayBg, DaySection.DAY.backgroundColor())
        assertEquals(WeatherColors.EveningBg, DaySection.EVENING.backgroundColor())
        assertEquals(WeatherColors.NightBg, DaySection.NIGHT.backgroundColor())
    }

    /** Verifies REQ-307: WCAG relative luminance values and 0.18 contrast threshold across all backgrounds. */
    @Test
    fun wcagLuminance_andStatusBarContrastThreshold_matchSpec() {
        assertEquals(0.18, STATUS_BAR_LUMINANCE_THRESHOLD, 1e-6)

        assertNear(0.536, calculateRelativeLuminance(WeatherColors.LoaderBg), 0.01)
        assertNear(0.536, calculateRelativeLuminance(WeatherColors.MorningBg), 0.01)
        assertNear(0.380, calculateRelativeLuminance(WeatherColors.DayBg), 0.01)
        assertNear(0.202, calculateRelativeLuminance(WeatherColors.EveningBg), 0.01)
        assertNear(0.077, calculateRelativeLuminance(WeatherColors.NightBg), 0.01)

        assertTrue(shouldUseDarkStatusBarIcons(WeatherColors.LoaderBg))
        assertTrue(shouldUseDarkStatusBarIcons(WeatherColors.MorningBg))
        assertTrue(shouldUseDarkStatusBarIcons(WeatherColors.DayBg))
        assertTrue(shouldUseDarkStatusBarIcons(WeatherColors.EveningBg))
        assertFalse(shouldUseDarkStatusBarIcons(WeatherColors.NightBg))

        // Edge cases: pure black, pure white, and strict boundary around 0.18.
        assertEquals(0.0, calculateRelativeLuminance(Color.Black), 1e-6)
        assertEquals(1.0, calculateRelativeLuminance(Color.White), 1e-6)
        assertFalse(shouldUseDarkStatusBarIcons(Color.Black))
        assertTrue(shouldUseDarkStatusBarIcons(Color.White))

        // Gray value with sRGB channel ~0.461 -> luminance just under 0.18 vs ~0.465 -> just over 0.18.
        val justBelowThreshold = Color(0.460f, 0.460f, 0.460f)
        val justAboveThreshold = Color(0.465f, 0.465f, 0.465f)
        assertTrue(calculateRelativeLuminance(justBelowThreshold) <= 0.18)
        assertTrue(calculateRelativeLuminance(justAboveThreshold) > 0.18)
        assertFalse(shouldUseDarkStatusBarIcons(justBelowThreshold))
        assertTrue(shouldUseDarkStatusBarIcons(justAboveThreshold))
    }

    private fun assertNear(expected: Double, actual: Double, tolerance: Double) {
        assertTrue(
            abs(expected - actual) <= tolerance,
            "Expected $actual to be within $tolerance of $expected",
        )
    }
}
