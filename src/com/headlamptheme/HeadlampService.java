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
 * <p>Which setting to watch, its lights-on value, and whether to invert are all
 * read from {@link Config} (set via the in-app calibration in {@link MainActivity}).
 * When the configuration changes, {@link MainActivity} restarts the service with
 * the {@link #EXTRA_RELOAD} extra and it re-reads prefs / re-registers its observer.
 *
 * <p>Detection uses a {@link ContentObserver} on the setting URI plus a periodic
 * safety poll, because some OEM firmwares update the value without notifying
 * observers.
 */
public class HeadlampService extends Service {

    /** When set on the start intent, the service re-reads {@link Config}. */
    static final String EXTRA_RELOAD = "reload";

    private static final String CHANNEL_ID = "headlamp";
    private static final int NOTIFICATION_ID = 1;
    private static final long POLL_INTERVAL_MS = 3000L;

    private ContentObserver observer;
    private UiModeManager uiModeManager;

    // Cached config; refreshed by reload().
    private String key;
    private int onValue;
    private boolean invert;

    private int lastValue = Integer.MIN_VALUE;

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
        loadConfig();
        startForegroundNotification();
        registerObserver();
        handler.post(poll); // starts the safety loop and performs the initial apply()
    }

    private void loadConfig() {
        key = Config.key(this);
        onValue = Config.onValue(this);
        invert = Config.invert(this);
    }

    private void registerObserver() {
        observer = new ContentObserver(handler) {
            @Override public void onChange(boolean selfChange) { apply(); }
        };
        Uri uri = Settings.System.getUriFor(key);
        getContentResolver().registerContentObserver(uri, false, observer);
    }

    private void unregisterObserver() {
        if (observer != null) {
            getContentResolver().unregisterContentObserver(observer);
            observer = null;
        }
    }

    /** Re-reads config; re-registers the observer if the watched key changed. */
    private void reload() {
        String oldKey = key;
        loadConfig();
        if (!key.equals(oldKey)) {
            unregisterObserver();
            registerObserver();
            startForegroundNotification(); // refresh notification text
        }
        lastValue = Integer.MIN_VALUE;     // force a re-apply under the new config
        apply();
    }

    /** Reads the signal and, if it changed, updates Android's night mode. */
    private void apply() {
        Integer v = Config.tryParse(Settings.System.getString(getContentResolver(), key));
        int current = (v == null) ? Integer.MIN_VALUE : v;
        if (current == lastValue) return;
        lastValue = current;

        boolean night = (v != null && v == onValue) ^ invert;
        uiModeManager.setNightMode(night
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
                .setContentText("Following \"" + key + "\"")
                .setSmallIcon(android.R.drawable.ic_menu_day)
                .build();
        startForeground(NOTIFICATION_ID, notification);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getBooleanExtra(EXTRA_RELOAD, false)) {
            reload();
        } else {
            apply();
        }
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(poll);
        unregisterObserver();
        super.onDestroy();
    }
}
