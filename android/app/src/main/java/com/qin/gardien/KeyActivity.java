package com.qin.gardien;

import android.app.Activity;
import android.view.KeyEvent;

/**
 * Base de toutes nos pages : la touche rouge y coupe l'appel, quelle que soit la page.
 *
 * Sur le Qin J36, la touche rouge est la touche marche/arrêt. Pendant un appel, le système ne la
 * donne à aucun service : il envoie à la place KEYCODE_ENDCALL, seulement à la page affichée.
 * CallKeysService ne la voit donc jamais ; c'est à chaque page de raccrocher.
 */
public abstract class KeyActivity extends Activity {

    /** L'appui a coupé un appel : on avale aussi ses répétitions et son relâchement. */
    private boolean redConsumed;

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_ENDCALL && redKey(e)) return true;
        return super.dispatchKeyEvent(e);
    }

    private boolean redKey(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            redConsumed = Calls.ongoing() != null;
            if (redConsumed) {
                Calls.diag("touche rouge : raccrocher (" + getClass().getSimpleName() + ")");
                Calls.hangUp();
            }
            return redConsumed;
        }
        boolean mine = redConsumed;
        if (e.getAction() == KeyEvent.ACTION_UP) redConsumed = false;
        return mine;
    }
}
