package com.headlamptheme;

import android.content.Context;
import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.InputStreamReader;
import java.util.regex.Pattern;

/**
 * Diagnostic capture for the "calibration found nothing" case: records the system
 * log while the user toggles the headlights, so a broadcast/CAN-based signal (which
 * never lands in any pollable setting) can be spotted by its log line.
 *
 * <p>Reading the full system log needs {@code READ_LOGS}, which a sideloaded app
 * only gets on ROMs with loose permissions (common on these head units) or via an
 * ADB grant. Where it's blocked, {@code logcat} returns just this app's own lines —
 * the report still includes {@code getprop}, which is useful on its own.
 *
 * <p>The report is written to the app's external files dir so it can be exported
 * (shared) at any later time, and shared as plain text (no FileProvider/network).
 */
final class Diag {

    private Diag() {}

    private static final int RAW_CAP = 80000;      // trim raw log tail to keep the share small
    private static final int RUN_CAP = 300000;     // hard cap on any single command's output
    private static final String FILE = "headlamp_diag.txt";
    private static final Pattern HINT =
            Pattern.compile("(?i)(ill|light|lamp|head|night|day|dim|dark|canbus|mcu|acc)");

    /** Clears all log buffers so the capture only contains what happens next. */
    static void clearLog() {
        run("logcat", "-b", "all", "-c");
    }

    /** Builds the diagnostic report (device info + filtered + raw log + getprop). */
    static String buildReport(Context c) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== Headlamp Theme diagnostic ===\n");
        sb.append("app: ").append(appVersion(c)).append("\n");
        sb.append("device: ").append(prop("ro.product.brand")).append(" ")
          .append(prop("ro.product.model")).append("  board=").append(prop("ro.board.platform")).append("\n");
        sb.append("android: ").append(Build.VERSION.RELEASE)
          .append("  sdk=").append(Build.VERSION.SDK_INT).append("\n");
        sb.append("watching: ").append(Config.key(c)).append(" [").append(Config.source(c)).append("]\n\n");

        String raw = run("logcat", "-b", "all", "-d", "-v", "time");
        boolean gotLog = raw != null && !raw.trim().isEmpty();
        if (!gotLog) raw = "(no logcat output — this ROM blocks app log access; needs ADB/root)";

        sb.append("--- log lines mentioning light / headlamp / etc ---\n");
        int hits = 0;
        for (String line : raw.split("\n")) {
            if (HINT.matcher(line).find()) { sb.append(line).append("\n"); hits++; }
        }
        if (hits == 0) sb.append("(none)\n");

        sb.append("\n--- full log since capture start (tail) ---\n");
        sb.append(raw.length() > RAW_CAP ? raw.substring(raw.length() - RAW_CAP) : raw).append("\n");

        sb.append("\n--- getprop ---\n");
        String props = run("getprop");
        sb.append(props == null || props.isEmpty() ? "(unavailable)" : props).append("\n");
        return sb.toString();
    }

    static File reportFile(Context c) {
        return new File(c.getExternalFilesDir(null), FILE);
    }

    static void save(Context c, String text) {
        FileWriter w = null;
        try {
            w = new FileWriter(reportFile(c));
            w.write(text);
        } catch (Exception ignored) {
        } finally {
            if (w != null) try { w.close(); } catch (Exception ignored) {}
        }
    }

    /** Reads the last saved report, or null if none exists. */
    static String load(Context c) {
        File f = reportFile(c);
        if (!f.exists()) return null;
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(f));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
            return sb.toString();
        } catch (Exception e) {
            return null;
        } finally {
            if (r != null) try { r.close(); } catch (Exception ignored) {}
        }
    }

    private static String prop(String n) {
        String v = Config.getProp(n);
        return v == null ? "?" : v;
    }

    private static String appVersion(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private static String run(String... cmd) {
        BufferedReader r = null;
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) {
                sb.append(line).append('\n');
                if (sb.length() > RUN_CAP) break;
            }
            p.waitFor();
            return sb.toString();
        } catch (Exception e) {
            return null;
        } finally {
            if (r != null) try { r.close(); } catch (Exception ignored) {}
        }
    }
}
