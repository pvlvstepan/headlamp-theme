package com.headlamptheme;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.UiModeManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Map;

/**
 * Configuration UI, built entirely in code (this project has no resources). It
 * lets the user calibrate which headlight setting to follow, flip the polarity,
 * and self-check that Android's night-mode control actually responds — then
 * (re)starts {@link HeadlampService} with the chosen config.
 */
public class MainActivity extends Activity {

    private UiModeManager uiMode;
    private TextView status;
    private CheckBox invertBox;
    private CheckBox bootBox;
    private float density;

    /** OFF snapshot captured in calibration step 1, consumed in step 2. */
    private Map<String, String> offSnapshot;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        uiMode = (UiModeManager) getSystemService(Context.UI_MODE_SERVICE);
        density = getResources().getDisplayMetrics().density;

        setContentView(buildUi());
        startService(false);   // ensure the watcher is running (and boot-persistent)
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    // ---- UI construction ---------------------------------------------------

    private View buildUi() {
        int pad = dp(20);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(pad, pad, pad, pad);

        col.addView(title("Headlamp Theme"));
        col.addView(body("Mirrors your car's headlights onto Android's day/night "
                + "theme so dark-capable apps follow the lights."));

        status = body("");
        status.setPadding(0, dp(16), 0, dp(16));
        col.addView(status);

        col.addView(button("Calibrate headlight setting", new View.OnClickListener() {
            @Override public void onClick(View v) { startCalibration(); }
        }));

        invertBox = new CheckBox(this);
        invertBox.setText("Invert (lights ON = day)");
        invertBox.setChecked(Config.invert(this));
        invertBox.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean checked) {
                Config.setInvert(MainActivity.this, checked);
                startService(true);
                refreshStatus();
            }
        });
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cbLp.topMargin = dp(8);
        col.addView(invertBox, cbLp);

        bootBox = new CheckBox(this);
        bootBox.setText("Start automatically on boot");
        bootBox.setChecked(Config.startOnBoot(this));
        bootBox.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean checked) {
                Config.setStartOnBoot(MainActivity.this, checked);
            }
        });
        LinearLayout.LayoutParams bootLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bootLp.topMargin = dp(8);
        col.addView(bootBox, bootLp);

        col.addView(spacer(dp(16)));
        col.addView(body("Self-check — confirm Android responds to night-mode control:"));
        col.addView(button("Test: force NIGHT", new View.OnClickListener() {
            @Override public void onClick(View v) { test(UiModeManager.MODE_NIGHT_YES); }
        }));
        col.addView(button("Test: force DAY", new View.OnClickListener() {
            @Override public void onClick(View v) { test(UiModeManager.MODE_NIGHT_NO); }
        }));

        // Troubleshooting: capture a log for the developer if calibration finds nothing.
        col.addView(spacer(dp(16)));
        col.addView(body("Troubleshooting — only if calibration finds nothing:"));
        col.addView(button("Capture headlight log", new View.OnClickListener() {
            @Override public void onClick(View v) { startLogCapture(); }
        }));
        col.addView(button("Export last capture", new View.OnClickListener() {
            @Override public void onClick(View v) {
                String last = Diag.load(MainActivity.this);
                if (last == null) toast("No capture yet — tap \"Capture headlight log\" first.");
                else shareText(last);
            }
        }));

        // Footer:  © pvlvstepan  |  buy me a coffee
        col.addView(spacer(dp(28)));
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        TextView cc = link("© pvlvstepan");
        cc.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openUrl(SupportQr.GH_URL); }
        });
        TextView bmc = link("buy me a coffee");
        bmc.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showBmcQr(); }
        });
        footer.addView(cc);
        footer.addView(body("   |   "));
        footer.addView(bmc);
        col.addView(footer);

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        return sv;
    }

    private TextView title(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(22);
        t.setPadding(0, 0, 0, dp(8));
        return t;
    }

    private TextView body(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(15);
        return t;
    }

    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView link(String s) {
        TextView t = body(s);
        t.setTextColor(0xFF1E88E5);
        t.setClickable(true);
        return t;
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            toast("No browser available to open:\n" + url);
        }
    }

    private void showBmcQr() {
        byte[] png = Base64.decode(SupportQr.QR_PNG_BASE64, Base64.DEFAULT);
        Bitmap bmp = BitmapFactory.decodeByteArray(png, 0, png.length);

        ImageView iv = new ImageView(this);
        iv.setImageBitmap(bmp);
        iv.setAdjustViewBounds(true);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(24), dp(8), dp(24), dp(4));
        int s = dp(200);
        box.addView(iv, new LinearLayout.LayoutParams(s, s));
        TextView cap = body("Scan to open\nbuymeacoffee.com/pvlvstepan");
        cap.setGravity(Gravity.CENTER_HORIZONTAL);
        cap.setPadding(0, dp(10), 0, 0);
        box.addView(cap);

        // Wrap in a ScrollView so nothing clips on short (720p) landscape screens.
        ScrollView scroller = new ScrollView(this);
        scroller.addView(box);

        new AlertDialog.Builder(this)
                .setTitle("Buy me a coffee ☕")
                .setView(scroller)
                .setPositiveButton("Open in browser", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { openUrl(SupportQr.BMC_URL); }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private View spacer(int h) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, h));
        return v;
    }

    private int dp(int v) {
        return (int) (v * density + 0.5f);
    }

    // ---- Calibration -------------------------------------------------------

    private void startCalibration() {
        new AlertDialog.Builder(this)
                .setTitle("Calibrate — step 1 of 2")
                .setMessage("Turn your headlights OFF, then tap Capture.")
                .setPositiveButton("Capture", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        offSnapshot = Detector.snapshot(MainActivity.this);
                        stepTwo();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void stepTwo() {
        new AlertDialog.Builder(this)
                .setTitle("Calibrate — step 2 of 2")
                .setMessage("Now turn your headlights ON, then tap Detect.")
                .setPositiveButton("Detect", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Map<String, String> onSnap = Detector.snapshot(MainActivity.this);
                        handleCandidates(Detector.diff(offSnapshot, onSnap));
                    }
                })
                .setNegativeButton("Back", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { startCalibration(); }
                })
                .show();
    }

    private void handleCandidates(final List<Detector.Candidate> cands) {
        if (cands.isEmpty()) {
            toast("Nothing changed across settings or system properties. Make sure the "
                + "lights actually toggled and try again. If it keeps finding nothing, your "
                + "unit probably broadcasts the signal — let the developer know.");
            return;
        }
        if (cands.size() == 1) {
            select(cands.get(0));
            return;
        }
        final List<Detector.Candidate> top = cands.size() > 8 ? cands.subList(0, 8) : cands;
        final String[] items = new String[top.size()];
        for (int i = 0; i < top.size(); i++) {
            Detector.Candidate c = top.get(i);
            items[i] = c.key + "  [" + c.source + "]  (" + c.off + " → " + c.on + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle("Pick the headlight setting")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { select(top.get(w)); }
                })
                .show();
    }

    private void select(Detector.Candidate c) {
        Config.saveDetection(this, c.key, c.source, c.on);
        invertBox.setChecked(false);
        startService(true);
        refreshStatus();
        toast("Now following \"" + c.key + "\" [" + c.source + "]");
    }

    // ---- Self-check --------------------------------------------------------

    private void test(int mode) {
        try {
            Config.setNightMode(MainActivity.this, uiMode, mode == UiModeManager.MODE_NIGHT_YES);
        } catch (Exception ignored) {
            // some ROMs throw instead of silently no-op'ing
        }
        int got = uiMode.getNightMode();
        if (got == mode) {
            toast("Night-mode control works ✓");
        } else {
            toast("Night mode didn't apply on this ROM — see the README (permission grant).");
        }
        refreshStatus();
    }

    // ---- Log capture (troubleshooting) -------------------------------------

    private void startLogCapture() {
        new AlertDialog.Builder(this)
                .setTitle("Capture headlight log")
                .setMessage("This records system activity so the developer can find your unit's "
                        + "headlight signal.\n\nTap Start, then toggle your headlights OFF → ON → OFF "
                        + "a few times, and tap Stop.")
                .setPositiveButton("Start", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Diag.clearLog();
                        showRecording();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showRecording() {
        new AlertDialog.Builder(this)
                .setTitle("Recording…")
                .setMessage("Toggle your headlights OFF → ON → OFF a few times now, then tap Stop.")
                .setCancelable(false)
                .setPositiveButton("Stop & export", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { exportLog(); }
                })
                .show();
    }

    private void exportLog() {
        toast("Building report…");
        new Thread(new Runnable() {
            @Override public void run() {
                final String report = Diag.buildReport(MainActivity.this);
                Diag.save(MainActivity.this, report);
                runOnUiThread(new Runnable() {
                    @Override public void run() { shareText(report); }
                });
            }
        }).start();
    }

    private void shareText(String text) {
        if (text != null && text.length() > 200000) {
            text = "[trimmed to last 200 KB]\n" + text.substring(text.length() - 200000);
        }
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, "Headlamp Theme diagnostic");
            send.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(send, "Export diagnostic"));
        } catch (Exception e) {
            toast("No app available to share the log.");
        }
    }

    // ---- Status ------------------------------------------------------------

    private void refreshStatus() {
        String key = Config.key(this);
        String src = Config.source(this);
        String onVal = Config.onValue(this);
        boolean inv = Config.invert(this);
        String live = Config.readValue(this, src, key);

        String nm;
        switch (uiMode.getNightMode()) {
            case UiModeManager.MODE_NIGHT_YES: nm = "NIGHT"; break;
            case UiModeManager.MODE_NIGHT_NO:  nm = "DAY";   break;
            default:                           nm = "AUTO";  break;
        }

        long hb = Config.prefs(this).getLong(HeadlampService.HB_TIME, 0);
        int starts = Config.prefs(this).getInt(HeadlampService.HB_STARTS, 0);
        String age = hb == 0 ? "never" : ((System.currentTimeMillis() - hb) / 1000) + "s ago";

        status.setText(
                "Watching:  " + key + "  [" + src + "]\n"
              + "Lights-on value:  " + onVal + (inv ? "  (inverted)" : "") + "\n"
              + "Live value now:  " + (live == null ? "(not present)" : live) + "\n"
              + "Android night mode:  " + nm + "\n"
              + "Last background update:  " + age + "  ·  restarts: " + starts);
    }

    private void startService(boolean reload) {
        Intent i = new Intent(this, HeadlampService.class);
        if (reload) i.putExtra(HeadlampService.EXTRA_RELOAD, true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(i);
        } else {
            startService(i);
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
