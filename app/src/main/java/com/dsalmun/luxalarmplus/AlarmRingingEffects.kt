/*
 * This file is part of luxAlarm+, authored by Daniel Salmun.
 *
 * luxAlarm+ is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * luxAlarm+ is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with luxAlarm+.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.dsalmun.luxalarmplus

import kotlin.math.roundToInt

/**
 * Pure, unit-testable math for gradual volume ramp, sunrise glow progression,
 * and alarm volume floor calculation.
 */
object AlarmRingingEffects {
    const val MIN_RAMP_GAIN = 0.05f
    const val MIN_SUNRISE_BRIGHTNESS = 0.15f

    /**
     * Normalized progress in `0f..1f` over [durationSeconds].
     */
    fun computeProgress(elapsedMs: Long, durationSeconds: Int): Float {
        if (durationSeconds <= 0) return 1f
        val durationMs = durationSeconds * 1000f
        return (elapsedMs.coerceAtLeast(0L) / durationMs).coerceIn(0f, 1f)
    }

    /**
     * Smooth ease-in ramp factor in `[MIN_RAMP_GAIN, 1f]`.
     * Quadratic ease-in keeps the alarm gentle at the start and swells
     * naturally toward full volume.
     */
    fun computeRampFactor(elapsedMs: Long, durationSeconds: Int): Float {
        val t = computeProgress(elapsedMs, durationSeconds)
        val eased = t * t
        return MIN_RAMP_GAIN + (1f - MIN_RAMP_GAIN) * eased
    }

    /**
     * Computes the `MediaPlayer` gain for the current elapsed time.
     */
    fun computeEffectiveVolume(
        targetVolume: Float,
        elapsedMs: Long,
        rampEnabled: Boolean,
        rampDurationSeconds: Int,
    ): Float {
        val safeTarget = targetVolume.coerceIn(0f, 1f)
        if (!rampEnabled) return safeTarget
        return (safeTarget * computeRampFactor(elapsedMs, rampDurationSeconds)).coerceIn(0f, 1f)
    }

    /**
     * Screen brightness override in `[MIN_SUNRISE_BRIGHTNESS, 1f]` for the
     * sunrise glow animation.
     */
    fun computeSunriseBrightness(
        elapsedMs: Long,
        sunriseEnabled: Boolean,
        durationSeconds: Int,
    ): Float {
        if (!sunriseEnabled) return 1f
        val t = computeProgress(elapsedMs, durationSeconds)
        return (MIN_SUNRISE_BRIGHTNESS + (1f - MIN_SUNRISE_BRIGHTNESS) * t).coerceIn(
            MIN_SUNRISE_BRIGHTNESS,
            1f,
        )
    }

    /**
     * Minimum `STREAM_ALARM` volume index corresponding to [floorPercent].
     * Always returns at least `1` (unless [maxVolume] is `<= 0`) so the alarm
     * cannot be silenced while the volume floor is enabled.
     */
    fun computeVolumeFloorIndex(maxVolume: Int, floorPercent: Int): Int {
        if (maxVolume <= 0) return 0
        val clampedPct = floorPercent.coerceIn(10, 100)
        return ((maxVolume * clampedPct) / 100f).roundToInt().coerceIn(1, maxVolume)
    }
}
