package com.qin.gardien;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.IntentFilter;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.UserManager;
import android.provider.AlarmClock;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

/**
 * Toute la logique de protection du téléphone.
 *
 * Principe : liste blanche. Toute appli qui a une icône et qui n'est pas
 * dans la liste « allow » est cachée (setApplicationHidden). Les navigateurs
 * sont cachés tant qu'on ne les autorise pas explicitement.
 */
final class Policy {
    private Policy() {}

    /** Restrictions actives quand le téléphone est verrouillé. */
    static final String[] LOCK_RESTRICTIONS = {
            UserManager.DISALLOW_INSTALL_APPS,
            UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES,
            UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY,
            UserManager.DISALLOW_UNINSTALL_APPS,
            UserManager.DISALLOW_APPS_CONTROL,
            UserManager.DISALLOW_DEBUGGING_FEATURES,
            UserManager.DISALLOW_FACTORY_RESET,
            UserManager.DISALLOW_SAFE_BOOT,
            UserManager.DISALLOW_ADD_USER,
            // Pas de fenêtre « … s'est arrêtée » : son bouton « infos sur l'appli » menait aux réglages
            // (ex. Quickstep, lancé par l'appui long sur la touche retour).
            UserManager.DISALLOW_SYSTEM_ERROR_DIALOGS,
    };

    /** Restrictions levées pendant les 10 minutes de maintenance (PIN). */
    static final String[] MAINTENANCE_LIFTED = {
            UserManager.DISALLOW_INSTALL_APPS,
            UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES,
            UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY,
            UserManager.DISALLOW_UNINSTALL_APPS,
            UserManager.DISALLOW_APPS_CONTROL,
            UserManager.DISALLOW_DEBUGGING_FEATURES,
    };

    /** Applis autorisées par défaut si elles sont installées. */
    static final String[] KNOWN_APPS = {
            "com.whatsapp",
            "com.waze",
            "com.google.android.gm",
    };

    static final int MAINTENANCE_MINUTES = 10;

    /**
     * Interdits POUR TOUJOURS sur le téléphone cachère : jamais affichés dans le menu,
     * jamais proposés dans le Manager, et cachés de force même s'ils étaient cochés.
     * (Les navigateurs détectés automatiquement s'ajoutent à cette liste.)
     */
    static final Set<String> FORBIDDEN = new HashSet<>(Arrays.asList(
            "com.android.vending",                       // Google Play
            "com.android.chrome",                        // Chrome
            "com.android.browser",
            "com.mi.globalbrowser",
            "com.google.android.youtube",                // YouTube
            "com.google.android.apps.youtube.music",     // YouTube Music
            "com.google.android.apps.youtube.kids",
            "com.google.android.googlequicksearchbox",   // Google
            "com.google.android.apps.tachyon",           // Meet (ex-Duo)
            "com.google.android.apps.meetings",          // Meet
            "com.google.android.apps.photos",            // Google Photos
            "com.google.android.apps.nbu.files",         // Files by Google
            "com.google.android.apps.docs",              // Drive
            "com.google.android.videos",                 // Google TV
            "com.google.android.apps.magazines",         // Google News
            "com.google.android.calendar",               // Google Agenda (remplacé par Fossify Calendar)
            "com.hebrewcal",                             // remplacé par notre « לוח עברי » (en hébreu)
            // E-mail : seulement Gmail officiel. Aucune autre appli n'a jamais accès au mail.
            "net.thunderbird.android", "net.thunderbird.android.beta", "com.fsck.k9",
            "com.microsoft.office.outlook", "com.yahoo.mobile.client.android.mail", "me.bluemail.mail",
            "com.easilydo.mail", "ru.mail.mailapp", "com.syntomo.email", "ch.protonmail.android",
            "com.android.email", "com.google.android.email",
            // Assistant de configuration : déjà fini, il ne doit plus revenir (« הטלפון בתהליך הגדרה… »)
            "com.google.android.setupwizard", "com.android.setupwizard", "com.google.android.apps.restore"
    ));

    static boolean isForbidden(String pkg) {
        return pkg != null && FORBIDDEN.contains(pkg);
    }

    /**
     * Applis qu'on ne ferme JAMAIS en revenant à l'accueil : elles doivent rester
     * en vie pour recevoir appels et messages (ou afficher le calendrier hébraïque).
     */
    static final Set<String> KEEP_RUNNING = new HashSet<>(Arrays.asList(
            "com.whatsapp",
            "com.google.android.gm",
            "org.fossify.messages",
            "org.fossify.phone",
            "com.hebrewcal",
            "com.waze",                 // navigation en cours
            "app.organicmaps"
    ));

    /** Fermer cette appli quand on revient à l'accueil ? (pur, testable) */
    static boolean closable(String pkg, String ownPkg, Set<String> protectedPkgs) {
        if (pkg == null || pkg.equals(ownPkg)) return false;
        if (KEEP_RUNNING.contains(pkg)) return false;
        return protectedPkgs == null || !protectedPkgs.contains(pkg);
    }

    /** 5. Fermer les applis quittées en revenant à l'accueil (réglable). */
    static boolean closeOnHome(Context c) { return pref(c, "close_on_home", true); }

    /** Ferme en arrière-plan les applis quittées (pas celles des messages, du téléphone, de l'accueil). */
    static void closeBackgroundApps(Context c) {
        if (!closeOnHome(c)) return;
        android.app.ActivityManager am =
                (android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return;
        Set<String> keep = alwaysVisible(c);
        String sms = Telephony.Sms.getDefaultSmsPackage(c);
        if (sms != null) keep.add(sms);
        Set<String> targets = getSet(c, "allow");
        targets.addAll(launchable(c));
        for (String p : targets) {
            if (!closable(p, c.getPackageName(), keep)) continue;
            try {
                am.killBackgroundProcesses(p);
            } catch (RuntimeException ignored) {
            }
        }
    }

    private static long lastEnforce = 0;

    /** Réapplique les interdictions (Chrome, Play…) au plus une fois toutes les 5 minutes. */
    static void enforceNow(Context c) {
        healIfExpired(c);
        long now = System.currentTimeMillis();
        if (now - lastEnforce < 5 * 60_000L) return;
        lastEnforce = now;
        if (isOwner(c) && setupDone(c)) {
            applyVisibility(c);
            removeForever(c);
        }
    }

    /** Désinstallées pour de bon (pas seulement cachées) : applis de mail non officielles, ancien calendrier. */
    static final String[] UNINSTALL = {
            "net.thunderbird.android", "net.thunderbird.android.beta", "com.fsck.k9", "com.hebrewcal",
    };

    static void removeForever(Context c) {
        if (!isOwner(c)) return;
        android.content.pm.PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        for (String p : UNINSTALL) {
            if (!installed(c, p)) continue;
            try {
                dpm(c).setApplicationHidden(admin(c), p, false);   // une appli cachée ne se désinstalle pas
                Intent done = new Intent("com.qin.gardien.UNINSTALLED").setPackage(c.getPackageName());
                android.app.PendingIntent sender = android.app.PendingIntent.getBroadcast(c, p.hashCode(), done,
                        android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT);
                pi.uninstall(p, sender.getIntentSender());
            } catch (RuntimeException ignored) {
            }
        }
    }

    /** Plus de fenêtres « Autoriser ? » (impossibles à choisir avec les touches) : accordé d'office. */
    static boolean autoGrant(Context c) { return pref(c, "auto_grant", true); }

    /** Appli Paramètres d'Android : jamais dans le menu (accessible seulement via le Manager, avec le code). */
    static Set<String> settingsPackages(Context c) {
        Set<String> out = packagesFor(c, new Intent(Settings.ACTION_SETTINGS));
        out.add("com.android.settings");
        return out;
    }

    /** Interdit = dans la liste fixe OU navigateur détecté sur ce téléphone. */
    static boolean isBlocked(Context c, String pkg) {
        return isForbidden(pkg) || browsers(c).contains(pkg) || replaced(c).contains(pkg);
    }

    /** Applis Google remplacées par une vraie appli Android sans Google, dès que celle-ci est installée. */
    static final String[][] REPLACEMENTS = {
            // Nos « אנשי קשר » (faits pour les touches) remplacent Google Contacts.
            {"com.google.android.contacts", "@self"},
    };

    static Set<String> replaced(Context c) {
        Set<String> out = new HashSet<>();
        for (String[] r : REPLACEMENTS) {
            if (r[1].equals("@self") || installed(c, r[1])) out.add(r[0]);
        }
        out.addAll(mediaApps(c));
        return out;
    }

    private static Set<String> mediaCache;
    private static long mediaAt;

    /**
     * Appareil photo et galerie d'origine : remplacés par nos « מצלמה » et « גלריה » (sans partage).
     * Retenus une fois pour toutes (une appli cachée n'apparaît plus dans les recherches).
     */
    static synchronized Set<String> mediaApps(Context c) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (mediaCache != null && now - mediaAt < 60_000) return mediaCache;
        Set<String> found = getSet(c, "media_replaced");
        int before = found.size();
        int flags = PackageManager.MATCH_ALL | PackageManager.MATCH_UNINSTALLED_PACKAGES
                | PackageManager.MATCH_DISABLED_COMPONENTS;
        Intent[] probes = {
                new Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE),
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY),
        };
        for (Intent i : probes) {
            try {
                for (ResolveInfo r : c.getPackageManager().queryIntentActivities(i, flags)) {
                    if (r.activityInfo == null) continue;
                    String p = r.activityInfo.packageName;
                    if (p.equals(c.getPackageName())) continue;
                    if (r.activityInfo.applicationInfo != null
                            && (r.activityInfo.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0) {
                        continue;                       // seulement les applis d'origine du téléphone
                    }
                    found.add(p);
                }
            } catch (RuntimeException ignored) {
            }
        }
        if (found.size() != before) putSet(c, "media_replaced", found);
        mediaCache = found;
        mediaAt = now;
        return found;
    }

    /** Autorise les applis (non interdites) installées depuis peu — ex. Waze posé par le PC. */
    static String allowRecentlyInstalled(Context c, long withinMs) {
        long since = System.currentTimeMillis() - withinMs;
        android.content.pm.PackageManager pm = c.getPackageManager();
        Set<String> allow = getSet(c, "allow");
        Set<String> off = getSet(c, "user_off");
        StringBuilder added = new StringBuilder();
        for (android.content.pm.PackageInfo pi : pm.getInstalledPackages(
                android.content.pm.PackageManager.MATCH_UNINSTALLED_PACKAGES)) {
            String p = pi.packageName;
            if (p.equals(c.getPackageName()) || pi.applicationInfo == null) continue;
            if ((pi.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            // Seulement une vraie première installation (pas une mise à jour remise par le PC),
            // et jamais une appli éteinte à la main.
            if (pi.firstInstallTime < since) continue;
            if (isBlocked(c, p) || off.contains(p)) continue;
            Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(p);
            if (pm.queryIntentActivities(launcher, android.content.pm.PackageManager.MATCH_UNINSTALLED_PACKAGES
                    | android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS).isEmpty()) continue;
            if (allow.add(p)) added.append(added.length() == 0 ? "" : ",").append(p);
        }
        putSet(c, "allow", allow);
        applyVisibility(c);
        return added.toString();
    }

    /** Notifications d'une appli coupées (WhatsApp, Gmail…) : rien ne s'affiche, l'appli marche quand même. */
    static boolean notificationsMuted(Context c, String pkg) {
        return getSet(c, "muted_notifs").contains(pkg);
    }

    static void setNotificationsMuted(Context c, String pkg, boolean muted) {
        Set<String> s = getSet(c, "muted_notifs");
        if (muted ? s.add(pkg) : s.remove(pkg)) putSet(c, "muted_notifs", s);
    }

    /** Une appli installée par nous (pas une appli système) : on peut la retirer du téléphone. */
    static boolean removable(Context c, String pkg) {
        if (pkg.equals(c.getPackageName()) || alwaysVisible(c).contains(pkg)) return false;
        try {
            android.content.pm.ApplicationInfo ai = c.getPackageManager().getApplicationInfo(pkg,
                    android.content.pm.PackageManager.MATCH_UNINSTALLED_PACKAGES);
            return (ai.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Désinstalle une appli (le propriétaire de l'appareil le fait sans question). */
    static void uninstall(Context c, String pkg) {
        if (!isOwner(c) || !removable(c, pkg)) return;
        try {
            dpm(c).setApplicationHidden(admin(c), pkg, false);    // une appli cachée ne se désinstalle pas
            Intent done = new Intent("com.qin.gardien.UNINSTALLED").setPackage(c.getPackageName());
            android.app.PendingIntent sender = android.app.PendingIntent.getBroadcast(c, pkg.hashCode(), done,
                    android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT);
            c.getPackageManager().getPackageInstaller().uninstall(pkg, sender.getIntentSender());
        } catch (RuntimeException ignored) {
        }
        Set<String> allow = getSet(c, "allow");
        if (allow.remove(pkg)) putSet(c, "allow", allow);
        Set<String> d = getSet(c, "discreet");
        if (d.remove(pkg)) putSet(c, "discreet", d);
    }

    /** Applis remplacées par ce qui est intégré au téléphone (un seul calendrier, un seul carnet). */
    static final String[] BUILT_IN_REPLACED = {"org.fossify.contacts", "org.fossify.calendar"};

    /** Une seule fois : on retire du menu Fossify Contacts / Calendar (on peut les remettre dans les réglages). */
    static void migrateBuiltins(Context c) {
        // Leumi : remise à chaque passage au PC par erreur ; éteinte une fois pour toutes.
        if (isOwner(c) && !prefs(c).getBoolean("leumi_off_v1", false)) {
            try {
                setAppVisible(c, "com.leumi.leumiwallet", false);
            } catch (RuntimeException ignored) {
            }
            prefs(c).edit().putBoolean("leumi_off_v1", true).apply();
        }
        if (!isOwner(c) || prefs(c).getBoolean("builtins_v1", false)) return;
        for (String p : BUILT_IN_REPLACED) {
            try {
                if (getSet(c, "allow").contains(p) && !alwaysVisible(c).contains(p)) setAppVisible(c, p, false);
            } catch (RuntimeException ignored) {
            }
        }
        prefs(c).edit().putBoolean("builtins_v1", true).apply();
    }

    static boolean installed(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ---------------------------------------------------------------- état

    static ComponentName admin(Context c) {
        return new ComponentName(c, AdminReceiver.class);
    }

    static DevicePolicyManager dpm(Context c) {
        return (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("gardien", Context.MODE_PRIVATE);
    }

    static boolean isOwner(Context c) {
        return dpm(c).isDeviceOwnerApp(c.getPackageName());
    }

    static boolean isLocked(Context c) {
        return prefs(c).getBoolean("locked", false);
    }

    static long maintenanceUntil(Context c) {
        return prefs(c).getLong("maint_until", 0);
    }

    static boolean inMaintenance(Context c) {
        return System.currentTimeMillis() < maintenanceUntil(c);
    }

    /** Le PC peut envoyer des commandes avant le premier verrouillage, ou pendant la maintenance. */
    static boolean acceptsCommands(Context c) {
        return !isLocked(c) || inMaintenance(c);
    }

    static Set<String> getSet(Context c, String key) {
        return new HashSet<>(prefs(c).getStringSet(key, Collections.<String>emptySet()));
    }

    static void putSet(Context c, String key, Set<String> value) {
        prefs(c).edit().putStringSet(key, new HashSet<>(value)).commit();
    }

    // ------------------------------------------------- verrouillage / PIN

    /**
     * Version de test (debug, émulateur) : le débogage USB reste permis pour que
     * les tests automatiques puissent continuer à parler au téléphone.
     * La version installée sur les vrais téléphones (release) bloque tout.
     */
    static boolean keepsDebugging(String restriction) {
        return BuildConfig.DEBUG && UserManager.DISALLOW_DEBUGGING_FEATURES.equals(restriction);
    }

    static void lock(Context c) {
        if (!isOwner(c)) return;
        DevicePolicyManager d = dpm(c);
        ComponentName a = admin(c);
        prefs(c).edit().putBoolean("locked", true).putLong("maint_until", 0).putLong("play_until", 0).commit();
        cancelRelock(c);
        applyVisibility(c);
        d.setUninstallBlocked(a, c.getPackageName(), true);
        try {
            // Seul notre service d'accessibilité est permis (les autres peuvent tout lire / tout piloter).
            d.setPermittedAccessibilityServices(a, Collections.singletonList(c.getPackageName()));
        } catch (RuntimeException ignored) {
        }
        for (String r : LOCK_RESTRICTIONS) {
            if (keepsDebugging(r)) continue;
            try {
                d.addUserRestriction(a, r);
            } catch (RuntimeException ignored) {
            }
        }
    }

    /** Si la maintenance (ou l'ouverture du Play Store) a expiré sans que l'alarme ait reverrouillé : on reverrouille. */
    static void healIfExpired(Context c) {
        if (isLocked(c) && !inMaintenance(c) && !playOpen(c)
                && (maintenanceUntil(c) != 0 || playUntil(c) != 0)) lock(c);
    }

    static long maintenanceMillis(Context c) {
        long test = prefs(c).getLong("test_maint_ms", 0);
        return BuildConfig.DEBUG && test > 0 ? test : MAINTENANCE_MINUTES * 60_000L;
    }

    static long maintenanceLeft(Context c) {
        return Math.max(0, maintenanceUntil(c) - System.currentTimeMillis());
    }

    static void startMaintenance(Context c) {
        if (!isOwner(c)) return;
        if (playOpen(c)) lock(c);                 // une seule ouverture à la fois (une seule alarme)
        long until = System.currentTimeMillis() + maintenanceMillis(c);
        prefs(c).edit().putLong("maint_until", until).commit();
        DevicePolicyManager d = dpm(c);
        ComponentName a = admin(c);
        for (String r : MAINTENANCE_LIFTED) {
            try {
                d.clearUserRestriction(a, r);
            } catch (RuntimeException ignored) {
            }
        }
        try {
            d.setGlobalSetting(a, Settings.Global.ADB_ENABLED, "1");
        } catch (RuntimeException ignored) {
            // Selon la version d'Android, il faut réactiver le débogage USB à la main.
        }
        scheduleRelock(c, until);
    }

    // ---- Play Store ouvert quelques minutes, après le code : les vraies applis ChatGPT et Claude ----
    static final String PLAY = "com.android.vending", WEBVIEW = "com.google.android.webview";
    static final long PLAY_MS = 15 * 60_000L;

    /** Ce dont le Play Store a besoin pour télécharger : ouvert seulement pendant ces minutes. */
    static final Set<String> PLAY_DOMAINS = new HashSet<>(Arrays.asList(
            "play.google.com", "gvt1.com", "dl.google.com", "dl-ssl.google.com", "android.apis.google.com"));

    static long playUntil(Context c) {
        return prefs(c).getLong("play_until", 0);
    }

    /** Ouvert maintenant (pur, testable) ; une horloge reculée ne prolonge pas l'ouverture. */
    static boolean playOpen(long until, long now) {
        return now < until && until - now <= PLAY_MS;
    }

    static boolean playOpen(Context c) {
        return playOpen(playUntil(c), System.currentTimeMillis());
    }

    /**
     * Montre le Play Store et permet d'installer. Le reste demeure fermé : débogage, sources
     * inconnues, navigateurs. Une appli installée sans être autorisée est cachée aussitôt.
     */
    static void openPlay(Context c) {
        if (!isOwner(c) || !isLocked(c) || playOpen(c)) return;
        if (inMaintenance(c)) lock(c);
        long until = System.currentTimeMillis() + PLAY_MS;
        prefs(c).edit().putLong("play_until", until).commit();
        try {
            dpm(c).clearUserRestriction(admin(c), UserManager.DISALLOW_INSTALL_APPS);
        } catch (RuntimeException ignored) {
        }
        applyVisibility(c);
        scheduleRelock(c, until);
    }

    /** Une appli installée pendant l'ouverture, mais que personne n'a autorisée. */
    static boolean strayApp(Context c, String pkg) {
        return !PLAY.equals(pkg) && !appVisible(c, pkg) && launchable(c).contains(pkg);
    }

    private static PendingIntent relockIntent(Context c) {
        return PendingIntent.getBroadcast(c, 0, new Intent(c, RelockReceiver.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void scheduleRelock(Context c, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, relockIntent(c));
                return;
            }
        } catch (SecurityException ignored) {
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, relockIntent(c));
    }

    static void cancelRelock(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(relockIntent(c));
    }

    static boolean hasPin(Context c) {
        return prefs(c).contains("pin_hash");
    }

    static void setPin(Context c, String pin) {
        String s = Pin.newSalt();
        prefs(c).edit().putString("pin_salt", s).putString("pin_hash", Pin.hash(s, pin))
                .putInt("pin_fail", 0).putLong("pin_block_until", 0).commit();
    }

    static boolean checkPin(Context c, String pin) {
        return Pin.matches(prefs(c).getString("pin_salt", null), prefs(c).getString("pin_hash", null), pin);
    }

    // ------------------------------------------------------ applis

    static Set<String> packagesFor(Context c, Intent i) {
        Set<String> out = new HashSet<>();
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(i, PackageManager.MATCH_ALL)) {
            if (r.activityInfo != null) out.add(r.activityInfo.packageName);
        }
        return out;
    }

    static Set<String> launchable(Context c) {
        return packagesFor(c, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER));
    }

    static Set<String> homes(Context c) {
        return packagesFor(c, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
    }

    /** Jamais cachés : écran d'accueil, le Gardien, et l'appli Téléphone (sinon plus d'appels). */
    /** Claviers (méthodes de saisie), y compris cachés : jamais cachés, sinon on ne peut plus écrire. */
    static Set<String> keyboards(Context c) {
        Set<String> out = new HashSet<>(getSet(c, "seen_ime"));
        out.removeAll(FORBIDDEN);
        try {
            for (android.content.pm.ResolveInfo r : c.getPackageManager().queryIntentServices(
                    new Intent("android.view.InputMethod"),
                    android.content.pm.PackageManager.MATCH_UNINSTALLED_PACKAGES
                            | android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS)) {
                // Pas les applis interdites (ex. l'appli Google a une « saisie vocale »).
                if (r.serviceInfo != null && !FORBIDDEN.contains(r.serviceInfo.packageName)) {
                    out.add(r.serviceInfo.packageName);
                }
            }
        } catch (RuntimeException ignored) {
        }
        if (!out.equals(getSet(c, "seen_ime"))) putSet(c, "seen_ime", out);
        return out;
    }

    /**
     * Un clavier doit toujours être actif (celui du Qin de préférence) : sinon les touches
     * ne tapent que des chiffres. Choisit et active un clavier si celui par défaut a disparu.
     */
    static void ensureKeyboard(Context c) {
        try {
            if (isOwner(c)) {
                for (String p : keyboards(c)) dpm(c).setApplicationHidden(admin(c), p, false);
            }
            android.view.inputmethod.InputMethodManager imm =
                    c.getSystemService(android.view.inputmethod.InputMethodManager.class);
            if (imm == null) return;
            java.util.List<android.view.inputmethod.InputMethodInfo> all = imm.getInputMethodList();
            if (all.isEmpty()) return;
            String cur = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            for (android.view.inputmethod.InputMethodInfo i : all) if (i.getId().equals(cur)) return;   // déjà bon
            android.view.inputmethod.InputMethodInfo best = all.get(0);
            for (android.view.inputmethod.InputMethodInfo i : all) {
                boolean google = i.getPackageName().startsWith("com.google");
                boolean system = (i.getServiceInfo().applicationInfo.flags
                        & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0;
                if (system && !google) { best = i; break; }
            }
            String enabled = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_INPUT_METHODS);
            if (enabled == null || enabled.isEmpty()) enabled = best.getId();
            else if (!enabled.contains(best.getId())) enabled = enabled + ":" + best.getId();
            Settings.Secure.putString(c.getContentResolver(), Settings.Secure.ENABLED_INPUT_METHODS, enabled);
            Settings.Secure.putString(c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD, best.getId());
        } catch (RuntimeException ignored) {
            // pas la permission WRITE_SECURE_SETTINGS (donnée par provision.bat)
        }
    }

    static Set<String> alwaysVisible(Context c) {
        Set<String> keep = homes(c);
        keep.add(c.getPackageName());
        keep.addAll(keyboards(c));
        TelecomManager tm = c.getSystemService(TelecomManager.class);
        if (tm != null) {
            String dialer = tm.getDefaultDialerPackage();
            if (dialer != null) keep.add(dialer);
            String sys = tm.getSystemDialerPackage();
            if (sys != null) keep.add(sys);
        }
        return keep;
    }

    /** Applis capables d'ouvrir n'importe quel lien web = navigateurs. */
    static Set<String> browsers(Context c) {
        Set<String> out = packagesFor(c, new Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com/"))
                .addCategory(Intent.CATEGORY_BROWSABLE));
        out.addAll(packagesFor(c, new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/"))
                .addCategory(Intent.CATEGORY_BROWSABLE)));
        out.addAll(packagesFor(c, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)));
        // On mémorise les navigateurs vus : une fois cachés, Android ne les liste plus.
        Set<String> seen = getSet(c, "browsers_seen");
        if (seen.addAll(out)) putSet(c, "browsers_seen", seen);
        return seen;
    }

    static Set<String> defaultAllowlist(Context c) {
        Set<String> out = new HashSet<>(Arrays.asList(KNOWN_APPS));
        out.add(c.getPackageName());

        TelecomManager tm = c.getSystemService(TelecomManager.class);
        if (tm != null && tm.getDefaultDialerPackage() != null) out.add(tm.getDefaultDialerPackage());
        String sms = Telephony.Sms.getDefaultSmsPackage(c);
        if (sms != null) out.add(sms);

        String[] categories = {
                Intent.CATEGORY_APP_CONTACTS,
                Intent.CATEGORY_APP_GALLERY,
                Intent.CATEGORY_APP_MESSAGING,
                Intent.CATEGORY_APP_CALCULATOR,
        };
        for (String cat : categories) {
            out.addAll(packagesFor(c, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, cat)));
        }
        out.addAll(packagesFor(c, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)));
        out.addAll(packagesFor(c, new Intent(AlarmClock.ACTION_SHOW_ALARMS)));
        out.addAll(packagesFor(c, new Intent(Settings.ACTION_SETTINGS)));
        out.addAll(packagesFor(c, new Intent(Intent.ACTION_DIAL)));
        out.addAll(packagesFor(c, new Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)));

        // Jamais de navigateur ni d'appli interdite par défaut.
        out.removeAll(browsers(c));
        out.removeAll(FORBIDDEN);
        return out;
    }

    /** Cache tout ce qui n'est pas autorisé, montre ce qui l'est. */
    static void applyVisibility(Context c) {
        if (!isOwner(c)) return;
        DevicePolicyManager d = dpm(c);
        ComponentName a = admin(c);
        Set<String> allow = getSet(c, "allow");
        Set<String> hidden = getSet(c, "hidden");
        Set<String> keep = alwaysVisible(c);

        Set<String> blocked = new HashSet<>(browsers(c));
        blocked.addAll(FORBIDDEN);
        blocked.addAll(replaced(c));
        boolean play = playOpen(c);
        // Les interdits sortent de la liste autorisée, même s'ils y avaient été mis.
        if (allow.removeAll(blocked)) putSet(c, "allow", allow);

        Set<String> all = new HashSet<>(launchable(c));
        all.addAll(hidden);
        all.addAll(blocked);

        for (String p : all) {
            boolean show = play && PLAY.equals(p)
                    || !blocked.contains(p) && (keep.contains(p) || allow.contains(p));
            try {
                d.setApplicationHidden(a, p, !show);
                if (d.isApplicationHidden(a, p)) hidden.add(p);
                else hidden.remove(p);
            } catch (RuntimeException ignored) {
            }
        }
        putSet(c, "hidden", hidden);
        ensureKeyboard(c);
        enforceLauncher(c);
        grantSelfNotifications(c);
        enforceNetwork(c);
        enforceFilter(c);
        enforceKosherLook(c);
    }

    // ------------------------------------------------------ configuration (téléphone)

    static boolean setupDone(Context c) {
        return prefs(c).getBoolean("setup_done", false);
    }

    static void allowOne(Context c, String pkg) {
        Set<String> allow = getSet(c, "allow");
        allow.add(pkg);
        putSet(c, "allow", allow);
        applyVisibility(c);
    }

    /** Fin de l'écran de configuration : on fige la liste, on verrouille, l'écran disparaît. */
    static void finishSetup(Context c) {
        // Filtre anti-pub/mauvais sites actif par défaut sur le téléphone livré.
        prefs(c).edit().putBoolean("setup_done", true).putBoolean("launcher", true)
                .putBoolean("filter", true).commit();
        if (isOwner(c)) {
            if (hasPin(c)) lock(c);
            else applyVisibility(c);
        }
    }

    // ---------------------------------------- réglages sur le téléphone (zone protégée par le PIN)

    /** Taille des icônes de l'écran d'accueil : 0 = petit, 1 = moyen, 2 = grand (petit par défaut). */
    static int iconSize(Context c) {
        return Math.max(0, Math.min(2, prefs(c).getInt("icon_size", 0)));
    }

    /** Taille du texte de nos écrans : 0 = petit, 1 = moyen (par défaut), 2 = grand. */
    static int textSize(Context c) {
        return Math.max(0, Math.min(2, prefs(c).getInt("text_size", 1)));
    }

    static void setTextSize(Context c, int size) {
        prefs(c).edit().putInt("text_size", Math.max(0, Math.min(2, size))).commit();
    }

    static void setIconSize(Context c, int size) {
        prefs(c).edit().putInt("icon_size", Math.max(0, Math.min(2, size))).commit();
    }

    /** Affiche ou cache une appli dans le menu (et pour le système). */
    static void setAppVisible(Context c, String pkg, boolean visible) {
        if (visible && isBlocked(c, pkg)) return;    // une appli interdite ne s'affiche jamais
        Set<String> allow = getSet(c, "allow");
        Set<String> off = getSet(c, "user_off");      // « כבוי » choisi à la main : ne revient jamais tout seul
        if (visible ? off.remove(pkg) : off.add(pkg)) putSet(c, "user_off", off);
        if (visible) {
            allow.add(pkg);
        } else {
            allow.remove(pkg);
            Set<String> d = getSet(c, "discreet");   // cacher = plus discrète non plus
            if (d.remove(pkg)) putSet(c, "discreet", d);
        }
        putSet(c, "allow", allow);
        applyVisibility(c);
    }

    /** Rend une appli discrète : installée et active (reçoit ses messages), mais absente du menu. */
    static void setAppDiscreet(Context c, String pkg, boolean discreet) {
        if (discreet && isBlocked(c, pkg)) return;
        Set<String> set = getSet(c, "discreet");
        if (discreet) {
            set.add(pkg);
            Set<String> allow = getSet(c, "allow");   // une discrète reste autorisée
            allow.add(pkg);
            putSet(c, "allow", allow);
        } else {
            set.remove(pkg);
        }
        putSet(c, "discreet", set);
        enforceLauncher(c);
        applyVisibility(c);
    }

    static boolean appVisible(Context c, String pkg) {
        return alwaysVisible(c).contains(pkg) || getSet(c, "allow").contains(pkg);
    }

    static boolean appDiscreet(Context c, String pkg) {
        return getSet(c, "discreet").contains(pkg);
    }

    /** Applis que l'utilisateur peut afficher / cacher depuis les réglages avancés. */
    static java.util.List<String> manageablePackages(Context c) {
        TreeSet<String> all = new TreeSet<>(launchable(c));
        all.addAll(getSet(c, "allow"));
        all.addAll(getSet(c, "hidden"));
        all.remove(c.getPackageName());
        // Les interdits (Chrome, Play, YouTube, Drive…) ne sont même pas proposés.
        all.removeAll(FORBIDDEN);
        all.removeAll(browsers(c));
        all.removeAll(replaced(c));
        all.removeAll(settingsPackages(c));
        return new java.util.ArrayList<>(all);
    }

    // ---------------------------------------- apparence cachère (chaque point réglable dans le Manager)

    /** Texte du badge / écran verrouillé : vide par défaut (rien ne s'affiche tant qu'on n'écrit rien). */
    static final String DEFAULT_KOSHER_TEXT = "";

    static boolean pref(Context c, String key, boolean def) {
        return prefs(c).getBoolean(key, def);
    }

    static void setPref(Context c, String key, boolean value) {
        prefs(c).edit().putBoolean(key, value).commit();
        if ("locked_mode".equals(key)) LockQuiet.apply(c, value);   // tactile bloqué = notifications cachées
        enforceKosherLook(c);
        enforceQsTiles(c);
        ContentGuardService.refreshTouchLock();
    }

    /** 1. Volet du haut (raccourcis Wi-Fi, Bluetooth…) bloqué. */
    /**
     * Volet Android du haut fermé (par défaut) : il montrait l'engrenage des Paramètres, « ניהול »,
     * le crayon… À la place, notre volet à nous (flèche haut / glisser sur l'accueil).
     */
    static boolean shadeBlocked(Context c) { return lockedMode(c) || pref(c, "shade_block4", false); }
    /** 2. Case « Notifications » dans le menu. */
    static boolean notifInMenu(Context c) { return pref(c, "notif_menu", false); }
    /** 3. Message sur l'écran de verrouillage. */
    static boolean lockMessageOn(Context c) { return pref(c, "lock_msg", true); }
    /** Étiquettes des touches en bas de l'accueil (Contacts / Menu). */
    static boolean softLabels(Context c) { return pref(c, "soft_labels", true); }
    /** 4. Badge cachère sous l'horloge. */
    static boolean badgeOn(Context c) { return pref(c, "badge", true); }

    static String kosherText(Context c) {
        return cleanKosherText(prefs(c).getString("kosher_text", DEFAULT_KOSHER_TEXT));
    }

    /** Texte vide ou absent => texte par défaut ; sinon le texte sans espaces autour (pur, testable). */
    static String cleanKosherText(String t) {
        if (t == null || t.trim().isEmpty()) return DEFAULT_KOSHER_TEXT;
        return t.trim();
    }

    static void setKosherText(Context c, String t) {
        prefs(c).edit().putString("kosher_text", t == null ? "" : t.trim()).commit();
        enforceKosherLook(c);
    }

    /** 6. Écran toujours vertical, sans rotation automatique (réglable). */
    static boolean portraitLock(Context c) { return pref(c, "portrait_lock", true); }
    /** Icônes réseau (barres de signal, Wi-Fi, VPN) cachées dans la barre du haut. */
    static boolean hideNetIcons(Context c) { return pref(c, "hide_net_icons", true); }

    /** Emplacements d'icônes cachés (heure et batterie restent). */
    // Le réseau du téléphone (barres de la carte SIM) reste visible ; le Wi-Fi et le VPN non.
    // « zen » = l'icône « Ne pas déranger » (utilisé pour cacher les notifications quand le tactile est bloqué)
    static final String HIDDEN_ICONS = "rotate,headset,wifi,vpn,airplane,ethernet,data_saver,hotspot,zen";
    static final String DEFAULT_ICONS = "rotate,headset,zen";

    static String iconBlacklist(boolean hide) {
        return hide ? HIDDEN_ICONS : DEFAULT_ICONS;
    }

    /** Volet du haut : seulement la lampe, le Bluetooth et « מתקדם » (code puis Wi-Fi). */
    static String qsTiles(Context c) {
        if (advancedHidden(c)) return "flashlight,bt";            // mode caché : aucune trace de מתקדם
        return "flashlight,bt,custom(" + c.getPackageName() + "/" + AdvancedTileService.class.getName() + ")";
    }

    // ---- Codes secrets tapés dans le téléphone ----

    /**
     * « Mode verrouillé » (un seul code, *#code#, pour tout) : écran tactile bloqué, מתקדם invisible
     * partout et volet du haut fermé. Le même code remet tout : tactile, מתקדם et volet.
     */
    static boolean lockedMode(Context c) { return pref(c, "locked_mode", false); }

    /** מתקדם n'est jamais dans le menu (sauf si on le demande) : on l'ouvre avec *#code# dans le téléphone. */
    static boolean advancedHidden(Context c) { return !pref(c, "adv_in_menu", false); }

    /** Code (dans le téléphone, *#code#) qui bloque / débloque le tactile et le volet. */
    static String touchCode(Context c) {
        String s = prefs(c).getString("touch_code", "2994");
        return s == null || s.isEmpty() ? "2994" : s;
    }

    static void setTouchCode(Context c, String code) {
        prefs(c).edit().putString("touch_code", code).apply();
    }

    static boolean touchLocked(Context c) { return lockedMode(c); }

    static final int SECRET_NONE = 0, SECRET_ADVANCED = 1, SECRET_TOUCH = 2;

    /** « *#3420# » → מתקדם ; « *#3420*# » → écran tactile ; sinon rien (pur, testable). */
    static int secretKind(String typed) {
        if (typed == null) return SECRET_NONE;
        if (typed.matches("\\*#[0-9]{4,12}#")) return SECRET_ADVANCED;
        if (typed.matches("\\*#[0-9]{4,12}\\*#")) return SECRET_TOUCH;
        return SECRET_NONE;
    }

    static String secretDigits(String typed) {
        return typed == null ? "" : typed.replaceAll("[^0-9]", "");
    }

    /** Surveille les boutons du volet : si quelqu'un rajoute le Wi-Fi, on le retire aussitôt. */
    static android.database.ContentObserver watchQsTiles(Context c) {
        final Context app = c.getApplicationContext();
        android.database.ContentObserver o = new android.database.ContentObserver(
                new android.os.Handler(android.os.Looper.getMainLooper())) {
            @Override
            public void onChange(boolean selfChange) {
                new Thread(() -> enforceQsTiles(app), "qs-tiles").start();
            }
        };
        try {
            app.getContentResolver().registerContentObserver(
                    Settings.Secure.getUriFor("sysui_qs_tiles"), false, o);
        } catch (RuntimeException ignored) {
        }
        return o;
    }

    /** Remet les boutons du volet (si quelqu'un a rajouté le Wi-Fi avec le crayon, il repart). */
    static void enforceQsTiles(Context c) {
        if (!setupDone(c) || c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                != android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        try {
            String want = qsTiles(c);
            String cur = Settings.Secure.getString(c.getContentResolver(), "sysui_qs_tiles");
            if (!want.equals(cur)) Settings.Secure.putString(c.getContentResolver(), "sysui_qs_tiles", want);
        } catch (RuntimeException ignored) {
        }
    }

    // ---- Paramètres Android : seulement après le code (10 minutes) ----
    static final long SETTINGS_WINDOW_MS = 10 * 60_000L;

    static void authorizeSettings(Context c) {
        prefs(c).edit().putLong("settings_ok_until", System.currentTimeMillis() + SETTINGS_WINDOW_MS).apply();
    }

    static boolean settingsAuthorized(Context c) {
        // Seulement après le code (la fenêtre « maintenance PC » n'ouvre plus les Paramètres).
        return !setupDone(c) || System.currentTimeMillis() < prefs(c).getLong("settings_ok_until", 0);
    }

    /** Pages des Paramètres permises sans code (ouvertes par le volet ou par une appli). */
    static boolean settingsScreenAllowedWithoutPin(String className) {
        if (className == null) return false;
        String n = className.toLowerCase(java.util.Locale.ROOT);
        // Seulement le Bluetooth (appui long sur la tuile). Plus les réglages de notifications
        // (bouton « ניהול » sous une notification) : ils menaient à toutes les applis.
        return n.contains("bluetooth");
    }

    static void enforceStatusIcons(Context c) {
        if (c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                != android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        if (setupDone(c)) {
            // La configuration du téléphone est terminée pour de bon.
            try {
                Settings.Secure.putInt(c.getContentResolver(), "user_setup_complete", 1);
                Settings.Global.putInt(c.getContentResolver(), Settings.Global.DEVICE_PROVISIONED, 1);
            } catch (RuntimeException ignored) {
            }
        }
        try {
            String want = iconBlacklist(setupDone(c) && hideNetIcons(c));
            String cur = Settings.Secure.getString(c.getContentResolver(), "icon_blacklist");
            if (!want.equals(cur)) Settings.Secure.putString(c.getContentResolver(), "icon_blacklist", want);
        } catch (RuntimeException ignored) {
        }
    }

    /** Coupe la rotation automatique et remet l'écran droit (si le droit WRITE_SETTINGS a été donné par le PC). */
    static void enforceRotation(Context c) {
        if (!portraitLock(c)) return;
        try {
            if (!Settings.System.canWrite(c)) return;
            android.content.ContentResolver r = c.getContentResolver();
            if (Settings.System.getInt(r, Settings.System.ACCELEROMETER_ROTATION, 1) != 0) {
                Settings.System.putInt(r, Settings.System.ACCELEROMETER_ROTATION, 0);
            }
            if (Settings.System.getInt(r, Settings.System.USER_ROTATION, 0) != 0) {
                Settings.System.putInt(r, Settings.System.USER_ROTATION, 0);
            }
        } catch (RuntimeException ignored) {
        }
    }

    /** Applique le volet bloqué (une fois la configuration finie) et le message d'écran verrouillé. */
    static void enforceKosherLook(Context c) {
        enforceRotation(c);
        if (isOwner(c)) {
            try {
                dpm(c).setPermissionPolicy(admin(c), autoGrant(c) && setupDone(c)
                        ? DevicePolicyManager.PERMISSION_POLICY_AUTO_GRANT
                        : DevicePolicyManager.PERMISSION_POLICY_PROMPT);
            } catch (RuntimeException ignored) {
            }
        }
        enforceStatusIcons(c);
        enforceQsTiles(c);
        if (!isOwner(c)) return;
        DevicePolicyManager d = dpm(c);
        ComponentName a = admin(c);
        try {
            d.setStatusBarDisabled(a, setupDone(c) && (shadeBlocked(c) || touchLocked(c)));
        } catch (RuntimeException ignored) {
        }
        LockQuiet.apply(c, setupDone(c) && touchLocked(c));
        try {
            String msg = kosherText(c);
            d.setDeviceOwnerLockScreenInfo(a, lockMessageOn(c) && !msg.isEmpty() ? msg : null);
        } catch (RuntimeException ignored) {
        }
        // Sans écran verrouillé : plus de « appartient à votre organisation », on arrive direct sur l'accueil.
        try {
            d.setKeyguardDisabled(a, setupDone(c) && noKeyguard(c));
        } catch (RuntimeException ignored) {
        }
    }

    static boolean noKeyguard(Context c) {
        return pref(c, "no_keyguard", true);
    }

    // ------------------------------------------------------ Wi-Fi et données mobiles

    static boolean wifiAllowed(Context c) {
        return prefs(c).getBoolean("wifi", true);
    }

    static boolean dataAllowed(Context c) {
        return prefs(c).getBoolean("data", true);
    }

    /** Mémorise le choix sans l'appliquer (le réseau doit rester actif pendant l'installation). */
    static void storeNetwork(Context c, boolean wifi, boolean data) {
        prefs(c).edit().putBoolean("wifi", wifi).putBoolean("data", data).commit();
    }

    static void setNetwork(Context c, boolean wifi, boolean data) {
        storeNetwork(c, wifi, data);
        enforceNetwork(c);
    }

    /**
     * Applique le choix Wi-Fi / données. Comme propriétaire de l'appareil on empêche
     * l'utilisateur de rallumer ce qui est coupé ; la coupure réelle de la radio dépend
     * du téléphone, donc chaque appel est protégé et le filtre reste le vrai garde-fou.
     */
    static void enforceNetwork(Context c) {
        if (!isOwner(c)) return;
        DevicePolicyManager d = dpm(c);
        ComponentName a = admin(c);
        boolean wifi = wifiAllowed(c);
        boolean data = dataAllowed(c);

        setRestriction(d, a, UserManager.DISALLOW_CONFIG_WIFI, !wifi);
        setRestriction(d, a, "no_add_wifi_config", !wifi);          // DISALLOW_ADD_WIFI_CONFIG (API 33)
        setRestriction(d, a, UserManager.DISALLOW_CONFIG_TETHERING, !wifi || !data);
        setRestriction(d, a, UserManager.DISALLOW_CONFIG_MOBILE_NETWORKS, !data);
        setRestriction(d, a, UserManager.DISALLOW_DATA_ROAMING, !data);

        if (!wifi) {
            try {
                WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                if (wm != null && wm.isWifiEnabled()) wm.setWifiEnabled(false);
            } catch (RuntimeException ignored) {
            }
        }
    }

    private static void setRestriction(DevicePolicyManager d, ComponentName a, String key, boolean on) {
        try {
            if (on) d.addUserRestriction(a, key);
            else d.clearUserRestriction(a, key);
        } catch (RuntimeException ignored) {
        }
    }

    // ------------------------------------------------------ inspection d'écran (couche 2)

    static boolean contentGuardEnabled(Context c) {
        return prefs(c).getBoolean("content_guard", true);
    }

    /** Mots interdits = liste livrée (assets/content_block.txt) + ajouts enregistrés. */
    static Set<String> contentWords(Context c) {
        Set<String> out = new HashSet<>();
        for (String w : getSet(c, "words")) {
            w = w.trim().toLowerCase(java.util.Locale.ROOT);
            if (!w.isEmpty()) out.add(w);
        }
        try (java.io.BufferedReader r = new java.io.BufferedReader(
                new java.io.InputStreamReader(c.getAssets().open("content_block.txt")))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim().toLowerCase(java.util.Locale.ROOT);
                if (!line.isEmpty() && !line.startsWith("#")) out.add(line);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static void addWords(Context c, java.util.Collection<String> newWords) {
        Set<String> w = getSet(c, "words");
        for (String x : newWords) {
            x = x.trim().toLowerCase(java.util.Locale.ROOT);
            if (!x.isEmpty()) w.add(x);
        }
        putSet(c, "words", w);
    }

    // ------------------------------------------------------ filtre réseau (couche 1)

    /** Filtre pub/sites : toujours actif une fois la configuration finie, impossible à couper. */
    static boolean filterEnabled(Context c) {
        return setupDone(c) || prefs(c).getBoolean("filter", false);
    }

    /** Internet fermé par défaut : seuls les domaines nécessaires aux applis autorisées répondent. */
    static boolean filterWhitelist(Context c) {
        return true;   // toujours fermé : non modifiable
    }

    /**
     * Domaines toujours ouverts en mode fermé : ce dont ont besoin les applis du
     * téléphone cachère (WhatsApp, Gmail et ses notifications, Waze, cartes
     * hors-ligne, installation d'applis F-Droid, textes du Loua'h, heure).
     * Tout le reste (Wikipedia, YouTube, sites…) est bloqué instantanément.
     */
    static final Set<String> KOSHER_DOMAINS = new HashSet<>(Arrays.asList(
            "whatsapp.net", "whatsapp.com",
            "gmail.com", "mail.google.com", "inbox.google.com", "accounts.google.com",
            "android.clients.google.com", "mtalk.google.com",
            "clients1.google.com", "clients2.google.com", "clients3.google.com",
            "clients4.google.com", "clients6.google.com",
            "googleapis.com", "gstatic.com", "googleusercontent.com", "ggpht.com",
            "waze.com", "waze.co.il", "crashlytics.com", "maps.google.com",   // Waze (pubs bloquées plus bas)
            "organicmaps.app", "omaps.app",
            "f-droid.org",
            "clalit.co.il", "clalit.org.il",                                      // כללית
            "leumi.co.il", "bankleumi.co.il",                                      // בנק לאומי
            "max.co.il", "leumi-card.co.il",                                       // max
            "moovitapp.com", "moovit.com", "moovit.co.il",                       // Moovit (horaires de bus)
            "kavim-t.co.il", "kavim-t.com", "kavim.co.il",                        // Kavim (bus) : kavim-t.co.il renvoie vers kavim-t.com
            "chatgpt.com", "openai.com", "oaistatic.com", "oaiusercontent.com",   // ChatGPT (appli)
            "claude.ai", "claude.com", "anthropic.com",                            // « Claude » (ClaudeActivity)
            "hcaptcha.com",                                                        // vérification « humain » à la connexion de Claude
            "challenges.cloudflare.com", "cdn.auth0.com",
            "duokanbox.com", "mi.com", "xiaomi.com", "xiaomi.net", "miui.com",     // Mi télécommande (codes des appareils)
            "mi-img.com",
            "time.android.com", "ntp.org", "connectivitycheck.android.com"
    ));

    /** Toujours bloqués, même sous un domaine autorisé : les pubs (Waze, Google). */
    static final Set<String> AD_DOMAINS = new HashSet<>(Arrays.asList(
            "ads-resources.waze.com", "ads-resources-legacy.waze.com", "adsassets.waze.com",
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "pagead2.googlesyndication.com", "adservice.google.com", "admob.com",
            // pubs et statistiques de Xiaomi (Mi télécommande)
            "ad.xiaomi.com", "ad.mi.com", "ad.intl.xiaomi.com", "mistat.xiaomi.com", "mistat.intl.xiaomi.com",
            "tracking.miui.com", "tracking.intl.miui.com", "sdkconfig.ad.xiaomi.com", "sdkconfig.ad.intl.xiaomi.com"
    ));

    /**
     * Jamais ouvrables à la main, même avec le code : recherche, vidéo, réseaux sociaux,
     * rencontres, jeux d'argent, navigateurs et contournement du filtre.
     * (Les sous-domaines utiles de KOSHER_DOMAINS, comme mail.google.com, restent ouverts.)
     */
    static final Set<String> NEVER_DOMAINS = new HashSet<>(Arrays.asList(
            "google.com", "google.co.il", "bing.com", "yahoo.com", "duckduckgo.com", "yandex.com", "yandex.ru",
            "baidu.com", "ecosia.org", "brave.com", "startpage.com", "qwant.com", "ask.com",
            "youtube.com", "youtu.be", "youtube-nocookie.com", "googlevideo.com", "ytimg.com",
            "netflix.com", "nflxvideo.net", "twitch.tv", "vimeo.com", "dailymotion.com", "rumble.com",
            "primevideo.com", "disneyplus.com", "hulu.com", "9gag.com", "imgur.com", "giphy.com", "tenor.com",
            "facebook.com", "facebook.net", "fbcdn.net", "fb.com", "messenger.com",
            "instagram.com", "cdninstagram.com", "threads.net", "threads.com",
            "tiktok.com", "tiktokcdn.com", "tiktokv.com", "musical.ly", "snapchat.com", "sc-cdn.net",
            "twitter.com", "x.com", "twimg.com", "t.co", "reddit.com", "redd.it", "redditmedia.com",
            "pinterest.com", "pinimg.com", "tumblr.com", "discord.com", "discordapp.com", "discord.gg",
            "telegram.org", "t.me", "telegram.me", "vk.com", "ok.ru", "4chan.org", "quora.com",
            "tinder.com", "gotinder.com", "bumble.com", "badoo.com", "okcupid.com", "grindr.com",
            "bet365.com", "888.com", "pokerstars.com", "winner.co.il", "stake.com",
            "mozilla.org", "firefox.com", "opera.com", "vivaldi.com", "torproject.org", "archive.org",
            "dns.google", "cloudflare-dns.com", "one.one.one.one", "quad9.net", "nextdns.io", "adguard-dns.com",
            "nordvpn.com", "expressvpn.com", "protonvpn.com", "surfshark.com", "psiphon.ca", "hide.me",
            "croxyproxy.com", "translate.goog"
    ));

    /** Site grave : le code ne suffit pas pour l'ouvrir (pur, testable). */
    static boolean neverOpen(String domain, Set<String> blocked, Set<String> words) {
        if (domain == null) return true;
        String d = domain.trim().toLowerCase(java.util.Locale.ROOT);
        if (FilterVpnService.matches(d, KOSHER_DOMAINS) && !FilterVpnService.matches(d, AD_DOMAINS)) return false;
        if (FilterVpnService.matches(d, NEVER_DOMAINS) || FilterVpnService.matches(d, AD_DOMAINS)
                || FilterVpnService.matches(d, blocked)) return true;
        // Noms avec des lettres non latines (« xn-- ») : on ne peut pas les vérifier.
        if (d.startsWith("xn--") || d.contains(".xn--")) return true;
        Set<String> parts = new HashSet<>(Arrays.asList(d.split("[^a-z]+")));
        for (String w : words) {
            // Mot court : seulement s'il est seul. Mot long : même collé à d'autres lettres.
            if (parts.contains(w)) return true;
            if (w.length() >= 5 && d.contains(w)) return true;
        }
        return false;
    }

    static boolean neverOpen(Context c, String domain) {
        return neverOpen(domain, filterBlocklist(c), contentWords(c));
    }

    /** Sites ouverts à la main (derrière le code). */
    static Set<String> userDomains(Context c) {
        return getSet(c, "domains");
    }

    /** Applis capables de composer un numéro (Téléphone d'origine, le nôtre…). */
    static Set<String> dialerPackages(Context c) {
        return packagesFor(c, new Intent(Intent.ACTION_DIAL));
    }

    /** « לוח עברי » (calendrier hébreu intégré, sans pub) dans le menu. */
    static boolean luachInMenu(Context c) { return pref(c, "luach_menu", true); }

    /** « סידור » (עדות המזרח) et « תהילים » dans le menu. */
    static boolean seferInMenu(Context c) { return pref(c, "sefer_menu", true); }

    /** « Claude » (une page limitée à claude.ai) dans le menu ; sinon, dans מתקדם, derrière le code. */
    static boolean claudeInMenu(Context c) {
        return pref(c, "claude_menu", false) && !usable(c, PlayStoreActivity.CLAUDE);
    }

    /** Appli installée, autorisée et qu'on peut ouvrir. */
    static boolean usable(Context c, String pkg) {
        return c.getPackageManager().getLaunchIntentForPackage(pkg) != null;
    }

    /** Temps laissé, après avoir ouvert Claude, pour revenir par le lien de connexion reçu par e-mail. */
    static final long CLAUDE_LINK_MS = 30 * 60 * 1000L;

    static void claudeSeen(Context c) {
        prefs(c).edit().putLong("claude_seen", System.currentTimeMillis()).apply();
    }

    /** Un lien claude.ai s'ouvre sans le code : Claude est dans le menu, ou vient d'être ouvert avec le code. */
    static boolean claudeLinkAllowed(Context c) {
        return claudeInMenu(c)
                || recent(prefs(c).getLong("claude_seen", 0), System.currentTimeMillis(), CLAUDE_LINK_MS);
    }

    static boolean recent(long then, long now, long within) {
        return then > 0 && now >= then && now - then < within;
    }

    static final String[] PHONE_PERMISSIONS = {
            "android.permission.CALL_PHONE", "android.permission.READ_CALL_LOG",
            "android.permission.WRITE_CALL_LOG", "android.permission.READ_CONTACTS",
            "android.permission.WRITE_CONTACTS", "android.permission.READ_PHONE_STATE",
            "android.permission.READ_EXTERNAL_STORAGE", "android.permission.READ_MEDIA_IMAGES",
            "android.permission.RECORD_AUDIO",
            "android.permission.CAMERA",
    };

    /** Le propriétaire de l'appareil donne à notre « טלפון » les droits d'appeler et de lire le journal. */
    static void grantPhonePermissions(Context c) {
        if (!isOwner(c)) return;
        for (String p : PHONE_PERMISSIONS) {
            try {
                if (c.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED) continue;
                dpm(c).setPermissionGrantState(admin(c), c.getPackageName(), p,
                        DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED);
            } catch (RuntimeException ignored) {
            }
        }
    }

    /** Applis à qui on ouvre Internet entièrement (hors filtre) — choisi derrière le code. */
    static Set<String> openInternetApps(Context c) {
        // Plus d'exception : toutes les applis passent TOUJOURS par le filtre.
        return new HashSet<>();
    }

    static void setOpenInternet(Context c, String pkg, boolean open) {
        if (open && isBlocked(c, pkg)) return;
        Set<String> s = getSet(c, "open_apps");
        if (open) s.add(pkg); else s.remove(pkg);
        putSet(c, "open_apps", s);
        reloadFilter(c);
    }

    /** Autorise un domaine (et ses sous-domaines) dans le filtre. */
    static void allowDomain(Context c, String domain) {
        String d = domain == null ? "" : domain.trim().toLowerCase(java.util.Locale.ROOT);
        if (d.startsWith("www.")) d = d.substring(4);
        if (d.isEmpty() || !d.contains(".")) return;
        if (neverOpen(c, d)) return;             // site grave : jamais, même avec le code
        Set<String> s = getSet(c, "domains");
        s.add(d);
        putSet(c, "domains", s);
        reloadFilter(c);
    }

    /** Demande au filtre de relire ses règles tout de suite. */
    static void reloadFilter(Context c) {
        try {
            c.startService(new Intent(c, FilterVpnService.class).setAction(FilterVpnService.ACTION_RELOAD));
        } catch (RuntimeException ignored) {
        }
    }

    /** Domaines bloqués = liste livrée (assets/filter_block.txt) + ajouts enregistrés. */
    static Set<String> filterBlocklist(Context c) {
        Set<String> out = new HashSet<>(getSet(c, "block"));
        try (java.io.BufferedReader r = new java.io.BufferedReader(
                new java.io.InputStreamReader(c.getAssets().open("filter_block.txt")))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim().toLowerCase(java.util.Locale.ROOT);
                if (!line.isEmpty() && !line.startsWith("#")) out.add(line);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static void setFilter(Context c, boolean enabled, boolean whitelist) {
        prefs(c).edit().putBoolean("filter", enabled).putBoolean("filter_whitelist", whitelist).commit();
        enforceFilter(c);
        reloadFilter(c);
    }

    /** Démarre ou arrête le filtre en « always-on » (sans action de l'utilisateur, via le propriétaire). */
    static void enforceFilter(Context c) {
        if (!isOwner(c)) return;
        try {
            if (filterEnabled(c)) {
                // lockdown=false : on ne route QUE le DNS ; le reste du trafic doit passer hors VPN.
                dpm(c).setAlwaysOnVpnPackage(admin(c), c.getPackageName(), false);
                // Un « DNS privé » choisi à la main passerait à côté du filtre : on le remet en automatique,
                // et on interdit de le changer.
                try {
                    if (Build.VERSION.SDK_INT >= 29) dpm(c).setGlobalPrivateDnsModeOpportunistic(admin(c));
                    dpm(c).addUserRestriction(admin(c), android.os.UserManager.DISALLOW_CONFIG_PRIVATE_DNS);
                } catch (Exception ignored) {
                }
            } else {
                dpm(c).setAlwaysOnVpnPackage(admin(c), null, false);
            }
        } catch (Exception ignored) {
            // Selon le téléphone, l'always-on VPN peut ne pas être réglable ; on n'échoue pas pour autant.
        }
    }

    /** Android 13+ : le Gardien doit détenir POST_NOTIFICATIONS pour poster les notifs neutres. */
    static void grantSelfNotifications(Context c) {
        if (Build.VERSION.SDK_INT < 33) return;
        try {
            dpm(c).setPermissionGrantState(admin(c), c.getPackageName(),
                    "android.permission.POST_NOTIFICATIONS",
                    DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED);
        } catch (RuntimeException ignored) {
        }
    }

    // ------------------------------------------------------ discrétion

    static boolean launcherOn(Context c) {
        return !getSet(c, "discreet").isEmpty() || prefs(c).getBoolean("launcher", false);
    }

    /** Active ou non l'écran d'accueil du Gardien (nécessaire pour cacher des icônes). */
    static void enforceLauncher(Context c) {
        if (!isOwner(c)) return;
        boolean on = launcherOn(c);
        ComponentName launcher = new ComponentName(c, Launcher.class);
        c.getPackageManager().setComponentEnabledSetting(launcher,
                on ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                   : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP);
        DevicePolicyManager d = dpm(c);
        ComponentName a = admin(c);
        if (on) {
            IntentFilter home = new IntentFilter(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            home.addCategory(Intent.CATEGORY_DEFAULT);
            try {
                d.addPersistentPreferredActivity(a, home, launcher);
            } catch (RuntimeException ignored) {
            }
        } else {
            try {
                d.clearPackagePersistentPreferredActivities(a, c.getPackageName());
            } catch (RuntimeException ignored) {
            }
        }
    }

    /** État complet pour l'appli PC, en JSON encodé en base64. */
    static String statusBase64(Context c) {
        JSONObject o = new JSONObject();
        try {
            boolean owner = isOwner(c);
            o.put("owner", owner);
            o.put("locked", isLocked(c));
            o.put("pin", hasPin(c));
            o.put("maintenance", inMaintenance(c));
            o.put("maint_until", maintenanceUntil(c));
            o.put("maint_left_ms", maintenanceLeft(c));
            o.put("debug", BuildConfig.DEBUG);
            o.put("launcher", launcherOn(c));
            o.put("setup_done", setupDone(c));
            o.put("wifi", wifiAllowed(c));
            o.put("data", dataAllowed(c));
            o.put("filter", filterEnabled(c));
            o.put("filter_whitelist", filterWhitelist(c));
            PackageManager pm = c.getPackageManager();
            try {
                o.put("version", pm.getPackageInfo(c.getPackageName(), 0).versionName);
            } catch (PackageManager.NameNotFoundException ignored) {
            }

            Set<String> allow = getSet(c, "allow");
            Set<String> discreet = getSet(c, "discreet");
            Set<String> browsers = browsers(c);
            Set<String> keep = alwaysVisible(c);
            Set<String> all = new TreeSet<>(launchable(c));
            all.addAll(getSet(c, "hidden"));
            all.addAll(allow);
            all.addAll(browsers);

            JSONArray arr = new JSONArray();
            for (String p : all) {
                ApplicationInfo ai;
                try {
                    ai = pm.getApplicationInfo(p, PackageManager.MATCH_UNINSTALLED_PACKAGES);
                } catch (PackageManager.NameNotFoundException e) {
                    continue;
                }
                boolean hidden = false;
                if (owner) {
                    try {
                        hidden = dpm(c).isApplicationHidden(admin(c), p);
                    } catch (RuntimeException ignored) {
                    }
                }
                JSONObject x = new JSONObject();
                x.put("pkg", p);
                x.put("label", String.valueOf(pm.getApplicationLabel(ai)));
                x.put("allowed", allow.contains(p) || keep.contains(p));
                x.put("visible", !hidden);
                x.put("browser", browsers.contains(p));
                x.put("system", (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0);
                x.put("protected", keep.contains(p));
                x.put("discreet", discreet.contains(p));
                arr.put(x);
            }
            o.put("apps", arr);
        } catch (Exception e) {
            try {
                o.put("error", String.valueOf(e));
            } catch (Exception ignored) {
            }
        }
        return Base64.encodeToString(o.toString().getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }
}
