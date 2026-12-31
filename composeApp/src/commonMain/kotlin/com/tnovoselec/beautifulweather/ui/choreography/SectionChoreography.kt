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
     * Usable vertical height of the forecast container below the top system bar / cutout inset.
     */
    fun usableHeight(
        containerHeightPx: Float,
        topInsetPx: Float = 0f,
    ): Float {
        if (!containerHeightPx.isFinite() || containerHeightPx <= 0f) return 0f
        val safeTopInset = if (topInsetPx.isFinite() && topInsetPx > 0f) topInsetPx else 0f
        return (containerHeightPx - safeTopInset).coerceAtLeast(0f)
    }

    /**
     * Height of each section band's usable content area (half of the usable forecast height).
     */
    fun sectionHeight(
        containerHeightPx: Float,
        topInsetPx: Float = 0f,
    ): Float {
        val usable = usableHeight(containerHeightPx, topInsetPx)
        if (usable <= 0f) return 0f
        return usable / 2f
    }

    /**
     * Visible strip height of each collapsed section's usable content area (one third of a band's height).
     */
    fun collapsedStripHeight(sectionHeightPx: Float): Float {
        if (!sectionHeightPx.isFinite() || sectionHeightPx <= 0f) return 0f
        return sectionHeightPx / COLLAPSED_SECTIONS
    }

    /**
     * Vertical translation offset in pixels within the usable content coordinate space
     * for band [index] when [selectedIndex] is active.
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
     * Top Y coordinate in container pixels for band [index] when [selectedIndex] is active,
     * keeping band `0` anchored full-bleed at `0f` behind the top inset while giving all four
     * bands identical usable heights both collapsed and expanded.
     */
    fun bandTopY(
        index: Int,
        selectedIndex: Int,
        containerHeightPx: Float,
        topInsetPx: Float = 0f,
    ): Float {
        if (index <= 0) return 0f
        if (!containerHeightPx.isFinite() || containerHeightPx <= 0f) return 0f
        val safeTopInset = if (topInsetPx.isFinite() && topInsetPx > 0f) {
            topInsetPx.coerceAtMost(containerHeightPx)
        } else {
            0f
        }
        val sectionHeightPx = sectionHeight(containerHeightPx, safeTopInset)
        return safeTopInset + translationY(index, selectedIndex, sectionHeightPx)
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
