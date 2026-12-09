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
        toggle(this);
        finish();
    }

    /** Bloque ou débloque le tactile ; un petit message dit ce qui s'est passé. */
    private static long last;

    static void toggle(Context c) {
        if (Policy.isOwner(c) && !Policy.setupDone(c)) return;
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - last < 3000) return;        // la même pression vue deux fois (touche + raccourci du Qin)
        last = now;
        boolean lock = !Policy.lockedMode(c);
        Policy.setPref(c, "locked_mode", lock);
        Toast.makeText(c.getApplicationContext(), lock ? R.string.secret_locked_on : R.string.secret_locked_off,
                Toast.LENGTH_SHORT).show();
        Calls.diag(lock ? "tactile bloqué" : "tactile débloqué");
    }
}
