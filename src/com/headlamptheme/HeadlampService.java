package com.headlamptheme;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.app.UiModeManager;
import android.content.Context;
import android.content.Intent;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.provider.Settings;

/**
 * Watches the head unit's illumination system setting and mirrors it onto
 * Android's {@link UiModeManager} night mode, so DayNight-aware apps follow the
 * car headlights.
 *
 * <p>Detection uses a {@link ContentObserver} on the setting URI plus a periodic
 * safety poll, because some OEM firmwares update the value without notifying
 * observers.
 *
 * <p><b>ROM compatibility:</b> {@link #KEY} is the {@code Settings.System} key that
 * carries the illumination (headlight) signal. On autochips/xyauto MTK head-unit
 * firmware this is {@code "Headlamp"} (1 = lights on/night, 0 = day), independent of
 * which launcher you run. Other head units may expose the signal under a different
 * key — see the README for how to find yours.
 */
public class HeadlampService extends Service {

    /** Settings.System key holding the illumination signal (1 = night, 0 = day). */
    private static final String KEY = "Headlamp";

    private static final String CHANNEL_ID = "headlamp";
    private static final int NOTIFICATION_ID = 1;
    private static final long POLL_INTERVAL_MS = 3000L;

    private ContentObserver observer;
    private UiModeManager uiModeManager;
    private int lastValue = -1;

    private final Handler handler = new Handler();
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            apply();
            handler.postDelayed(this, POLL_INTERVAL_MS);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        uiModeManager = (UiModeManager) getSystemService(Context.UI_MODE_SERVICE);
        startForegroundNotification();

        observer = new ContentObserver(handler) {
            @Override public void onChange(boolean selfChange) { apply(); }
        };
        Uri uri = Settings.System.getUriFor(KEY);
        getContentResolver().registerContentObserver(uri, false, observer);

        handler.post(poll); // starts the safety loop and performs the initial apply()
    }

    /** Reads the signal and, if it changed, updates Android's night mode. */
    private void apply() {
        int value = Settings.System.getInt(getContentResolver(), KEY, 0);
        if (value == lastValue) return;
        lastValue = value;
        uiModeManager.setNightMode(value == 1
                ? UiModeManager.MODE_NIGHT_YES
                : UiModeManager.MODE_NIGHT_NO);
    }

    private void startForegroundNotification() {
        NotificationManager nm =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Headlamp Theme", NotificationManager.IMPORTANCE_MIN);
            nm.createNotificationChannel(channel);
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }
        Notification notification = builder
                .setContentTitle("Headlamp theme sync")
                .setContentText("Following headlights")
                .setSmallIcon(android.R.drawable.ic_menu_day)
                .build();
        startForeground(NOTIFICATION_ID, notification);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        apply();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(poll);
        if (observer != null) {
            getContentResolver().unregisterContentObserver(observer);
        }
        super.onDestroy();
    }
}
