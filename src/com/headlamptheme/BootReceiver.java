package com.headlamptheme;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;

/**
 * Keeps {@link HeadlampService} alive across boots AND sleep/quick-resume. These
 * head units don't re-broadcast BOOT_COMPLETED on wake (they quick-resume) and kill
 * user services during sleep, so we also listen for QUICKBOOT_POWERON and a frequent
 * OEM heartbeat broadcast ({@link #HEARTBEAT}), throttled to avoid churn. Honors the
 * "start on boot" preference.
 */
public class BootReceiver extends BroadcastReceiver {

    static final String HEARTBEAT = "xy.android.intent.action_GLA_DATA";
    private static long lastStart;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Config.startOnBoot(context)) return;
        if (HEARTBEAT.equals(intent.getAction())) {
            long now = SystemClock.elapsedRealtime();
            if (now - lastStart < 5000) return;
            lastStart = now;
        }
        Intent service = new Intent(context, HeadlampService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(service);
        } else {
            context.startService(service);
        }
    }
}
