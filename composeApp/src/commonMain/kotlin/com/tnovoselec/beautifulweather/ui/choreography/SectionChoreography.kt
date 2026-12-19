package com.tnovoselec.beautifulweather.ui.choreography

/**
 * Pure layout geometry and timing constants for the four-band forecast choreography.
 *
 * The selected section occupies half of the forecast container height, while the remaining
 * 3 collapsed sections share the other half as equal strips in chronological order.
 *
 * Satisfies REQ-301, REQ-303, REQ-304, and REQ-305.
 */
object SectionChoreography {
    const val SECTION_COUNT: Int = 4
    const val COLLAPSED_SECTIONS: Int = 3
    const val SHIFT_DURATION_MS: Int = 500
    const val ICON_DURATION_MS: Int = 250
    const val DATA_REVEAL_DELAY_MS: Int = 500
    const val DATA_REVEAL_DURATION_MS: Int = 300

    /**
     * Height of each section band (half of the forecast container).
     */
    fun sectionHeight(containerHeightPx: Float): Float {
        if (!containerHeightPx.isFinite() || containerHeightPx <= 0f) return 0f
        return containerHeightPx / 2f
    }

    /**
     * Visible strip height of each collapsed section (one third of a band's height).
     */
    fun collapsedStripHeight(sectionHeightPx: Float): Float {
        if (!sectionHeightPx.isFinite() || sectionHeightPx <= 0f) return 0f
        return sectionHeightPx / COLLAPSED_SECTIONS
    }

    /**
     * Vertical translation offset in pixels for band [index] when [selectedIndex] is active.
     */
    fun translationY(
        index: Int,
        selectedIndex: Int,
        sectionHeightPx: Float,
    ): Float {
        if (!sectionHeightPx.isFinite() || sectionHeightPx <= 0f) return 0f
        val steps = if (index <= selectedIndex) index else index + COLLAPSED_SECTIONS - 1
        return steps * collapsedStripHeight(sectionHeightPx)
    }

    /**
     * Convenience helper computing [translationY] directly from the forecast container height.
     */
    fun translationYForContainer(
        index: Int,
        selectedIndex: Int,
        containerHeightPx: Float,
    ): Float = translationY(
        index = index,
        selectedIndex = selectedIndex,
        sectionHeightPx = sectionHeight(containerHeightPx),
    )
}
