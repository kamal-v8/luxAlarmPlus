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

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import java.util.Locale

/**
 * Optional, opt-in AccessibilityService that dismisses the software power menu
 * (Global Actions dialog) and — when Lock Screen Pinning is also enabled — the
 * Quick Settings / notification shade while an alarm is actively ringing.
 *
 * Least-privilege configuration:
 *  - `canRetrieveWindowContent="false"` — never reads screen text or UI trees.
 *  - `packageNames="com.android.systemui"` — ignores all other apps.
 *  - `notificationTimeout="0"` — reacts immediately without an added 100ms delay.
 *  - Active ONLY when both the in-app toggle is enabled AND an alarm is ringing.
 *
 * Limitation: Android does not allow any app to block a hardware long-press
 * force-shutdown (holding Power for 10–15s).
 */
class PowerMenuGuardService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var lastShadeDismissMs = 0L

    private val followUpBackRunnable = Runnable {
        if (isGuardActive()) {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return
        }
        if (!isGuardActive()) return

        val className = event.className?.toString()?.lowercase(Locale.ROOT) ?: return

        if (isPowerMenuWindow(className)) {
            Log.i(TAG, "Dismissing SystemUI power menu while alarm is ringing ($className)")
            performGlobalAction(GLOBAL_ACTION_BACK)
            // Send one fast follow-up back in case the first fired mid-animation
            // or closed a nested shutdown confirmation overlay.
            handler.removeCallbacks(followUpBackRunnable)
            handler.postDelayed(followUpBackRunnable, FOLLOW_UP_BACK_DELAY_MS)
            return
        }

        // Many OEM skins (including Samsung One UI) also expose a power button
        // inside Quick Settings; collapse the shade when pinning is enabled.
        val pinEnabled = try {
            AppContainer.settingsManager.getLockScreenPinEnabled()
        } catch (_: Exception) {
            false
        }
        if (pinEnabled && isNotificationShadeWindow(className)) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastShadeDismissMs >= SHADE_DISMISS_DEBOUNCE_MS) {
                lastShadeDismissMs = now
                Log.i(TAG, "Collapsing notification shade while alarm is ringing ($className)")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                } else {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
            }
        }
    }

    private fun isGuardActive(): Boolean {
        val enabled = try {
            AppContainer.settingsManager.getBlockPowerMenuEnabled()
        } catch (_: Exception) {
            return false
        }
        if (!enabled) return false

        return try {
            AppContainer.repository.isAlarmRinging()
        } catch (_: Exception) {
            false
        }
    }

    override fun onInterrupt() {
        handler.removeCallbacksAndMessages(null)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
    }

    companion object {
        private const val TAG = "PowerMenuGuard"
        private const val FOLLOW_UP_BACK_DELAY_MS = 120L
        private const val SHADE_DISMISS_DEBOUNCE_MS = 250L

        /**
         * Matches common AOSP and OEM SystemUI global-actions / power-menu
         * window class names without inspecting window content.
         */
        internal fun isPowerMenuWindow(classNameLower: String): Boolean =
            classNameLower.contains("globalactions") ||
                classNameLower.contains("powermenu") ||
                classNameLower.contains("powerdialog") ||
                classNameLower.contains("shutdown") ||
                classNameLower.contains("poweroff") ||
                classNameLower.contains("secglobalactions")

        /**
         * Matches common AOSP and OEM SystemUI notification shade / Quick Settings
         * panels where an in-shade power icon can be tapped.
         */
        internal fun isNotificationShadeWindow(classNameLower: String): Boolean =
            classNameLower.contains("notificationshade") ||
                classNameLower.contains("notificationpanel") ||
                classNameLower.contains("quicksettings") ||
                classNameLower.contains("qsfragment") ||
                classNameLower.contains("statusbarsub")

        /**
         * Returns `true` when the user has enabled this service in Android's
         * Accessibility settings.
         */
        fun isEnabledInSystem(context: Context): Boolean {
            return try {
                val expected = ComponentName(context, PowerMenuGuardService::class.java)
                val enabledServices =
                    Settings.Secure.getString(
                        context.contentResolver,
                        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                    ) ?: return false
                val splitter = TextUtils.SimpleStringSplitter(':')
                splitter.setString(enabledServices)
                while (splitter.hasNext()) {
                    val component = ComponentName.unflattenFromString(splitter.next())
                    if (component == expected) return true
                }
                false
            } catch (e: Exception) {
                Log.w(TAG, "Failed to query enabled accessibility services", e)
                false
            }
        }
    }
}
