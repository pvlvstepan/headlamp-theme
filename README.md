# Headlamp Theme

Make Android's **light/dark theme follow your car's headlights** on a Chinese Android head unit.

These units drive their *own* launcher theme and backlight from the illumination (ILL)
wire, but never tell **Android** to switch — so third‑party apps that support a dark
theme stay light at night. This tiny app bridges that gap: it watches the head unit's
illumination signal and mirrors it onto Android's `UiModeManager` night mode. No root.

---

## ⚠️ Compatibility — read this first

This app reads a single `Settings.System` key — **`Headlamp`** (`1` = lights on/night,
`0` = day). That key is exposed by the **autochips / xyauto MTK** head‑unit firmware
(independent of which launcher you run). On units with that firmware it works out of the
box. I found it on my unit — your mileage may vary.

- **Other head units** may carry the illumination signal under a **different setting
  name** (or not expose it as a setting at all). There the app installs fine but does
  nothing — see [Adapting to your ROM](#adapting-to-your-rom).
- **Android version matters.** On Android 8/9 there's no system‑wide forced dark theme,
  so only apps built with AppCompat *DayNight* follow the switch. On Android 10+ the
  reach is much wider.

## Install

1. Sideload `HeadlampTheme.apk` (Play Protect / "unknown sources" prompt is expected).
2. **Open it once.** It shows a quick toast and starts a background service. Opening it
   also lets it auto‑start on future boots.
3. That's it — toggle your headlights and watch a dark‑capable app (e.g. the stock
   Settings) follow.

The service runs in the foreground, so Android shows a **silent, minimal notification** —
this is required for a reliable background watcher on Android 8+ and can't be removed.

## How it works

A foreground `Service` registers a `ContentObserver` on the illumination setting **and**
polls it every 3 s (some firmwares change the value without notifying observers). When it
changes, it calls `UiModeManager.setNightMode(YES/NO)`. A `BOOT_COMPLETED` receiver
restarts it after reboot. That's the whole app — see `src/com/headlamptheme/`.

## Adapting to your ROM

If nothing happens when you toggle the headlights, your unit likely uses a different key.
Find it with a **before/after diff** over ADB:

```bash
# 1. with headlights OFF:
adb shell settings list system | sort > before.txt
# 2. turn headlights ON, then:
adb shell settings list system | sort > after.txt
# 3. see what changed:
diff before.txt after.txt
```

Look for a key that flips 0↔1 (or 1↔2) with the lights. Put its name in
[`HeadlampService.java`](src/com/headlamptheme/HeadlampService.java) (`private static final String KEY = "…"`)
and rebuild. If your value uses `1`/`2` instead of `0`/`1`, adjust the check in `apply()`.

> PRs welcome to make the key runtime‑configurable / auto‑detected.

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
- A foreground service (hence the persistent notification).

**No root, no `WRITE_SECURE_SETTINGS`, no internet.** It only reads one system setting and
sets the UI night mode.

## License

MIT — see [LICENSE](LICENSE).
