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

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import com.dsalmun.luxalarmplus.data.RingingAlarmState
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Post-dismissal wake-up check.
 *
 * When enabled in settings, dismissing a real alarm schedules a single one-shot
 * check 5–10 minutes later. It briefly samples the ambient light sensor; if the
 * room is back below the required lux threshold, it re-triggers the alarm once
 * (marked as a wake-up check so dismissing the re-ring does not loop).
 */
class WakeUpCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val appContext = context.applicationContext
        val settings = try {
            AppContainer.settingsManager
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read settings during wake-up check", e)
            return
        }
        if (!settings.getWakeUpCheckEnabled()) {
            Log.i(TAG, "Wake-up check skipped: disabled in settings")
            return
        }
        // Do not overlap if another alarm is already ringing.
        val alreadyRinging = try {
            AppContainer.repository.isAlarmRinging()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to check ringing state", e)
            false
        }
        if (alreadyRinging) {
            Log.i(TAG, "Wake-up check skipped: alarm already ringing")
            return
        }

        val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)
        if (lightSensor == null) {
            Log.w(TAG, "Wake-up check skipped: no ambient light sensor available")
            return
        }

        val alarmId = intent?.getIntExtra(EXTRA_ALARM_ID, -1) ?: -1
        val ringtoneUri = intent?.getStringExtra(EXTRA_RINGTONE_URI)
        val volume =
            if (intent?.hasExtra(EXTRA_VOLUME) == true) {
                intent.getFloatExtra(EXTRA_VOLUME, 1.0f).coerceIn(0f, 1f)
            } else {
                null
            }
        val vibrationEnabled = intent?.getBooleanExtra(EXTRA_VIBRATION_ENABLED, true) ?: true
        val requiredLux = settings.getRequiredLuxLevel()

        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "luxalarmplus:WakeUpCheck",
        )
        try {
            wakeLock.acquire(WAKELOCK_TIMEOUT_MS)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to acquire wake lock for wake-up check", e)
        }

        val pendingResult = goAsync()
        val completed = AtomicBoolean(false)
        val handler = Handler(Looper.getMainLooper())
        var listener: SensorEventListener? = null

        fun finishCheck(measuredLux: Float?) {
            if (!completed.compareAndSet(false, true)) return
            handler.removeCallbacksAndMessages(null)
            listener?.let {
                try {
                    sensorManager.unregisterListener(it)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to unregister light listener", e)
                }
            }
            try {
                if (measuredLux != null && measuredLux >= requiredLux) {
                    Log.i(TAG, "Wake-up check passed: ${measuredLux.toInt()} lx >= ${requiredLux.toInt()} lx")
                } else {
                    Log.w(
                        TAG,
                        "Wake-up check failed (measured=${measuredLux?.toInt()} lx < ${requiredLux.toInt()} lx); re-ringing alarm",
                    )
                    triggerReRing(
                        context = appContext,
                        alarmId = alarmId,
                        ringtoneUri = ringtoneUri,
                        volume = volume,
                        vibrationEnabled = vibrationEnabled,
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to process wake-up check result", e)
            } finally {
                try {
                    if (wakeLock.isHeld) wakeLock.release()
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to release wake lock", e)
                }
                pendingResult.finish()
            }
        }

        listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_LIGHT) {
                    finishCheck(event.values[0])
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
        }

        val registered = try {
            sensorManager.registerListener(listener, lightSensor, SensorManager.SENSOR_DELAY_NORMAL, handler)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register light listener for wake-up check", e)
            false
        }
        if (!registered) {
            finishCheck(requiredLux) // Fail safe: do not re-ring if sensor registration fails
            return
        }

        // Wait up to SAMPLE_TIMEOUT_MS for a reading; if none arrives (e.g. sensor
        // suppressed in darkness), assume the room is dark and re-ring.
        handler.postDelayed({ finishCheck(null) }, SAMPLE_TIMEOUT_MS)
    }

    private fun triggerReRing(
        context: Context,
        alarmId: Int,
        ringtoneUri: String?,
        volume: Float?,
        vibrationEnabled: Boolean,
    ) {
        if (!AppContainer.repository.setRingingAlarm()) return
        AppContainer.repository.saveRingingAlarmState(
            RingingAlarmState(
                alarmId = alarmId,
                ringtoneUri = ringtoneUri,
                volume = volume,
                vibrationEnabled = vibrationEnabled,
                isWakeUpCheck = true,
            )
        )
        AlarmReceiver.postAlarmNotification(
            context = context,
            alarmId = alarmId,
            ringtoneUri = ringtoneUri,
            volume = volume,
            vibrationEnabled = vibrationEnabled,
            isWakeUpCheck = true,
        )
        AlarmWatchdogReceiver.scheduleWatchdog(context)
    }

    companion object {
        private const val TAG = "WakeUpCheckReceiver"
        private const val REQUEST_CODE = 9998
        private const val SAMPLE_TIMEOUT_MS = 3_000L
        private const val WAKELOCK_TIMEOUT_MS = 10_000L

        const val EXTRA_ALARM_ID = "alarm_id"
        const val EXTRA_RINGTONE_URI = "ringtone_uri"
        const val EXTRA_VOLUME = "volume"
        const val EXTRA_VIBRATION_ENABLED = "vibration_enabled"

        fun schedule(
            context: Context,
            delayMinutes: Int,
            alarmId: Int,
            ringtoneUri: String?,
            volume: Float?,
            vibrationEnabled: Boolean,
        ) {
            val safeMinutes =
                delayMinutes.coerceIn(
                    SettingsManager.MIN_WAKE_UP_CHECK_DELAY,
                    SettingsManager.MAX_WAKE_UP_CHECK_DELAY,
                )
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, WakeUpCheckReceiver::class.java).apply {
                putExtra(EXTRA_ALARM_ID, alarmId)
                ringtoneUri?.let { putExtra(EXTRA_RINGTONE_URI, it) }
                volume?.let { putExtra(EXTRA_VOLUME, it.coerceIn(0f, 1f)) }
                putExtra(EXTRA_VIBRATION_ENABLED, vibrationEnabled)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val triggerAt = System.currentTimeMillis() + safeMinutes * 60_000L
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerAt,
                            pendingIntent,
                        )
                        Log.i(TAG, "Scheduled wake-up check in ${safeMinutes}m")
                    } else {
                        Log.w(TAG, "Cannot schedule wake-up check: exact alarm permission missing")
                    }
                } else {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAt,
                        pendingIntent,
                    )
                    Log.i(TAG, "Scheduled wake-up check in ${safeMinutes}m")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to schedule wake-up check", e)
            }
        }

        fun cancel(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, WakeUpCheckReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            alarmManager.cancel(pendingIntent)
        }
    }
}
