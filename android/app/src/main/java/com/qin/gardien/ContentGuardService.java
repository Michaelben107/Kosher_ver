package com.qin.gardien;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Inspection d'écran, couche 2.
 *
 * Le service lit le texte affiché à l'écran et le compare à une liste locale de
 * mots interdits (sur le téléphone, jamais envoyée ni reçue d'un serveur). Si un
 * mot interdit apparaît, il renvoie aussitôt à l'écran d'accueil.
 *
 * Il ne lit AUCUN mot de passe ni code (le système ne les expose pas à
 * l'accessibilité), n'enregistre rien et n'envoie rien ailleurs. C'est une
 * comparaison locale, puis un retour à l'accueil.
 */
public class ContentGuardService extends AccessibilityService {

    private static final String TAG = "QinContent";
    private static final long MIN_INTERVAL_MS = 400;
    private static final int MAX_NODES = 400;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Words words = new Words(new HashSet<>());
    private Set<String> exempt;
    private Set<String> settingsApps = new HashSet<>();
    private long lastScan = 0;

    /** Mise à true quand la liste de mots change, pour la recharger. */
    static volatile boolean DIRTY = false;

    /** Le service en marche (pour poser / enlever la vitre qui bloque l'écran tactile). */
    static volatile ContentGuardService instance;
    private android.view.View touchBlocker;

    static void refreshTouchLock() {
        ContentGuardService s = instance;
        if (s != null) s.handler.post(s::applyTouchLock);
    }

    /**
     * Écran tactile bloqué : une vitre invisible par-dessus tout l'écran avale les doigts.
     * Elle ne prend pas les touches (elles vont toujours à l'appli en dessous).
     */
    void applyTouchLock() {
        boolean on = Policy.touchLocked(this);
        android.view.WindowManager wm = getSystemService(android.view.WindowManager.class);
        if (wm == null) return;
        try {
            if (on && touchBlocker == null) {
                android.view.View v = new android.view.View(this);
                v.setOnTouchListener((x, e) -> true);
                android.view.WindowManager.LayoutParams lp = new android.view.WindowManager.LayoutParams(
                        android.view.WindowManager.LayoutParams.MATCH_PARENT,
                        android.view.WindowManager.LayoutParams.MATCH_PARENT,
                        android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                                | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                        android.graphics.PixelFormat.TRANSLUCENT);
                wm.addView(v, lp);
                touchBlocker = v;
            } else if (!on && touchBlocker != null) {
                wm.removeView(touchBlocker);
                touchBlocker = null;
            }
        } catch (RuntimeException e) {
            Log.w("ContentGuard", "vitre tactile", e);
        }
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override
    protected void onServiceConnected() {
        instance = this;
        applyTouchLock();
        reload();
        Policy.watchQsTiles(this);
        new Thread(() -> Policy.enforceQsTiles(this), "qs-tiles").start();
    }

    void reload() {
        words = new Words(Policy.contentWords(this));
        exempt = new HashSet<>(Policy.alwaysVisible(this));
        exempt.add(getPackageName());
        exempt.add("com.android.systemui");
        exempt.add("com.android.settings");
        settingsApps = Policy.settingsPackages(this);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        CharSequence pkgSeq = event.getPackageName();
        String pkg = pkgSeq == null ? "" : pkgSeq.toString();
        if (DIRTY) {
            DIRTY = false;
            reload();
        }
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            // Paramètres Android (donc le Wi-Fi) : seulement après le code.
            if (settingsApps.contains(pkg) && !Policy.settingsAuthorized(this)
                    && !Policy.settingsScreenAllowedWithoutPin(
                            event.getClassName() == null ? null : event.getClassName().toString())) {
                performGlobalAction(GLOBAL_ACTION_HOME);
                handler.post(() -> {
                    try {
                        Toast.makeText(this, R.string.settings_need_code, Toast.LENGTH_SHORT).show();
                    } catch (RuntimeException ignored) {
                    }
                });
                return;
            }
            // Play Store ouvert quelques minutes : on referme à l'heure, et rien d'autre ne s'installe en douce.
            if (Policy.playUntil(this) != 0) {
                if (!Policy.playOpen(this)) {
                    Policy.healIfExpired(this);
                } else if (Policy.strayApp(this, pkg)) {
                    performGlobalAction(GLOBAL_ACTION_HOME);
                    Policy.applyVisibility(this);
                    return;
                }
            }
            // Volet du haut : on remet lampe + Bluetooth + מתקדם (le Wi-Fi ne revient pas).
            if ("com.android.systemui".equals(pkg)) {
                Policy.enforceQsTiles(this);
                // Volet fermé (ou écran tactile bloqué) : s'il s'ouvre quand même, on le referme aussitôt.
                if (Policy.shadeBlocked(this) || Policy.touchLocked(this)) {
                    performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
                }
            }
        }
        // Nos écrans ne sont pas surveillés, sauf les pages Claude et ChatGPT : leur texte vient d'Internet.
        ClaudeActivity page = getPackageName().equals(pkg) ? ClaudeActivity.front : null;
        if (pkg.isEmpty() || (exempt.contains(pkg) && page == null) || trusted(pkg)) return;

        long now = System.currentTimeMillis();
        if (now - lastScan < MIN_INTERVAL_MS) return;
        lastScan = now;

        if (words.none()) return;

        // 1) le texte porté par l'événement lui-même
        String hit = words.find(event.getText() == null ? "" : event.getText().toString());
        // 2) sinon, l'arborescence visible de la fenêtre active
        if (hit == null) {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) hit = scanTree(root, words, new int[]{MAX_NODES});
        }
        if (hit != null) {
            if (page != null) page.startOver = true;
            block();
        }
    }

    @Override
    public void onInterrupt() {
    }

    private void block() {
        performGlobalAction(GLOBAL_ACTION_HOME);
        handler.post(() -> {
            try {
                Toast.makeText(this, R.string.content_blocked, Toast.LENGTH_SHORT).show();
            } catch (RuntimeException ignored) {
            }
        });
        Log.i(TAG, "contenu bloqué");  // aucun détail : ni le mot, ni le texte
    }

    /**
     * Applis sans contenu à lire, que l'on ne surveille pas : la télécommande Mi (son écran
     * « accepter les conditions » contient des mots du texte juridique qui la faisaient fermer).
     */
    static boolean trusted(String pkg) {
        String p = pkg.toLowerCase(Locale.ROOT);
        return p.contains("remotecontrol") || p.startsWith("com.duokan.") || p.contains(".tvassistant");
    }

    // ---------------------------------------------------------------- analyse

    /**
     * La liste, rangée pour aller vite : un mot simple se cherche d'un coup dans un ensemble, au lieu
     * de parcourir tout le texte pour chacun des 2000 mots (l'écran de Claude en était ralenti).
     */
    static final class Words {
        private final Set<String> simple = new HashSet<>();
        private final java.util.List<String> others = new java.util.ArrayList<>();   // expressions, « a-b »

        Words(Set<String> all) {
            for (String w : all) {
                if (w.isEmpty()) continue;
                if (w.chars().allMatch(Character::isLetterOrDigit)) simple.add(w);
                else others.add(w);
            }
        }

        boolean none() {
            return simple.isEmpty() && others.isEmpty();
        }

        String find(String text) {
            if (text == null || text.isEmpty()) return null;
            String t = text.toLowerCase(Locale.ROOT);
            int start = -1;
            for (int i = 0; i <= t.length(); i++) {
                boolean in = i < t.length() && Character.isLetterOrDigit(t.charAt(i));
                if (in && start < 0) start = i;
                if (!in && start >= 0) {                 // un mot entier vient de finir
                    String word = t.substring(start, i);
                    if (simple.contains(word)) return word;
                    start = -1;
                }
            }
            for (String w : others) {
                if (w.indexOf(' ') >= 0 ? t.contains(w) : containsWord(t, w)) return w;
            }
            return null;
        }
    }

    static String scan(String text, Set<String> words) {
        return new Words(words).find(text);
    }

    /** Vrai si w apparaît comme mot entier dans t (bornes = caractères non alphanumériques). */
    static boolean containsWord(String t, String w) {
        int from = 0;
        while (true) {
            int i = t.indexOf(w, from);
            if (i < 0) return false;
            boolean leftOk = i == 0 || !Character.isLetterOrDigit(t.charAt(i - 1));
            int end = i + w.length();
            boolean rightOk = end >= t.length() || !Character.isLetterOrDigit(t.charAt(end));
            if (leftOk && rightOk) return true;
            from = i + 1;
        }
    }

    private static String scanTree(AccessibilityNodeInfo node, Words words, int[] budget) {
        if (node == null || budget[0]-- <= 0) return null;
        CharSequence text = node.getText();
        if (text != null) {
            String hit = words.find(text.toString());
            if (hit != null) return hit;
        }
        CharSequence desc = node.getContentDescription();
        if (desc != null) {
            String hit = words.find(desc.toString());
            if (hit != null) return hit;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            String hit = scanTree(node.getChild(i), words, budget);
            if (hit != null) return hit;
        }
        return null;
    }
}
