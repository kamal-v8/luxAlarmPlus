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

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.dsalmun.luxalarmplus.ui.theme.LuxAlarmTheme

class MainActivity : ComponentActivity() {
    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean
            ->
            // TODO: Handle notification permission result
        }

    private val requestExactAlarmPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            // Check if permission was granted after returning from settings
            if (!AppContainer.repository.canScheduleExactAlarms()) {
                // TODO: User didn't grant permission. Show a dialog explaining why it's needed
            }
        }

    override fun onResume() {
        super.onResume()
        if (AppContainer.repository.isAlarmRinging()) {
            // Re-launch AlarmActivity to resume the ringing alarm.
            // The notification's full-screen intent may have been dismissed or
            // the activity killed (e.g. swipe from recents). Re-posting the
            // notification re-launches AlarmActivity with the persisted state.
            val state = AppContainer.repository.loadRingingAlarmState()
            if (state != null) {
                val intent = Intent(this, AlarmActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("alarm_id", state.alarmId)
                    state.ringtoneUri?.let { putExtra("ringtone_uri", it) }
                    state.volume?.let { putExtra("volume", it) }
                    putExtra("vibration_enabled", state.vibrationEnabled)
                    putExtra(AlarmActivity.EXTRA_IS_WAKE_UP_CHECK, state.isWakeUpCheck)
                }
                startActivity(intent)
            } else {
                AppContainer.repository.clearRingingAlarm()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestRequiredPermissions()

        enableEdgeToEdge()
        setContent {
            LuxAlarmTheme {
                var currentScreen by remember { mutableStateOf(AppScreen.Alarms) }

                BackHandler(enabled = currentScreen != AppScreen.Alarms) {
                    currentScreen = when (currentScreen) {
                        AppScreen.Diagnostics -> AppScreen.Settings
                        else -> AppScreen.Alarms
                    }
                }
                when (currentScreen) {
                    AppScreen.Alarms ->
                        AlarmScreen(onSettingsClick = { currentScreen = AppScreen.Settings })
                    AppScreen.Settings ->
                        SettingsScreen(
                            onBackClick = { currentScreen = AppScreen.Alarms },
                            onDiagnosticsClick = { currentScreen = AppScreen.Diagnostics },
                        )
                    AppScreen.Diagnostics ->
                        DiagnosticsScreen(onBackClick = { currentScreen = AppScreen.Settings })
                }
            }
        }
    }

    private enum class AppScreen {
        Alarms,
        Settings,
        Diagnostics,
    }

    private fun requestRequiredPermissions() {
        // Request notification permission (Android 13+)
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
        ) {
            requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        // Request exact alarm permission
        if (!AppContainer.repository.canScheduleExactAlarms()) {
            requestExactAlarmPermission()
        }

        // Request full-screen intent permission (Android 14+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = getSystemService(NotificationManager::class.java)
            if (!nm.canUseFullScreenIntent()) {
                val intent =
                    Intent(
                        Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        "package:$packageName".toUri(),
                    )
                startActivity(intent)
            }
        }
    }

    private fun requestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent =
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = "package:$packageName".toUri()
                }
            requestExactAlarmPermissionLauncher.launch(intent)
        }
    }
}
