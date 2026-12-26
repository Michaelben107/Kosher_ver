package com.qin.gardien;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import java.util.List;

/**
 * « חיוג מהיר » : appui long sur une touche 1 à 9 = appeler le contact rangé sur cette touche.
 * Touche encore vide : on choisit le contact dans la liste. Se change aussi dans la fiche du contact.
 */
final class SpeedDial {

    /** Durée de l'appui long. */
    static final long HOLD_MS = 600;

    /** Le contact rangé sur une touche. */
    static final class Entry {
        final long contactId;
        final String number;
        final String name;

        Entry(long contactId, String number, String name) {
            this.contactId = contactId;
            this.number = number;
            this.name = name == null ? "" : name;
        }

        /** (pur, testable) */
        String encode() {
            return contactId + "|" + number + "|" + name;
        }

        /** (pur, testable) null si illisible. */
        static Entry decode(String s) {
            String[] p = s == null ? new String[0] : s.split("\\|", 3);
            if (p.length < 3 || p[1].isEmpty()) return null;
            try {
                return new Entry(Long.parseLong(p[0]), p[1], p[2]);
            } catch (NumberFormatException e) {
                return null;
            }
        }

        String label() {
            return name.isEmpty() ? number : name;
        }
    }

    /** Touches 1 à 9 seulement : 0, * et # gardent leur rôle (pur, testable). */
    static boolean isKey(String digit) {
        return digit != null && digit.length() == 1 && digit.charAt(0) >= '1' && digit.charAt(0) <= '9';
    }

    /** Le numéro à appeler : celui choisi, ou le nouveau s'il a été changé dans la fiche (pur, testable). */
    static String currentNumber(String saved, List<String> contactNumbers) {
        if (contactNumbers == null || contactNumbers.isEmpty()
                || ContactsStore.containsNumber(contactNumbers, saved)) return saved;
        return contactNumbers.get(0);
    }

    static Entry get(Context c, String key) {
        return Entry.decode(Policy.prefs(c).getString("speed_" + key, null));
    }

    static void set(Context c, String key, Entry e) {
        Policy.prefs(c).edit().putString("speed_" + key, e.encode()).apply();
    }

    static void clear(Context c, String key) {
        Policy.prefs(c).edit().remove("speed_" + key).apply();
    }

    /** La touche de ce contact, ou null. */
    static String keyOf(Context c, long contactId) {
        for (int k = 1; k <= 9; k++) {
            Entry e = get(c, String.valueOf(k));
            if (e != null && e.contactId == contactId) return String.valueOf(k);
        }
        return null;
    }

    /** Appui long : appeler, ou choisir un contact si la touche est vide. */
    static void run(Activity a, String key) {
        Entry e = get(a, key);
        if (e == null) {
            Toast.makeText(a, a.getString(R.string.speed_empty, key), Toast.LENGTH_LONG).show();
            a.startActivity(new Intent(a, ContactsActivity.class).putExtra(ContactsActivity.EXTRA_SPEED_KEY, key));
            return;
        }
        ContactsStore.Contact ct = ContactsStore.get(a, e.contactId);
        if (Calls.placeCall(a, currentNumber(e.number, ct == null ? null : ct.numbers))) {
            Toast.makeText(a, a.getString(R.string.speed_calling, e.label()), Toast.LENGTH_SHORT).show();
        }
    }

    /** Range ce contact sur la touche (s'il a plusieurs numéros, on demande lequel). */
    static void assign(Activity a, String key, ContactsStore.Contact ct, Runnable done) {
        if (ct.numbers.isEmpty()) return;
        if (ct.numbers.size() == 1) {
            save(a, key, ct, ct.firstNumber(), done);
            return;
        }
        Ui.choose(a, ct.name, ct.numbers.toArray(new String[0]), 0,
                which -> save(a, key, ct, ct.numbers.get(which), done));
    }

    private static void save(Activity a, String key, ContactsStore.Contact ct, String number, Runnable done) {
        String before = keyOf(a, ct.id);
        if (before != null) clear(a, before);          // une seule touche par contact
        set(a, key, new Entry(ct.id, number, ct.name));
        Toast.makeText(a, a.getString(R.string.speed_saved, key, ct.name.isEmpty() ? number : ct.name),
                Toast.LENGTH_LONG).show();
        done.run();
    }

    /** Depuis la fiche : choisir la touche 1 à 9, ou « ללא ». */
    static void chooseKey(Activity a, ContactsStore.Contact ct, Runnable done) {
        String current = keyOf(a, ct.id);
        String[] items = new String[10];
        items[0] = a.getString(R.string.speed_none);
        for (int k = 1; k <= 9; k++) {
            Entry e = get(a, String.valueOf(k));
            items[k] = e == null ? String.valueOf(k) : k + "  ·  " + e.label();
        }
        Ui.choose(a, a.getString(R.string.speed_dial), items, current == null ? 0 : Integer.parseInt(current),
                which -> {
                    if (which > 0) {
                        assign(a, String.valueOf(which), ct, done);
                        return;
                    }
                    if (current != null) clear(a, current);
                    done.run();
                });
    }

    private SpeedDial() {}
}
