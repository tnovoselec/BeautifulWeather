package com.tnovoselec.beautifulweather.ui.theme

import androidx.compose.ui.graphics.Color
import com.tnovoselec.beautifulweather.domain.model.DaySection
import kotlin.math.pow

/**
 * Exact legacy visual palette tokens and WCAG relative luminance contrast helpers.
 * Satisfies REQ-302 and REQ-307.
 */
object WeatherColors {
    val MorningBg: Color = Color(0xFFE3BB88)
    val DayBg: Color = Color(0xFFD89864)
    val EveningBg: Color = Color(0xFFB1695A)
    val NightBg: Color = Color(0xFF644749)
    val LoaderBg: Color = MorningBg
    val LoaderGradientStops: List<Color> = listOf(MorningBg, DayBg, EveningBg, NightBg)
    val SectionLabelCream: Color = Color(0xFFEED6B7)
    val SectionLabel: Color = SectionLabelCream
    val CityBarBg: Color = Color(0xFF000000)
    val White: Color = Color(0xFFFFFFFF)
    val PrimaryForeground: Color = White

    fun backgroundFor(daySection: DaySection): Color = when (daySection) {
        DaySection.MORNING -> MorningBg
        DaySection.DAY -> DayBg
        DaySection.EVENING -> EveningBg
        DaySection.NIGHT -> NightBg
    }
}

fun DaySection.backgroundColor(): Color = WeatherColors.backgroundFor(this)

const val STATUS_BAR_LUMINANCE_THRESHOLD: Double = 0.18

/**
 * Computes WCAG 2.0 relative luminance L in [0.0, 1.0] for an sRGB Compose [Color].
 * Satisfies REQ-307.
 */
fun calculateRelativeLuminance(color: Color): Double {
    val r = linearizeSrgbChannel(color.red.toDouble())
    val g = linearizeSrgbChannel(color.green.toDouble())
    val b = linearizeSrgbChannel(color.blue.toDouble())
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

/**
 * Returns `true` when dark status bar icons should be used over [backgroundColor]
 * (i.e. relative luminance strictly exceeds [STATUS_BAR_LUMINANCE_THRESHOLD] = 0.18).
 * Satisfies REQ-307.
 */
fun shouldUseDarkStatusBarIcons(backgroundColor: Color): Boolean =
    calculateRelativeLuminance(backgroundColor) > STATUS_BAR_LUMINANCE_THRESHOLD

private fun linearizeSrgbChannel(channel: Double): Double {
    val clamped = channel.coerceIn(0.0, 1.0)
    return if (clamped <= 0.03928) {
        clamped / 12.92
    } else {
        ((clamped + 0.055) / 1.055).pow(2.4)
    }
}
