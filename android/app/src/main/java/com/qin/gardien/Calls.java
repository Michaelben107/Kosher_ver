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
    /** Notre grand écran d'appel est affiché (alors pas de bandeau en haut par-dessus). */
    static volatile boolean screenShown;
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

    /** Un appel pas encore terminé (en cours, en attente, qui compose ou qui sonne), sinon null. */
    static Call ongoing() {
        Call c = primary();
        if (c == null) return null;
        int st = state(c);
        return st == Call.STATE_DISCONNECTED || st == Call.STATE_DISCONNECTING ? null : c;
    }

    /**
     * Touche rouge : quel appel couper ? L'indice dans la liste des états, ou -1 (pur, testable).
     * Celui qui sonne, puis celui qui compose, puis celui en cours, puis celui en attente.
     * Si un appel est déjà en train de se couper, on ne touche à rien : sinon un seul appui
     * couperait aussi l'appel en attente.
     */
    static int toHangUp(int[] states) {
        for (int st : states) if (st == Call.STATE_DISCONNECTING) return -1;
        int[] order = {Call.STATE_RINGING, Call.STATE_SELECT_PHONE_ACCOUNT, Call.STATE_DIALING,
                Call.STATE_CONNECTING, Call.STATE_PULLING_CALL, Call.STATE_ACTIVE, Call.STATE_HOLDING};
        for (int want : order) {
            for (int i = 0; i < states.length; i++) if (states[i] == want) return i;
        }
        return -1;
    }

    /** Coupe l'appel (ou le refuse s'il sonne), depuis n'importe quel écran. */
    static boolean hangUp() {
        List<Call> now = new java.util.ArrayList<>(calls);
        int[] states = new int[now.size()];
        for (int i = 0; i < states.length; i++) states[i] = state(now.get(i));
        int i = toHangUp(states);
        if (i < 0) return false;
        Call c = now.get(i);
        try {
            if (states[i] == Call.STATE_RINGING) c.reject(false, null);
            else c.disconnect();
            return true;
        } catch (RuntimeException e) {
            diag("raccrocher : erreur " + e.getClass().getSimpleName());
            return false;
        }
    }

    /** Revenir à l'écran d'appel (depuis l'accueil, le téléphone, ou n'importe quelle appli). */
    static void openCallScreen(android.content.Context c) {
        try {
            c.startActivity(new android.content.Intent(c, InCallActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                            | android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP));
        } catch (RuntimeException ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    static int state(Call c) {
        return c.getDetails() != null && android.os.Build.VERSION.SDK_INT >= 31
                ? c.getDetails().getState() : c.getState();
    }

    /** Durée d'une tonalité envoyée (comme un vrai appui de touche). */
    static final long DTMF_MS = 250;
    /** Durée minimale même si la touche est relâchée très vite. */
    static final long DTMF_MIN_MS = 180;
    private static final Object DTMF_TOKEN = new Object();
    private static Call tonePlaying;

    static Call active() {
        for (Call c : calls) if (state(c) == Call.STATE_ACTIVE) return c;
        return null;
    }

    /** Envoie la tonalité dans l'appel en cours (serveur vocal « tapez 1 ») : appui + relâchement. */
    static boolean sendDtmf(char ch) {
        if (!startDtmf(ch)) return false;
        main.postAtTime(Calls::stopDtmfNow, DTMF_TOKEN, android.os.SystemClock.uptimeMillis() + DTMF_MS);
        return true;
    }

    private static long toneStart;

    /** Touche enfoncée : la tonalité commence (comme l'appli Téléphone d'Android). */
    static boolean startDtmf(char ch) {
        if (!CallDtmfService.dtmfChar(ch)) return false;
        Call a = active();
        if (a == null) {
            diag("touche " + ch + " : aucun appel actif (" + calls.size() + " appel(s))");
            return false;
        }
        try {
            main.removeCallbacksAndMessages(DTMF_TOKEN);
            if (tonePlaying != null) tonePlaying.stopDtmfTone();
            a.playDtmfTone(ch);
            tonePlaying = a;
            toneStart = android.os.SystemClock.uptimeMillis();
            diag("touche " + ch + " envoyée" + describe(a));
        } catch (RuntimeException e) {
            diag("touche " + ch + " : erreur " + e.getClass().getSimpleName());
            return false;
        }
        main.post(() -> {
            for (Listener l : listeners) l.onDigit(ch);
        });
        return true;
    }

    /** Touche relâchée : la tonalité s'arrête, après au moins DTMF_MIN_MS. */
    static void stopDtmf() {
        long held = android.os.SystemClock.uptimeMillis() - toneStart;
        main.removeCallbacksAndMessages(DTMF_TOKEN);
        if (held >= DTMF_MIN_MS) stopDtmfNow();
        else main.postAtTime(Calls::stopDtmfNow, DTMF_TOKEN,
                android.os.SystemClock.uptimeMillis() + (DTMF_MIN_MS - held));
    }

    private static void stopDtmfNow() {
        Call t = tonePlaying;
        tonePlaying = null;
        if (t == null) return;
        try {
            t.stopDtmfTone();
        } catch (RuntimeException ignored) {
        }
    }

    private static String describe(Call c) {
        Call.Details d = c.getDetails();
        if (d == null) return "";
        StringBuilder sb = new StringBuilder();
        if (d.hasProperty(Call.Details.PROPERTY_HIGH_DEF_AUDIO)) sb.append(" HD");
        if (d.hasProperty(Call.Details.PROPERTY_WIFI)) sb.append(" WiFi");
        if (d.getAccountHandle() != null) sb.append(" ").append(d.getAccountHandle().getId());
        sb.append(" ").append(voiceNetwork());
        return sb.length() == 0 ? "" : " (" + sb.toString().trim() + ")";
    }

    /** Appels manqués pas encore vus : combien, et de qui le dernier. */
    static final class Missed {
        int count;
        String who = "";
        long when;
    }

    static Missed missed(Context c) {
        Missed m = new Missed();
        try (android.database.Cursor cur = c.getContentResolver().query(android.provider.CallLog.Calls.CONTENT_URI,
                new String[]{android.provider.CallLog.Calls.NUMBER, android.provider.CallLog.Calls.CACHED_NAME,
                        android.provider.CallLog.Calls.DATE},
                android.provider.CallLog.Calls.TYPE + "=" + android.provider.CallLog.Calls.MISSED_TYPE
                        + " AND " + android.provider.CallLog.Calls.NEW + "=1",
                null, android.provider.CallLog.Calls.DATE + " DESC")) {
            while (cur != null && cur.moveToNext()) {
                if (m.count == 0) {
                    String number = cur.getString(0) == null ? "" : cur.getString(0);
                    String name = cur.getString(1);
                    if (name == null || name.isEmpty()) name = contactName(c, number);
                    m.who = name != null && !name.isEmpty() ? name
                            : (number.isEmpty() ? c.getString(R.string.call_unknown) : number);
                    m.when = cur.getLong(2);
                }
                m.count++;
            }
        } catch (RuntimeException ignored) {
            // pas encore la permission
        }
        return m;
    }

    /** Réseau de la voix : « VoLTE » (4G), « 3G » ou « 2G » — pour comprendre si les touches passent. */
    static String voiceNetwork() {
        try {
            Context c = service;
            if (c == null) return "?";
            android.telephony.TelephonyManager tm =
                    (android.telephony.TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE);
            int t = tm.getVoiceNetworkType();
            switch (t) {
                case android.telephony.TelephonyManager.NETWORK_TYPE_LTE:
                case android.telephony.TelephonyManager.NETWORK_TYPE_IWLAN:
                case android.telephony.TelephonyManager.NETWORK_TYPE_NR:
                    return "VoLTE";
                case android.telephony.TelephonyManager.NETWORK_TYPE_GSM:
                case android.telephony.TelephonyManager.NETWORK_TYPE_GPRS:
                case android.telephony.TelephonyManager.NETWORK_TYPE_EDGE:
                    return "2G";
                case android.telephony.TelephonyManager.NETWORK_TYPE_UNKNOWN:
                    return "?";
                default:
                    return "3G";
            }
        } catch (RuntimeException e) {
            return "?";
        }
    }

    // ---- petit journal de diagnostic (visible dans הגדרות כשר), jamais envoyé nulle part ----
    private static final java.util.LinkedList<String> DIAG = new java.util.LinkedList<>();

    static void diag(String line) {
        String t = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT).format(new java.util.Date());
        synchronized (DIAG) {
            DIAG.addFirst(t + "  " + line);
            while (DIAG.size() > 15) DIAG.removeLast();
        }
        android.util.Log.i("QinCall", line);
    }

    static List<String> diagnostics() {
        synchronized (DIAG) {
            return new java.util.ArrayList<>(DIAG);
        }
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
