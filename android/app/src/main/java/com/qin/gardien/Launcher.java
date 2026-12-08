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
 * Accueil épuré : horloge + un grand bouton « Menu ». Le menu s'ouvre en PLEIN
 * ÉCRAN avec la liste des applis autorisées (celles cochées « affichée » dans les
 * Réglages avancés ; les applis discrètes n'y sont pas). Un petit cadenas en bas
 * ouvre, après le code PIN, les « Réglages avancés ».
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
    private LinearLayout homeView;
    private LinearLayout menuView;
    private LinearLayout bottomBar;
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
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(bg());

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        buildHome(content);
        buildMenu(content);

        // Bas : petit cadenas vers les réglages avancés (visible seulement sur l'accueil).
        TextView lock = new TextView(this);
        lock.setText("🔒");
        lock.setTextSize(18);
        lock.setAlpha(0.35f);
        lock.setPadding(dp(14), dp(12), dp(14), dp(12));
        lock.setOnClickListener(v -> askPinThenSettings());
        bottomBar = new LinearLayout(this);
        bottomBar.setGravity(Gravity.END);
        bottomBar.addView(lock);
        root.addView(bottomBar);

        setContentView(root);
    }

    // ------------------------------------------------------------ accueil

    private void buildHome(LinearLayout parent) {
        homeView = new LinearLayout(this);
        homeView.setOrientation(LinearLayout.VERTICAL);
        homeView.setGravity(Gravity.CENTER_HORIZONTAL);
        homeView.setPadding(dp(24), dp(56), dp(24), dp(8));
        parent.addView(homeView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        clock = new TextView(this);
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(58);
        clock.setGravity(Gravity.CENTER);
        homeView.addView(clock);

        date = new TextView(this);
        date.setTextColor(Color.parseColor("#B9C4E0"));
        date.setTextSize(16);
        date.setGravity(Gravity.CENTER);
        homeView.addView(date);

        View spacerTop = new View(this);
        homeView.addView(spacerTop, new LinearLayout.LayoutParams(0, 0, 1f));

        TextView menuButton = new TextView(this);
        menuButton.setText(R.string.menu_open);
        menuButton.setTextColor(Color.WHITE);
        menuButton.setTextSize(22);
        menuButton.setGravity(Gravity.CENTER);
        menuButton.setBackground(pill());
        menuButton.setPadding(dp(56), dp(20), dp(56), dp(20));
        menuButton.setOnClickListener(v -> showMenu(true));
        homeView.addView(menuButton);

        View spacerBottom = new View(this);
        homeView.addView(spacerBottom, new LinearLayout.LayoutParams(0, 0, 1f));
    }

    // ------------------------------------------------------------ menu plein écran

    private void buildMenu(LinearLayout parent) {
        menuView = new LinearLayout(this);
        menuView.setOrientation(LinearLayout.VERTICAL);
        menuView.setVisibility(View.GONE);
        menuView.setPadding(dp(14), dp(40), dp(14), dp(6));
        parent.addView(menuView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(6), 0, dp(6), dp(14));

        TextView back = new TextView(this);
        back.setText("✕");                 // ✕ fermer
        back.setTextColor(Color.WHITE);
        back.setTextSize(22);
        back.setPadding(dp(6), dp(6), dp(18), dp(6));
        back.setOnClickListener(v -> showMenu(false));
        header.addView(back);

        TextView title = new TextView(this);
        title.setText(R.string.menu_open);
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        menuView.addView(header);

        grid = new GridView(this);
        grid.setVerticalSpacing(dp(20));
        grid.setPadding(dp(4), dp(6), dp(4), dp(6));
        grid.setSelector(new GradientDrawable());
        grid.setVerticalScrollBarEnabled(false);
        grid.setOnItemClickListener((p, v, pos, id) -> launch(apps.get(pos).pkg));
        menuView.addView(grid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // ------------------------------------------------------------ cycle de vie

    @Override
    protected void onResume() {
        super.onResume();
        if (Policy.isOwner(this) && !Policy.setupDone(this)) {
            startActivity(new Intent(this, SetupActivity.class));
            return;
        }
        handler.post(tick);
        loadApps();
        showMenu(false);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    @Override
    public void onBackPressed() {
        // La touche retour ferme le menu ; l'accueil ne « recule » pas.
        if (menuView != null && menuView.getVisibility() == View.VISIBLE) showMenu(false);
    }

    private void showMenu(boolean open) {
        if (menuView == null || homeView == null) return;
        menuView.setVisibility(open ? View.VISIBLE : View.GONE);
        homeView.setVisibility(open ? View.GONE : View.VISIBLE);
        if (bottomBar != null) bottomBar.setVisibility(open ? View.GONE : View.VISIBLE);
    }

    private GradientDrawable bg() {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#23408E"), Color.parseColor("#16233F")});
    }

    private GradientDrawable pill() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor("#33FFFFFF"));
        g.setCornerRadius(dp(999));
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

    // ---- taille d'icônes : fonctions pures, testables (petit = plus de colonnes) ----
    static int columnsFor(int size) { return size <= 0 ? 5 : size >= 2 ? 3 : 4; }
    static int iconDpFor(int size) { return size <= 0 ? 40 : size >= 2 ? 64 : 52; }

    // ------------------------------------------------------------ zone protégée (PIN)

    private void askPinThenSettings() {
        if (!Policy.hasPin(this)) {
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
                cell.setPadding(dp(4), dp(10), dp(4), dp(10));
                ImageView icon = new ImageView(Launcher.this);
                cell.addView(icon);
                TextView label = new TextView(Launcher.this);
                label.setTextColor(Color.WHITE);
                label.setTextSize(13);
                label.setGravity(Gravity.CENTER);
                label.setMaxLines(1);
                label.setPadding(0, dp(8), 0, 0);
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
