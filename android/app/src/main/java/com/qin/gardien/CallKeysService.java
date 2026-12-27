package com.qin.gardien;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.telecom.TelecomManager;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.List;
import java.util.Locale;

/**
 * Touches du clavier physique pendant un appel.
 *
 * Sur le Qin J36, pendant un appel, les touches 0-9, * et # ne vont pas à
 * l'écran d'appel : impossible de répondre à un serveur vocal (« tapez 1 »).
 * Ce service, actif seulement pendant un appel, transforme chaque appui en
 * appui sur le pavé numérique de l'écran d'appel (qu'il ouvre si besoin).
 * La touche rouge : voir KeyActivity (sur le Qin, ce service ne la reçoit pas).
 * En dehors des appels, il ne fait rien.
 */
public class CallKeysService extends AccessibilityService {

    private static final String[] DIALPAD_WORDS = {
            "dialpad", "keypad", "clavier", "pavé", "numérique", "מקלדת", "לוח מקשים", "键盘", "拨号盘",
    };

    private static final String TAG = "QinCallKeys";
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onServiceConnected() {
        Log.i(TAG, "service actif");
    }

    private static void log(String msg) {
        if (BuildConfig.DEBUG) Log.i(TAG, msg);
    }
    /** Touches dont on a « avalé » l'appui : on avale aussi leur relâchement, et seulement elles. */
    private final java.util.Set<Integer> consumed = new java.util.HashSet<>();
    /** Touches dont la tonalité joue tant qu'elles sont enfoncées. */
    private final java.util.Set<Integer> pressing = new java.util.HashSet<>();

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Rien à observer : on agit seulement sur les touches.
    }

    @Override
    public void onInterrupt() {
    }

    // ------------------------------------------------------------ touche du côté, touche verte

    /** Touche du côté tenue ~2 s : bloque / débloque le tactile (comme le code). */
    static final long SIDE_LONG_MS = 2000;
    private int sideKey = -1;
    private boolean sideDone;
    private final Runnable sideLong = () -> {
        sideDone = true;
        TouchLockActivity.toggle(this, TouchLockActivity.FROM_KEY);
    };

    /**
     * Une touche « spéciale » (côté, raccourci…) : ni chiffre, ni flèche, ni OK, ni les touches
     * ordinaires du clavier. Ce sont celles dont l'appui long bloque le tactile (pur, testable).
     */
    static boolean isSideKey(int k) {
        if (digitFor(k) != null) return false;
        if (k >= KeyEvent.KEYCODE_A && k <= KeyEvent.KEYCODE_Z) return false;
        switch (k) {
            case KeyEvent.KEYCODE_UNKNOWN:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_SOFT_LEFT:
            case KeyEvent.KEYCODE_SOFT_RIGHT:
            case KeyEvent.KEYCODE_CALL:
            case KeyEvent.KEYCODE_ENDCALL:
            case KeyEvent.KEYCODE_HOME:
            case KeyEvent.KEYCODE_APP_SWITCH:
            case KeyEvent.KEYCODE_POWER:
            case KeyEvent.KEYCODE_VOLUME_UP:
            case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_VOLUME_MUTE:
            case KeyEvent.KEYCODE_DEL:
            case KeyEvent.KEYCODE_FORWARD_DEL:
            case KeyEvent.KEYCODE_CLEAR:
            case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_TAB:
            case KeyEvent.KEYCODE_ESCAPE:
            case KeyEvent.KEYCODE_SHIFT_LEFT:
            case KeyEvent.KEYCODE_SHIFT_RIGHT:
            case KeyEvent.KEYCODE_ALT_LEFT:
            case KeyEvent.KEYCODE_ALT_RIGHT:
            case KeyEvent.KEYCODE_SYM:
            case KeyEvent.KEYCODE_NUM:
            case KeyEvent.KEYCODE_ASSIST:
            case KeyEvent.KEYCODE_VOICE_ASSIST:
            case KeyEvent.KEYCODE_SEARCH:
            case KeyEvent.KEYCODE_HEADSETHOOK:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KeyEvent.KEYCODE_MEDIA_STOP:
            case KeyEvent.KEYCODE_COMMA:
            case KeyEvent.KEYCODE_PERIOD:
                return false;
            default:
                return true;
        }
    }

    /** Touche du côté : on observe (sans gêner l'appui court) ; tenue 2 s → tactile bloqué/débloqué. */
    private boolean sideKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            Calls.diag("touche spéciale : " + KeyEvent.keyCodeToString(k));
            sideKey = k;
            sideDone = false;
            handler.removeCallbacks(sideLong);
            handler.postDelayed(sideLong, SIDE_LONG_MS);
            return false;
        }
        if (k != sideKey) return false;
        if (e.getAction() == KeyEvent.ACTION_UP) {
            handler.removeCallbacks(sideLong);
            sideKey = -1;
            boolean done = sideDone;
            sideDone = false;
            return done;               // appui long : l'appli du Qin ne reçoit pas la fin
        }
        return sideDone;               // répétitions après le blocage : avalées
    }

    /** Une de nos pages est au premier plan : elle gère la touche verte elle-même. */
    private boolean ourScreenInFront() {
        try {
            AccessibilityNodeInfo r = getRootInActiveWindow();
            return r != null && r.getPackageName() != null && getPackageName().contentEquals(r.getPackageName());
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    protected boolean onKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (isSideKey(code)) return sideKeyEvent(e);
        // Touche rouge des téléphones qui la donnent aux services (pas le Qin : voir KeyActivity).
        if (code == KeyEvent.KEYCODE_ENDCALL) {
            if (e.getAction() == KeyEvent.ACTION_UP) return consumed.remove(code);
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0 && Calls.ongoing() != null) {
                Calls.diag("touche rouge : raccrocher");
                Calls.hangUp();
                consumed.add(code);
                return true;
            }
            return consumed.contains(code);
        }
        // Touche verte dans une autre appli pendant un appel : retour à l'écran d'appel.
        if (code == KeyEvent.KEYCODE_CALL) {
            if (e.getAction() == KeyEvent.ACTION_UP) return consumed.remove(code);
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0 && Calls.ongoing() != null
                    && !Calls.screenShown && !ourScreenInFront()) {
                Calls.openCallScreen(this);
                consumed.add(code);
                return true;
            }
            return consumed.contains(code);
        }
        String digit = digitFor(code);
        if (digit == null) return false;
        // Tonalités seulement quand l'écran d'appel est devant : pendant un appel, dans WhatsApp,
        // le menu ou le code, les chiffres restent des chiffres.
        boolean call = inCall() && callScreenInFront();
        // Journal seulement dans la version de test, et seulement pendant un appel
        // (jamais les touches tapées ailleurs, comme le PIN).
        if (call && e.getAction() == KeyEvent.ACTION_DOWN) log("touche " + digit);
        if (e.getAction() == KeyEvent.ACTION_UP) {
            boolean mine = consumed.remove(e.getKeyCode());
            if (mine && pressing.remove(e.getKeyCode())) Calls.stopDtmf();   // touche relâchée : fin du son
            return mine;
        }
        if (!call || e.getAction() != KeyEvent.ACTION_DOWN) return false;
        if (e.getRepeatCount() > 0) return consumed.contains(e.getKeyCode());
        // 1) le plus sûr : tonalité envoyée directement dans l'appel (notre écran d'appel, ou compagnon)
        if (Calls.startDtmf(digit.charAt(0))) {
            pressing.add(e.getKeyCode());
            consumed.add(e.getKeyCode());
            return true;
        }
        if (CallDtmfService.send(digit.charAt(0))) {
            log("tonalité : " + digit);
            consumed.add(e.getKeyCode());
            return true;
        }
        // 2) sinon : appui sur le pavé de l'écran d'appel
        if (press(digit)) {
            log("pavé : " + digit);
            consumed.add(e.getKeyCode());
            return true;
        }
        // Pavé fermé : on l'ouvre, puis on réessaie (le pavé met un instant à s'afficher).
        if (openDialpad()) {
            log("pavé ouvert");
            retryPress(digit, 0);
            consumed.add(e.getKeyCode());
            return true;
        }
        log("écran d'appel introuvable");
        return false;
    }

    private void retryPress(String digit, int attempt) {
        handler.postDelayed(() -> {
            boolean ok = press(digit);
            log("pavé (après ouverture) : " + digit + " essai " + attempt + " " + ok);
            if (!ok && attempt < 5) retryPress(digit, attempt + 1);
        }, 150L * (attempt + 1));
    }

    static String digitFor(int keyCode) {
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
            return String.valueOf(keyCode - KeyEvent.KEYCODE_0);
        }
        if (keyCode >= KeyEvent.KEYCODE_NUMPAD_0 && keyCode <= KeyEvent.KEYCODE_NUMPAD_9) {
            return String.valueOf(keyCode - KeyEvent.KEYCODE_NUMPAD_0);
        }
        if (keyCode == KeyEvent.KEYCODE_STAR || keyCode == KeyEvent.KEYCODE_NUMPAD_MULTIPLY) return "*";
        if (keyCode == KeyEvent.KEYCODE_POUND) return "#";
        return null;
    }

    /** Notre écran d'appel est affiché (ou celui de l'appli Téléphone d'origine, si c'est elle). */
    private boolean callScreenInFront() {
        if (Calls.screenShown) return true;
        String d = dialerPackage();
        if (d == null || d.equals(getPackageName())) return false;
        try {
            AccessibilityNodeInfo r = getRootInActiveWindow();
            return r != null && r.getPackageName() != null && d.contentEquals(r.getPackageName());
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean inCall() {
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        int mode = am == null ? AudioManager.MODE_NORMAL : am.getMode();
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION;
    }

    private String dialerPackage() {
        TelecomManager tm = getSystemService(TelecomManager.class);
        return tm == null ? null : tm.getDefaultDialerPackage();
    }

    /** Identifiants des touches du pavé dans les applis Téléphone courantes (AOSP, MTK, Google). */
    private static final String[] KEY_IDS = {
            "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
    };
    private static final String[] TOGGLE_IDS = {
            "incall_dialpad_button", "dialpad_button", "dialpadButton", "dialpad", "toggle_dialpad", "keypad",
    };

    /** Clique sur la touche « digit » du pavé de l'écran d'appel. */
    private boolean press(String digit) {
        for (AccessibilityNodeInfo root : callRoots()) {
            String pkg = root.getPackageName() == null ? "" : root.getPackageName().toString();
            // 1) par identifiant de bouton (le plus sûr)
            String id = idFor(digit);
            if (id != null) {
                for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByViewId(pkg + ":id/" + id)) {
                    if (n.isVisibleToUser() && click(n)) return true;
                }
            }
            // 2) par texte exact « 1 », « * », « # »
            for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText(digit)) {
                CharSequence t = n.getText();
                if (t != null && digit.contentEquals(t.toString().trim()) && n.isVisibleToUser() && click(n)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String idFor(String digit) {
        if ("*".equals(digit)) return "star";
        if ("#".equals(digit)) return "pound";
        return KEY_IDS[digit.charAt(0) - '0'];
    }

    private boolean openDialpad() {
        for (AccessibilityNodeInfo root : callRoots()) {
            String pkg = root.getPackageName() == null ? "" : root.getPackageName().toString();
            AccessibilityNodeInfo toggle = null;
            for (String id : TOGGLE_IDS) {
                for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByViewId(pkg + ":id/" + id)) {
                    if (n.isVisibleToUser()) {
                        toggle = n;
                        break;
                    }
                }
                if (toggle != null) break;
            }
            if (toggle == null) {
                for (String w : DIALPAD_WORDS) {
                    for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText(w)) {
                        if (n.isVisibleToUser()) {
                            toggle = n;
                            break;
                        }
                    }
                    if (toggle != null) break;
                }
            }
            if (toggle == null) toggle = findDialpadToggle(root);
            if (toggle == null) {
                // Qin : le pavé est dans le menu « … » de l'écran d'appel
                AccessibilityNodeInfo more = findMore(root);
                if (more != null && click(more)) {
                    handler.postDelayed(this::clickDialpadEntry, 300);
                    return true;
                }
                continue;
            }
            if ((toggle.isCheckable() && toggle.isChecked()) || toggle.isSelected()) {
                return true;  // déjà ouvert : surtout ne pas le refermer
            }
            if (click(toggle)) return true;
        }
        return false;
    }

    /** Les fenêtres de l'appli Téléphone uniquement (la plus grande en premier) : on ne clique jamais ailleurs. */
    private List<AccessibilityNodeInfo> callRoots() {
        String dialer = dialerPackage();
        List<AccessibilityNodeInfo> phone = new java.util.ArrayList<>();
        List<AccessibilityWindowInfo> windows = getWindows();
        if (windows != null) {
            List<AccessibilityWindowInfo> sorted = new java.util.ArrayList<>(windows);
            sorted.sort((a, b) -> Integer.compare(area(b), area(a)));
            for (AccessibilityWindowInfo w : sorted) {
                AccessibilityNodeInfo r = w.getRoot();
                if (r == null || r.getPackageName() == null) continue;
                String pkg = r.getPackageName().toString();
                if ((dialer != null && dialer.equals(pkg)) || pkg.contains("incallui") || pkg.contains("dialer")
                        || pkg.contains("telecom")) {
                    phone.add(r);
                }
            }
        }
        if (phone.isEmpty()) {
            AccessibilityNodeInfo active = getRootInActiveWindow();
            if (active != null && active.getPackageName() != null
                    && (active.getPackageName().toString().contains("dialer")
                    || active.getPackageName().toString().contains("incallui"))) {
                phone.add(active);
            }
        }
        return phone;
    }

    private static int area(AccessibilityWindowInfo w) {
        android.graphics.Rect b = new android.graphics.Rect();
        w.getBoundsInScreen(b);
        return b.width() * b.height();
    }

    private static final String[] MORE_WORDS = {"more", "…", "...", "עוד", "אפשרויות", "plus", "options", "更多"};

    private static AccessibilityNodeInfo findMore(AccessibilityNodeInfo n) {
        if (n == null) return null;
        String id = n.getViewIdResourceName() == null ? "" : n.getViewIdResourceName().toLowerCase(Locale.ROOT);
        String desc = n.getContentDescription() == null ? "" : n.getContentDescription().toString().toLowerCase(Locale.ROOT);
        String text = n.getText() == null ? "" : n.getText().toString().trim().toLowerCase(Locale.ROOT);
        if (n.isVisibleToUser()) {
            if (id.contains("overflow") || id.contains("more")) return n;
            for (String w : MORE_WORDS) {
                if (desc.contains(w) || text.equals(w)) return n;
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = findMore(n.getChild(i));
            if (r != null) return r;
        }
        return null;
    }

    /** Après « … » : clique l'entrée « Clavier / מקלדת » du menu ouvert (toutes fenêtres confondues). */
    private void clickDialpadEntry() {
        List<AccessibilityWindowInfo> windows = getWindows();
        if (windows == null) return;
        for (AccessibilityWindowInfo w : windows) {
            AccessibilityNodeInfo r = w.getRoot();
            if (r == null) continue;
            AccessibilityNodeInfo t = findDialpadToggle(r);
            if (t != null && click(t)) return;
        }
    }

    private static AccessibilityNodeInfo findDialpadToggle(AccessibilityNodeInfo n) {
        if (n == null) return null;
        String id = n.getViewIdResourceName() == null ? "" : n.getViewIdResourceName().toLowerCase(Locale.ROOT);
        String desc = n.getContentDescription() == null ? "" : n.getContentDescription().toString().toLowerCase(Locale.ROOT);
        String text = n.getText() == null ? "" : n.getText().toString().toLowerCase(Locale.ROOT);
        if (n.isVisibleToUser()) {
            if (id.contains("dialpad") && !id.contains("key") && !id.contains("digits")) return n;
            for (String w : DIALPAD_WORDS) {
                if (desc.contains(w) || text.contains(w)) return n;
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = findDialpadToggle(n.getChild(i));
            if (r != null) return r;
        }
        return null;
    }

    private static boolean click(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo cur = n;
        for (int i = 0; i < 4 && cur != null; i++) {
            if (cur.isClickable() && cur.isEnabled()) return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            cur = cur.getParent();
        }
        return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }
}
