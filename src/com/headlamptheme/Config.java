package com.headlamptheme;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import android.app.UiModeManager;

/**
 * Persisted configuration for the headlight watcher, stored in
 * {@link SharedPreferences}.
 *
 * <p>The illumination signal can live in different places depending on the head
 * unit: the {@code Settings.System} / {@code Settings.Secure} /
 * {@code Settings.Global} tables, or a system property (MCU-driven). {@link #source}
 * records which, and {@link #readValue} reads from the right one. The lights-on
 * value is stored as a <em>string</em> so non-numeric signals ({@code true}/{@code on})
 * work too.
 *
 * <p>Defaults reproduce v1.0/v1.1 behaviour exactly: key {@code "Headlamp"} in
 * {@code system}, lights-on {@code "1"}, not inverted.
 */
final class Config {

    static final String PREFS = "headlamp";
    static final String K_KEY = "headlight_key";
    static final String K_SRC = "source";        // system | secure | global | prop
    static final String K_ON = "on_value_str";   // raw value when lights are ON
    static final String K_INV = "invert";
    static final String K_BOOT = "start_on_boot";

    static final String DEFAULT_KEY = "Headlamp";
    static final String SRC_SYSTEM = "system";
    static final String SRC_SECURE = "secure";
    static final String SRC_GLOBAL = "global";
    static final String SRC_PROP = "prop";
    static final String DEFAULT_ON = "1";

    private Config() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String key(Context c) {
        return prefs(c).getString(K_KEY, DEFAULT_KEY);
    }

    /** Where the key lives: system / secure / global / prop. */
    static String source(Context c) {
        return prefs(c).getString(K_SRC, SRC_SYSTEM);
    }

    /** Raw value of the key observed when the headlights are ON (= night). */
    static String onValue(Context c) {
        return prefs(c).getString(K_ON, DEFAULT_ON);
    }

    static boolean invert(Context c) {
        return prefs(c).getBoolean(K_INV, false);
    }

    static boolean startOnBoot(Context c) {
        return prefs(c).getBoolean(K_BOOT, true);
    }

    static void saveDetection(Context c, String key, String source, String onValue) {
        prefs(c).edit()
                .putString(K_KEY, key)
                .putString(K_SRC, source)
                .putString(K_ON, onValue)
                .putBoolean(K_INV, false)
                .apply();
    }

    static void setInvert(Context c, boolean inv) {
        prefs(c).edit().putBoolean(K_INV, inv).apply();
    }

    static void setStartOnBoot(Context c, boolean enabled) {
        prefs(c).edit().putBoolean(K_BOOT, enabled).apply();
    }

    /** Reads the current value of {@code key} from the given source (null if absent). */
    static String readValue(Context c, String source, String key) {
        try {
            if (SRC_SECURE.equals(source)) {
                return Settings.Secure.getString(c.getContentResolver(), key);
            } else if (SRC_GLOBAL.equals(source)) {
                return Settings.Global.getString(c.getContentResolver(), key);
            } else if (SRC_PROP.equals(source)) {
                return getProp(key);
            } else {
                return Settings.System.getString(c.getContentResolver(), key);
            }
        } catch (Exception e) {
            return null;
        }
    }

    /** True if the string parses as an integer (used to rank numeric-looking signals). */
    static boolean tryParseNum(String s) {
        if (s == null) return false;
        try {
            Long.parseLong(s.trim());
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * Reads a single system property (null if unset/unreadable). Prefers
     * {@code SystemProperties.get} — a direct in-process read (~microseconds) — so
     * polling a property signal is cheap; falls back to forking {@code getprop}
     * only where reflection is blocked.
     */
    static String getProp(String name) {
        Method m = propGetMethod();
        if (m != null) {
            try {
                Object r = m.invoke(null, name);
                String v = (r == null) ? null : r.toString().trim();
                return (v == null || v.isEmpty()) ? null : v;
            } catch (Throwable ignored) {
                // fall through to the exec path on unexpected failure
            }
        }
        return getPropExec(name);
    }

    private static volatile boolean sPropTried;
    private static Method sPropGet;

    private static Method propGetMethod() {
        if (!sPropTried) {
            synchronized (Config.class) {
                if (!sPropTried) {
                    try {
                        sPropGet = Class.forName("android.os.SystemProperties")
                                .getMethod("get", String.class);
                    } catch (Throwable t) {
                        sPropGet = null;
                    }
                    sPropTried = true;
                }
            }
        }
        return sPropGet;
    }

    private static String getPropExec(String name) {
        BufferedReader r = null;
        try {
            Process p = new ProcessBuilder("getprop", name).redirectErrorStream(true).start();
            r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line = r.readLine();
            p.waitFor();
            if (line == null) return null;
            line = line.trim();
            return line.isEmpty() ? null : line;
        } catch (Exception e) {
            return null;
        } finally {
            if (r != null) try { r.close(); } catch (Exception ignored) {}
        }
    }
/**
     * Applies Android's global night mode. Calls {@link UiModeManager#setNightMode}
     * first (works directly on unlocked head-unit ROMs). On ROMs where night mode
     * is locked ({@code MODIFY_DAY_NIGHT_MODE} required), falls back to writing
     * {@code Settings.Secure.ui_night_mode} and toggling car mode briefly so
     * {@code UiModeManagerService} picks up the new value (requires
     * {@code WRITE_SECURE_SETTINGS} granted once via ADB).
     */
    static boolean setNightMode(Context context, UiModeManager uiModeManager, boolean night) {
        int mode = night ? UiModeManager.MODE_NIGHT_YES : UiModeManager.MODE_NIGHT_NO;
        uiModeManager.setNightMode(mode);
        if (uiModeManager.getNightMode() != mode) {
            try {
                Settings.Secure.putInt(context.getContentResolver(), "ui_night_mode", mode);
                uiModeManager.enableCarMode(0);
                uiModeManager.disableCarMode(0);
            } catch (SecurityException ignored) {
                // WRITE_SECURE_SETTINGS not granted
            }
        }
        return uiModeManager.getNightMode() == mode;
    }
}
}
