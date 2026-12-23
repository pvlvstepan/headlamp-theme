# Headlamp Theme

Make Android's **light/dark theme follow your car's headlights** on a Chinese Android head unit.

These units drive their *own* launcher theme and backlight from the illumination (ILL)
wire, but never tell **Android** to switch — so third‑party apps that support a dark
theme stay light at night. This tiny app bridges that gap: it watches the head unit's
illumination signal and mirrors it onto Android's `UiModeManager` night mode. No root.

---

## ⚠️ Compatibility — read this first

This app watches one `Settings.System` key and mirrors it onto Android's night mode.
It defaults to **`Headlamp`** (`1` = lights on/night, `0` = day), the key exposed by
the **autochips / xyauto MTK** head‑unit firmware — so on those units it works out of
the box.

- **Other head units** carry the illumination signal under a **different setting name**.
  You no longer need to edit code for that: open the app and run **Calibrate headlight
  setting**, which finds your unit's key automatically ([details](#adapting-to-your-rom)).
- **Android version matters.** On Android 8/9 there's no system‑wide forced dark theme,
  so only apps built with AppCompat *DayNight* follow the switch. On Android 10+ the
  reach is much wider.

### Known working devices

Verified units and the signal each one uses. The app shows this as `Watching: <key>
[<source>]` on its status screen after setup.

| Head unit / SoC | Android | Signal (key) | Source | Setup |
|---|---|---|---|---|
| autochips / xyauto MTK (e.g. AC8227L) | 8.1 (often badged "10") | `Headlamp` | `Settings.System` | works out of the box |
| UNISOC ums9620 (uis7870sc) | 14 | `persist.tw.theme.mode` | system property | run **Calibrate** once |
| Qualcomm `bengal_515` (Snapdragon head unit) | 14 | `debug.tracing.screen_brightness` | system property | run **Calibrate** + grant `WRITE_SECURE_SETTINGS` via ADB |

> **Got it working on another unit?** Open an issue or PR with your SoC, Android version,
> and the `Watching: … [source]` line from the app — I'll add it to the table.

## Install

1. Sideload `HeadlampTheme.apk` (Play Protect / "unknown sources" prompt is expected).
2. **Open it.** The app starts a background service (and lets it auto‑start on future
   boots) and shows a status screen with the current key, live value, and Android's
   night‑mode state.
3. On autochips/xyauto units it works immediately. On any other unit, tap **Calibrate
   headlight setting** once (see below). Then toggle your headlights and watch a
   dark‑capable app (e.g. the stock Settings) follow.

Use **Test: force NIGHT / DAY** to confirm your ROM actually honours night‑mode control,
and **Invert** if your unit uses lights‑on = day.

#### If night mode doesn't apply (permission grant)

Some Android 10+ head-unit ROMs keep AOSP's day/night lock enabled
(`UiModeManager: Night mode locked, requires MODIFY_DAY_NIGHT_MODE permission`),
blocking normal apps from calling `UiModeManager.setNightMode()` directly.

If **Test: force NIGHT / DAY** reports that night mode didn't apply, grant
`WRITE_SECURE_SETTINGS` once over ADB:

```bash
adb shell pm grant com.headlamptheme android.permission.WRITE_SECURE_SETTINGS
```
The service runs in the foreground, so Android shows a **silent, minimal notification** —
this is required for a reliable background watcher on Android 8+ and can't be removed.

## How it works

A foreground `Service` watches the configured signal and, when it changes, calls
`UiModeManager.setNightMode(YES/NO)`. On ROMs that lock `setNightMode()` behind
`MODIFY_DAY_NIGHT_MODE`, it transparently falls back to writing
`Settings.Secure.ui_night_mode` and briefly toggling car mode (`enableCarMode(0)` /
`disableCarMode(0)`) so Android applies the new setting. For a settings key it registers a `ContentObserver`
for instant updates plus a lazy safety poll; for a system property (no observer possible)
it polls a little faster, reading the value in‑process via `SystemProperties.get` so the
poll stays cheap. A `BOOT_COMPLETED` receiver restarts it after reboot. The watched key,
its source, lights‑on value, and the invert flag live in `SharedPreferences` (see
`Config.java`) and are set by the in‑app UI — see `src/com/headlamptheme/`.

## Adapting to your ROM

If nothing happens when you toggle the headlights, your unit uses a different key —
let the app find it:

1. Open the app → **Calibrate headlight setting**.
2. Turn your headlights **OFF**, tap **Capture** (step 1).
3. Turn them **ON**, tap **Detect** (step 2).

The app snapshots the whole `Settings.System` table at each step, diffs them, and picks
the key that flipped — auto‑selecting it, or letting you choose if more than one changed.
It also records the lights‑on value, so `1↔2` (or any) polarity is handled; use the
**Invert** checkbox if day/night end up swapped.

<details>
<summary>Manual method over ADB (optional)</summary>

```bash
adb shell settings list system | sort > before.txt   # headlights OFF
# turn headlights ON, then:
adb shell settings list system | sort > after.txt
diff before.txt after.txt                             # look for a key that flips
```
</details>

## Building

No Gradle — just the Android build‑tools:

```bash
# requires a JDK (11+) and Android SDK build-tools + a platform (android.jar)
ANDROID_SDK_ROOT=~/Library/Android/sdk ./build.sh
# -> out/HeadlampTheme.apk  (debug-signed)
```

Override `JAVA_HOME`, `ANDROID_SDK_ROOT`, `BUILD_TOOLS_VERSION`, `PLATFORM_VERSION` as
needed (see the top of `build.sh`). The APK is debug‑signed; keep `debug.keystore` if you
want to publish updates users can install without uninstalling first.

## Permissions

- `RECEIVE_BOOT_COMPLETED` — restart the watcher after a reboot.
- `READ_LOGS` — only for the optional **Capture headlight log** troubleshooting tool
  (see below). A sideloaded app is only granted this on ROMs with loose permissions
  or via an ADB grant; where it's blocked, the capture simply contains less.
- A foreground service (hence the persistent notification).
- `WRITE_SECURE_SETTINGS` — optional; only used by the fallback on ROMs where
  `UiModeManager.setNightMode()` is locked. Cannot be granted by the app itself
  and must be granted once via ADB if needed.

**No root, no `INTERNET`.** It reads settings/properties and sets the UI night mode; the
diagnostic export hands a text report to the system share sheet — it never sends anything
itself.

## Troubleshooting: capture a log

If calibration finds nothing, your unit may signal the headlights via a **broadcast** that
isn't stored in any pollable setting. Under **Troubleshooting → Capture headlight log**,
tap Start, toggle the lights a few times, tap Stop — the app records the system log +
`getprop` to a report you can export via the share sheet (and re-export later). Sending
that to a developer reveals the broadcast/service that carries the signal.

## Support & credits

Built by [pvlvstepan](https://github.com/pvlvstepan), a frontend engineer. Free,
open-source, no ads, no tracking.

If it saved you a headache, you can [buy me a coffee](https://buymeacoffee.com/pvlvstepan)
— the app also shows a scannable QR of that page under **buy me a coffee** in its
footer (the support links live in `SupportQr.java`, regenerated by `gen_qr.py`).

## License

MIT — see [LICENSE](LICENSE).
