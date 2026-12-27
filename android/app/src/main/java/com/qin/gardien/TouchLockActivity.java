package com.qin.gardien;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;

/**
 * « נעילת מגע » : bloque / débloque l'écran tactile et le volet du haut, puis disparaît.
 * Choisie comme appli de la touche du côté (appui long) dans les réglages du Qin.
 */
public class TouchLockActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        toggle(this);
        finish();
    }

    private static long last;

    /** Bloque ou débloque le tactile sans rien écrire à l'écran : personne ne doit le savoir. */
    static void toggle(Context c) {
        if (Policy.isOwner(c) && !Policy.setupDone(c)) return;
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - last < 3000) return;        // la même pression vue deux fois (touche + raccourci du Qin)
        last = now;
        boolean lock = !Policy.lockedMode(c);
        Policy.setPref(c, "locked_mode", lock);
        Calls.diag(lock ? "tactile bloqué" : "tactile débloqué");
    }
}
