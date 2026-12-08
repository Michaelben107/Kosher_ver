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
 * Écran d'accueil façon téléphone à touches (Nokia), look cachère.
 *
 * Accueil : horloge, date et (si activé) le badge « טלפון כשר ». Aucun bouton,
 * aucun texte d'aide. Touche OK (centre) ou glisser vers le haut : le menu
 * s'ouvre en plein écran. Dans la grille : les applis autorisées, puis « מנהל »
 * (Manager) comme une appli, protégé par le code. Les applis interdites (Chrome,
 * Play, YouTube…) n'apparaissent jamais.
 */
public class Launcher extends Activity {

    /** Entrées spéciales de la grille (pas de vraies applis). */
    static final String ITEM_MANAGER = "@manager";
    static final String ITEM_NOTIFS = "@notifs";

    private static final class App {
        final String pkg;
        final CharSequence label;
        final Drawable icon;
        App(String p, CharSequence l, Drawable i) { pkg = p; label = l; icon = i; }
        boolean special() { return pkg.startsWith("@"); }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView clock;
    private TextView date;
    private TextView badge;
    private LinearLayout softKeys;
    private GridView grid;
    private LinearLayout homeView;
    private LinearLayout menuView;
    private GestureDetector gestures;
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
        // Accueil = le fond d'écran du téléphone (le même que l'écran verrouillé) ; le menu a son propre fond.
        root.setBackgroundColor(Color.TRANSPARENT);

        buildHome(root);
        buildMenu(root);
        setContentView(root);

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
        clock.setShadowLayer(8, 0, 2, 0x99000000);
        homeView.addView(clock);

        date = new TextView(this);
        date.setTextColor(Color.WHITE);
        date.setTextSize(16);
        date.setGravity(Gravity.CENTER);
        date.setShadowLayer(6, 0, 1, 0x99000000);
        homeView.addView(date);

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

        // Étiquettes en bas, au-dessus des touches (comme un Nokia) : gauche = contacts, centre = menu.
        View spacer = new View(this);
        homeView.addView(spacer, new LinearLayout.LayoutParams(0, 0, 1f));
        softKeys = new LinearLayout(this);
        softKeys.setOrientation(LinearLayout.HORIZONTAL);
        softKeys.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);   // suit la position physique des touches
        TextView left = softLabel(getString(R.string.soft_contacts), Gravity.START);
        left.setOnClickListener(v -> onKeyDown(KeyEvent.KEYCODE_MENU,
                new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU)));
        TextView center = softLabel(getString(R.string.menu_open), Gravity.CENTER);
        center.setOnClickListener(v -> showMenu(true));
        TextView right = softLabel("", Gravity.END);
        softKeys.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        softKeys.addView(center, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        softKeys.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        homeView.addView(softKeys, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private TextView softLabel(String text, int gravity) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(Color.WHITE);
        t.setTextSize(16);
        t.setGravity(gravity);
        t.setShadowLayer(6, 0, 1, 0x99000000);
        t.setPadding(dp(4), dp(10), dp(4), dp(4));
        return t;
    }

    // ------------------------------------------------------------ menu plein écran

    private void buildMenu(LinearLayout parent) {
        menuView = new LinearLayout(this);
        menuView.setOrientation(LinearLayout.VERTICAL);
        menuView.setVisibility(View.GONE);
        menuView.setBackground(bg());
        menuView.setPadding(dp(12), dp(36), dp(12), dp(10));
        parent.addView(menuView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView title = new TextView(this);
        title.setText(R.string.menu_open);
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, dp(16));
        menuView.addView(title);

        grid = new GridView(this);
        grid.setVerticalSpacing(dp(20));
        grid.setPadding(dp(4), dp(4), dp(4), dp(6));
        grid.setSelector(selector());          // cadre lumineux = appli sélectionnée (touches)
        grid.setDrawSelectorOnTop(false);
        grid.setFocusable(true);
        grid.setVerticalScrollBarEnabled(false);
        grid.setOnItemClickListener((p, v, pos, id) -> open(apps.get(pos)));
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
        if (open) grid.requestFocus();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        return gestures != null && gestures.onTouchEvent(e);
    }

    // Actions des touches sur l'accueil, comme un téléphone à touches.
    static final int KEY_NONE = 0, KEY_MENU = 1, KEY_DIAL = 2, KEY_CALL_LOG = 3, KEY_CONTACTS = 4;

    /** Que fait cette touche sur l'accueil ? (pur, testable) */
    static int homeAction(int keyCode) {
        if (opensMenu(keyCode)) return KEY_MENU;
        if (CallKeysService.digitFor(keyCode) != null) return KEY_DIAL;        // 0-9, * et #
        if (keyCode == KeyEvent.KEYCODE_CALL) return KEY_CALL_LOG;            // touche verte
        if (keyCode == KeyEvent.KEYCODE_MENU                                  // touche « chat » (haut gauche)
                || keyCode == KeyEvent.KEYCODE_SOFT_LEFT
                || keyCode == KeyEvent.KEYCODE_ASSIST
                || keyCode == KeyEvent.KEYCODE_VOICE_ASSIST) return KEY_CONTACTS;
        return KEY_NONE;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (menuOpen()) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                showMenu(false);
                return true;
            }
            return super.onKeyDown(keyCode, event);
        }
        if (event.getRepeatCount() > 0) return super.onKeyDown(keyCode, event);
        switch (homeAction(keyCode)) {
            case KEY_MENU:
                showMenu(true);
                return true;
            case KEY_DIAL:
                startSafely(new Intent(Intent.ACTION_DIAL,
                        android.net.Uri.parse("tel:" + android.net.Uri.encode(CallKeysService.digitFor(keyCode)))));
                return true;
            case KEY_CALL_LOG:
                startSafely(new Intent(Intent.ACTION_VIEW).setType(android.provider.CallLog.Calls.CONTENT_TYPE));
                return true;
            case KEY_CONTACTS:
                Intent c = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS);
                if (!startSafely(c)) {
                    startSafely(new Intent(Intent.ACTION_VIEW, android.provider.ContactsContract.Contacts.CONTENT_URI));
                }
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    private boolean startSafely(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Seule la touche OK (centre / Entrée) ouvre le menu (pur, testable). */
    static boolean opensMenu(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER;
    }

    @Override
    public void onBackPressed() {
        if (menuOpen()) showMenu(false);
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
        String kosherText = Policy.kosherText(this);
        boolean showBadge = Policy.badgeOn(this) && !kosherText.isEmpty();
        badge.setVisibility(showBadge ? View.VISIBLE : View.GONE);
        if (showBadge) badge.setText(kosherText);
        softKeys.setVisibility(Policy.softLabels(this) ? View.VISIBLE : View.GONE);
        loadApps();
        showMenu(false);
        // En arrière-plan : fermer les applis quittées, et réappliquer les interdictions.
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            Policy.closeBackgroundApps(app);
            Policy.enforceRotation(app);
            Policy.enforceNow(app);
        }, "home-cleanup").start();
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

    /** Surbrillance de l'appli sélectionnée : carré arrondi lumineux (focus / appui). */
    private android.graphics.drawable.StateListDrawable selector() {
        GradientDrawable on = new GradientDrawable();
        on.setColor(Color.parseColor("#40FFFFFF"));
        on.setCornerRadius(dp(18));
        on.setStroke(dp(2), Color.parseColor("#CCFFFFFF"));
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, on);
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{android.R.attr.state_selected}, on);
        s.addState(new int[]{}, new GradientDrawable());
        return s;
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
        Set<String> settingsApps = Policy.settingsPackages(this);
        for (String p : base) {
            if (p.equals(getPackageName())) continue;
            if (settingsApps.contains(p)) continue;        // Paramètres Android : seulement via le Manager
            if (discreet.contains(p)) continue;            // les discrètes ne sont pas dans le menu
            if (Policy.isBlocked(this, p)) continue;       // Chrome, Play, YouTube… jamais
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

        // Entrées spéciales à la fin, comme des applis.
        if (Policy.notifInMenu(this)) {
            list.add(new App(ITEM_NOTIFS, getString(R.string.notifications),
                    getDrawable(android.R.drawable.ic_popup_reminder)));
        }
        list.add(new App(ITEM_MANAGER, getString(R.string.manager),
                getDrawable(android.R.drawable.ic_menu_manage)));
        apps = list;

        int size = Policy.iconSize(this);
        grid.setNumColumns(columnsFor(size));
        grid.setAdapter(new Adapter(iconDpFor(size)));
    }

    private void open(App a) {
        if (ITEM_MANAGER.equals(a.pkg)) {
            askPinThenSettings();
            return;
        }
        if (ITEM_NOTIFS.equals(a.pkg)) {
            startActivity(new Intent(this, NotificationsActivity.class));
            return;
        }
        Intent i = getPackageManager().getLaunchIntentForPackage(a.pkg);
        if (i != null) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        }
    }

    // ---- taille d'icônes : fonctions pures, testables (petit = plus de colonnes) ----
    static int columnsFor(int size) { return size <= 0 ? 5 : size >= 2 ? 3 : 4; }
    static int iconDpFor(int size) { return size <= 0 ? 40 : size >= 2 ? 64 : 52; }

    // ------------------------------------------------------------ Manager (code PIN)

    private void askPinThenSettings() {
        if (!Policy.hasPin(this)) {     // jamais d'accès sans code
            Toast.makeText(this, R.string.need_pin, Toast.LENGTH_LONG).show();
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
            if (a.special()) {
                // Icône ronde claire pour Manager / Notifications, comme une appli.
                GradientDrawable round = new GradientDrawable();
                round.setShape(GradientDrawable.OVAL);
                round.setColor(Color.parseColor("#E8EEFF"));
                icon.setBackground(round);
                int p = dp(iconDp / 5);
                icon.setPadding(p, p, p, p);
            } else {
                icon.setBackground(null);
                icon.setPadding(0, 0, 0, 0);
            }
            ((TextView) cell.getChildAt(1)).setText(a.label);
            cell.setContentDescription(a.label);
            return cell;
        }
    }
}
