<div align="center">
  <img src="app/src/main/ic_launcher-playstore.png" alt="luxAlarm+ icon" width="112" />
  <h1>luxAlarm+</h1>
  <p><strong>An alarm clock built for heavy sleepers. It keeps ringing until you turn on the lights.</strong></p>

  <p>
    <a href="https://github.com/kamal-v8/luxAlarmPlus/releases/latest">
      <img src="https://img.shields.io/github/v/release/kamal-v8/luxAlarmPlus?style=flat-square&color=6366f1" alt="Latest release" />
    </a>
    <img src="https://img.shields.io/badge/Android-9%2B-3ddc84?style=flat-square" alt="Android 9+" />
    <img src="https://img.shields.io/badge/Network%20permission-none-1f2937?style=flat-square" alt="No network permission" />
    <img src="https://img.shields.io/github/license/kamal-v8/luxAlarmPlus?style=flat-square" alt="GPLv3 License" />
  </p>

  <p>
    <a href="https://obtainium.imranr.dev/add.html?url=https://github.com/kamal-v8/luxAlarmPlus">
      <img src="https://obtainium.imranr.dev/badge_obtainium.png" alt="Get it on Obtainium" height="64" />
    </a>
  </p>
</div>

---

## Overview

luxAlarm+ uses your phone's built-in ambient light sensor to confirm you are actually up before letting you dismiss an alarm. Turn on a lamp or open the curtains to reach your configured lux threshold — there is no snooze button and no dismissal in the dark.

It is an actively maintained fork of [LuxAlarm](https://github.com/salmundani/LuxAlarm), focused on wake-up reliability, Direct Boot survival across reboots, gradual wake-up effects, and device diagnostics.

## Features

### Wake-Up & Dismissal
- **Light-based dismissal:** Requires ambient brightness above your threshold (`1-1000 lx`) to unlock the Turn Off button.
- **Lux hold timer:** Optional requirement (`5-120 s`) to keep the room bright continuously before dismissal unlocks.
- **Gradual volume ramp:** Smooth quadratic fade-in from quiet to full volume over `10-180 s`.
- **Sunrise screen glow:** Transitions the ringing screen from deep indigo through amber to warm morning light with automatic contrast adjustment.
- **Re-ring wake-up check:** Optional single post-dismissal light check (`5-10 min` later). If the room goes dark again, the alarm re-rings once.

### Reliability & Protection
- **Direct Boot reboot recovery:** Mirrors active alarms into device-protected storage so alarms are re-armed immediately after a reboot, even before the first unlock.
- **Interrupted-alarm resume:** If the phone restarts while an alarm is actively ringing, the alarm resumes shortly after boot.
- **Bounded watchdog:** Recovers the ringing screen if the process is swiped away or killed, with a 15-second interval and a 30-minute safety cap to prevent runaway battery drain.
- **Alarm volume floor:** Optionally restores `STREAM_ALARM` to a minimum percentage (`10-100%`) while ringing if lowered via Quick Settings or Bluetooth.
- **Lock screen pinning:** Reclaims focus if you try to leave via Home, Recents, or the notification shade while ringing.
- **Volume button blocking:** Ignores hardware volume keys while ringing so alarms cannot be silenced accidentally.
- **Optional power-menu guard:** Opt-in, least-privilege Accessibility service (`canRetrieveWindowContent="false"`, `com.android.systemui` only) that auto-closes the software power menu and, when pinning is on, collapses the Quick Settings shade while ringing.
- **Reliability diagnostics:** Live checks for Exact Alarms, Notifications, Full-Screen Intent (Android 14+), Battery Optimization (`isIgnoringBatteryOptimizations` and `isBackgroundRestricted`), Direct Boot mirror count, and a live ambient light sensor graph.

### Design & Customization
- **Material Design 3:** Minimal grouped settings, dynamic colors, and full edge-to-edge layout across every screen.
- **Per-alarm settings:** Repeating weekdays, custom local ringtone, per-alarm volume, and vibration toggle.
- **Adaptive and themed icons:** Custom indigo/violet `+` launcher icon with a matching Android 13+ monochrome layer and dedicated notification icon.

## Screenshots

| Alarms | Ringing | Settings | Diagnostics |
| :---: | :---: | :---: | :---: |
| ![Alarms](docs/screenshots/alarms.png) | ![Ringing](docs/screenshots/ringing.png) | ![Settings](docs/screenshots/settings.png) | ![Diagnostics](docs/screenshots/diagnostics.png) |

## Privacy and Offline Design

luxAlarm+ operates entirely on your device. It has no accounts, analytics, crash reporting, cloud backups, or network libraries. The app cannot access the internet because it does not request the `INTERNET` or `ACCESS_NETWORK_STATE` permissions.

**Requested permissions (merged release manifest):**
- `USE_EXACT_ALARM` / `SCHEDULE_EXACT_ALARM` (API 32 and below) — fire alarms at the exact minute
- `RECEIVE_BOOT_COMPLETED` — re-arm alarms after reboot
- `WAKE_LOCK` — keep audio playback and brief wake-up sensor checks reliable
- `VIBRATE` — alarm vibration
- `POST_NOTIFICATIONS` — show ringing alarm notification
- `USE_FULL_SCREEN_INTENT` / `USE_FULL_SCREEN_ALARM` — open the alarm screen over the lock screen

Cloud backup and device-to-device transfer are explicitly disabled (`android:allowBackup="false"`).

**Verify the APK yourself:**
```bash
apkanalyzer manifest permissions app-release.apk
# Or with aapt2:
aapt2 dump permissions app-release.apk
```
Neither `android.permission.INTERNET` nor `android.permission.ACCESS_NETWORK_STATE` will appear in the output.

## Installation

### Obtainium (Recommended)

Use [Obtainium](https://obtainium.imranr.dev/) to install luxAlarm+ and receive updates directly from GitHub Releases:

1. Tap the **Get it on Obtainium** badge at the top of this page, or add the app manually with URL:
   `https://github.com/kamal-v8/luxAlarmPlus`
2. Confirm and install.

### GitHub Releases

Download the signed APK from the [Releases](https://github.com/kamal-v8/luxAlarmPlus/releases/latest) page and install it on your device (Android 9 or newer).

<details>
<summary>Enabling the optional "Dismiss power menu" setting on Android 13+</summary>

Android restricts Accessibility services for APKs installed outside an app store until you unlock them in App Info:

1. In **luxAlarm+ -> Settings -> Protection**, toggle **Dismiss power menu** on and tap **Accessibility**. Select **luxAlarm+** once (if Android displays *"App was denied access"*, close the dialog — this unlocks the next step).
2. Open **Settings -> Apps -> luxAlarm+**, tap the three-dot menu in the top-right corner, select **Allow restricted settings**, and confirm with your PIN or fingerprint. *(On Samsung devices, if that option is missing, check **Settings -> Security and privacy -> Auto Blocker**.)*
3. Return to **Settings -> Accessibility -> Installed/Downloaded apps -> luxAlarm+** and turn it on.

This service uses `canRetrieveWindowContent="false"` and monitors only `com.android.systemui` while an alarm is actively ringing. It cannot read screen text, passwords, or notifications.
</details>

## Platform Limitations

- **Hardware power button / force shutdown:** Non-rooted Android apps cannot intercept `KEYCODE_POWER` or prevent a 10-15 second hardware long-press force reboot. On Samsung devices, remapping **Side button -> Press and hold** away from the power menu helps avoid sleepy shutdowns.
- **Powering on a shut-down phone:** Only manufacturer-signed system Clock apps can schedule hardware RTC power-on alarms. Direct Boot recovers alarms immediately after a reboot (before unlock), not from a powered-off state.
- **OEM background limits:** Aggressive battery savers vary by manufacturer. Use **Settings -> Reliability Diagnostics** to confirm permissions and unrestricted battery status.

## Building from Source

Requirements: JDK 17 and Android SDK (API 36).

```bash
git clone https://github.com/kamal-v8/luxAlarmPlus.git
cd luxAlarmPlus

# Run unit tests and build debug APK
./gradlew test assembleDebug

# Build release APK (unsigned unless app/keystore.properties is configured)
./gradlew assembleRelease
```

To sign release builds locally, create `app/keystore.properties` (already ignored by Git):
```properties
storeFile=luxalarm.keystore
storePassword=your-store-password
keyAlias=your-key-alias
keyPassword=your-key-password
```

Never commit keystores or passwords.

## Releasing

1. Update `versionCode` and `versionName` in `app/build.gradle.kts` (or run `./release.sh X.Y.Z`).
2. Commit and push to `main`.
3. Create and push an annotated tag:
   ```bash
   git tag -a vX.Y.Z -m "Release vX.Y.Z"
   git push origin vX.Y.Z
   ```
4. GitHub Actions (`.github/workflows/release.yml`) builds, signs, verifies with `apksigner`, and publishes the APK to GitHub Releases.

## Upstream & License

luxAlarm+ is a fork of [LuxAlarm](https://github.com/salmundani/LuxAlarm) by Daniel Salmun.
Licensed under the GNU General Public License v3.0 — see [LICENSE](LICENSE) for details.
