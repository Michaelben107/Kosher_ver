package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Écran de configuration qui s'affiche une seule fois, sur le téléphone.
 *
 * La personne coche les applis qu'elle veut, appuie sur « Terminer », les applis
 * s'installent, puis le téléphone se verrouille et cet écran disparaît (il ne
 * réapparaît plus : il faudra le code PIN et l'appli PC pour changer les choses).
 */
public class SetupActivity extends KeyActivity {

    private final List<Ui.Row> boxes = new ArrayList<>();
    private final List<Catalog.Entry> entries = new ArrayList<>();
    private LinearLayout list;
    private Ui.Row wifiBox;
    private Ui.Row dataBox;
    private Button next;
    private TextView status;
    private boolean working = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        LinearLayout root = Ui.page(this, getString(R.string.setup_title), getString(R.string.setup_subtitle));

        // Réseau : Wi-Fi et données mobiles, chacun activable ou non.
        Ui.section(root, getString(R.string.setup_network));
        wifiBox = Ui.checkRow(root, Ui.roundIcon(this, R.drawable.ic_wifi, Ui.BLUE), getString(R.string.setup_wifi), null, true);
        dataBox = Ui.checkRow(root, Ui.roundIcon(this, R.drawable.ic_cell, Ui.TEAL), getString(R.string.setup_data), null, true);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        status = Ui.text(this, "", 13, Ui.ACCENT);
        status.setPadding(dp(4), dp(8), dp(4), dp(4));
        status.setVisibility(View.GONE);
        root.addView(status);

        next = Ui.addButton(root, getString(R.string.setup_finish), Ui.GREEN);
        next.setOnClickListener(v -> finishSetup());
        wifiBox.view.requestFocus();
        loadCatalog();
    }

    @Override
    public void onBackPressed() {
        // On ne quitte pas la configuration en arrière.
    }

    private void loadCatalog() {
        String override = BuildConfig.DEBUG ? getIntent().getStringExtra("catalog_url") : null;
        status.setVisibility(View.VISIBLE);
        status.setText(getString(R.string.setup_loading));
        new Thread(() -> {
            List<Catalog.Entry> all;
            String error = null;
            try {
                all = Catalog.load(this, override);
            } catch (Exception e) {
                all = new ArrayList<>();
                error = String.valueOf(e.getMessage());
            }
            final List<Catalog.Entry> result = all;
            final String err = error;
            new Handler(Looper.getMainLooper()).post(() -> showCatalog(result, err));
        }, "catalog").start();
    }

    private void showCatalog(List<Catalog.Entry> all, String error) {
        if (error != null) {
            status.setText(getString(R.string.setup_catalog_error, error));
        } else {
            status.setVisibility(View.GONE);
        }
        Map<String, List<Catalog.Entry>> byCat = new LinkedHashMap<>();
        for (Catalog.Entry e : all) {
            byCat.computeIfAbsent(e.category, k -> new ArrayList<>()).add(e);
        }
        for (Map.Entry<String, List<Catalog.Entry>> cat : byCat.entrySet()) {
            if (!cat.getKey().isEmpty()) {
                Ui.section(list, cat.getKey());
            }
            for (Catalog.Entry e : cat.getValue()) addRow(e);
        }
    }

    private void addRow(Catalog.Entry e) {
        boolean installed = isInstalled(e.pkg);
        boolean selectable = selectable(e, installed);
        Ui.Row row = Ui.checkRow(list, Ui.roundIcon(this, Catalog.icon(e), selectable ? Catalog.color(e) : Ui.GREY), e.label,
                installed ? getString(R.string.setup_already_installed)
                        : e.installable() ? null : getString(R.string.setup_source_todo), preselected(e, installed));
        if (!selectable) row.off();
        boxes.add(row);
        entries.add(e);
    }

    private boolean isInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Une appli est proposable si on sait la télécharger OU si elle est déjà sur le téléphone. */
    static boolean selectable(Catalog.Entry e, boolean installed) {
        return e.installable() || installed;
    }

    /** Cochée au départ si elle est « par défaut » et proposable. */
    static boolean preselected(Catalog.Entry e, boolean installed) {
        return e.byDefault && selectable(e, installed);
    }

    private void finishSetup() {
        if (working) return;
        working = true;
        List<Catalog.Entry> chosen = new ArrayList<>();
        for (int i = 0; i < boxes.size(); i++) {
            if (boxes.get(i).check.on) chosen.add(entries.get(i));
        }
        // On mémorise le choix réseau, mais on l'applique seulement à la fin
        // (le réseau doit rester actif pour télécharger les applis).
        Policy.storeNetwork(this, wifiBox.check.on, dataBox.check.on);
        next.setEnabled(false);
        status.setVisibility(View.VISIBLE);
        wifiBox.off();
        dataBox.off();
        for (Ui.Row row : boxes) row.off();
        installNext(chosen, 0, new ArrayList<>());
    }

    private void installNext(List<Catalog.Entry> apps, int i, List<String> failed) {
        if (i >= apps.size()) {
            status.setText(getString(R.string.setup_locking));
            Policy.finishSetup(this);
            goHome();
            return;
        }
        Catalog.Entry app = apps.get(i);
        if (isInstalled(app.pkg)) {            // déjà présent (ex. Gmail) : on autorise sans télécharger
            Policy.allowOne(this, app.pkg);
            installNext(apps, i + 1, failed);
            return;
        }
        if (!app.installable()) {              // ni présent ni téléchargeable : on passe
            installNext(apps, i + 1, failed);
            return;
        }
        status.setText(getString(R.string.setup_installing, app.label, i + 1, apps.size()));
        new Installer(this).install(app, (pkg, ok, msg) -> {
            if (ok) Policy.allowOne(this, pkg);
            else failed.add(app.label);
            installNext(apps, i + 1, failed);
        });
    }

    private void goHome() {
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
