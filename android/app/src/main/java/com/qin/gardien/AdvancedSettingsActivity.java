package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Set;

/**
 * « הגדרות כשר » (derrière le code), présentées comme les Paramètres d'Android :
 * une page d'accueil avec les grandes rubriques, puis une page par rubrique.
 * Grandes lignes, icônes en couleur, interrupteurs ; tout se fait avec les flèches et OK.
 */
public class AdvancedSettingsActivity extends KeyActivity {

    static final String EXTRA_PAGE = "page";
    static final String PAGE_MAIN = "main", PAGE_LOOK = "look", PAGE_APPS = "apps", PAGE_NET = "net",
            PAGE_PHONE = "phone", PAGE_SYSTEM = "system";
    private static final int REQ_MENU_PHOTO = 11, REQ_HOME_PHOTO = 12;

    private String page;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        page = getIntent().getStringExtra(EXTRA_PAGE);
        if (page == null) page = PAGE_MAIN;
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
    }

    private void build() {
        switch (page) {
            case PAGE_LOOK: look(); break;
            case PAGE_APPS: apps(); break;
            case PAGE_NET: net(); break;
            case PAGE_PHONE: phone(); break;
            case PAGE_SYSTEM: system(); break;
            default: main();
        }
    }

    private void open(String p) {
        startActivity(new Intent(this, AdvancedSettingsActivity.class).putExtra(EXTRA_PAGE, p));
    }

    // ------------------------------------------------------------ accueil des réglages

    private void main() {
        LinearLayout col = Ui.page(this, getString(R.string.vault_settings),
                getString(R.string.set_version, BuildConfig.VERSION_CODE));
        Ui.Row first = Ui.row(col, R.drawable.ic_palette, Ui.PURPLE, getString(R.string.set_look),
                getString(R.string.set_look_sub)).chevron().onClick(v -> open(PAGE_LOOK));
        Ui.row(col, R.drawable.ic_apps, Ui.BLUE, getString(R.string.set_apps),
                getString(R.string.set_apps_sub)).chevron().onClick(v -> open(PAGE_APPS));
        Ui.row(col, R.drawable.ic_shield, Ui.GREEN, getString(R.string.set_net),
                getString(R.string.set_net_sub)).chevron().onClick(v -> open(PAGE_NET));
        Ui.row(col, R.drawable.ic_call, Ui.TEAL, getString(R.string.set_phone),
                getString(R.string.set_phone_sub)).chevron().onClick(v -> open(PAGE_PHONE));
        Ui.row(col, R.drawable.ic_smartphone, Ui.ORANGE, getString(R.string.set_system),
                getString(R.string.set_system_sub)).chevron().onClick(v -> open(PAGE_SYSTEM));
        Ui.row(col, R.drawable.ic_settings, Ui.GREY, getString(R.string.adv_phone_settings), null)
                .chevron().onClick(v -> androidSettings(android.provider.Settings.ACTION_SETTINGS));
        // Le code a déjà été tapé pour entrer ici : on ouvre les 10 minutes sans le redemander.
        Ui.row(col, R.drawable.ic_build, Ui.RED, getString(R.string.adv_open_maintenance),
                getString(R.string.set_maint_sub)).onClick(v -> {
                    if (Policy.isLocked(this) && !Policy.inMaintenance(this)) Policy.startMaintenance(this);
                    startActivity(new Intent(this, MainActivity.class));
                });
        first.view.requestFocus();
    }

    private void androidSettings(String action) {
        Policy.authorizeSettings(this);
        try {
            startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException ignored) {
            }
        }
    }

    // ------------------------------------------------------------ apparence et menu

    private void look() {
        LinearLayout col = Ui.page(this, getString(R.string.set_look), null);
        Ui.section(col, getString(R.string.set_backgrounds));
        Ui.Row first = Ui.row(col, R.drawable.ic_image, Ui.PURPLE, getString(R.string.set_menu_bg),
                Backgrounds.colorName(this, Backgrounds.menuKey(this))).onClick(v -> chooseMenuBg());
        Ui.row(col, R.drawable.ic_wallpaper, Ui.BLUE, getString(R.string.set_home_bg),
                getString(R.string.set_home_bg_sub)).onClick(v -> chooseHomeBg());

        Ui.section(col, getString(R.string.set_menu));
        String[] sizes = {getString(R.string.adv_small), getString(R.string.adv_medium), getString(R.string.adv_large)};
        Ui.row(col, R.drawable.ic_apps, Ui.TEAL, getString(R.string.adv_icon_size), sizes[Policy.iconSize(this)])
                .onClick(v -> Ui.choose(this, getString(R.string.adv_icon_size), sizes, Policy.iconSize(this), w -> {
                    Policy.setIconSize(this, w);
                    build();
                }));
        Ui.row(col, R.drawable.ic_arrange, Ui.ORANGE, getString(R.string.vault_arrange),
                getString(R.string.set_arrange_sub)).onClick(v -> startActivity(
                new Intent(this, Launcher.class).putExtra(Launcher.EXTRA_ARRANGE, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        Ui.row(col, R.drawable.ic_sort, Ui.GREY, getString(R.string.adv_reset_order), null).onClick(v ->
                Ui.confirm(this, getString(R.string.adv_reset_order) + "?", getString(R.string.pin_ok), Ui.BLUE, () -> {
                    MenuOrder.reset(this);
                    saved();
                }));
        prefSwitch(col, R.drawable.ic_event, Ui.ORANGE, R.string.adv_luach_menu, "luach_menu", Policy.luachInMenu(this));
        prefSwitch(col, R.drawable.ic_book, Ui.BLUE, R.string.adv_sefer_menu, "sefer_menu", Policy.seferInMenu(this));
        prefSwitch(col, R.drawable.ic_bell, Ui.TEAL, R.string.adv_notif_menu, "notif_menu", Policy.notifInMenu(this));

        Ui.section(col, getString(R.string.set_home));
        prefSwitch(col, R.drawable.ic_keyboard, Ui.GREY, R.string.adv_soft_labels, "soft_labels", Policy.softLabels(this));
        prefSwitch(col, R.drawable.ic_title, Ui.PURPLE, R.string.adv_badge, "badge", Policy.badgeOn(this));
        String text = Policy.kosherText(this);
        Ui.row(col, R.drawable.ic_edit, Ui.BLUE, getString(R.string.adv_kosher_text),
                text.isEmpty() ? getString(R.string.set_empty) : text).onClick(v ->
                Ui.prompt(this, getString(R.string.adv_kosher_text), Policy.kosherText(this), t -> {
                    Policy.setKosherText(this, t);
                    build();
                }));
        prefSwitch(col, R.drawable.ic_lock, Ui.GREY, R.string.adv_lock_msg, "lock_msg", Policy.lockMessageOn(this));
        first.view.requestFocus();
    }

    /** Fond du menu : la grille de fonds en images (couleurs, photos, dessinés, ajoutés). */
    private void chooseMenuBg() {
        startActivityForResult(new Intent(this, PhotoPickerActivity.class)
                .putExtra(PhotoPickerActivity.EXTRA_FOR_MENU, true)
                .putExtra(PhotoPickerActivity.EXTRA_CURRENT, Backgrounds.menuKey(this)), REQ_MENU_PHOTO);
    }

    private void chooseHomeBg() {
        startActivityForResult(new Intent(this, PhotoPickerActivity.class)
                .putExtra(PhotoPickerActivity.EXTRA_CURRENT, Policy.prefs(this).getString("home_bg", "")),
                REQ_HOME_PHOTO);
    }

    private void setHome(String key) {
        Policy.prefs(this).edit().putString("home_bg", key).apply();
        Toast.makeText(this, R.string.set_working, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            boolean ok = Backgrounds.setHomeColor(getApplicationContext(), key);
            runOnUiThread(() -> done(ok));
        }, "wallpaper").start();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        String key = data.getStringExtra(PhotoPickerActivity.EXTRA_KEY);
        if (key != null) {                     // fond livré avec le téléphone ou dessiné
            if (req == REQ_MENU_PHOTO) {
                Backgrounds.setMenuKey(this, key);
                saved();
                build();
            } else {
                setHome(key);
            }
            return;
        }
        if (data.getData() == null) return;
        android.net.Uri uri = data.getData();
        Toast.makeText(this, R.string.set_working, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            boolean ok;
            if (req == REQ_MENU_PHOTO) {
                ok = Backgrounds.saveMenuPhoto(getApplicationContext(), uri);
                if (ok) Backgrounds.setMenuKey(getApplicationContext(), Backgrounds.PHOTO);
            } else {
                ok = Backgrounds.setHomePhoto(getApplicationContext(), uri);
            }
            runOnUiThread(() -> {
                done(ok);
                build();
            });
        }, "photo").start();
    }

    private void done(boolean ok) {
        Toast.makeText(this, ok ? R.string.adv_saved : R.string.set_failed, Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------ applications

    private void apps() {
        LinearLayout col = Ui.page(this, getString(R.string.set_apps), getString(R.string.set_apps_hint));
        PackageManager pm = getPackageManager();
        Set<String> keep = Policy.alwaysVisible(this);
        Ui.Row first = null;
        for (String pkg : Policy.manageablePackages(this)) {
            String label;
            Drawable icon;
            try {
                android.content.pm.ApplicationInfo ai = pm.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES);
                label = String.valueOf(pm.getApplicationLabel(ai));
                icon = pm.getApplicationIcon(ai);
            } catch (PackageManager.NameNotFoundException e) {
                label = pkg;
                icon = null;
            }
            boolean protectedApp = keep.contains(pkg);
            Ui.Row r = Ui.row(col, icon, label, placeText(pkg));
            final String name = label;
            r.onClick(v -> choosePlace(pkg, name, protectedApp));
            if (first == null) first = r;
        }

        Ui.section(col, getString(R.string.adv_install_header));
        installSection(col);
        if (first != null) first.view.requestFocus();
    }

    private String placeText(String pkg) {
        String place;
        if (Policy.appDiscreet(this, pkg)) place = getString(R.string.adv_place_vault);
        else if (Policy.appVisible(this, pkg)) place = getString(R.string.adv_place_menu);
        else place = getString(R.string.adv_place_off);
        return Policy.notificationsMuted(this, pkg) ? place + "  ·  " + getString(R.string.set_notifs_off) : place;
    }

    private void choosePlace(String pkg, String label, boolean protectedApp) {
        boolean removable = !protectedApp && Policy.removable(this, pkg);
        boolean muted = Policy.notificationsMuted(this, pkg);
        String notifs = getString(muted ? R.string.set_notifs_turn_on : R.string.set_notifs_turn_off);
        String[] names = removable
                ? new String[]{getString(R.string.adv_place_menu), getString(R.string.adv_place_vault),
                getString(R.string.adv_place_off), notifs, getString(R.string.set_uninstall)}
                : new String[]{getString(R.string.adv_place_menu), getString(R.string.adv_place_vault),
                getString(R.string.adv_place_off), notifs};
        int checked = Policy.appDiscreet(this, pkg) ? 1 : Policy.appVisible(this, pkg) ? 0 : 2;
        boolean[] disabled = removable ? new boolean[]{false, false, false, false, false}
                : new boolean[]{false, false, protectedApp, false};
        Ui.choose(this, label, names, checked, disabled, w -> {
            if (w == 3) {                      // notifications : couper / remettre
                Policy.setNotificationsMuted(this, pkg, !muted);
                saved();
                build();
                return;
            }
            if (w == 4) {                      // retirer complètement du téléphone
                Ui.confirm(this, getString(R.string.set_uninstall_q, label), getString(R.string.set_uninstall),
                        Ui.RED, () -> {
                            Policy.uninstall(getApplicationContext(), pkg);
                            saved();
                            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(this::build, 2500);
                        });
                return;
            }
            if (w == 0) {
                Policy.setAppVisible(this, pkg, true);
                Policy.setAppDiscreet(this, pkg, false);
            } else if (w == 1) {
                Policy.setAppDiscreet(this, pkg, true);
            } else {
                Policy.setAppVisible(this, pkg, false);
            }
            saved();
            build();
        });
    }

    /** Applis du catalogue pas encore installées : une ligne pour les installer. */
    private void installSection(LinearLayout parent) {
        List<Catalog.Entry> all;
        try {
            all = Catalog.load(this, null);
        } catch (java.io.IOException e) {
            return;
        }
        PackageManager pm = getPackageManager();
        int n = 0;
        for (Catalog.Entry e : all) {
            if (!e.installable() || Policy.isForbidden(e.pkg)) continue;
            try {
                pm.getPackageInfo(e.pkg, 0);
                continue;                               // déjà installée
            } catch (PackageManager.NameNotFoundException ignored) {
            }
            Ui.Row r = Ui.row(parent, R.drawable.ic_download, Ui.GREEN, e.label, getString(R.string.set_tap_install));
            r.onClick(v -> {
                r.view.setEnabled(false);
                r.summary(getString(R.string.adv_installing, e.label));
                new Installer(this).install(e, (pkg, ok, msg) -> {
                    if (ok) {
                        Policy.allowOne(this, pkg);
                        r.summary("✓");
                    } else {
                        r.view.setEnabled(true);
                        r.summary("✗  " + getString(R.string.set_failed));
                    }
                });
            });
            n++;
        }
        if (n == 0) Ui.note(parent, getString(R.string.adv_all_installed));
    }

    // ------------------------------------------------------------ Internet et filtre

    private void net() {
        LinearLayout col = Ui.page(this, getString(R.string.set_net), null);
        Ui.row(col, R.drawable.ic_shield, Ui.GREEN, getString(R.string.adv_filter),
                getString(R.string.adv_filter_locked)).value("✓");
        Ui.section(col, getString(R.string.adv_network));
        final boolean[] wifi = {Policy.wifiAllowed(this)};
        final boolean[] data = {Policy.dataAllowed(this)};
        Ui.Row first = Ui.switchRow(col, R.drawable.ic_wifi, Ui.BLUE, getString(R.string.setup_wifi), null,
                wifi[0], on -> {
                    wifi[0] = on;
                    Policy.setNetwork(this, wifi[0], data[0]);
                    saved();
                });
        Ui.switchRow(col, R.drawable.ic_cell, Ui.TEAL, getString(R.string.setup_data), null, data[0], on -> {
            data[0] = on;
            Policy.setNetwork(this, wifi[0], data[0]);
            saved();
        });
        Ui.row(col, R.drawable.ic_wifi, Ui.GREY, getString(R.string.set_wifi_networks), null).chevron()
                .onClick(v -> androidSettings(android.provider.Settings.ACTION_WIFI_SETTINGS));

        Ui.section(col, getString(R.string.adv_blocked_header));
        // Les sites graves ne sont ni proposés ni affichés : on ne peut pas les ouvrir.
        List<String> recent = new java.util.ArrayList<>();
        java.util.Set<String> blocked = Policy.filterBlocklist(this), words = Policy.contentWords(this);
        for (String d : FilterVpnService.recentBlocked()) {
            if (!Policy.neverOpen(d, blocked, words)) recent.add(d);
        }
        if (recent.isEmpty()) Ui.note(col, getString(R.string.adv_no_blocked));
        for (String d : recent) {
            Ui.Row r = Ui.row(col, R.drawable.ic_block, Ui.RED, d, getString(R.string.set_tap_allow));
            r.title.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
            r.title.setTextAlignment(android.view.View.TEXT_ALIGNMENT_VIEW_START);
            r.onClick(v -> Ui.confirm(this, getString(R.string.set_allow_q, d), getString(R.string.adv_allow), Ui.GREEN, () -> {
                Policy.allowDomain(this, d);
                FilterVpnService.forgetBlocked(d);
                saved();
                build();
            }));
        }
        first.view.requestFocus();
    }

    // ------------------------------------------------------------ téléphone

    private void phone() {
        LinearLayout col = Ui.page(this, getString(R.string.set_phone), null);
        boolean dialer = Calls.isDefaultDialer(this);
        Ui.Row first = Ui.row(col, R.drawable.ic_call, dialer ? Ui.GREEN : Ui.RED, getString(R.string.phone_app),
                getString(dialer ? R.string.set_dialer_ok : R.string.set_dialer_no));
        Ui.row(col, R.drawable.ic_sim, Ui.TEAL, getString(R.string.set_sim), getString(R.string.set_sim_sub))
                .chevron().onClick(v -> androidSettings(android.provider.Settings.ACTION_NETWORK_OPERATOR_SETTINGS));
        prefSwitch(col, R.drawable.ic_record, Ui.RED, R.string.set_auto_record, "auto_record",
                Policy.pref(this, "auto_record", false)).summary(getString(R.string.set_auto_record_sub));

        Ui.section(col, getString(R.string.adv_call_diag));
        List<String> diag = Calls.diagnostics();
        TextView t = Ui.note(col, diag.isEmpty() ? "—" : android.text.TextUtils.join("\n", diag));
        t.setTextSize(13);
        t.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        first.view.requestFocus();
    }

    // ------------------------------------------------------------ système

    private void system() {
        LinearLayout col = Ui.page(this, getString(R.string.set_system), null);
        Ui.Row first = prefSwitch(col, R.drawable.ic_lock, Ui.ORANGE, R.string.adv_no_keyguard, "no_keyguard",
                Policy.noKeyguard(this));
        prefSwitch(col, R.drawable.ic_shield, Ui.GREEN, R.string.adv_auto_grant, "auto_grant", Policy.autoGrant(this));
        prefSwitch(col, R.drawable.ic_eye_off, Ui.GREY, R.string.adv_hide_net_icons, "hide_net_icons", Policy.hideNetIcons(this));
        prefSwitch(col, R.drawable.ic_block, Ui.RED, R.string.adv_block_shade, "shade_block4", Policy.pref(this, "shade_block4", false));
        prefSwitch(col, R.drawable.ic_apps, Ui.BLUE, R.string.adv_close_apps, "close_on_home", Policy.closeOnHome(this));
        prefSwitch(col, R.drawable.ic_smartphone, Ui.TEAL, R.string.adv_portrait, "portrait_lock", Policy.portraitLock(this));

        Ui.section(col, getString(R.string.secret_header));
        Ui.switchRow(col, R.drawable.ic_lock, Ui.PURPLE, getString(R.string.secret_adv_menu_title),
                getString(R.string.secret_adv_menu_sub), !Policy.advancedHidden(this), on -> {
                    Policy.setPref(this, "adv_in_menu", on);
                    saved();
                });
        Ui.switchRow(col, R.drawable.ic_keyboard, Ui.RED, getString(R.string.secret_locked_title),
                getString(R.string.secret_locked_sub, Policy.touchCode(this)), Policy.lockedMode(this), on -> {
                    Policy.setPref(this, "locked_mode", on);
                    saved();
                });
        Ui.row(col, R.drawable.ic_dialpad, Ui.GREY, getString(R.string.secret_touch_code),
                "*#" + Policy.touchCode(this) + "#").onClick(v ->
                Ui.prompt(this, getString(R.string.secret_touch_code), Policy.touchCode(this), t -> {
                    String code = t.replaceAll("[^0-9]", "");
                    if (code.length() < 4 || code.length() > 12 || Policy.checkPin(this, code)) {
                        Toast.makeText(this, R.string.secret_touch_code_bad, Toast.LENGTH_LONG).show();
                        return;
                    }
                    Policy.setTouchCode(this, code);
                    saved();
                    build();
                }));
        first.view.requestFocus();
    }

    // ------------------------------------------------------------ outils

    private Ui.Row prefSwitch(LinearLayout col, int icon, int color, int label, String key, boolean value) {
        return Ui.switchRow(col, icon, color, getString(label), null, value, on -> {
            Policy.setPref(this, key, on);
            saved();
        });
    }

    private void saved() {
        Toast.makeText(this, R.string.adv_saved, Toast.LENGTH_SHORT).show();
    }
}
