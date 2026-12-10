package com.qin.gardien;

import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;

/**
 * Tactile bloqué : les notifications (WhatsApp, SMS, rappels…) se cachent — pas d'icône en haut,
 * pas de bandeau qui descend, pas de son. Elles ne sont pas effacées : dès que le tactile revient,
 * elles réapparaissent comme avant. Les appels sonnent toujours (et les réveils).
 *
 * Moyen : le mode « Ne pas déranger » d'Android, réglé pour tout cacher sauf les appels.
 * L'icône de ce mode est elle-même cachée (liste des icônes du haut).
 */
final class LockQuiet {

    private LockQuiet() {
    }

    /** Ce qui passe quand même : appels (tous), appel répété, réveils. */
    static final int ALLOWED = NotificationManager.Policy.PRIORITY_CATEGORY_CALLS
            | NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS
            | NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS;

    /** Tout ce qui se voit est caché pour le reste. */
    static final int HIDDEN = NotificationManager.Policy.SUPPRESSED_EFFECT_FULL_SCREEN_INTENT
            | NotificationManager.Policy.SUPPRESSED_EFFECT_LIGHTS
            | NotificationManager.Policy.SUPPRESSED_EFFECT_PEEK
            | NotificationManager.Policy.SUPPRESSED_EFFECT_STATUS_BAR
            | NotificationManager.Policy.SUPPRESSED_EFFECT_BADGE
            | NotificationManager.Policy.SUPPRESSED_EFFECT_AMBIENT
            | NotificationManager.Policy.SUPPRESSED_EFFECT_NOTIFICATION_LIST;

    /** Met l'appareil dans l'état voulu (sans rien faire s'il y est déjà). */
    static void apply(Context c, boolean locked) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        SharedPreferences p = Policy.prefs(c);
        boolean on = p.getBoolean("quiet_on", false);
        try {
            if (!nm.isNotificationPolicyAccessGranted()) {
                if (locked) Calls.diag("tactile bloqué : pas d'accès « Ne pas déranger »");
                return;
            }
            if (locked) {
                try {                                    // tactile bloqué : pas de clavier à l'écran
                    android.provider.Settings.Secure.putInt(c.getContentResolver(), "show_ime_with_hard_keyboard", 0);
                } catch (RuntimeException ignored) {
                }
                if (!on) {
                    NotificationManager.Policy old = nm.getNotificationPolicy();
                    p.edit().putInt("quiet_prev_filter", nm.getCurrentInterruptionFilter())
                            .putInt("quiet_prev_cat", old.priorityCategories)
                            .putInt("quiet_prev_calls", old.priorityCallSenders)
                            .putInt("quiet_prev_msgs", old.priorityMessageSenders)
                            .putInt("quiet_prev_fx", old.suppressedVisualEffects)
                            .putBoolean("quiet_on", true).commit();
                }
                nm.setNotificationPolicy(new NotificationManager.Policy(ALLOWED,
                        NotificationManager.Policy.PRIORITY_SENDERS_ANY,
                        NotificationManager.Policy.PRIORITY_SENDERS_ANY, HIDDEN));
                if (nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_PRIORITY) {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
                }
            } else if (on) {
                nm.setNotificationPolicy(new NotificationManager.Policy(
                        p.getInt("quiet_prev_cat", ALLOWED),
                        p.getInt("quiet_prev_calls", NotificationManager.Policy.PRIORITY_SENDERS_ANY),
                        p.getInt("quiet_prev_msgs", NotificationManager.Policy.PRIORITY_SENDERS_ANY),
                        p.getInt("quiet_prev_fx", 0)));
                int prev = p.getInt("quiet_prev_filter", NotificationManager.INTERRUPTION_FILTER_ALL);
                nm.setInterruptionFilter(prev == NotificationManager.INTERRUPTION_FILTER_UNKNOWN
                        ? NotificationManager.INTERRUPTION_FILTER_ALL : prev);
                p.edit().putBoolean("quiet_on", false).commit();
            }
        } catch (RuntimeException e) {
            Calls.diag("notifications cachées : " + e.getClass().getSimpleName());
        }
    }
}
