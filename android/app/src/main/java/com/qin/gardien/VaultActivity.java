package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * « מתקדם » : ouvert après le code. Même grille d'icônes que le menu :
 * les applis rangées ici (pas dans le menu), puis Wi-Fi, « bouger le menu » et Réglages.
 */
public class VaultActivity extends KeyActivity {

    static final String ITEM_WIFI = "@wifi";
    static final String ITEM_ARRANGE = "@arrange";
    static final String ITEM_SETTINGS = "@settings";

    private GridView grid;
    private final AppGrid.Adapter adapter = new AppGrid.Adapter(this);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Backgrounds.menuDrawable(this));
        Ui.Palette p = Backgrounds.menuPalette(this);
        adapter.colors = p;
        LinearLayout head = Ui.header(this, getString(R.string.vault_title), "");
        TextView title = (TextView) head.getChildAt(0);
        title.setTextColor(p.text);
        Ui.iconText(title, R.drawable.ic_lock, p.gold, 16);
        root.addView(head);
        grid = AppGrid.make(this);
        grid.setOnItemClickListener((l, v, pos, id) -> open(adapter.items.get(pos)));
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(AppGrid.hint(this, null, getString(R.string.vault_exit_hint), p));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
        grid.requestFocus();
    }

    private void load() {
        PackageManager pm = getPackageManager();
        List<AppGrid.Item> list = new ArrayList<>();
        for (String p : Policy.getSet(this, "discreet")) {
            if (Policy.isBlocked(this, p) || pm.getLaunchIntentForPackage(p) == null) continue;
            try {
                list.add(new AppGrid.Item(p, pm.getApplicationLabel(pm.getApplicationInfo(p, 0)),
                        pm.getApplicationIcon(p)));
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        Collections.sort(list, Comparator.comparing(a -> a.label.toString().toLowerCase(Locale.ROOT)));
        if (!Policy.claudeInMenu(this)) {
            list.add(new AppGrid.Item(Launcher.ITEM_CLAUDE, siteLabel(R.string.claude_app, PlayStoreActivity.CLAUDE),
                    getDrawable(R.drawable.ic_spark), Ui.ORANGE));
        }
        list.add(new AppGrid.Item(Launcher.ITEM_CHATGPT, siteLabel(R.string.chatgpt_app, PlayStoreActivity.CHATGPT),
                getDrawable(R.drawable.ic_message), Ui.TEAL));
        // Les Paramètres du téléphone, directement ici (comme une appli)
        AppGrid.Item phoneSettings = androidSettings(pm);
        if (phoneSettings != null) list.add(phoneSettings);
        // Pas d'icône Wi-Fi ici : il est dans les Paramètres du téléphone.
        // « סידור התפריט » est dans הגדרות כשר → מראה ותפריט (pas besoin d une icône ici).
        list.add(new AppGrid.Item(ITEM_SETTINGS, getString(R.string.vault_settings), getDrawable(R.drawable.ic_shield), Ui.ACCENT));
        adapter.items = list;
        AppGrid.apply(grid, adapter, Policy.iconSize(this));
    }

    /** « ChatGPT (אתר) » pour notre page, quand la vraie appli est aussi sur le téléphone. */
    private String siteLabel(int name, String app) {
        return getPackageManager().getLaunchIntentForPackage(app) == null ? getString(name)
                : getString(R.string.site_of, getString(name));
    }

    private AppGrid.Item androidSettings(PackageManager pm) {
        android.content.pm.ResolveInfo r = pm.resolveActivity(
                new Intent(android.provider.Settings.ACTION_SETTINGS), 0);
        if (r == null || r.activityInfo == null) return null;
        return new AppGrid.Item(r.activityInfo.packageName, getString(R.string.vault_phone_settings),
                getDrawable(R.drawable.ic_settings), Ui.GREY);
    }

    private void open(AppGrid.Item it) {
        if (Policy.settingsPackages(this).contains(it.pkg)) {
            Policy.authorizeSettings(this);
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException ignored) {
            }
            return;
        }
        Intent i;
        switch (it.pkg) {
            case ITEM_WIFI:
                Policy.authorizeSettings(this);
                i = new Intent(android.provider.Settings.ACTION_WIFI_SETTINGS);
                break;
            case ITEM_ARRANGE:
                i = new Intent(this, Launcher.class).putExtra(Launcher.EXTRA_ARRANGE, true);
                break;
            case Launcher.ITEM_CLAUDE:
                i = new Intent(this, ClaudeActivity.class);
                break;
            case Launcher.ITEM_CHATGPT:
                i = new Intent(this, ChatGptActivity.class);
                break;
            case ITEM_SETTINGS:
                i = new Intent(this, AdvancedSettingsActivity.class);
                break;
            default:
                i = getPackageManager().getLaunchIntentForPackage(it.pkg);
        }
        if (i == null) return;
        try {
            if (!ITEM_SETTINGS.equals(it.pkg)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (RuntimeException ignored) {
        }
    }
}
