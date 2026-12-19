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

class PowerMenuGuardServiceTest {
    @Test
    fun isPowerMenuWindow_matchesAospAndOemDialogs() {
        assertTrue(PowerMenuGuardService.isPowerMenuWindow("com.android.systemui.globalactions.globalactionsdialoglite"))
        assertTrue(PowerMenuGuardService.isPowerMenuWindow("com.samsung.android.globalactions.secglobalactionsdialog"))
        assertTrue(PowerMenuGuardService.isPowerMenuWindow("miui.systemui.powermenu"))
        assertTrue(PowerMenuGuardService.isPowerMenuWindow("com.android.systemui.powerdialog"))
        assertTrue(PowerMenuGuardService.isPowerMenuWindow("com.android.systemui.poweroffdialog"))
        assertTrue(PowerMenuGuardService.isPowerMenuWindow("com.android.systemui.shutdownconfirm"))
    }

    @Test
    fun isPowerMenuWindow_ignoresUnrelatedSystemUiWindows() {
        assertFalse(PowerMenuGuardService.isPowerMenuWindow("android.widget.framelayout"))
        assertFalse(PowerMenuGuardService.isPowerMenuWindow("com.android.systemui.volume.volumedialogimpl"))
        assertFalse(PowerMenuGuardService.isPowerMenuWindow("com.android.systemui.statusbar.notification.shade"))
    }

    @Test
    fun isNotificationShadeWindow_matchesShadeAndQuickSettingsPanels() {
        assertTrue(PowerMenuGuardService.isNotificationShadeWindow("com.android.systemui.shade.notificationshadewindowview"))
        assertTrue(PowerMenuGuardService.isNotificationShadeWindow("com.android.systemui.statusbar.phone.notificationpanelview"))
        assertTrue(PowerMenuGuardService.isNotificationShadeWindow("com.samsung.android.systemui.quicksettingspanel"))
    }

    @Test
    fun isNotificationShadeWindow_ignoresUnrelatedWindows() {
        assertFalse(PowerMenuGuardService.isNotificationShadeWindow("com.android.systemui.volume.volumedialogimpl"))
        assertFalse(PowerMenuGuardService.isNotificationShadeWindow("com.dsalmun.luxalarmplus.alarmactivity"))
    }
}
