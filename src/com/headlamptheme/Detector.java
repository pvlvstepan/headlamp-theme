package com.headlamptheme;

import android.content.Context;
import android.database.Cursor;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Auto-detects which {@code Settings.System} key carries the illumination signal
 * by diffing a snapshot of the whole table taken with the headlights OFF against
 * one taken with them ON. Any key that changed is a candidate; candidates are
 * ranked so the most likely one (a clean 0&harr;1 flip, or a light-sounding name)
 * floats to the top.
 *
 * <p>Reading {@code Settings.System} is a public operation — no root or special
 * permission needed.
 */
final class Detector {

    private Detector() {}

    private static final Pattern NAME_HINT =
            Pattern.compile("(?i)(ill|light|lamp|head|day|night|dim|dark)");

    /** A key whose value changed between the OFF and ON snapshots. */
    static final class Candidate {
        final String key;
        final String off;
        final String on;
        final int score;

        Candidate(String key, String off, String on, int score) {
            this.key = key;
            this.off = off;
            this.on = on;
            this.score = score;
        }
    }

    /** Captures every {@code name -> value} row in {@code Settings.System}. */
    static Map<String, String> snapshot(Context c) {
        Map<String, String> m = new HashMap<>();
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(
                    Settings.System.CONTENT_URI,
                    new String[]{"name", "value"}, null, null, null);
            if (cur != null) {
                while (cur.moveToNext()) {
                    m.put(cur.getString(0), cur.getString(1));
                }
            }
        } catch (Exception ignored) {
            // fall through with whatever we gathered
        } finally {
            if (cur != null) cur.close();
        }
        return m;
    }

    /**
     * Returns the keys that changed between {@code off} and {@code on}, best
     * candidate first. Only keys present in both snapshots are considered, so
     * transient keys that appear/vanish are ignored.
     */
    static List<Candidate> diff(Map<String, String> off, Map<String, String> on) {
        List<Candidate> out = new ArrayList<>();
        Set<String> keys = new HashSet<>(off.keySet());
        keys.addAll(on.keySet());

        for (String k : keys) {
            String a = off.get(k);
            String b = on.get(k);
            if (a == null || b == null) continue;   // require presence in both
            if (a.equals(b)) continue;               // require an actual change

            int score = 0;
            boolean boolFlip = ("0".equals(a) && "1".equals(b))
                    || ("1".equals(a) && "0".equals(b));
            if (boolFlip) {
                score += 100;
            } else if (Config.tryParse(a) != null && Config.tryParse(b) != null) {
                score += 50;                         // numeric change, not a clean flip
            }
            if (NAME_HINT.matcher(k).find()) score += 25;

            out.add(new Candidate(k, a, b, score));
        }

        Collections.sort(out, new Comparator<Candidate>() {
            @Override public int compare(Candidate x, Candidate y) {
                if (y.score != x.score) return y.score - x.score;
                return x.key.compareToIgnoreCase(y.key);
            }
        });
        return out;
    }
}
