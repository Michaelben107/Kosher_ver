package com.qin.gardien;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;

/**
 * Base de toutes nos pages : le thème choisi (nuit ou jour), et la touche rouge qui coupe l'appel.
 *
 * Sur le Qin J36, la touche rouge est la touche marche/arrêt. Pendant un appel, le système ne la
 * donne à aucun service : il envoie à la place KEYCODE_ENDCALL, seulement à la page affichée.
 * CallKeysService ne la voit donc jamais ; c'est à chaque page de raccrocher.
 */
public abstract class KeyActivity extends Activity {

    /** L'appui a coupé un appel : on avale aussi ses répétitions et son relâchement. */
    private boolean redConsumed;

    /** Thème avec lequel la page a été construite. */
    private boolean builtDay;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        builtDay = Ui.day;
        Ui.bars(this);
        if (!showsWallpaper()) {
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Ui.BG));
        }
    }

    /** L'accueil laisse voir le fond d'écran du téléphone. */
    protected boolean showsWallpaper() {
        return false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (builtDay != Ui.isDay(this)) recreate();      // le thème a changé pendant que la page attendait
    }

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
