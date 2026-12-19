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

import android.content.Context
import android.content.SharedPreferences
import android.os.UserManager
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The user settings.
 *
 * The settings live in device-protected storage so that they are readable
 * before the user has unlocked the device: the alarm screen may be shown
 * while the device is still locked.
 *
 * None of the settings are sensitive — the "screen pinning" setting is only
 * a flag that tells the app to enable Android's system screen pinning, no
 * secret is stored.
 */
class SettingsManager(context: Context) {
    private val appContext: Context = context.applicationContext

    private val prefs: SharedPreferences =
        context.createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _requiredLuxLevel = MutableStateFlow(getRequiredLuxLevel())
    val requiredLuxLevel: StateFlow<Float> = _requiredLuxLevel.asStateFlow()

    private val _lockScreenPinEnabled = MutableStateFlow(getLockScreenPinEnabled())
    val lockScreenPinEnabled: StateFlow<Boolean> = _lockScreenPinEnabled.asStateFlow()

    private val _luxHoldTimerEnabled = MutableStateFlow(getLuxHoldTimerEnabled())
    val luxHoldTimerEnabled: StateFlow<Boolean> = _luxHoldTimerEnabled.asStateFlow()

    private val _luxHoldDurationSeconds = MutableStateFlow(getLuxHoldDurationSeconds())
    val luxHoldDurationSeconds: StateFlow<Int> = _luxHoldDurationSeconds.asStateFlow()

    private val _blockVolumeButtonsEnabled = MutableStateFlow(getBlockVolumeButtonsEnabled())
    val blockVolumeButtonsEnabled: StateFlow<Boolean> = _blockVolumeButtonsEnabled.asStateFlow()

    private val _rebootRescheduleEnabled = MutableStateFlow(getRebootRescheduleEnabled())
    val rebootRescheduleEnabled: StateFlow<Boolean> = _rebootRescheduleEnabled.asStateFlow()

    private val _volumeFloorEnabled = MutableStateFlow(getVolumeFloorEnabled())
    val volumeFloorEnabled: StateFlow<Boolean> = _volumeFloorEnabled.asStateFlow()

    private val _volumeFloorPercent = MutableStateFlow(getVolumeFloorPercent())
    val volumeFloorPercent: StateFlow<Int> = _volumeFloorPercent.asStateFlow()

    private val _volumeRampEnabled = MutableStateFlow(getVolumeRampEnabled())
    val volumeRampEnabled: StateFlow<Boolean> = _volumeRampEnabled.asStateFlow()

    private val _volumeRampDurationSeconds = MutableStateFlow(getVolumeRampDurationSeconds())
    val volumeRampDurationSeconds: StateFlow<Int> = _volumeRampDurationSeconds.asStateFlow()

    private val _sunriseGlowEnabled = MutableStateFlow(getSunriseGlowEnabled())
    val sunriseGlowEnabled: StateFlow<Boolean> = _sunriseGlowEnabled.asStateFlow()

    private val _wakeUpCheckEnabled = MutableStateFlow(getWakeUpCheckEnabled())
    val wakeUpCheckEnabled: StateFlow<Boolean> = _wakeUpCheckEnabled.asStateFlow()

    private val _wakeUpCheckDelayMinutes = MutableStateFlow(getWakeUpCheckDelayMinutes())
    val wakeUpCheckDelayMinutes: StateFlow<Int> = _wakeUpCheckDelayMinutes.asStateFlow()

    private val _blockPowerMenuEnabled = MutableStateFlow(getBlockPowerMenuEnabled())
    val blockPowerMenuEnabled: StateFlow<Boolean> = _blockPowerMenuEnabled.asStateFlow()

    init {
        migrateLegacyPreferences()
    }

    fun getRequiredLuxLevel(): Float {
        return prefs.getFloat(KEY_REQUIRED_LUX_LEVEL, DEFAULT_LUX_LEVEL)
    }

    fun setRequiredLuxLevel(level: Float) {
        prefs.edit { putFloat(KEY_REQUIRED_LUX_LEVEL, level) }
        _requiredLuxLevel.value = level
    }

    fun getLockScreenPinEnabled(): Boolean {
        return prefs.getBoolean(KEY_LOCK_SCREEN_PIN, DEFAULT_LOCK_SCREEN_PIN)
    }

    fun setLockScreenPinEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_LOCK_SCREEN_PIN, enabled) }
        _lockScreenPinEnabled.value = enabled
    }

    fun getLuxHoldTimerEnabled(): Boolean {
        return prefs.getBoolean(KEY_LUX_HOLD_TIMER_ENABLED, DEFAULT_LUX_HOLD_TIMER_ENABLED)
    }

    fun setLuxHoldTimerEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_LUX_HOLD_TIMER_ENABLED, enabled) }
        _luxHoldTimerEnabled.value = enabled
    }

    fun getLuxHoldDurationSeconds(): Int {
        return prefs.getInt(KEY_LUX_HOLD_DURATION, DEFAULT_LUX_HOLD_DURATION)
    }

    fun setLuxHoldDurationSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(MIN_LUX_HOLD_DURATION, MAX_LUX_HOLD_DURATION)
        prefs.edit { putInt(KEY_LUX_HOLD_DURATION, clamped) }
        _luxHoldDurationSeconds.value = clamped
    }

    fun getBlockVolumeButtonsEnabled(): Boolean {
        return prefs.getBoolean(KEY_BLOCK_VOLUME_BUTTONS, DEFAULT_BLOCK_VOLUME_BUTTONS)
    }

    fun setBlockVolumeButtonsEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_BLOCK_VOLUME_BUTTONS, enabled) }
        _blockVolumeButtonsEnabled.value = enabled
    }

    fun getRebootRescheduleEnabled(): Boolean {
        return prefs.getBoolean(KEY_REBOOT_RESCHEDULE, DEFAULT_REBOOT_RESCHEDULE)
    }

    fun setRebootRescheduleEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_REBOOT_RESCHEDULE, enabled) }
        _rebootRescheduleEnabled.value = enabled
    }

    fun getVolumeFloorEnabled(): Boolean {
        return prefs.getBoolean(KEY_VOLUME_FLOOR_ENABLED, DEFAULT_VOLUME_FLOOR_ENABLED)
    }

    fun setVolumeFloorEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_VOLUME_FLOOR_ENABLED, enabled) }
        _volumeFloorEnabled.value = enabled
    }

    fun getVolumeFloorPercent(): Int {
        return prefs.getInt(KEY_VOLUME_FLOOR_PERCENT, DEFAULT_VOLUME_FLOOR_PERCENT)
            .coerceIn(MIN_VOLUME_FLOOR_PERCENT, MAX_VOLUME_FLOOR_PERCENT)
    }

    fun setVolumeFloorPercent(percent: Int) {
        val clamped = percent.coerceIn(MIN_VOLUME_FLOOR_PERCENT, MAX_VOLUME_FLOOR_PERCENT)
        prefs.edit { putInt(KEY_VOLUME_FLOOR_PERCENT, clamped) }
        _volumeFloorPercent.value = clamped
    }

    fun getVolumeRampEnabled(): Boolean {
        return prefs.getBoolean(KEY_VOLUME_RAMP_ENABLED, DEFAULT_VOLUME_RAMP_ENABLED)
    }

    fun setVolumeRampEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_VOLUME_RAMP_ENABLED, enabled) }
        _volumeRampEnabled.value = enabled
    }

    fun getVolumeRampDurationSeconds(): Int {
        return prefs.getInt(KEY_VOLUME_RAMP_DURATION, DEFAULT_VOLUME_RAMP_DURATION)
            .coerceIn(MIN_VOLUME_RAMP_DURATION, MAX_VOLUME_RAMP_DURATION)
    }

    fun setVolumeRampDurationSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(MIN_VOLUME_RAMP_DURATION, MAX_VOLUME_RAMP_DURATION)
        prefs.edit { putInt(KEY_VOLUME_RAMP_DURATION, clamped) }
        _volumeRampDurationSeconds.value = clamped
    }

    fun getSunriseGlowEnabled(): Boolean {
        return prefs.getBoolean(KEY_SUNRISE_GLOW_ENABLED, DEFAULT_SUNRISE_GLOW_ENABLED)
    }

    fun setSunriseGlowEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SUNRISE_GLOW_ENABLED, enabled) }
        _sunriseGlowEnabled.value = enabled
    }

    fun getWakeUpCheckEnabled(): Boolean {
        return prefs.getBoolean(KEY_WAKE_UP_CHECK_ENABLED, DEFAULT_WAKE_UP_CHECK_ENABLED)
    }

    fun setWakeUpCheckEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_WAKE_UP_CHECK_ENABLED, enabled) }
        _wakeUpCheckEnabled.value = enabled
    }

    fun getWakeUpCheckDelayMinutes(): Int {
        return prefs.getInt(KEY_WAKE_UP_CHECK_DELAY_MIN, DEFAULT_WAKE_UP_CHECK_DELAY)
            .coerceIn(MIN_WAKE_UP_CHECK_DELAY, MAX_WAKE_UP_CHECK_DELAY)
    }

    fun setWakeUpCheckDelayMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(MIN_WAKE_UP_CHECK_DELAY, MAX_WAKE_UP_CHECK_DELAY)
        prefs.edit { putInt(KEY_WAKE_UP_CHECK_DELAY_MIN, clamped) }
        _wakeUpCheckDelayMinutes.value = clamped
    }

    fun getBlockPowerMenuEnabled(): Boolean {
        return prefs.getBoolean(KEY_BLOCK_POWER_MENU, DEFAULT_BLOCK_POWER_MENU)
    }

    fun setBlockPowerMenuEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_BLOCK_POWER_MENU, enabled) }
        _blockPowerMenuEnabled.value = enabled
    }

    /**
     * The settings used to live in credential-encrypted storage, which is
     * only readable after the first unlock. Copy the values that are still
     * missing from the old location into the device-protected one.
     *
     * Called again once the user unlocks the device, in case the app was
     * started in the locked (direct boot) state.
     */
    fun migrateLegacyPreferences() {
        try {
            val userManager = appContext.getSystemService(Context.USER_SERVICE) as UserManager
            if (!userManager.isUserUnlocked()) return
            val legacy = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            var migrated = false
            for (key in LEGACY_KEYS) {
                if (prefs.contains(key) || !legacy.contains(key)) continue
                when (key) {
                    KEY_REQUIRED_LUX_LEVEL ->
                        prefs.edit { putFloat(key, legacy.getFloat(key, DEFAULT_LUX_LEVEL)) }
                    KEY_LUX_HOLD_DURATION ->
                        prefs.edit { putInt(key, legacy.getInt(key, DEFAULT_LUX_HOLD_DURATION)) }
                    else ->
                        prefs.edit { putBoolean(key, legacy.getBoolean(key, false)) }
                }
                migrated = true
            }
            if (migrated) {
                Log.i(TAG, "Migrated the settings to device-protected storage")
                _requiredLuxLevel.value = getRequiredLuxLevel()
                _lockScreenPinEnabled.value = getLockScreenPinEnabled()
                _luxHoldTimerEnabled.value = getLuxHoldTimerEnabled()
                _luxHoldDurationSeconds.value = getLuxHoldDurationSeconds()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to migrate the settings to device-protected storage", e)
        }
    }

    companion object {
        private const val TAG = "SettingsManager"
        private const val PREFS_NAME = "lux_alarm_settings"
        private const val KEY_REQUIRED_LUX_LEVEL = "required_lux_level"
        private const val KEY_LOCK_SCREEN_PIN = "lock_screen_pin_enabled"
        private const val KEY_LUX_HOLD_TIMER_ENABLED = "lux_hold_timer_enabled"
        private const val KEY_LUX_HOLD_DURATION = "lux_hold_duration_seconds"
        private const val KEY_BLOCK_VOLUME_BUTTONS = "block_volume_buttons_enabled"
        private const val KEY_REBOOT_RESCHEDULE = "reboot_reschedule_enabled"
        private const val KEY_VOLUME_FLOOR_ENABLED = "volume_floor_enabled"
        private const val KEY_VOLUME_FLOOR_PERCENT = "volume_floor_percent"
        private const val KEY_VOLUME_RAMP_ENABLED = "volume_ramp_enabled"
        private const val KEY_VOLUME_RAMP_DURATION = "volume_ramp_duration_seconds"
        private const val KEY_SUNRISE_GLOW_ENABLED = "sunrise_glow_enabled"
        private const val KEY_WAKE_UP_CHECK_ENABLED = "wake_up_check_enabled"
        private const val KEY_WAKE_UP_CHECK_DELAY_MIN = "wake_up_check_delay_minutes"
        private const val KEY_BLOCK_POWER_MENU = "block_power_menu_enabled"
        private val LEGACY_KEYS =
            listOf(
                KEY_REQUIRED_LUX_LEVEL,
                KEY_LOCK_SCREEN_PIN,
                KEY_LUX_HOLD_TIMER_ENABLED,
                KEY_LUX_HOLD_DURATION,
            )
        const val DEFAULT_LUX_LEVEL = 50f
        const val MIN_LUX_LEVEL = 1f
        const val MAX_LUX_LEVEL = 1000f
        const val DEFAULT_LOCK_SCREEN_PIN = false
        const val DEFAULT_LUX_HOLD_TIMER_ENABLED = false
        const val DEFAULT_LUX_HOLD_DURATION = 15
        const val MIN_LUX_HOLD_DURATION = 5
        const val MAX_LUX_HOLD_DURATION = 120
        const val DEFAULT_BLOCK_VOLUME_BUTTONS = false
        const val DEFAULT_REBOOT_RESCHEDULE = true
        const val DEFAULT_VOLUME_FLOOR_ENABLED = false
        const val DEFAULT_VOLUME_FLOOR_PERCENT = 80
        const val MIN_VOLUME_FLOOR_PERCENT = 10
        const val MAX_VOLUME_FLOOR_PERCENT = 100
        const val DEFAULT_VOLUME_RAMP_ENABLED = false
        const val DEFAULT_VOLUME_RAMP_DURATION = 30
        const val MIN_VOLUME_RAMP_DURATION = 10
        const val MAX_VOLUME_RAMP_DURATION = 180
        const val DEFAULT_SUNRISE_GLOW_ENABLED = false
        const val DEFAULT_WAKE_UP_CHECK_ENABLED = false
        const val DEFAULT_WAKE_UP_CHECK_DELAY = 7
        const val MIN_WAKE_UP_CHECK_DELAY = 5
        const val MAX_WAKE_UP_CHECK_DELAY = 10
        const val DEFAULT_BLOCK_POWER_MENU = false
    }
}
