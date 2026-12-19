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

import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class AlarmWatchdogPolicyTest {
    @Test
    fun shouldContinueWatchdog_stopsWhenNotRinging() {
        assertFalse(
            AlarmWatchdogReceiver.shouldContinueWatchdog(
                isRinging = false,
                startedAtMs = 1_000L,
                nowMs = 5_000L,
            )
        )
    }

    @Test
    fun shouldContinueWatchdog_runsWithinMaxDuration() {
        val start = 10_000L
        assertTrue(
            AlarmWatchdogReceiver.shouldContinueWatchdog(
                isRinging = true,
                startedAtMs = start,
                nowMs = start + AlarmWatchdogReceiver.MAX_WATCHDOG_DURATION_MS - 1L,
            )
        )
    }

    @Test
    fun shouldContinueWatchdog_stopsAtMaxDurationCap() {
        val start = 10_000L
        assertFalse(
            AlarmWatchdogReceiver.shouldContinueWatchdog(
                isRinging = true,
                startedAtMs = start,
                nowMs = start + AlarmWatchdogReceiver.MAX_WATCHDOG_DURATION_MS,
            )
        )
        assertFalse(
            AlarmWatchdogReceiver.shouldContinueWatchdog(
                isRinging = true,
                startedAtMs = start,
                nowMs = start + AlarmWatchdogReceiver.MAX_WATCHDOG_DURATION_MS + 60_000L,
            )
        )
    }

    @Test
    fun shouldContinueWatchdog_toleratesBriefBackwardClockStep() {
        assertTrue(
            AlarmWatchdogReceiver.shouldContinueWatchdog(
                isRinging = true,
                startedAtMs = 10_000L,
                nowMs = 9_500L,
            )
        )
    }
}
