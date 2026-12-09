package com.qin.gardien;

import android.telecom.Call;
import android.telecom.InCallService;
import android.util.Log;

/**
 * Service « compagnon » d'appel (sans écran) : Android nous passe l'appel en cours,
 * ce qui permet d'envoyer les tonalités (« tapez 1 ») directement au réseau,
 * sans dépendre de l'écran d'appel du Qin (dont le pavé est caché derrière « … »).
 * Autorisé par provision.bat : appops set … MANAGE_ONGOING_CALLS allow.
 */
public class CallDtmfService extends InCallService {

    private static volatile CallDtmfService instance;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    /** Envoie la tonalité au correspondant. false si aucun appel actif n'est connu. */
    static boolean send(char c) {
        CallDtmfService s = instance;
        if (s == null || !dtmfChar(c)) return false;
        Call active = null;
        for (Call call : s.getCalls()) {
            if (call.getDetails() != null && call.getDetails().getState() == Call.STATE_ACTIVE) {
                active = call;
                break;
            }
        }
        if (active == null) return false;
        try {
            active.playDtmfTone(c);
            final Call call = active;
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                try {
                    call.stopDtmfTone();
                } catch (RuntimeException ignored) {
                }
            }, Calls.DTMF_MS);       // assez long pour que le serveur vocal l'entende
            return true;
        } catch (RuntimeException e) {
            Log.w("QinCallKeys", "DTMF impossible", e);
            return false;
        }
    }

    static boolean dtmfChar(char c) {
        return (c >= '0' && c <= '9') || c == '*' || c == '#';
    }
}
