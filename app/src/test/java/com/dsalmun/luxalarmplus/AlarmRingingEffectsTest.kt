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

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class AlarmRingingEffectsTest {
    @Test
    fun computeProgress_clampsToUnitInterval() {
        assertEquals(0f, AlarmRingingEffects.computeProgress(-5_000L, 30))
        assertEquals(0.5f, AlarmRingingEffects.computeProgress(15_000L, 30), 0.0001f)
        assertEquals(1f, AlarmRingingEffects.computeProgress(45_000L, 30))
        assertEquals(1f, AlarmRingingEffects.computeProgress(0L, 0))
    }

    @Test
    fun computeRampFactor_usesQuadraticEaseInWithFloor() {
        assertEquals(AlarmRingingEffects.MIN_RAMP_GAIN, AlarmRingingEffects.computeRampFactor(0L, 30), 0.0001f)
        val mid = AlarmRingingEffects.computeRampFactor(15_000L, 30)
        // t = 0.5 -> t^2 = 0.25 -> MIN_RAMP_GAIN + 0.95 * 0.25 = 0.2875
        assertEquals(0.2875f, mid, 0.0001f)
        assertEquals(1f, AlarmRingingEffects.computeRampFactor(30_000L, 30), 0.0001f)
    }

    @Test
    fun computeEffectiveVolume_respectsDisabledAndClampsTarget() {
        assertEquals(0.75f, AlarmRingingEffects.computeEffectiveVolume(0.75f, 0L, false, 30), 0.0001f)
        assertEquals(1f, AlarmRingingEffects.computeEffectiveVolume(1.5f, 0L, false, 30), 0.0001f)
        assertEquals(0f, AlarmRingingEffects.computeEffectiveVolume(-0.2f, 10_000L, true, 30), 0.0001f)
        assertTrue(AlarmRingingEffects.computeEffectiveVolume(0.8f, 0L, true, 30) < 0.1f)
        assertEquals(0.8f, AlarmRingingEffects.computeEffectiveVolume(0.8f, 30_000L, true, 30), 0.0001f)
    }

    @Test
    fun computeSunriseBrightness_rampsFromMinimumToFull() {
        assertEquals(1f, AlarmRingingEffects.computeSunriseBrightness(0L, false, 30), 0.0001f)
        assertEquals(
            AlarmRingingEffects.MIN_SUNRISE_BRIGHTNESS,
            AlarmRingingEffects.computeSunriseBrightness(0L, true, 30),
            0.0001f,
        )
        assertEquals(1f, AlarmRingingEffects.computeSunriseBrightness(30_000L, true, 30), 0.0001f)
        val halfway = AlarmRingingEffects.computeSunriseBrightness(15_000L, true, 30)
        assertEquals(0.575f, halfway, 0.0001f)
    }

    @Test
    fun computeVolumeFloorIndex_clampsSafely() {
        assertEquals(0, AlarmRingingEffects.computeVolumeFloorIndex(0, 80))
        assertEquals(1, AlarmRingingEffects.computeVolumeFloorIndex(7, 10))
        assertEquals(6, AlarmRingingEffects.computeVolumeFloorIndex(7, 80))
        assertEquals(7, AlarmRingingEffects.computeVolumeFloorIndex(7, 100))
        assertEquals(7, AlarmRingingEffects.computeVolumeFloorIndex(7, 150))
        assertEquals(1, AlarmRingingEffects.computeVolumeFloorIndex(7, 0))
    }
}
