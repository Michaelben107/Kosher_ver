package com.qin.gardien;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Écran d'accueil.
 *
 * Accueil épuré : horloge + un seul bouton « Menu ». Le menu ouvre un tiroir
 * avec la liste des applis autorisées (hors applis discrètes). La taille des
 * icônes est réglable (petit / moyen / grand). Un petit cadenas en bas ouvre,
 * après le code PIN, les « Réglages avancés ».
 */
public class Launcher extends Activity {

    private static final class App {
        final String pkg;
        final CharSequence label;
        final Drawable icon;
        App(String p, CharSequence l, Drawable i) { pkg = p; label = l; icon = i; }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView clock;
    private TextView date;
    private GridView grid;
    private LinearLayout homePanel;
    private LinearLayout drawerPanel;
    private List<App> apps = new ArrayList<>();

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            clock.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
            date.setText(new SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(new Date()));
            handler.postDelayed(this, 10_000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int pad = dp(20);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(bg());
        root.setPadding(pad, dp(48), pad, dp(8));

        clock = new TextView(this);
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(52);
        clock.setGravity(Gravity.CENTER);
        root.addView(clock);

        date = new TextView(this);
        date.setTextColor(Color.parseColor("#B9C4E0"));
        date.setTextSize(15);
        date.setGravity(Gravity.CENTER);
        date.setPadding(0, 0, 0, dp(24));
        root.addView(date);

        // --- Accueil : un seul bouton « Menu » ---
        homePanel = new LinearLayout(this);
        homePanel.setOrientation(LinearLayout.VERTICAL);
        homePanel.setGravity(Gravity.CENTER);
        root.addView(homePanel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button menuButton = new Button(this);
        menuButton.setAllCaps(false);
        menuButton.setText(R.string.menu_open);
        menuButton.setTextSize(20);
        menuButton.setTextColor(Color.WHITE);
        menuButton.setBackground(menuBg());
        menuButton.setPadding(dp(44), dp(22), dp(44), dp(22));
        menuButton.setOnClickListener(v -> showDrawer(true));
        homePanel.addView(menuButton);

        // --- Tiroir : la liste des applis ---
        drawerPanel = new LinearLayout(this);
        drawerPanel.setOrientation(LinearLayout.VERTICAL);
        drawerPanel.setVisibility(View.GONE);
        root.addView(drawerPanel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView back = new TextView(this);
        back.setText(R.string.menu_back);
        back.setTextColor(Color.WHITE);
        back.setTextSize(16);
        back.setPadding(dp(4), dp(2), dp(4), dp(10));
        back.setOnClickListener(v -> showDrawer(false));
        drawerPanel.addView(back);

        grid = new GridView(this);
        grid.setVerticalSpacing(dp(18));
        grid.setSelector(new GradientDrawable());
        grid.setVerticalScrollBarEnabled(false);
        grid.setOnItemClickListener((p, v, pos, id) -> launch(apps.get(pos).pkg));
        drawerPanel.addView(grid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // --- Bas : petit cadenas vers les réglages avancés ---
        TextView lock = new TextView(this);
        lock.setText("🔒");
        lock.setTextSize(18);
        lock.setAlpha(0.35f);
        lock.setPadding(dp(10), dp(10), dp(10), dp(10));
        lock.setGravity(Gravity.CENTER);
        lock.setOnClickListener(v -> askPinThenSettings());
        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.END);
        bottom.addView(lock);
        root.addView(bottom);

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Policy.isOwner(this) && !Policy.setupDone(this)) {
            startActivity(new Intent(this, SetupActivity.class));
            return;
        }
        handler.post(tick);
        loadApps();
        showDrawer(false);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    @Override
    public void onBackPressed() {
        // Le menu se referme ; l'accueil ne « recule » pas.
        if (drawerPanel != null && drawerPanel.getVisibility() == View.VISIBLE) {
            showDrawer(false);
        }
    }

    private void showDrawer(boolean open) {
        if (drawerPanel == null || homePanel == null) return;
        drawerPanel.setVisibility(open ? View.VISIBLE : View.GONE);
        homePanel.setVisibility(open ? View.GONE : View.VISIBLE);
    }

    private GradientDrawable bg() {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#23408E"), Color.parseColor("#16233F")});
    }

    private GradientDrawable menuBg() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor("#33FFFFFF"));
        g.setCornerRadius(dp(16));
        g.setStroke(dp(1), Color.parseColor("#66FFFFFF"));
        return g;
    }

    // ------------------------------------------------------------ applis

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Set<String> allow = Policy.getSet(this, "allow");
        Set<String> discreet = Policy.getSet(this, "discreet");

        List<String> pkgs = new ArrayList<>();
        Set<String> base = Policy.alwaysVisible(this);
        base.addAll(allow);
        for (String p : base) {
            if (p.equals(getPackageName())) continue;
            if (discreet.contains(p)) continue;        // les discrètes ne sont pas dans le menu
            if (!pkgs.contains(p)) pkgs.add(p);
        }

        List<App> list = new ArrayList<>();
        for (String p : pkgs) {
            if (pm.getLaunchIntentForPackage(p) == null) continue;
            try {
                list.add(new App(p, pm.getApplicationLabel(pm.getApplicationInfo(p, 0)), pm.getApplicationIcon(p)));
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        Collections.sort(list, Comparator.comparing(a -> a.label.toString().toLowerCase(Locale.ROOT)));
        apps = list;

        int size = Policy.iconSize(this);
        grid.setNumColumns(columnsFor(size));
        grid.setAdapter(new Adapter(iconDpFor(size)));
    }

    private void launch(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i != null) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        }
    }

    // ---- taille d'icônes : fonctions pures, testables ----
    static int columnsFor(int size) { return size <= 0 ? 5 : size >= 2 ? 3 : 4; }
    static int iconDpFor(int size) { return size <= 0 ? 40 : size >= 2 ? 64 : 52; }

    // ------------------------------------------------------------ zone protégée (PIN)

    private void askPinThenSettings() {
        if (!Policy.hasPin(this)) {       // pas encore de code : accès direct
            openSettings();
            return;
        }
        final EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        in.setGravity(Gravity.CENTER);
        new AlertDialog.Builder(this)
                .setTitle(R.string.advanced_settings)
                .setView(in)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    if (Policy.checkPin(this, in.getText().toString())) openSettings();
                    else Toast.makeText(this, R.string.wrong_pin, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void openSettings() {
        startActivity(new Intent(this, AdvancedSettingsActivity.class));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ------------------------------------------------------------ grille

    private final class Adapter extends BaseAdapter {
        private final int iconDp;
        Adapter(int iconDp) { this.iconDp = iconDp; }

        @Override public int getCount() { return apps.size(); }
        @Override public Object getItem(int i) { return apps.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            LinearLayout cell;
            if (convert instanceof LinearLayout) {
                cell = (LinearLayout) convert;
            } else {
                cell = new LinearLayout(Launcher.this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(dp(4), dp(8), dp(4), dp(8));
                ImageView icon = new ImageView(Launcher.this);
                cell.addView(icon);
                TextView label = new TextView(Launcher.this);
                label.setTextColor(Color.WHITE);
                label.setTextSize(12);
                label.setGravity(Gravity.CENTER);
                label.setMaxLines(1);
                label.setPadding(0, dp(6), 0, 0);
                cell.addView(label);
            }
            ImageView icon = (ImageView) cell.getChildAt(0);
            icon.setLayoutParams(new LinearLayout.LayoutParams(dp(iconDp), dp(iconDp)));
            App a = apps.get(pos);
            icon.setImageDrawable(a.icon);
            ((TextView) cell.getChildAt(1)).setText(a.label);
            cell.setContentDescription(a.label);
            return cell;
        }
    }
}
