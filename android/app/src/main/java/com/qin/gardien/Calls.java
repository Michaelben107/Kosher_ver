package com.qin.gardien;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.telecom.Call;
import android.telecom.TelecomManager;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CopyOnWriteArraySet;

/** État des appels en cours (fourni par PhoneInCallService) et petites aides téléphone. */
final class Calls {

    interface Listener {
        void onCallsChanged();
        default void onDigit(char c) {}
    }

    static final List<Call> calls = new CopyOnWriteArrayList<>();
    static volatile PhoneInCallService service;
    private static final Set<Listener> listeners = new CopyOnWriteArraySet<>();
    private static final Handler main = new Handler(Looper.getMainLooper());

    static void add(Listener l) { listeners.add(l); }
    static void remove(Listener l) { listeners.remove(l); }

    static void changed() {
        main.post(() -> {
            for (Listener l : listeners) l.onCallsChanged();
        });
    }

    /** L'appel à montrer : celui qui sonne, puis celui qui compose, puis celui en cours. */
    static Call primary() {
        int[] order = {Call.STATE_RINGING, Call.STATE_SELECT_PHONE_ACCOUNT, Call.STATE_DIALING,
                Call.STATE_CONNECTING, Call.STATE_PULLING_CALL, Call.STATE_ACTIVE, Call.STATE_HOLDING,
                Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED};
        for (int st : order) {
            for (Call c : calls) if (state(c) == st) return c;
        }
        return calls.isEmpty() ? null : calls.get(0);
    }

    @SuppressWarnings("deprecation")
    static int state(Call c) {
        return c.getDetails() != null && android.os.Build.VERSION.SDK_INT >= 31
                ? c.getDetails().getState() : c.getState();
    }

    /** Durée d'une tonalité envoyée (comme un vrai appui de touche). */
    static final long DTMF_MS = 250;
    private static final Object DTMF_TOKEN = new Object();
    private static Call tonePlaying;

    static Call active() {
        for (Call c : calls) if (state(c) == Call.STATE_ACTIVE) return c;
        return null;
    }

    /** Envoie la tonalité dans l'appel en cours (serveur vocal « tapez 1 »). */
    static boolean sendDtmf(char ch) {
        if (!CallDtmfService.dtmfChar(ch)) return false;
        Call a = active();
        if (a == null) return false;
        try {
            main.removeCallbacksAndMessages(DTMF_TOKEN);
            if (tonePlaying != null) tonePlaying.stopDtmfTone();
            a.playDtmfTone(ch);
            tonePlaying = a;
            // La tonalité doit durer un peu, sinon le serveur vocal ne l'entend pas.
            main.postAtTime(() -> {
                try {
                    a.stopDtmfTone();
                } catch (RuntimeException ignored) {
                }
                if (tonePlaying == a) tonePlaying = null;
            }, DTMF_TOKEN, android.os.SystemClock.uptimeMillis() + DTMF_MS);
        } catch (RuntimeException e) {
            return false;
        }
        main.post(() -> {
            for (Listener l : listeners) l.onDigit(ch);
        });
        return true;
    }

    static String number(Call c) {
        if (c == null || c.getDetails() == null || c.getDetails().getHandle() == null) return "";
        String s = c.getDetails().getHandle().getSchemeSpecificPart();
        return s == null ? "" : s;
    }

    /** Nom du contact pour ce numéro (ou null). */
    static String contactName(Context ctx, String number) {
        if (number == null || number.isEmpty()) return null;
        Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
        try (Cursor cur = ctx.getContentResolver().query(uri,
                new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst()) return cur.getString(0);
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    /** Appelle ce numéro (la carte SIM est demandée par Android s'il y en a deux). */
    static boolean placeCall(Context ctx, String number) {
        if (number == null || number.trim().isEmpty()) return false;
        Uri uri = Uri.fromParts("tel", number.trim(), null);
        try {
            TelecomManager tm = ctx.getSystemService(TelecomManager.class);
            tm.placeCall(uri, new Bundle());
            return true;
        } catch (SecurityException | NullPointerException e) {
            try {
                ctx.startActivity(new android.content.Intent(android.content.Intent.ACTION_CALL, uri)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            } catch (RuntimeException e2) {
                return false;
            }
        }
    }

    static boolean isDefaultDialer(Context ctx) {
        try {
            TelecomManager tm = ctx.getSystemService(TelecomManager.class);
            return tm != null && ctx.getPackageName().equals(tm.getDefaultDialerPackage());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** « 1:05 » ou « 12:30:07 » (pur, testable). */
    static String duration(long seconds) {
        if (seconds < 0) seconds = 0;
        long h = seconds / 3600, m = (seconds % 3600) / 60, s = seconds % 60;
        return h > 0 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, s)
                : String.format(java.util.Locale.ROOT, "%d:%02d", m, s);
    }

    private Calls() {}
}
