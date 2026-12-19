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

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.PowerManager
import android.os.UserManager
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dsalmun.luxalarmplus.data.DeviceProtectedAlarmStore
import kotlin.math.max

data class DiagnosticStatus(
    val exactAlarmOk: Boolean,
    val notificationsOk: Boolean,
    val fullScreenIntentOk: Boolean,
    val batteryOptimizationExempt: Boolean,
    val backgroundRestricted: Boolean,
    val powerMenuGuardSystemEnabled: Boolean,
    val userUnlocked: Boolean,
    val mirroredAlarmCount: Int,
    val lightSensorAvailable: Boolean,
    val lightSensorName: String?,
    val lightSensorVendor: String?,
    val lightSensorMaxRange: Float?,
    val lightSensorResolution: Float?,
) {
    val batteryOk: Boolean
        get() = batteryOptimizationExempt && !backgroundRestricted

    val totalChecks: Int = 5
    val passingChecks: Int
        get() =
            listOf(
                exactAlarmOk,
                notificationsOk,
                fullScreenIntentOk,
                batteryOk,
                lightSensorAvailable,
            ).count { it }
}

fun collectDiagnosticStatus(context: Context): DiagnosticStatus {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val exactAlarmOk =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

    val notificationsOk = NotificationManagerCompat.from(context).areNotificationsEnabled()

    val fullScreenIntentOk =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.canUseFullScreenIntent() ?: false
        } else {
            true
        }

    val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val batteryExempt = powerManager.isIgnoringBatteryOptimizations(context.packageName)

    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val backgroundRestricted =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            activityManager.isBackgroundRestricted
        } else {
            false
        }

    val powerMenuGuardSystemEnabled = PowerMenuGuardService.isEnabledInSystem(context)

    val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
    val userUnlocked = userManager.isUserUnlocked()

    val mirroredAlarmCount =
        try {
            DeviceProtectedAlarmStore(context).loadActiveAlarms().size
        } catch (_: Exception) {
            0
        }

    val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

    return DiagnosticStatus(
        exactAlarmOk = exactAlarmOk,
        notificationsOk = notificationsOk,
        fullScreenIntentOk = fullScreenIntentOk,
        batteryOptimizationExempt = batteryExempt,
        backgroundRestricted = backgroundRestricted,
        powerMenuGuardSystemEnabled = powerMenuGuardSystemEnabled,
        userUnlocked = userUnlocked,
        mirroredAlarmCount = mirroredAlarmCount,
        lightSensorAvailable = lightSensor != null,
        lightSensorName = lightSensor?.name,
        lightSensorVendor = lightSensor?.vendor,
        lightSensorMaxRange = lightSensor?.maximumRange,
        lightSensorResolution = lightSensor?.resolution,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(onBackClick: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settingsManager = remember { AppContainer.settingsManager }
    val requiredLuxLevel by settingsManager.requiredLuxLevel.collectAsState()

    var status by remember { mutableStateOf(collectDiagnosticStatus(context)) }
    val luxHistory = remember { mutableStateListOf<Float>() }
    var latestLux by remember { mutableFloatStateOf(0f) }

    // Refresh permissions/status on resume and sample live ambient light readings.
    DisposableEffect(lifecycleOwner) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

        val sensorListener =
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    if (event.sensor.type == Sensor.TYPE_LIGHT) {
                        val value = event.values[0].coerceAtLeast(0f)
                        latestLux = value
                        luxHistory.add(value)
                        while (luxHistory.size > MAX_LUX_SAMPLES) {
                            luxHistory.removeAt(0)
                        }
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
            }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    status = collectDiagnosticStatus(context)
                    lightSensor?.let {
                        sensorManager.registerListener(
                            sensorListener,
                            it,
                            SensorManager.SENSOR_DELAY_UI,
                        )
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    sensorManager.unregisterListener(sensorListener)
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            sensorManager.unregisterListener(sensorListener)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Reliability Diagnostics") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back_24px),
                            contentDescription = "Back",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.primary,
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
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Overall summary banner
            val allPassing = status.passingChecks == status.totalChecks
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.cardColors(
                        containerColor =
                            if (allPassing) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.errorContainer
                    ),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text =
                            if (allPassing) "All alarm checks passing"
                            else "${status.totalChecks - status.passingChecks} check(s) need attention",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color =
                            if (allPassing) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${status.passingChecks} of ${status.totalChecks} reliability checks ready. Tap any action below to open system settings.",
                        fontSize = 13.sp,
                        color =
                            (if (allPassing) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onErrorContainer)
                                .copy(alpha = 0.8f),
                    )
                }
            }

            // Permission & power checks
            DiagnosticCheckCard(
                title = "Exact Alarms",
                description = "Required so alarms fire at the exact minute, even during Doze.",
                ok = status.exactAlarmOk,
                statusText = if (status.exactAlarmOk) "Allowed" else "Missing",
                actionLabel = if (status.exactAlarmOk) "Manage" else "Grant",
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        openSettingsSafely(
                            context,
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                data = "package:${context.packageName}".toUri()
                            },
                        )
                    } else {
                        openAppDetails(context)
                    }
                },
            )

            DiagnosticCheckCard(
                title = "Notifications",
                description = "Needed to post the ringing alarm alert and reopen the alarm screen.",
                ok = status.notificationsOk,
                statusText = if (status.notificationsOk) "Enabled" else "Blocked",
                actionLabel = if (status.notificationsOk) "Manage" else "Enable",
                onAction = {
                    openSettingsSafely(
                        context,
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        },
                    )
                },
            )

            DiagnosticCheckCard(
                title = "Full-Screen Intent",
                description = "Allows the alarm screen to wake and cover your lock screen (Android 14+).",
                ok = status.fullScreenIntentOk,
                statusText = if (status.fullScreenIntentOk) "Allowed" else "Denied",
                actionLabel = if (status.fullScreenIntentOk) "Manage" else "Grant",
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        openSettingsSafely(
                            context,
                            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                data = "package:${context.packageName}".toUri()
                            },
                        )
                    } else {
                        openAppDetails(context)
                    }
                },
            )

            DiagnosticCheckCard(
                title = "Battery Optimization",
                description =
                    when {
                        status.batteryOk ->
                            "Unrestricted — exempted from Doze and background restrictions."
                        status.backgroundRestricted ->
                            "Background usage is restricted. Open App info → App battery usage → Allow background usage → Unrestricted."
                        else ->
                            "Background is allowed, but Android still reports Doze optimization enabled. Open App info → App battery usage → tap \"Allow background usage\" → choose \"Unrestricted\"."
                    },
                ok = status.batteryOk,
                statusText =
                    when {
                        status.batteryOk -> "Unrestricted"
                        status.backgroundRestricted -> "Restricted"
                        else -> "Optimized"
                    },
                actionLabel = if (status.batteryOk) "Open" else "Fix",
                onAction = {
                    // On Android 12–16, App Info hosts the Unrestricted battery toggle.
                    openAppDetails(context)
                },
                secondaryActionLabel = if (!status.batteryOk) "Battery list" else null,
                onSecondaryAction = {
                    openSettingsSafely(
                        context,
                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                    )
                },
            )

            // Direct boot snapshot status
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Direct Boot Mirror",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        StatusPill(
                            text = if (status.userUnlocked) "Synced" else "Locked",
                            ok = true,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text =
                            "${status.mirroredAlarmCount} active alarm(s) mirrored in device-protected storage for reboot recovery before unlock.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    )
                }
            }

            // Ambient light sensor card + live graph
            LightSensorDiagnosticsCard(
                status = status,
                latestLux = latestLux,
                requiredLuxLevel = requiredLuxLevel,
                luxHistory = luxHistory,
            )

            // Hardware / OS notes
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    ),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Platform Notes",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text =
                            "• Some OEM skins (Xiaomi, Samsung, OnePlus, Vivo) add extra autostart / background-activity toggles inside App Info.\n" +
                                "• Standard apps cannot block the physical power button or turn on a completely powered-off phone.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = { openAppDetails(context) }) {
                        Text("Open App Info")
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticCheckCard(
    title: String,
    description: String,
    ok: Boolean,
    statusText: String,
    actionLabel: String,
    onAction: () -> Unit,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StatusPill(text = statusText, ok = ok)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (secondaryActionLabel != null && onSecondaryAction != null) {
                    TextButton(onClick = onSecondaryAction) { Text(secondaryActionLabel) }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                if (ok) {
                    TextButton(onClick = onAction) { Text(actionLabel) }
                } else {
                    FilledTonalButton(onClick = onAction) { Text(actionLabel) }
                }
            }
        }
    }
}

@Composable
private fun LightSensorDiagnosticsCard(
    status: DiagnosticStatus,
    latestLux: Float,
    requiredLuxLevel: Float,
    luxHistory: List<Float>,
) {
    val meetsThreshold = latestLux >= requiredLuxLevel
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Ambient Light Sensor",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StatusPill(
                    text = if (status.lightSensorAvailable) "Detected" else "Missing",
                    ok = status.lightSensorAvailable,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (!status.lightSensorAvailable) {
                Text(
                    text = "No TYPE_LIGHT hardware sensor reported by this device.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                Text(
                    text = "${status.lightSensorName ?: "Unknown"} (${status.lightSensorVendor ?: "Unknown"})",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                )
                Text(
                    text =
                        "Range: 0–${status.lightSensorMaxRange?.toInt() ?: 0} lx • Resolution: ${status.lightSensorResolution ?: 0f} lx",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = "${latestLux.toInt()} lx",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color =
                            if (meetsThreshold) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Target: ${requiredLuxLevel.toInt()} lx",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                LiveLuxGraph(
                    samples = luxHistory,
                    threshold = requiredLuxLevel,
                    lineColor = MaterialTheme.colorScheme.primary,
                    thresholdColor = MaterialTheme.colorScheme.tertiary,
                    gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f),
                    modifier = Modifier.fillMaxWidth().height(110.dp),
                )
            }
        }
    }
}

@Composable
private fun LiveLuxGraph(
    samples: List<Float>,
    threshold: Float,
    lineColor: Color,
    thresholdColor: Color,
    gridColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val w = size.width
            val h = size.height
            val maxVal = max(threshold * 1.4f, (samples.maxOrNull() ?: 0f) * 1.1f).coerceAtLeast(10f)

            // Baseline
            drawLine(
                color = gridColor,
                start = Offset(0f, h),
                end = Offset(w, h),
                strokeWidth = 1.5f,
            )

            // Threshold dashed line
            val thresholdY = (h - (threshold / maxVal) * h).coerceIn(0f, h)
            drawLine(
                color = thresholdColor,
                start = Offset(0f, thresholdY),
                end = Offset(w, thresholdY),
                strokeWidth = 2.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
            )

            if (samples.size >= 2) {
                val stepX = w / (MAX_LUX_SAMPLES - 1).coerceAtLeast(1)
                val startOffset = (MAX_LUX_SAMPLES - samples.size) * stepX
                val path = Path()
                samples.forEachIndexed { idx, value ->
                    val x = startOffset + idx * stepX
                    val y = (h - (value / maxVal) * h).coerceIn(0f, h)
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(width = 4f, cap = StrokeCap.Round),
                )
            } else if (samples.size == 1) {
                val y = (h - (samples[0] / maxVal) * h).coerceIn(0f, h)
                drawCircle(color = lineColor, radius = 5f, center = Offset(w, y))
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, ok: Boolean) {
    Surface(
        shape = RoundedCornerShape(50),
        color =
            if (ok) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.errorContainer,
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color =
                if (ok) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

private fun openSettingsSafely(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        openAppDetails(context)
    } catch (_: SecurityException) {
        openAppDetails(context)
    }
}

private fun openAppDetails(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = "package:${context.packageName}".toUri()
            }
        )
    } catch (_: Exception) {
        // Ignore if device has no settings handler
    }
}

private const val MAX_LUX_SAMPLES = 30
