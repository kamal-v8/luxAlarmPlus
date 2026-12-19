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

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.dsalmun.luxalarmplus.data.RingingAlarmState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val alarmIds = intent?.getIntegerArrayListExtra("alarm_ids") ?: arrayListOf()
        val alarmId = alarmIds.firstOrNull() ?: -1
        val ringtoneUri = intent?.getStringExtra("ringtone_uri")
        val volume =
            if (intent?.hasExtra("volume") == true) intent.getFloatExtra("volume", 1.0f) else null
        val vibrationEnabled = intent?.getBooleanExtra("vibration_enabled", true) ?: true
        val isWakeUpCheck =
            intent?.getBooleanExtra(AlarmActivity.EXTRA_IS_WAKE_UP_CHECK, false) ?: false

        // The alarm may fire while the device is still locked, so nothing here
        // may depend on credential-encrypted storage: the ringing flag and
        // the ringing state both live in device-protected storage.
        val isFirstRing = try {
            AppContainer.repository.setRingingAlarm()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to set the ringing flag", e)
            false
        }

        if (isFirstRing) {
            // Cancel any pending wake-up check from a prior alarm so checks don't overlap.
            try {
                WakeUpCheckReceiver.cancel(context)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to cancel pending wake-up check", e)
            }
            // Persist ringing state so AlarmActivity can reconstruct if killed.
            try {
                AppContainer.repository.saveRingingAlarmState(
                    RingingAlarmState(alarmId, ringtoneUri, volume, vibrationEnabled, isWakeUpCheck)
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to save the ringing state", e)
            }
            // Post a notification with a full-screen intent that launches AlarmActivity.
            // No foreground service is used — this avoids the "Force stop" menu
            // in the notification shade.
            try {
                postAlarmNotification(
                    context = context,
                    alarmId = alarmId,
                    ringtoneUri = ringtoneUri,
                    volume = volume,
                    vibrationEnabled = vibrationEnabled,
                    isWakeUpCheck = isWakeUpCheck,
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to post the alarm notification", e)
            }
            // Schedule the watchdog so the alarm re-fires if the app is killed
            // (e.g. user swipes from Recents).
            try {
                AlarmWatchdogReceiver.scheduleWatchdog(context)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to schedule the watchdog", e)
            }
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Only deactivate valid Room alarm IDs (ignore test alarm -1).
                val realIds = alarmIds.filter { it >= 0 }
                if (realIds.isNotEmpty()) {
                    // The repository defers the deactivation while the device is
                    // locked, and applies it on the next unlock.
                    AppContainer.repository.deactivateOneShotAlarms(realIds)
                }
                AppContainer.repository.scheduleNextAlarm()
            } catch (e: Exception) {
                Log.w(TAG, "Post-alarm housekeeping failed", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postAlarmNotification(
        context: Context,
        alarmId: Int,
        ringtoneUri: String?,
        volume: Float?,
        vibrationEnabled: Boolean,
    ) {
        postAlarmNotification(context, alarmId, ringtoneUri, volume, vibrationEnabled, ALARM_NOTIFICATION_ID)
    }

    private fun createNotificationChannel(context: Context, ringtoneUri: Uri?) {
        createAlarmNotificationChannel(context, ringtoneUri)
    }

    companion object {
        private const val TAG = "AlarmReceiver"
        const val ALARM_CHANNEL_ID = "alarm_channel_id"
        const val ALARM_NOTIFICATION_ID = 1001

        /**
         * Posts an alarm notification with a full-screen intent that launches [AlarmActivity].
         * Can be called from [AlarmReceiver] (real alarm) or from [AlarmScreen] (mock/test alarm).
         */
        fun postAlarmNotification(
            context: Context,
            alarmId: Int,
            ringtoneUri: String?,
            volume: Float?,
            vibrationEnabled: Boolean,
            notificationId: Int = ALARM_NOTIFICATION_ID,
            isWakeUpCheck: Boolean = false,
        ) {
            createAlarmNotificationChannel(context, ringtoneUri?.toUri())

            val fullScreenIntent = Intent(context, AlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("alarm_id", alarmId)
                ringtoneUri?.let { putExtra("ringtone_uri", it) }
                volume?.let { putExtra("volume", it.coerceIn(0f, 1f)) }
                putExtra("vibration_enabled", vibrationEnabled)
                putExtra(AlarmActivity.EXTRA_IS_WAKE_UP_CHECK, isWakeUpCheck)
            }
            val fullScreenPendingIntent = PendingIntent.getActivity(
                context,
                0,
                fullScreenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(context, ALARM_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_luxalarm_plus)
                .setColor(ContextCompat.getColor(context, R.color.notification_accent))
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(
                    if (isWakeUpCheck) "Wake-up check — turn on the light"
                    else "Alarm Ringing"
                )
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setContentIntent(fullScreenPendingIntent)
                .setFullScreenIntent(fullScreenPendingIntent, true)
                .setOngoing(true)
                .build()

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            notificationManager.notify(notificationId, notification)
        }

        /**
         * Creates (or updates) the alarm notification channel with the given ringtone.
         */
        fun createAlarmNotificationChannel(context: Context, ringtoneUri: Uri?) {
            val name = "Alarm notifications"
            val descriptionText = "Notifications for triggered alarms"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(ALARM_CHANNEL_ID, name, importance).apply {
                description = descriptionText
                setBypassDnd(true)
                enableVibration(false) // Vibration handled by AlarmActivity
                setShowBadge(false)
                val soundUri = ringtoneUri ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                val audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .build()
                setSound(soundUri, audioAttributes)
            }
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
}
