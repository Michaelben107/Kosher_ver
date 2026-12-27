package com.qin.gardien;

import android.app.Activity;
import android.content.Context;
import android.provider.Settings;
import android.text.Editable;
import android.view.KeyEvent;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

/**
 * Écrire des lettres avec les touches, comme sur les vieux téléphones :
 * appuyer plusieurs fois sur la même touche fait défiler ses lettres (2 = ד ה ו).
 * « # » change de mode : אבג (hébreu) → abc → 123. « * » ouvre le clavier tactile.
 * Les lettres suivent les touches du Qin : 2 דהו ABC, 3 אבג DEF, 4 מנ GHI, 5 יכל JKL,
 * 6 זחט MNO, 7 רשת PQRS, 8 צק TUV, 9 סעפ WXYZ, 0 = espace, 1 = ponctuation.
 */
final class MultiTap {

    static final int HEBREW = 0, LATIN = 1, DIGITS = 2;
    static final long DELAY = 1000;

    private static final String[] HEB = {" ", ".,?!-'@", "דהו", "אבג", "מנםן", "יכלך", "זחט", "רשת", "צקץ", "סעפף"};
    private static final String[] LAT = {" ", ".,?!-'@", "abc", "def", "ghi", "jkl", "mno", "pqrs", "tuv", "wxyz"};

    interface Listener {
        void onModeChanged(int mode);
    }

    int mode;
    private int lastKey = -1;
    private int index;
    private long lastTime;
    Listener listener;

    MultiTap(int startMode) {
        mode = startMode;
    }

    /** Lettres d'une touche (0-9) dans un mode ; null en mode chiffres (pur, testable). */
    static String letters(int mode, int digit) {
        if (digit < 0 || digit > 9 || mode == DIGITS) return null;
        return (mode == HEBREW ? HEB : LAT)[digit];
    }

    static String modeName(int mode) {
        return mode == HEBREW ? "אבג" : mode == LATIN ? "abc" : "123";
    }

    void nextMode() {
        mode = (mode + 1) % 3;
        lastKey = -1;
        if (listener != null) listener.onModeChanged(mode);
    }

    /**
     * Applique une touche au texte. Renvoie vrai si la touche a été utilisée.
     * « now » = l'heure de l'appui (ms), pour savoir si c'est la même lettre qui défile.
     */
    boolean onKey(int keyCode, Editable text, int cursor, long now, int[] newCursor) {
        if (keyCode == KeyEvent.KEYCODE_POUND) {
            nextMode();
            newCursor[0] = cursor;
            return true;
        }
        String d = CallKeysService.digitFor(keyCode);
        if (d == null || !Character.isDigit(d.charAt(0))) return false;
        int digit = d.charAt(0) - '0';
        if (cursor < 0 || cursor > text.length()) cursor = text.length();
        String set = letters(mode, digit);
        if (set == null) {                                   // mode 123
            text.insert(cursor, d);
            newCursor[0] = cursor + 1;
            lastKey = -1;
            return true;
        }
        boolean again = digit == lastKey && now - lastTime < DELAY && cursor > 0 && set.length() > 1;
        if (again) {
            index = (index + 1) % set.length();
            text.replace(cursor - 1, cursor, String.valueOf(set.charAt(index)));
            newCursor[0] = cursor;
        } else {
            index = 0;
            text.insert(cursor, String.valueOf(set.charAt(0)));
            newCursor[0] = cursor + 1;
        }
        lastKey = digit;
        lastTime = now;
        return true;
    }

    /** Branche l'écriture par touches sur un champ de texte. « * » ouvre le clavier tactile. */
    static MultiTap attach(EditText e, int startMode) {
        MultiTap m = new MultiTap(startMode);
        keysOnly(e);
        e.setOnKeyListener((v, code, ev) -> {
            if (code == KeyEvent.KEYCODE_STAR) {
                if (ev.getAction() == KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0) showKeyboard(e);
                return true;
            }
            if (code != KeyEvent.KEYCODE_POUND && CallKeysService.digitFor(code) == null) return false;
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return true;
            if (ev.getRepeatCount() > 0) return true;
            int[] cur = new int[1];
            boolean used = m.onKey(code, e.getText(), e.getSelectionStart(), System.currentTimeMillis(), cur);
            if (used) e.setSelection(Math.min(cur[0], e.length()));
            return used;
        });
        return m;
    }

    /**
     * Champ « touches seulement » : le clavier à l'écran (Gboard) ne s'y branche pas du tout, donc
     * il ne peut jamais s'ouvrir tout seul — ni au toucher, ni en tapant. Les touches du Qin écrivent
     * quand même (directement dans le champ). Le vrai clavier revient seulement si on le demande
     * (* ou bouton clavier), et repart dès qu'on quitte le champ.
     */
    static void keysOnly(EditText e) {
        e.setShowSoftInputOnFocus(false);
        if (e instanceof KeyField) ((KeyField) e).ime = false;
        e.setOnFocusChangeListener((v, has) -> {
            if (!has) {
                InputMethodManager imm = v.getContext().getSystemService(InputMethodManager.class);
                if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
                if (e instanceof KeyField && ((KeyField) e).ime) {
                    ((KeyField) e).ime = false;
                    if (imm != null) imm.restartInput(e);
                }
            }
        });
    }

    /**
     * Champ de texte dont le clavier à l'écran est débranché : pas de lien avec Gboard tant qu'on ne
     * l'a pas demandé (le petit trait | clignote quand même, et les touches écrivent).
     */
    static final class KeyField extends EditText {
        boolean ime;

        KeyField(Context c) {
            super(c);
        }

        @Override
        public android.view.inputmethod.InputConnection onCreateInputConnection(
                android.view.inputmethod.EditorInfo out) {
            return ime ? super.onCreateInputConnection(out) : null;
        }
    }

    /** Clavier tactile (même avec les touches du Qin, qui cachent normalement le clavier à l'écran). */
    static void showKeyboard(EditText e) {
        Context c = e.getContext();
        if (Policy.touchLocked(c)) {                  // tactile bloqué : jamais de clavier à l'écran
            InputMethodManager imm = c.getSystemService(InputMethodManager.class);
            if (imm != null) imm.hideSoftInputFromWindow(e.getWindowToken(), 0);
            return;
        }
        if (e instanceof KeyField) ((KeyField) e).ime = true;       // on rebranche le clavier, ici seulement
        try {
            Settings.Secure.putInt(c.getContentResolver(), "show_ime_with_hard_keyboard", 1);
        } catch (RuntimeException ignored) {
        }
        Policy.ensureKeyboard(c);
        e.requestFocus();
        InputMethodManager imm = c.getSystemService(InputMethodManager.class);
        if (imm != null) {
            imm.restartInput(e);
            e.postDelayed(() -> imm.showSoftInput(e, InputMethodManager.SHOW_FORCED), 120);
        }
    }

    /** En quittant l'écran : le clavier tactile ne revient plus tout seul ailleurs. */
    static void hideKeyboardMode(Activity a) {
        try {
            Settings.Secure.putInt(a.getContentResolver(), "show_ime_with_hard_keyboard", 0);
        } catch (RuntimeException ignored) {
        }
    }
}
