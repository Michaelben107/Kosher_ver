package com.qin.gardien;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;

import java.util.Calendar;
import java.util.List;

/**
 * Rappels des événements du לוח עברי : une seule alarme Android, réglée sur le prochain
 * rappel ; quand elle sonne, on affiche les rappels dus et on règle la suivante.
 * Après un redémarrage, les rappels manqués des 12 dernières heures s'affichent quand même.
 */
public class Reminders extends BroadcastReceiver {

    static final String ACTION = "com.qin.gardien.REMIND";
    static final String CHANNEL = "reminders";
    private static final String LAST = "remind_last";
    private static final long CATCH_UP = 12 * 60 * 60 * 1000L;

    @Override
    public void onReceive(Context c, Intent intent) {
        String a = intent == null ? null : intent.getAction();
        if (ACTION.equals(a) || Intent.ACTION_BOOT_COMPLETED.equals(a)) fire(c);
        else schedule(c);
    }

    private static PendingIntent alarmIntent(Context c) {
        return PendingIntent.getBroadcast(c, 77, new Intent(c, Reminders.class).setAction(ACTION),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** Règle l'alarme sur le prochain rappel (ou l'annule s'il n'y en a pas). */
    static synchronized void schedule(Context c) {
        long now = System.currentTimeMillis();
        long last = Policy.prefs(c).getLong(LAST, 0);
        if (last <= 0) {
            last = now;
            Policy.prefs(c).edit().putLong(LAST, last).apply();
        }
        long after = Math.max(last, now);
        long next = -1;
        for (Events.Event e : Events.load(c)) {
            long t = Events.nextReminder(e, after);
            if (t > 0 && (next < 0 || t < next)) next = t;
        }
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        PendingIntent pi = alarmIntent(c);
        if (next < 0) {
            am.cancel(pi);
            return;
        }
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
        }
    }

    /** Affiche les rappels dus depuis la dernière fois, puis règle le suivant. */
    static synchronized void fire(Context c) {
        long now = System.currentTimeMillis();
        long last = Policy.prefs(c).getLong(LAST, 0);
        if (last <= 0 || last < now - CATCH_UP) last = now - 60_000;
        long upTo = now + 30_000;
        List<Events.Event> all = Events.load(c);
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(last);
        day.add(Calendar.DAY_OF_MONTH, -1);
        Calendar end = Calendar.getInstance();
        end.setTimeInMillis(upTo);
        end.add(Calendar.DAY_OF_MONTH, 2);
        while (!day.after(end)) {
            int y = day.get(Calendar.YEAR), m = day.get(Calendar.MONTH), d = day.get(Calendar.DAY_OF_MONTH);
            for (Events.Event e : all) {
                if (!Events.occursOn(e, y, m, d)) continue;
                long t = Events.reminderTime(e, y, m, d);
                if (t > last && t <= upTo) notify(c, e, y, m, d);
            }
            day.add(Calendar.DAY_OF_MONTH, 1);
        }
        Policy.prefs(c).edit().putLong(LAST, upTo).apply();
        schedule(c);
    }

    static void createChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null || nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, c.getString(R.string.event_channel),
                NotificationManager.IMPORTANCE_HIGH);
        ch.enableVibration(true);
        ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).build());
        nm.createNotificationChannel(ch);
    }

    private static void notify(Context c, Events.Event e, int y, int m, int d) {
        createChannel(c);
        Calendar when = Events.dayOf(y, m, d);
        Intent open = new Intent(c, LuachActivity.class)
                .putExtra(LuachActivity.EXTRA_DATE, when.getTimeInMillis())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, (int) (e.id % 100000), open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Calendar today = Calendar.getInstance();
        boolean isToday = today.get(Calendar.YEAR) == y && today.get(Calendar.MONTH) == m
                && today.get(Calendar.DAY_OF_MONTH) == d;
        String dayText = isToday ? c.getString(R.string.day_today) : (d + "." + (m + 1));
        String text = e.allDay() ? dayText : dayText + "  " + Events.time(e.minute);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(e.title.isEmpty() ? c.getString(R.string.event_untitled) : e.title)
                .setContentText(text)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setGroup(NotifHider.group("rappel", e.id))
                .setContentIntent(pi)
                .build();
        try {
            c.getSystemService(NotificationManager.class).notify("event", (int) (e.id % 1_000_000), n);
        } catch (RuntimeException ignored) {
        }
    }
}
