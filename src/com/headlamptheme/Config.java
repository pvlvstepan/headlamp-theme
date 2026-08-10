package com.headlamptheme;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Persisted configuration for the headlight watcher, stored in
 * {@link SharedPreferences}. Replaces the old hardcoded key so the app can be
 * pointed at whatever setting a given head unit uses to carry the illumination
 * signal — either by the in-app calibration flow ({@link Detector}) or manually.
 *
 * <p>Defaults reproduce the original behaviour exactly: key {@code "Headlamp"},
 * lights-on value {@code 1}, not inverted — so existing users are unaffected.
 */
final class Config {

    static final String PREFS = "headlamp";
    static final String K_KEY = "headlight_key";
    static final String K_ON = "on_value";
    static final String K_INV = "invert";
    static final String K_BOOT = "start_on_boot";

    static final String DEFAULT_KEY = "Headlamp";
    static final int DEFAULT_ON = 1;

    private Config() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** The {@code Settings.System} key that carries the illumination signal. */
    static String key(Context c) {
        return prefs(c).getString(K_KEY, DEFAULT_KEY);
    }

    /** The value of {@link #key} observed when the headlights are ON (= night). */
    static int onValue(Context c) {
        return prefs(c).getInt(K_ON, DEFAULT_ON);
    }

    /** If true, treat lights-on as day and lights-off as night (manual override). */
    static boolean invert(Context c) {
        return prefs(c).getBoolean(K_INV, false);
    }

    /** Persists a detected/chosen key and its lights-on value; clears inversion. */
    static void saveDetection(Context c, String key, int onValue) {
        prefs(c).edit()
                .putString(K_KEY, key)
                .putInt(K_ON, onValue)
                .putBoolean(K_INV, false)
                .apply();
    }

    static void setInvert(Context c, boolean inv) {
        prefs(c).edit().putBoolean(K_INV, inv).apply();
    }

    /** Whether the watcher should auto-start after a reboot (default on). */
    static boolean startOnBoot(Context c) {
        return prefs(c).getBoolean(K_BOOT, true);
    }

    static void setStartOnBoot(Context c, boolean enabled) {
        prefs(c).edit().putBoolean(K_BOOT, enabled).apply();
    }

    /** Lenient int parse: returns null for null/blank/non-numeric values. */
    static Integer tryParse(String s) {
        if (s == null) return null;
        try {
            return Integer.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
