package com.headlamptheme;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Thin launcher entry point: starts {@link HeadlampService} and exits. The
 * service does all the work; this exists only so the app has an icon to open
 * once after install (which also lifts it out of the stopped state so the boot
 * receiver fires on later reboots).
 */
public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent service = new Intent(this, HeadlampService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(service);
        } else {
            startService(service);
        }
        Toast.makeText(this, "Headlamp → theme sync running", Toast.LENGTH_SHORT).show();
        finish();
    }
}
