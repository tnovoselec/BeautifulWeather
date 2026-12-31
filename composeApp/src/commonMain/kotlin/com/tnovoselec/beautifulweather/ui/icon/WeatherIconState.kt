package com.tnovoselec.beautifulweather.ui.icon

import com.tnovoselec.beautifulweather.domain.model.WeatherIcon
import kotlin.math.floor

/**
 * Deterministic, frame-rate-independent, strictly bounded animation state for each [WeatherIcon].
 *
 * Progression is normalized to legacy 60fps pacing (`steps = clampedDt * 60f`, where
 * `clampedDt = dtSeconds.coerceIn(0f, MAX_ADVANCE_DT_SECONDS)`), satisfying REQ-401, REQ-402,
 * and REQ-403.
 */
sealed interface WeatherIconState {
    /**
     * Returns a new state advanced by [dtSeconds] seconds.
     * Negative, zero, or non-finite deltas are treated as `0f`; large deltas are clamped to `0.1f`.
     */
    fun advance(dtSeconds: Float): WeatherIconState

    data class Sun(
        val angleDeg: Float = 0f,
    ) : WeatherIconState {
        override fun advance(dtSeconds: Float): Sun {
            val steps = normalizedSteps(dtSeconds)
            if (steps == 0f) return this
            return copy(angleDeg = wrapMod(angleDeg + 1.5f * steps, 360f))
        }
    }

    data class Moon(
        /**
         * Continuous ping-pong cycle position in `[0f, 200f)`.
         * `[0, 100)` corresponds to clockwise (`startAngle = 15 + m/2`),
         * `[100, 200)` corresponds to anticlockwise (`startAngle = 65 - m/2`).
         */
        val cyclePos: Float = 0f,
    ) : WeatherIconState {
        val clockwise: Boolean
            get() = cyclePos < 100f

        val m: Float
            get() = if (clockwise) cyclePos else cyclePos - 100f

        val startAngleDeg: Float
            get() = if (clockwise) 15f + (m / 2f) else 65f - (m / 2f)

        override fun advance(dtSeconds: Float): Moon {
            val steps = normalizedSteps(dtSeconds)
            if (steps == 0f) return this
            return copy(cyclePos = wrapMod(cyclePos + 1.5f * steps, 200f))
        }
    }

    data class Cloud(
        val count: Float = 0f,
    ) : WeatherIconState {
        override fun advance(dtSeconds: Float): Cloud {
            val steps = normalizedSteps(dtSeconds)
            if (steps == 0f) return this
            return copy(count = wrapMod(count + 3.5f * steps, 360f))
        }
    }

    data class Rain(
        val cloudCount: Float = 0f,
        /**
         * Continuous 3-drop cycle in `[0f, 3f)` advancing at `2.5 / 100` per 60fps frame (`1.5` drops/s).
         */
        val dropCycle: Float = 0f,
    ) : WeatherIconState {
        val activeDropIndex: Int
            get() = dropCycle.toInt().coerceIn(0, 2)

        val fallProgress: Float
            get() = (dropCycle - activeDropIndex).coerceIn(0f, 1f)

        override fun advance(dtSeconds: Float): Rain {
            val steps = normalizedSteps(dtSeconds)
            if (steps == 0f) return this
            return copy(
                cloudCount = wrapMod(cloudCount + 3.5f * steps, 360f),
                dropCycle = wrapMod(dropCycle + (2.5f / 100f) * steps, 3f),
            )
        }
    }

    data class Thunder(
        val cloudCount: Float = 0f,
        /**
         * Continuous bolt draw/erase cycle in `[0f, 2f)` advancing at `2 / 100` per 60fps frame (`1.2` half-cycles/s).
         * `[0, 1)` draws the bolt `[0, progress]`; `[1, 2)` erases top-to-bottom `[progress, 1]`.
         */
        val boltCycle: Float = 0f,
    ) : WeatherIconState {
        val isErasing: Boolean
            get() = boltCycle >= 1f

        val progress: Float
            get() = (if (isErasing) boltCycle - 1f else boltCycle).coerceIn(0f, 1f)

        val tStart: Float
            get() = if (isErasing) progress else 0f

        val tEnd: Float
            get() = if (isErasing) 1f else progress

        override fun advance(dtSeconds: Float): Thunder {
            val steps = normalizedSteps(dtSeconds)
            if (steps == 0f) return this
            return copy(
                cloudCount = wrapMod(cloudCount + 3.5f * steps, 360f),
                boltCycle = wrapMod(boltCycle + (2f / 100f) * steps, 2f),
            )
        }
    }

    data class Snow(
        val cloudCount: Float = 0f,
        val fallPhase: Float = 0f,
        val rotationDeg: Float = 0f,
    ) : WeatherIconState {
        override fun advance(dtSeconds: Float): Snow {
            val steps = normalizedSteps(dtSeconds)
            if (steps == 0f) return this
            return copy(
                cloudCount = wrapMod(cloudCount + 3.5f * steps, 360f),
                fallPhase = wrapMod(fallPhase + (0.45f / 60f) * steps, 1f),
                rotationDeg = wrapMod(rotationDeg + (45f / 60f) * steps, 360f),
            )
        }
    }

    data class Mist(
        val phase: Float = 0f,
    ) : WeatherIconState {
        override fun advance(dtSeconds: Float): Mist {
            val steps = normalizedSteps(dtSeconds)
            if (steps == 0f) return this
            return copy(phase = wrapMod(phase + (0.35f / 60f) * steps, 1f))
        }
    }

    data class Wind(
        val phase: Float = 0f,
    ) : WeatherIconState {
        override fun advance(dtSeconds: Float): Wind {
            val steps = normalizedSteps(dtSeconds)
            if (steps == 0f) return this
            return copy(phase = wrapMod(phase + (0.55f / 60f) * steps, 1f))
        }
    }

    companion object {
        const val MAX_ADVANCE_DT_SECONDS: Float = 0.1f
        const val REFERENCE_FPS: Float = 60f

        fun initialFor(icon: WeatherIcon): WeatherIconState = when (icon) {
            WeatherIcon.SUN -> Sun()
            WeatherIcon.MOON -> Moon()
            WeatherIcon.CLOUD -> Cloud()
            WeatherIcon.RAIN -> Rain()
            WeatherIcon.THUNDERSTORM -> Thunder()
            WeatherIcon.SNOW -> Snow()
            WeatherIcon.MIST -> Mist()
            WeatherIcon.WIND -> Wind()
        }

        internal fun normalizedSteps(dtSeconds: Float): Float {
            if (!dtSeconds.isFinite() || dtSeconds <= 0f) return 0f
            val clamped = dtSeconds.coerceAtMost(MAX_ADVANCE_DT_SECONDS)
            return clamped * REFERENCE_FPS
        }

        internal fun wrapMod(value: Float, period: Float): Float {
            if (!value.isFinite() || period <= 0f) return 0f
            val wrapped = value - floor(value / period) * period
            return if (wrapped >= period || wrapped < 0f) 0f else wrapped
        }
    }
}
