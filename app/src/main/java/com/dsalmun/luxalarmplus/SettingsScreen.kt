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

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun rememberLightSensorValue(): Float {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var lightLevel by remember { mutableFloatStateOf(0f) }

    DisposableEffect(lifecycleOwner) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

        val listener =
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    if (event.sensor.type == Sensor.TYPE_LIGHT) {
                        lightLevel = event.values[0]
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
            }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    lightSensor?.let {
                        sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL)
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    sensorManager.unregisterListener(listener)
                }
                else -> {}
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            sensorManager.unregisterListener(listener)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    return lightLevel
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBackClick: () -> Unit,
    onDiagnosticsClick: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settingsManager = remember { AppContainer.settingsManager }

    val requiredLuxLevel by settingsManager.requiredLuxLevel.collectAsState()
    var luxSlider by remember(requiredLuxLevel) { mutableFloatStateOf(requiredLuxLevel) }
    val currentLightLevel = rememberLightSensorValue()

    val luxHoldTimerEnabled by settingsManager.luxHoldTimerEnabled.collectAsState()
    val luxHoldDurationSeconds by settingsManager.luxHoldDurationSeconds.collectAsState()
    var holdSlider by remember(luxHoldDurationSeconds) {
        mutableFloatStateOf(luxHoldDurationSeconds.toFloat())
    }

    val volumeRampEnabled by settingsManager.volumeRampEnabled.collectAsState()
    val sunriseGlowEnabled by settingsManager.sunriseGlowEnabled.collectAsState()
    val volumeRampDurationSeconds by settingsManager.volumeRampDurationSeconds.collectAsState()
    var rampSlider by remember(volumeRampDurationSeconds) {
        mutableFloatStateOf(volumeRampDurationSeconds.toFloat())
    }

    val volumeFloorEnabled by settingsManager.volumeFloorEnabled.collectAsState()
    val volumeFloorPercent by settingsManager.volumeFloorPercent.collectAsState()
    var floorSlider by remember(volumeFloorPercent) {
        mutableFloatStateOf(volumeFloorPercent.toFloat())
    }

    val wakeUpCheckEnabled by settingsManager.wakeUpCheckEnabled.collectAsState()
    val wakeUpCheckDelayMinutes by settingsManager.wakeUpCheckDelayMinutes.collectAsState()
    var wakeUpSlider by remember(wakeUpCheckDelayMinutes) {
        mutableFloatStateOf(wakeUpCheckDelayMinutes.toFloat())
    }

    val lockScreenPinEnabled by settingsManager.lockScreenPinEnabled.collectAsState()
    val blockVolumeButtonsEnabled by settingsManager.blockVolumeButtonsEnabled.collectAsState()
    val blockPowerMenuEnabled by settingsManager.blockPowerMenuEnabled.collectAsState()
    val rebootRescheduleEnabled by settingsManager.rebootRescheduleEnabled.collectAsState()

    var showPowerMenuSetupDialog by remember { mutableStateOf(false) }

    var diagSummary by remember { mutableStateOf(collectDiagnosticStatus(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val updated = collectDiagnosticStatus(context)
                diagSummary = updated
                if (updated.powerMenuGuardSystemEnabled) {
                    showPowerMenuSetupDialog = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back_24px),
                            contentDescription = "Back",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .consumeWindowInsets(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Compact diagnostics row
            DiagnosticsBanner(status = diagSummary, onClick = onDiagnosticsClick)

            // LIGHT
            SettingsSection(title = "LIGHT") {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Light threshold",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Now ${currentLightLevel.toInt()} lx",
                                fontSize = 12.sp,
                                color =
                                    if (currentLightLevel >= luxSlider) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${luxSlider.toInt()} lx",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Slider(
                        value = luxSlider,
                        onValueChange = { luxSlider = it },
                        onValueChangeFinished = { settingsManager.setRequiredLuxLevel(luxSlider) },
                        valueRange = SettingsManager.MIN_LUX_LEVEL..SettingsManager.MAX_LUX_LEVEL,
                    )
                }

                SettingsDivider()

                ToggleRow(
                    title = "Hold timer",
                    subtitle = "Require bright light for ${holdSlider.toInt()}s before dismiss",
                    checked = luxHoldTimerEnabled,
                    onCheckedChange = { settingsManager.setLuxHoldTimerEnabled(it) },
                )
                AnimatedVisibility(visible = luxHoldTimerEnabled) {
                    InlineSlider(
                        label = "Duration",
                        valueLabel = "${holdSlider.toInt()}s",
                        value = holdSlider,
                        onValueChange = { holdSlider = it },
                        onValueChangeFinished = {
                            settingsManager.setLuxHoldDurationSeconds(holdSlider.toInt())
                        },
                        valueRange =
                            SettingsManager.MIN_LUX_HOLD_DURATION.toFloat()..
                                SettingsManager.MAX_LUX_HOLD_DURATION.toFloat(),
                    )
                }
            }

            // WAKE-UP
            SettingsSection(title = "WAKE-UP") {
                ToggleRow(
                    title = "Gradual volume ramp",
                    subtitle = "Fade audio up smoothly",
                    checked = volumeRampEnabled,
                    onCheckedChange = { settingsManager.setVolumeRampEnabled(it) },
                )
                SettingsDivider()
                ToggleRow(
                    title = "Sunrise screen glow",
                    subtitle = "Warm indigo-to-morning light screen",
                    checked = sunriseGlowEnabled,
                    onCheckedChange = { settingsManager.setSunriseGlowEnabled(it) },
                )
                AnimatedVisibility(visible = volumeRampEnabled || sunriseGlowEnabled) {
                    InlineSlider(
                        label = "Transition",
                        valueLabel = "${rampSlider.toInt()}s",
                        value = rampSlider,
                        onValueChange = { rampSlider = it },
                        onValueChangeFinished = {
                            settingsManager.setVolumeRampDurationSeconds(rampSlider.toInt())
                        },
                        valueRange =
                            SettingsManager.MIN_VOLUME_RAMP_DURATION.toFloat()..
                                SettingsManager.MAX_VOLUME_RAMP_DURATION.toFloat(),
                    )
                }
                SettingsDivider()
                ToggleRow(
                    title = "Volume floor",
                    subtitle = "Restore alarm volume if lowered",
                    checked = volumeFloorEnabled,
                    onCheckedChange = { settingsManager.setVolumeFloorEnabled(it) },
                )
                AnimatedVisibility(visible = volumeFloorEnabled) {
                    InlineSlider(
                        label = "Minimum",
                        valueLabel = "${floorSlider.toInt()}%",
                        value = floorSlider,
                        onValueChange = { floorSlider = it },
                        onValueChangeFinished = {
                            settingsManager.setVolumeFloorPercent(floorSlider.toInt())
                        },
                        valueRange =
                            SettingsManager.MIN_VOLUME_FLOOR_PERCENT.toFloat()..
                                SettingsManager.MAX_VOLUME_FLOOR_PERCENT.toFloat(),
                    )
                }
                SettingsDivider()
                ToggleRow(
                    title = "Re-ring wake-up check",
                    subtitle = "Re-ring once if room goes dark again",
                    checked = wakeUpCheckEnabled,
                    onCheckedChange = { settingsManager.setWakeUpCheckEnabled(it) },
                )
                AnimatedVisibility(visible = wakeUpCheckEnabled) {
                    InlineSlider(
                        label = "Delay",
                        valueLabel = "${wakeUpSlider.toInt()} min",
                        value = wakeUpSlider,
                        onValueChange = { wakeUpSlider = it },
                        onValueChangeFinished = {
                            settingsManager.setWakeUpCheckDelayMinutes(wakeUpSlider.toInt())
                        },
                        valueRange =
                            SettingsManager.MIN_WAKE_UP_CHECK_DELAY.toFloat()..
                                SettingsManager.MAX_WAKE_UP_CHECK_DELAY.toFloat(),
                        steps =
                            SettingsManager.MAX_WAKE_UP_CHECK_DELAY -
                                SettingsManager.MIN_WAKE_UP_CHECK_DELAY - 1,
                    )
                }
            }

            // PROTECTION
            SettingsSection(title = "PROTECTION") {
                ToggleRow(
                    title = "Lock screen pinning",
                    subtitle = "Keep alarm screen on top until dismissed",
                    checked = lockScreenPinEnabled,
                    onCheckedChange = { settingsManager.setLockScreenPinEnabled(it) },
                )
                SettingsDivider()
                ToggleRow(
                    title = "Block volume buttons",
                    subtitle = "Ignore volume keys while ringing",
                    checked = blockVolumeButtonsEnabled,
                    onCheckedChange = { settingsManager.setBlockVolumeButtonsEnabled(it) },
                )
                SettingsDivider()
                ToggleRow(
                    title = "Dismiss power menu",
                    subtitle =
                        if (diagSummary.powerMenuGuardSystemEnabled) {
                            "Optional • Accessibility active"
                        } else {
                            "Optional • Needs Accessibility setup"
                        },
                    checked = blockPowerMenuEnabled,
                    onCheckedChange = { enabled ->
                        settingsManager.setBlockPowerMenuEnabled(enabled)
                        if (enabled && !diagSummary.powerMenuGuardSystemEnabled) {
                            showPowerMenuSetupDialog = true
                        }
                    },
                )
                AnimatedVisibility(visible = blockPowerMenuEnabled) {
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Cannot block hardware force-off.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { showPowerMenuSetupDialog = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text(
                                text =
                                    if (diagSummary.powerMenuGuardSystemEnabled) "Guide"
                                    else "Setup",
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }

            // SYSTEM
            SettingsSection(title = "SYSTEM") {
                ToggleRow(
                    title = "Reboot recovery",
                    subtitle = "Re-arm alarms after reboot before unlock (Direct Boot)",
                    checked = rebootRescheduleEnabled,
                    onCheckedChange = { settingsManager.setRebootRescheduleEnabled(it) },
                )
            }

            Text(
                text = "Standard Android apps cannot power on a completely shut-down phone or disable a 10–15s hardware force-shutdown.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                lineHeight = 17.sp,
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showPowerMenuSetupDialog) {
        PowerMenuSetupDialog(
            serviceEnabled = diagSummary.powerMenuGuardSystemEnabled,
            onOpenAppInfo = { openAppInfoSettings(context) },
            onOpenAccessibility = { openAccessibilitySettings(context) },
            onDismiss = { showPowerMenuSetupDialog = false },
        )
    }
}

@Composable
private fun PowerMenuSetupDialog(
    serviceEnabled: Boolean,
    onOpenAppInfo: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text =
                    if (serviceEnabled) "Power-menu guard active"
                    else "Enable Accessibility access",
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (serviceEnabled) {
                    Text(
                        text =
                            "luxAlarm+ will auto-close the software power menu (and the Quick Settings shade when Lock Screen Pinning is on) while an alarm is ringing.",
                        fontSize = 14.sp,
                    )
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Text(
                        text = "Android blocks Accessibility for sideloaded apps until you allow restricted settings:",
                        fontSize = 13.sp,
                    )
                    Text(
                        text = "1. Tap Accessibility and select luxAlarm+ once. If Android shows \"App was denied access\", close it.",
                        fontSize = 13.sp,
                    )
                    Text(
                        text = "2. Tap App Info → ⋮ (top-right) → Allow restricted settings → confirm your PIN or fingerprint.",
                        fontSize = 13.sp,
                    )
                    Text(
                        text = "3. Return to Accessibility → Installed/Downloaded apps → luxAlarm+ → turn On.",
                        fontSize = 13.sp,
                    )
                    Text(
                        text = "Samsung: if the ⋮ option is missing, temporarily disable Security & privacy → Auto Blocker.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Open Accessibility settings, select luxAlarm+, and turn the service On.",
                        fontSize = 13.sp,
                    )
                }
                Text(
                    text = "Privacy: this service cannot read screen content and ignores all apps except SystemUI. It cannot stop a 10–15s hardware force-shutdown.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenAccessibility) {
                Text(if (serviceEnabled) "Manage" else "Accessibility")
            }
        },
        dismissButton = {
            Row {
                if (!serviceEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    TextButton(onClick = onOpenAppInfo) {
                        Text("App Info")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        },
    )
}

@Composable
private fun DiagnosticsBanner(
    status: DiagnosticStatus,
    onClick: () -> Unit,
) {
    val allOk = status.passingChecks == status.totalChecks
    val bg =
        if (allOk) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.errorContainer
    val fg =
        if (allOk) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onErrorContainer

    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Reliability Diagnostics",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = fg,
                )
                Text(
                    text =
                        if (allOk) "All ${status.totalChecks} checks passing"
                        else "${status.passingChecks}/${status.totalChecks} checks passing",
                    fontSize = 12.sp,
                    color = fg.copy(alpha = 0.8f),
                )
            }
            Text(
                text = "Open ›",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = fg,
            )
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun InlineSlider(
    label: String,
    valueLabel: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = valueLabel,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps,
        )
    }
}

private fun openAccessibilitySettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        // Device does not expose Accessibility Settings directly.
    }
}

private fun openAppInfoSettings(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = "package:${context.packageName}".toUri()
            }
        )
    } catch (_: ActivityNotFoundException) {
        // Device does not expose App Info directly.
    }
}
