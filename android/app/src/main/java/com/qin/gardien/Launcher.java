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
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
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
 * Écran d'accueil façon « téléphone à touches » (Nokia).
 *
 * Accueil : seulement l'horloge et la date, SANS bouton. Le menu s'ouvre en
 * plein écran dès qu'on appuie sur la touche OK (centre) ou qu'on glisse vers le
 * haut. Dans le menu : les applis autorisées + un « מנהל » (Manager) protégé par
 * le code pour tout régler. Les applis discrètes n'apparaissent pas dans le menu.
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
    private GestureDetector gestures;
    private TextView badge;
    private TextView notifButton;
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

        buildHome(root);
        buildMenu(root);
        setContentView(root);

        // Glisser vers le haut => ouvrir le menu (comme on relève un volet).
        gestures = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 == null || e2 == null) return false;
                if (!menuOpen() && e1.getY() - e2.getY() > dp(60) && Math.abs(vy) > 150) {
                    showMenu(true);
                    return true;
                }
                return false;
            }
        });
    }

    // ------------------------------------------------------------ accueil

    private void buildHome(LinearLayout parent) {
        homeView = new LinearLayout(this);
        homeView.setOrientation(LinearLayout.VERTICAL);
        homeView.setGravity(Gravity.CENTER_HORIZONTAL);
        homeView.setPadding(dp(24), dp(64), dp(24), dp(16));
        parent.addView(homeView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        clock = new TextView(this);
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(62);
        clock.setGravity(Gravity.CENTER);
        homeView.addView(clock);

        date = new TextView(this);
        date.setTextColor(Color.parseColor("#B9C4E0"));
        date.setTextSize(16);
        date.setGravity(Gravity.CENTER);
        homeView.addView(date);

        // Badge cachère (texte réglable dans le Manager).
        badge = new TextView(this);
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(15);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(pill());
        badge.setPadding(dp(20), dp(7), dp(20), dp(7));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bl.topMargin = dp(18);
        homeView.addView(badge, bl);

        View spacer = new View(this);
        homeView.addView(spacer, new LinearLayout.LayoutParams(0, 0, 1f));

        // Indice discret (pas un bouton) : OK ou glisser vers le haut.
        TextView hint = new TextView(this);
        hint.setText("∧\n" + getString(R.string.menu_hint));   // ∧
        hint.setTextColor(Color.parseColor("#88A0C0"));
        hint.setTextSize(13);
        hint.setGravity(Gravity.CENTER);
        homeView.addView(hint);
    }

    // ------------------------------------------------------------ menu plein écran

    private void buildMenu(LinearLayout parent) {
        menuView = new LinearLayout(this);
        menuView.setOrientation(LinearLayout.VERTICAL);
        menuView.setVisibility(View.GONE);
        menuView.setPadding(dp(14), dp(40), dp(14), dp(10));
        parent.addView(menuView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(6), 0, dp(6), dp(12));

        TextView close = new TextView(this);
        close.setText("✕");                 // ✕
        close.setTextColor(Color.WHITE);
        close.setTextSize(22);
        close.setPadding(dp(6), dp(6), dp(16), dp(6));
        close.setOnClickListener(v -> showMenu(false));
        header.addView(close);

        TextView title = new TextView(this);
        title.setText(R.string.menu_open);
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        menuView.addView(header);

        // Ligne d'actions : Notifications (réglable) + Manager (code PIN).
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(dp(4), 0, dp(4), dp(12));

        notifButton = actionPill(getString(R.string.notifications));
        notifButton.setOnClickListener(v -> startActivity(new Intent(this, NotificationsActivity.class)));
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nl.rightMargin = dp(8);
        actions.addView(notifButton, nl);

        TextView manager = actionPill(getString(R.string.manager));
        manager.setOnClickListener(v -> askPinThenSettings());
        actions.addView(manager, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        menuView.addView(actions);

        grid = new GridView(this);
        grid.setVerticalSpacing(dp(20));
        grid.setPadding(dp(4), dp(8), dp(4), dp(6));
        grid.setSelector(new GradientDrawable());
        grid.setVerticalScrollBarEnabled(false);
        grid.setOnItemClickListener((p, v, pos, id) -> launch(apps.get(pos).pkg));
        menuView.addView(grid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // ------------------------------------------------------------ ouverture / fermeture

    private boolean menuOpen() {
        return menuView != null && menuView.getVisibility() == View.VISIBLE;
    }

    private void showMenu(boolean open) {
        if (menuView == null || homeView == null) return;
        menuView.setVisibility(open ? View.VISIBLE : View.GONE);
        homeView.setVisibility(open ? View.GONE : View.VISIBLE);
        if (open) grid.requestFocus();           // navigation au pavé directionnel
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        return gestures != null && gestures.onTouchEvent(e);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // Touche OK (centre) / Entrée / Menu => ouvrir le menu, comme un Nokia.
        if (!menuOpen() && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                || keyCode == KeyEvent.KEYCODE_MENU)) {
            showMenu(true);
            return true;
        }
        if (menuOpen() && keyCode == KeyEvent.KEYCODE_BACK) {
            showMenu(false);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        if (menuOpen()) showMenu(false);
        // sinon : l'accueil ne « recule » pas.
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
        applyKosherLook();
        showMenu(false);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private GradientDrawable bg() {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#23408E"), Color.parseColor("#16233F")});
    }

    private TextView actionPill(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(Color.parseColor("#E4ECFF"));
        t.setTextSize(16);
        t.setGravity(Gravity.CENTER);
        t.setBackground(pill());
        t.setPadding(dp(12), dp(10), dp(12), dp(10));
        return t;
    }

    /** Badge et bouton Notifications selon les réglages du Manager. */
    private void applyKosherLook() {
        boolean showBadge = Policy.badgeOn(this);
        badge.setVisibility(showBadge ? View.VISIBLE : View.GONE);
        if (showBadge) badge.setText(Policy.kosherText(this));
        notifButton.setVisibility(Policy.notifInMenu(this) ? View.VISIBLE : View.GONE);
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
                .setTitle(R.string.manager)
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
