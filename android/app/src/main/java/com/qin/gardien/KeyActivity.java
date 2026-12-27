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

    /** Thème et taille du texte avec lesquels la page a été construite. */
    private boolean builtDay;
    private int builtText;

    /** Taille du texte choisie dans les réglages, en plus de celle du téléphone. */
    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(base);
        builtText = Policy.textSize(base);
        android.content.res.Configuration bigger = new android.content.res.Configuration();
        bigger.fontScale = base.getResources().getConfiguration().fontScale
                * Math.min(Ui.textScale(builtText), maxTextScale());
        applyOverrideConfiguration(bigger);
    }

    /** Plus grand agrandissement que la page supporte sans que ses boutons sortent de l'écran. */
    protected float maxTextScale() {
        return Ui.TEXT_SCALES[2];
    }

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
        // Le thème ou la taille du texte a changé pendant que la page attendait.
        if (builtDay != Ui.isDay(this) || builtText != Policy.textSize(this)) recreate();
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
