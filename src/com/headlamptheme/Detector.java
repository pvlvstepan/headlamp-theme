package com.headlamptheme;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.Settings;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Auto-detects which signal carries the illumination state by diffing a snapshot
 * taken with the headlights OFF against one taken with them ON. It scans several
 * sources a head unit might use — the {@code Settings.System} / {@code Secure} /
 * {@code Global} tables and system properties — because different ROMs expose it
 * differently. Any value that changed (or a key that appeared/disappeared) is a
 * candidate, ranked so the most likely one floats to the top.
 *
 * <p>All reads are unprivileged (no root). A pure broadcast/CAN signal that is
 * never stored anywhere pollable can't be caught this way — that needs logcat.
 */
final class Detector {

    private Detector() {}

    // composite-key delimiter (source \t name); \t never appears in a setting/prop name
    private static final String SEP = "\t";
    private static final String ABSENT = "(absent)";
    private static final Pattern NAME_HINT =
            Pattern.compile("(?i)(ill|light|lamp|head|day|night|dim|dark)");
    private static final Pattern PROP_LINE =
            Pattern.compile("^\\[(.+?)\\]:\\s*\\[(.*)\\]$");

    /** A source+key whose value changed (or appeared/disappeared) between snapshots. */
    static final class Candidate {
        final String source; // system | secure | global | prop
        final String key;
        final String off;
        final String on;
        final int score;

        Candidate(String source, String key, String off, String on, int score) {
            this.source = source;
            this.key = key;
            this.off = off;
            this.on = on;
            this.score = score;
        }
    }

    /** Captures name->value across all scanned sources, keyed as {@code source\tname}. */
    static Map<String, String> snapshot(Context c) {
        Map<String, String> m = new HashMap<>();
        addSettings(c, Settings.System.CONTENT_URI, Config.SRC_SYSTEM, m);
        addSettings(c, Settings.Secure.CONTENT_URI, Config.SRC_SECURE, m);
        addSettings(c, Settings.Global.CONTENT_URI, Config.SRC_GLOBAL, m);
        addProps(m);
        return m;
    }

    private static void addSettings(Context c, Uri uri, String source, Map<String, String> m) {
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(uri, new String[]{"name", "value"}, null, null, null);
            if (cur != null) {
                while (cur.moveToNext()) {
                    m.put(source + SEP + cur.getString(0), cur.getString(1));
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cur != null) cur.close();
        }
    }

    private static void addProps(Map<String, String> m) {
        BufferedReader r = null;
        try {
            Process p = new ProcessBuilder("getprop").redirectErrorStream(true).start();
            r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = r.readLine()) != null) {
                Matcher mt = PROP_LINE.matcher(line.trim());
                if (mt.matches()) m.put(Config.SRC_PROP + SEP + mt.group(1), mt.group(2));
            }
            p.waitFor();
        } catch (Exception ignored) {
        } finally {
            if (r != null) try { r.close(); } catch (Exception ignored) {}
        }
    }

    /** Returns changed/appeared/disappeared entries, best candidate first. */
    static List<Candidate> diff(Map<String, String> off, Map<String, String> on) {
        List<Candidate> out = new ArrayList<>();
        Set<String> keys = new HashSet<>(off.keySet());
        keys.addAll(on.keySet());

        for (String ck : keys) {
            String a = off.get(ck);
            String b = on.get(ck);
            if (a == null && b == null) continue;
            if (a != null && a.equals(b)) continue;   // unchanged

            int sep = ck.indexOf(SEP);
            String source = ck.substring(0, sep);
            String name = ck.substring(sep + 1);
            String offVal = (a == null) ? ABSENT : a;
            String onVal = (b == null) ? ABSENT : b;

            int score = 0;
            boolean boolFlip = ("0".equals(a) && "1".equals(b)) || ("1".equals(a) && "0".equals(b));
            if (boolFlip) {
                score += 100;
            } else if (a != null && b != null && isNum(a) && isNum(b)) {
                score += 50;
            } else if (a == null || b == null) {
                score += 40;                          // appeared / disappeared
            } else {
                score += 30;                          // some other value change
            }
            if (NAME_HINT.matcher(name).find()) score += 25;

            out.add(new Candidate(source, name, offVal, onVal, score));
        }

        Collections.sort(out, new Comparator<Candidate>() {
            @Override public int compare(Candidate x, Candidate y) {
                if (y.score != x.score) return y.score - x.score;
                return x.key.compareToIgnoreCase(y.key);
            }
        });
        return out;
    }

    private static boolean isNum(String s) {
        return Config.tryParseNum(s);
    }
}
