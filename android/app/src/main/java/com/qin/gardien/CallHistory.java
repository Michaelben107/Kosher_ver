package com.qin.gardien;

import android.content.Context;
import android.database.Cursor;
import android.provider.CallLog;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Journal d'appels « intelligent » : les appels d'une même personne le même jour sont réunis
 * (« חנה (5) »), et on sait dire « שיחה אחרונה: לפני 3 שעות ».
 */
final class CallHistory {

    private CallHistory() {
    }

    /** Un appel du journal. */
    static final class Item {
        final long id;
        final String number;
        final String name;
        final int type;
        final long date;
        final long duration;     // secondes de conversation

        Item(long id, String number, String name, int type, long date, long duration) {
            this.id = id;
            this.number = number == null ? "" : number;
            this.name = name;
            this.type = type;
            this.date = date;
            this.duration = duration;
        }

        boolean missed() {
            return CallLogActivity.isMissed(type);
        }
    }

    /** Tous les appels d'une personne pendant une journée (le plus récent d'abord). */
    static final class Group {
        final String key;
        final long day;
        final List<Item> calls = new ArrayList<>();

        Group(String key, long day) {
            this.key = key;
            this.day = day;
        }

        Item last() {
            return calls.get(0);
        }

        int count() {
            return calls.size();
        }

        int missed() {
            int n = 0;
            for (Item i : calls) if (i.missed()) n++;
            return n;
        }

        String name() {
            for (Item i : calls) if (i.name != null && !i.name.isEmpty()) return i.name;
            return null;
        }
    }

    /** Le même numéro, écrit 0501234567 ou +972501234567 : on garde les 9 derniers chiffres (pur). */
    static String key(String number) {
        if (number == null) return "";
        String d = number.replaceAll("[^0-9]", "");
        if (d.isEmpty()) return number.trim();
        return d.length() > 9 ? d.substring(d.length() - 9) : d;
    }

    /** Minuit du jour de « t » (heure du téléphone). */
    static long dayStart(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** Réunit les appels (déjà triés du plus récent au plus ancien) par personne et par jour (pur). */
    static List<Group> group(List<Item> items) {
        Map<String, Group> groups = new LinkedHashMap<>();
        for (Item i : items) {
            long day = dayStart(i.date);
            String k = key(i.number) + "|" + day;
            Group g = groups.get(k);
            if (g == null) {
                g = new Group(key(i.number), day);
                groups.put(k, g);
            }
            g.calls.add(i);
        }
        return new ArrayList<>(groups.values());
    }

    /** Appels du journal, du plus récent au plus ancien ; seulement ce numéro si onlyKey n'est pas null. */
    static List<Item> load(Context c, String onlyKey, int max) {
        List<Item> out = new ArrayList<>();
        Map<String, String> names = new HashMap<>();
        try (Cursor cur = c.getContentResolver().query(CallLog.Calls.CONTENT_URI,
                new String[]{CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME,
                        CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION},
                null, null, CallLog.Calls.DATE + " DESC")) {
            while (cur != null && cur.moveToNext() && out.size() < max) {
                String number = cur.getString(1) == null ? "" : cur.getString(1);
                if (onlyKey != null && !onlyKey.equals(key(number))) continue;
                String name = cur.getString(2);
                if (name == null || name.isEmpty()) {
                    String k = key(number);
                    if (!names.containsKey(k)) names.put(k, Calls.contactName(c, number));
                    name = names.get(k);
                }
                out.add(new Item(cur.getLong(0), number, name, cur.getInt(3), cur.getLong(4), cur.getLong(5)));
            }
        } catch (RuntimeException ignored) {
            // pas encore la permission : liste vide
        }
        return out;
    }

    static final int AGO_NOW = 0, AGO_MINUTES = 1, AGO_HOURS = 2, AGO_OTHER_DAY = 3;

    /** Même jour : « il y a N minutes / heures » ; sinon la date (pur, testable). {genre, nombre} */
    static int[] agoParts(long then, long now) {
        if (dayStart(then) != dayStart(now) || then > now) return new int[]{AGO_OTHER_DAY, 0};
        long min = (now - then) / 60_000L;
        if (min < 1) return new int[]{AGO_NOW, 0};
        if (min < 60) return new int[]{AGO_MINUTES, (int) min};
        return new int[]{AGO_HOURS, (int) (min / 60)};
    }

    /** « לפני 3 שעות » le même jour, sinon « 12 בדצמבר, 14:05 ». */
    static String ago(Context c, long then, long now) {
        int[] p = agoParts(then, now);
        switch (p[0]) {
            case AGO_NOW:
                return c.getString(R.string.ago_now);
            case AGO_MINUTES:
                return c.getString(R.string.ago_minutes, p[1]);
            case AGO_HOURS:
                return p[1] == 1 ? c.getString(R.string.ago_hour) : c.getString(R.string.ago_hours, p[1]);
            default:
                return dateTime(c, then);
        }
    }

    /** « 14:05 ». */
    static String time(long t) {
        return new SimpleDateFormat("H:mm", Locale.ROOT).format(new java.util.Date(t));
    }

    /** « היום », « אתמול », sinon « יום שני, 7 בדצמבר ». */
    static String dayLabel(Context c, long day) {
        long today = dayStart(System.currentTimeMillis());
        if (day == today) return c.getString(R.string.day_today);
        Calendar y = Calendar.getInstance();
        y.setTimeInMillis(today);
        y.add(Calendar.DAY_OF_MONTH, -1);
        if (day == y.getTimeInMillis()) return c.getString(R.string.day_yesterday);
        return new SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(new java.util.Date(day));
    }

    /** « 12 בדצמבר, 14:05 ». */
    static String dateTime(Context c, long t) {
        return new SimpleDateFormat("d MMMM, H:mm", Locale.getDefault()).format(new java.util.Date(t));
    }

    /** Ligne sous le nom pendant un appel : « שיחה אחרונה: לפני 3 שעות · 3 שיחות היום ». */
    static String lastCallLine(Context c, String number) {
        String k = key(number);
        if (k.isEmpty()) return "";
        List<Item> calls = load(c, k, 60);
        if (calls.isEmpty()) return c.getString(R.string.call_last_never);
        long now = System.currentTimeMillis();
        String line = c.getString(R.string.call_last, ago(c, calls.get(0).date, now));
        int today = 0;
        long start = dayStart(now);
        for (Item i : calls) if (i.date >= start) today++;
        if (today > 1) line += "  ·  " + c.getString(R.string.calls_today, today);
        return line;
    }
}
