package com.qin.gardien;

import android.content.Context;

import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * Rendez-vous et rappels du « לוח עברי » (un seul calendrier pour tout).
 * Gardés sur le téléphone dans un petit fichier ; jamais envoyés nulle part.
 * Répétition possible chaque semaine, chaque mois, chaque année (date civile)
 * ou chaque année selon la date hébraïque (anniversaires, יארצייט).
 */
final class Events {

    static final int REPEAT_NONE = 0, REPEAT_WEEK = 1, REPEAT_MONTH = 2, REPEAT_YEAR = 3, REPEAT_HEBREW_YEAR = 4;
    /** Rappel : minutes avant (-1 = pas de rappel). */
    static final int[] REMIND_OPTIONS = {-1, 0, 10, 30, 60, 120, 1440};
    /** Heure du rappel pour un événement « toute la journée ». */
    static final int ALL_DAY_REMIND_MINUTE = 8 * 60;

    static final class Event {
        long id;
        String title = "";
        int year, month, day;          // date civile (mois 0-11, comme Calendar)
        int minute = -1;               // minutes depuis minuit, -1 = toute la journée
        int remind = 0;                // minutes avant, -1 = sans rappel
        int repeat = REPEAT_NONE;

        boolean allDay() {
            return minute < 0;
        }
    }

    // ------------------------------------------------------------ dates (pur, testable)

    static Calendar dayOf(int y, int m, int d) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m, d, 0, 0, 0);
        return c;
    }

    private static int key(int y, int m, int d) {
        return y * 10000 + m * 100 + d;
    }

    /** L'événement a-t-il lieu ce jour-là ? */
    static boolean occursOn(Event e, int y, int m, int d) {
        if (key(y, m, d) < key(e.year, e.month, e.day)) return false;
        if (y == e.year && m == e.month && d == e.day) return true;
        switch (e.repeat) {
            case REPEAT_WEEK: {
                Calendar a = dayOf(e.year, e.month, e.day), b = dayOf(y, m, d);
                return a.get(Calendar.DAY_OF_WEEK) == b.get(Calendar.DAY_OF_WEEK);
            }
            case REPEAT_MONTH:
                return d == e.day;
            case REPEAT_YEAR:
                return m == e.month && d == e.day;
            case REPEAT_HEBREW_YEAR:
                return sameHebrewDay(dayOf(e.year, e.month, e.day), dayOf(y, m, d));
            default:
                return false;
        }
    }

    /** Même date hébraïque (Adar d'une année simple = Adar ב׳ d'une année embolismique, 30 → 29). */
    static boolean sameHebrewDay(Calendar origin, Calendar day) {
        JewishCalendar o = new JewishCalendar(origin);
        JewishCalendar j = new JewishCalendar(day);
        int om = o.getJewishMonth(), od = o.getJewishDayOfMonth();
        int jm = j.getJewishMonth(), jd = j.getJewishDayOfMonth();
        int target = om;
        if (j.isJewishLeapYear() && !o.isJewishLeapYear() && om == JewishCalendar.ADAR) target = JewishCalendar.ADAR_II;
        if (!j.isJewishLeapYear() && om == JewishCalendar.ADAR_II) target = JewishCalendar.ADAR;
        if (jm != target) return false;
        if (jd == od) return true;
        // 30 du mois, mais cette année le mois n'a que 29 jours : on le fête le 29.
        return od == 30 && jd == 29 && j.getDaysInJewishMonth() == 29;
    }

    /** Les événements de ce jour, toute la journée d'abord, puis par heure. */
    static List<Event> on(List<Event> all, int y, int m, int d) {
        List<Event> out = new ArrayList<>();
        for (Event e : all) if (occursOn(e, y, m, d)) out.add(e);
        out.sort((a, b) -> Integer.compare(a.minute, b.minute));
        return out;
    }

    /** Moment du rappel pour l'occurrence de ce jour (ms), ou -1 sans rappel. */
    static long reminderTime(Event e, int y, int m, int d) {
        if (e.remind < 0) return -1;
        Calendar c = dayOf(y, m, d);
        c.add(Calendar.MINUTE, (e.allDay() ? ALL_DAY_REMIND_MINUTE : e.minute) - e.remind);
        return c.getTimeInMillis();
    }

    /** Prochain rappel strictement après « after » (ms), ou -1. */
    static long nextReminder(Event e, long after) {
        if (e.remind < 0) return -1;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(after);
        Calendar day = dayOf(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        Calendar start = dayOf(e.year, e.month, e.day);
        if (day.before(start)) day = start;
        int limit = e.repeat == REPEAT_NONE ? 3 : 800;
        for (int i = 0; i < limit; i++) {
            int y = day.get(Calendar.YEAR), m = day.get(Calendar.MONTH), d = day.get(Calendar.DAY_OF_MONTH);
            if (occursOn(e, y, m, d)) {
                long t = reminderTime(e, y, m, d);
                if (t > after) return t;
            }
            day.add(Calendar.DAY_OF_MONTH, 1);
        }
        return -1;
    }

    static String time(int minute) {
        return String.format(java.util.Locale.ROOT, "%02d:%02d", minute / 60, minute % 60);
    }

    // ------------------------------------------------------------ fichier (une ligne par événement)

    static String encode(List<Event> list) {
        StringBuilder sb = new StringBuilder();
        for (Event e : list) {
            sb.append(e.id).append('\t').append(e.year).append('\t').append(e.month).append('\t').append(e.day)
                    .append('\t').append(e.minute).append('\t').append(e.remind).append('\t').append(e.repeat)
                    .append('\t').append(clean(e.title)).append('\n');
        }
        return sb.toString();
    }

    static List<Event> decode(String s) {
        List<Event> out = new ArrayList<>();
        if (s == null) return out;
        for (String line : s.split("\n")) {
            String[] p = line.split("\t", 8);
            if (p.length < 8) continue;
            try {
                Event e = new Event();
                e.id = Long.parseLong(p[0]);
                e.year = Integer.parseInt(p[1]);
                e.month = Integer.parseInt(p[2]);
                e.day = Integer.parseInt(p[3]);
                e.minute = Integer.parseInt(p[4]);
                e.remind = Integer.parseInt(p[5]);
                e.repeat = Integer.parseInt(p[6]);
                e.title = p[7];
                out.add(e);
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    static String clean(String t) {
        return t == null ? "" : t.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
    }

    private static File file(Context c) {
        return new File(c.getFilesDir(), "events.txt");
    }

    static synchronized List<Event> load(Context c) {
        File f = file(c);
        if (!f.exists()) return new ArrayList<>();
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int n = 0;
            while (n < b.length) {
                int r = in.read(b, n, b.length - n);
                if (r < 0) break;
                n += r;
            }
            return decode(new String(b, 0, n, StandardCharsets.UTF_8));
        } catch (IOException e) {
            return new ArrayList<>();
        }
    }

    static synchronized void save(Context c, List<Event> list) {
        File tmp = new File(c.getFilesDir(), "events.tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(encode(list).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(file(c));
        Reminders.schedule(c);
    }

    static Event find(List<Event> list, long id) {
        for (Event e : list) if (e.id == id) return e;
        return null;
    }

    static void put(Context c, Event e) {
        List<Event> list = load(c);
        Event old = find(list, e.id);
        if (old != null) list.remove(old);
        list.add(e);
        save(c, list);
    }

    static void delete(Context c, long id) {
        List<Event> list = load(c);
        Event old = find(list, id);
        if (old != null) {
            list.remove(old);
            save(c, list);
        }
    }

    private Events() {}
}
