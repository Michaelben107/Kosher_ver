package com.qin.gardien;

import android.content.Context;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Ordre du menu choisi par l'utilisateur (mode « bouger »).
 * Les applis rangées gardent leur place ; les nouvelles se mettent à la suite, dans l'ordre par défaut.
 */
final class MenuOrder {

    private static final String KEY = "menu_order";

    static List<String> load(Context c) {
        String s = Policy.prefs(c).getString(KEY, "");
        List<String> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        for (String p : s.split(",")) {
            if (!p.isEmpty() && !out.contains(p)) out.add(p);
        }
        return out;
    }

    static void save(Context c, List<String> order) {
        Policy.prefs(c).edit().putString(KEY, String.join(",", order)).apply();
    }

    static void reset(Context c) {
        Policy.prefs(c).edit().remove(KEY).apply();
    }

    /** Applique l'ordre enregistré à la liste par défaut (pur, testable). */
    static List<String> ordered(List<String> byDefault, List<String> saved) {
        List<String> out = new ArrayList<>();
        for (String p : saved) {
            if (byDefault.contains(p) && !out.contains(p)) out.add(p);
        }
        for (String p : byDefault) {
            if (!out.contains(p)) out.add(p);
        }
        return out;
    }

    /** Déplace l'élément « from » à la place « to » (pur, testable). */
    static List<String> moved(List<String> items, int from, int to) {
        List<String> out = new ArrayList<>(items);
        if (from < 0 || from >= out.size() || to < 0 || to >= out.size() || from == to) return out;
        String it = out.remove(from);
        out.add(to, it);
        return out;
    }

    static List<String> of(String... s) {
        return new ArrayList<>(Arrays.asList(s));
    }

    private MenuOrder() {}
}
