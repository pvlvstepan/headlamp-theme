package com.headlamptheme;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;

/**
 * Transparent launcher trampoline. It's what the app icon AND the head unit's
 * Autostart launch. It always (re)starts the background watcher service, but only
 * opens the settings UI when the launch looks user-initiated — so an Autostart
 * wake after sleep restores the theme sync <b>silently</b> instead of popping the
 * app.
 *
 * <p>Show the UI iff: the service was already running (active use), OR first launch
 * after install, OR a double-tap (escape hatch). Otherwise stay in the background.
 */
public class Launcher extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        // Autostart/boot fire the launcher exactly ONCE; only a human double-taps.
        // So the UI opens only on first-launch-ever or a double-tap — every single
        // launch (boot, Autostart, resume) just (re)starts the service silently.
        SharedPreferences sp = getSharedPreferences(Config.PREFS, MODE_PRIVATE);
        long now = SystemClock.elapsedRealtime();
        long delta = now - sp.getLong("last_launch", 0);
        boolean doubleTap = delta >= 0 && delta < 2000;   // >=0 guards the reboot clock reset
        boolean firstEver = !sp.getBoolean("launched_before", false);
        sp.edit().putLong("last_launch", now).putBoolean("launched_before", true).apply();

        Intent svc = new Intent(this, HeadlampService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc);
        else startService(svc);

        if (firstEver || doubleTap) {
            startActivity(new Intent(this, MainActivity.class));
        }
        finish();
    }
}
