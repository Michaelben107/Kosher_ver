package com.qin.gardien;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.widget.Toast;

/**
 * « נעילת מגע » : bloque / débloque l'écran tactile et le volet du haut, puis disparaît.
 * Choisie comme appli de la touche du côté (appui long) dans les réglages du Qin.
 */
public class TouchLockActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        toggle(this, FROM_SHORTCUT);
        finish();
    }

    /** D'où vient la pression : raccourci du Qin (cette page) ou touche vue par CallKeysService. */
    static final int FROM_SHORTCUT = 1, FROM_KEY = 2;

    private static long last;
    private static int lastFrom;

    /**
     * La même pression vue deux fois ? Le raccourci et la touche peuvent arriver à 2 s d'écart ; deux
     * pressions du même côté, elles, sont voulues dès qu'elles sont séparées (pur, testable).
     */
    static boolean samePress(long sinceLast, boolean sameSource) {
        return sinceLast < (sameSource ? 700 : 3000);
    }

    /**
     * Bloque ou débloque le tactile ; un petit message dit un instant ce qui s'est passé.
     * Rien ne reste écrit ensuite sur l'accueil : personne ne doit savoir que le tactile est bloqué.
     */
    static void toggle(Context c, int from) {
        if (Policy.isOwner(c) && !Policy.setupDone(c)) return;
        long now = android.os.SystemClock.elapsedRealtime();
        if (last != 0 && samePress(now - last, from == lastFrom)) return;
        last = now;
        lastFrom = from;
        boolean lock = !Policy.lockedMode(c);
        Policy.setPref(c, "locked_mode", lock);
        Toast.makeText(c.getApplicationContext(), lock ? R.string.secret_locked_on : R.string.secret_locked_off,
                Toast.LENGTH_SHORT).show();
        Calls.diag(lock ? "tactile bloqué" : "tactile débloqué");
    }
}
