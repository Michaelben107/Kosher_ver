package com.qin.gardien;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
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
import android.widget.EditText;
import android.widget.FrameLayout;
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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Écran d'accueil façon téléphone à touches (Nokia), sur le fond d'écran du téléphone.
 *
 * Accueil : horloge et date. OK ou glisser vers le haut : le menu (grille d'icônes,
 * sans titre, depuis le haut). Glisser vers le bas : petit volet avec Bluetooth et
 * lampe torche seulement (pas de Wi-Fi). « מתקדם » est une appli de la grille,
 * protégée par le code, qui contient les autres applis et les réglages.
 * Mode « bouger » (depuis מתקדם) : on choisit une appli, puis sa nouvelle place.
 */
public class Launcher extends KeyActivity {

    /** Entrées spéciales de la grille (pas de vraies applis). */
    static final String ITEM_MANAGER = "@manager";
    static final String ITEM_NOTIFS = "@notifs";
    static final String ITEM_PHONE = "@phone";
    static final String ITEM_LUACH = "@luach";
    static final String ITEM_SIDDUR = "@siddur";
    static final String ITEM_CALENDAR = "@hcal";
    static final String ITEM_TEHILLIM = "@tehillim";
    static final String ITEM_CONTACTS = "@contacts";
    static final String ITEM_CAMERA = "@camera";
    static final String ITEM_GALLERY = "@gallery";
    /** Extra : ouvrir le menu en mode « bouger ». */
    static final String EXTRA_ARRANGE = "arrange";
    /** Répertoire sans Google, ouvert par la touche « chat ». */
    static final String CONTACTS_APP = "org.fossify.contacts";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView clock;
    private TextView date;
    private TextView badge;
    private LinearLayout softKeys;
    private GridView grid;
    private final AppGrid.Adapter adapter = new AppGrid.Adapter(this);
    private LinearLayout homeView;
    private FrameLayout menuFrame;
    private ImageView menuPhoto;
    private View menuScrim;
    private LinearLayout menuView;
    private TextView missedView;
    private CallBanner callBanner;
    private TextView agendaView;
    private android.database.ContentObserver callLogWatcher;
    /** Rangement lancé par un appui long dans le menu (fini dès qu'on pose l'appli). */
    private boolean arrangeOnce;
    private TextView arrangeBar;
    private LinearLayout panel;
    private TextView btButton;
    private TextView torchButton;
    private TextView silentButton;
    private GestureDetector gestures;
    private boolean arrange;
    private boolean torchOn;
    private String torchId;
    private android.database.ContentObserver qsWatcher;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            clock.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
            date.setText(new SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(new Date())
                    + "\n" + hebrewDateToday());
            handler.postDelayed(this, 10_000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        // Accueil = le fond d'écran du téléphone (le même que l'écran verrouillé) ; le menu a son propre fond.
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.TRANSPARENT);

        buildHome(root);
        buildMenu(root);
        buildPanel(root);
        setContentView(root);
        arrange = getIntent().getBooleanExtra(EXTRA_ARRANGE, false);

        gestures = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 == null || e2 == null || menuOpen()) return false;
                float dy = e2.getY() - e1.getY();
                if (Math.abs(vy) < 150 || Math.abs(dy) < dp(60)) return false;
                if (dy < 0) {                       // vers le haut
                    if (panelOpen()) showPanel(false);
                    else showMenu(true);
                } else if (!panelOpen()) {          // vers le bas
                    showPanel(true);
                }
                return true;
            }
        });
        setupTorch();
        grantBluetooth();
        new Thread(() -> Policy.grantPhonePermissions(getApplicationContext()), "grant-phone").start();
        qsWatcher = Policy.watchQsTiles(this);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        arrange = intent.getBooleanExtra(EXTRA_ARRANGE, false);
    }

    // ------------------------------------------------------------ accueil

    private void buildHome(FrameLayout parent) {
        homeView = new LinearLayout(this);
        homeView.setOrientation(LinearLayout.VERTICAL);
        homeView.setGravity(Gravity.CENTER_HORIZONTAL);
        homeView.setPadding(dp(24), dp(64), dp(24), dp(16));
        parent.addView(homeView, new FrameLayout.LayoutParams(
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

        // Appel en cours : bandeau vert pour revenir à l'appel (toucher ou touche verte)
        callBanner = new CallBanner(this);
        callBanner.setFocusable(false);
        LinearLayout.LayoutParams cbl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cbl.topMargin = dp(18);
        homeView.addView(callBanner, cbl);

        // Appel manqué : bien visible sur l'accueil (touche verte ou toucher = journal d'appels)
        missedView = new TextView(this);
        missedView.setTextColor(Color.WHITE);
        missedView.setTextSize(17);
        missedView.setGravity(Gravity.CENTER);
        missedView.setCompoundDrawablePadding(dp(10));
        GradientDrawable red = new GradientDrawable();
        red.setColor(Color.parseColor("#E6D64545"));
        red.setCornerRadius(dp(999));
        missedView.setBackground(red);
        missedView.setPadding(dp(18), dp(10), dp(18), dp(10));
        missedView.setVisibility(View.GONE);
        missedView.setOnClickListener(v -> startSafely(new Intent(this, CallLogActivity.class)));
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ml.topMargin = dp(18);
        homeView.addView(missedView, ml);

        // Prochain rendez-vous d'aujourd'hui (לוח עברי)
        agendaView = new TextView(this);
        agendaView.setTextColor(Color.WHITE);
        agendaView.setTextSize(16);
        agendaView.setGravity(Gravity.CENTER);
        agendaView.setShadowLayer(6, 0, 1, 0x99000000);
        agendaView.setBackground(pill());
        agendaView.setPadding(dp(18), dp(8), dp(18), dp(8));
        agendaView.setVisibility(View.GONE);
        agendaView.setOnClickListener(v -> startSafely(new Intent(this, LuachActivity.class)));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        al.topMargin = dp(12);
        homeView.addView(agendaView, al);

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

    // ------------------------------------------------------------ menu plein écran (sans titre)

    private void buildMenu(FrameLayout parent) {
        // Le menu a son propre fond, au choix : couleur, fond d'écran du téléphone ou photo.
        menuFrame = new FrameLayout(this);
        menuFrame.setVisibility(View.GONE);
        parent.addView(menuFrame, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        menuPhoto = new ImageView(this);
        menuPhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
        menuFrame.addView(menuPhoto, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        menuScrim = new View(this);
        menuScrim.setBackgroundColor(0x80000000);
        menuFrame.addView(menuScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        menuView = new LinearLayout(this);
        menuView.setOrientation(LinearLayout.VERTICAL);
        menuView.setPadding(dp(12), dp(30), dp(12), dp(10));
        menuFrame.addView(menuView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Bandeau visible seulement en mode « bouger ».
        arrangeBar = new TextView(this);
        arrangeBar.setText(R.string.arrange_hint);
        arrangeBar.setTextColor(Color.parseColor("#FFD54F"));
        arrangeBar.setTextSize(15);
        arrangeBar.setGravity(Gravity.CENTER);
        arrangeBar.setPadding(0, 0, 0, dp(10));
        arrangeBar.setVisibility(View.GONE);
        menuView.addView(arrangeBar);

        grid = AppGrid.make(this);
        grid.setOnItemClickListener((p, v, pos, id) -> {
            if (arrange) arrangeTap(pos);
            else open(adapter.items.get(pos));
        });
        // Appui long (OK ou doigt) sur une appli : on la déplace avec les flèches, OK pour la poser.
        grid.setOnItemLongClickListener((p, v, pos, id) -> {
            if (!arrange) {
                arrange = true;
                arrangeOnce = true;
            }
            adapter.picked = pos;
            arrangeBar.setText(R.string.arrange_move_hint);
            arrangeBar.setVisibility(View.VISIBLE);
            adapter.notifyDataSetChanged();
            return true;
        });
        grid.setOnKeyListener((v, code, ev) -> {
            if (!arrange || adapter.picked < 0 || ev.getAction() != KeyEvent.ACTION_DOWN) return false;
            int step = moveStep(code, grid.getNumColumns(), grid.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL);
            if (step == 0) return false;
            int to = adapter.picked + step;
            if (to < 0 || to >= adapter.items.size()) return true;
            java.util.Collections.swap(adapter.items, adapter.picked, to);
            adapter.picked = to;
            adapter.notifyDataSetChanged();
            grid.setSelection(to);
            return true;
        });
        menuView.addView(grid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private boolean menuOpen() {
        return menuFrame != null && menuFrame.getVisibility() == View.VISIBLE;
    }

    private String menuBgKey;
    private android.graphics.Bitmap menuBgBitmap;

    /** Applique le fond choisi pour le menu (couleur, fond d'écran du téléphone, photo). */
    private void applyMenuBackground() {
        String key = Backgrounds.menuKey(this);
        android.graphics.Bitmap photo = Backgrounds.PHOTO.equals(key) ? Backgrounds.loadMenuPhoto(this) : null;
        if (Backgrounds.isPicture(key)) {            // photo intégrée ou fond dessiné (Jérusalem…)
            if (!key.equals(menuBgKey) || menuBgBitmap == null) {
                int[] s = Backgrounds.screen(this);
                menuBgBitmap = Backgrounds.render(this, key, s[0], s[1]);
                menuBgKey = key;
            }
            menuFrame.setBackground(null);
            menuPhoto.setImageBitmap(menuBgBitmap);
            menuPhoto.setVisibility(View.VISIBLE);
            menuScrim.setBackgroundColor(0x40000000);
            menuScrim.setVisibility(View.VISIBLE);
        } else if (photo != null) {
            menuScrim.setBackgroundColor(0x80000000);
            menuFrame.setBackground(null);
            menuPhoto.setImageBitmap(photo);
            menuPhoto.setVisibility(View.VISIBLE);
            menuScrim.setVisibility(View.VISIBLE);
        } else if (Backgrounds.WALLPAPER.equals(key)) {
            menuScrim.setBackgroundColor(0x80000000);
            menuFrame.setBackground(null);          // le fond d'écran du téléphone, assombri
            menuPhoto.setImageDrawable(null);
            menuPhoto.setVisibility(View.GONE);
            menuScrim.setVisibility(View.VISIBLE);
        } else {
            menuFrame.setBackground(Backgrounds.drawable(Backgrounds.isColor(key) ? key : "blue"));
            menuPhoto.setImageDrawable(null);
            menuPhoto.setVisibility(View.GONE);
            menuScrim.setVisibility(View.GONE);
        }
    }

    /** Déplacement d'une appli dans la grille selon la flèche (pur, testable). */
    static int moveStep(int keyCode, int columns, boolean rtl) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT: return rtl ? 1 : -1;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return rtl ? -1 : 1;
            case KeyEvent.KEYCODE_DPAD_UP: return -columns;
            case KeyEvent.KEYCODE_DPAD_DOWN: return columns;
            default: return 0;
        }
    }

    private void showMenu(boolean open) {
        if (menuFrame == null || homeView == null) return;
        if (open) showPanel(false);
        menuFrame.setVisibility(open ? View.VISIBLE : View.GONE);
        homeView.setVisibility(open ? View.GONE : View.VISIBLE);
        if (open && arrange) arrangeBar.setText(adapter.picked >= 0 ? R.string.arrange_move_hint : R.string.arrange_hint);
        arrangeBar.setVisibility(open && arrange ? View.VISIBLE : View.GONE);
        if (open) {
            grid.setSelection(0);
            grid.requestFocus();
        }
    }

    // ------------------------------------------------------------ mode « bouger »

    /** 1er appui : on choisit l'appli. 2e appui : elle va à cette place. */
    private void arrangeTap(int pos) {
        if (adapter.picked < 0) {
            adapter.picked = pos;
            arrangeBar.setText(R.string.arrange_move_hint);
            adapter.notifyDataSetChanged();
            return;
        }
        List<String> keys = new ArrayList<>();
        for (AppGrid.Item it : adapter.items) keys.add(it.pkg);
        List<String> order = MenuOrder.moved(keys, adapter.picked, pos);
        MenuOrder.save(this, order);
        adapter.picked = -1;
        if (arrangeOnce) endArrange();
        else arrangeBar.setText(R.string.arrange_hint);
        loadApps();
        grid.setSelection(pos);
        Toast.makeText(this, R.string.adv_saved, Toast.LENGTH_SHORT).show();
    }

    private void endArrange() {
        arrange = false;
        arrangeOnce = false;
        adapter.picked = -1;
        Intent cleared = new Intent(getIntent());
        cleared.removeExtra(EXTRA_ARRANGE);
        setIntent(cleared);
        arrangeBar.setVisibility(View.GONE);
        adapter.notifyDataSetChanged();
    }

    // ------------------------------------------------------------ volet du haut : Bluetooth + lampe

    private void buildPanel(FrameLayout parent) {
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setGravity(Gravity.CENTER);
        panel.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        GradientDrawable card = new GradientDrawable();
        card.setColor(Color.parseColor("#E616233F"));
        card.setCornerRadii(new float[]{0, 0, 0, 0, dp(24), dp(24), dp(24), dp(24)});
        panel.setBackground(card);
        panel.setPadding(dp(8), dp(36), dp(8), dp(22));
        panel.setVisibility(View.GONE);

        // רטט · שקט · פנס (le Bluetooth n'y est plus : on ne pouvait rien y faire)
        btButton = panelButton(R.drawable.ic_bluetooth, getString(R.string.panel_bluetooth));
        btButton.setOnClickListener(v -> toggleBluetooth());
        torchButton = panelButton(R.drawable.ic_torch, getString(R.string.panel_torch));
        torchButton.setOnClickListener(v -> toggleTorch());
        silentButton = panelButton(R.drawable.ic_silent, getString(R.string.panel_silent));
        silentButton.setOnClickListener(v -> toggleSilent());
        vibrateButton = panelButton(R.drawable.ic_vibrate, getString(R.string.panel_vibrate));
        vibrateButton.setOnClickListener(v -> toggleVibrate());
        panel.addView(vibrateButton, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        panel.addView(silentButton, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        panel.addView(torchButton, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // Les notifications (le volet d'Android est fermé : on les lit ici)
        notifButton = panelButton(R.drawable.ic_bell, getString(R.string.notifications));
        notifButton.setOnClickListener(v -> {
            showPanel(false);
            startSafely(new Intent(this, NotificationsActivity.class));
        });
        panel.addView(notifButton, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        parent.addView(panel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
    }

    private TextView notifButton;
    private TextView vibrateButton;

    private TextView panelButton(int icon, String label) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(Color.WHITE);
        t.setTextSize(14);
        t.setGravity(Gravity.CENTER);
        t.setFocusable(true);
        t.setCompoundDrawablePadding(dp(8));
        t.setPadding(dp(6), dp(8), dp(6), dp(8));
        t.setBackground(AppGrid.selector(this));
        t.setTag(icon);
        return t;
    }

    /** Icône ronde : allumée = claire, éteinte = sombre. */
    private void paintPanelButton(TextView t, boolean on) {
        android.graphics.drawable.Drawable ic = getDrawable((Integer) t.getTag()).mutate();
        ic.setTint(on ? Color.parseColor("#16233F") : Color.WHITE);
        GradientDrawable round = new GradientDrawable();
        round.setShape(GradientDrawable.OVAL);
        round.setColor(on ? Color.parseColor("#E8EEFF") : Color.parseColor("#33FFFFFF"));
        int size = dp(56), pad = dp(14);
        android.graphics.drawable.LayerDrawable d =
                new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{round, ic});
        d.setLayerInset(1, pad, pad, pad, pad);
        d.setBounds(0, 0, size, size);
        t.setCompoundDrawables(null, d, null, null);
    }

    private boolean panelOpen() {
        return panel != null && panel.getVisibility() == View.VISIBLE;
    }

    /** Ouvre le vrai volet Android (lampe, Bluetooth, מתקדם). */
    @SuppressWarnings({"WrongConstant", "JavaReflectionMemberAccess"})
    private boolean expandSystemQs() {
        try {
            Object sb = getSystemService("statusbar");
            sb.getClass().getMethod("expandSettingsPanel").invoke(sb);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void showPanel(boolean open) {
        if (panel == null) return;
        if (open && !Policy.shadeBlocked(this) && expandSystemQs()) return;
        if (open) {
            refreshPanel();
            // Tactile bloqué : pas de bouton « התראות » (les notifications sont cachées)
            notifButton.setVisibility(Policy.touchLocked(this) ? View.GONE : View.VISIBLE);
            panel.setVisibility(View.VISIBLE);
            vibrateButton.requestFocus();
        } else {
            panel.setVisibility(View.GONE);
        }
    }

    private void refreshPanel() {
        paintPanelButton(btButton, bluetoothOn());
        paintPanelButton(torchButton, torchOn);
        paintPanelButton(silentButton, ringer() == android.media.AudioManager.RINGER_MODE_SILENT);
        paintPanelButton(vibrateButton, ringer() == android.media.AudioManager.RINGER_MODE_VIBRATE);
        paintPanelButton(notifButton, false);
    }

    private BluetoothAdapter bluetooth() {
        BluetoothManager m = getSystemService(BluetoothManager.class);
        return m == null ? null : m.getAdapter();
    }

    private boolean bluetoothOn() {
        BluetoothAdapter a = bluetooth();
        try {
            return a != null && a.isEnabled();
        } catch (SecurityException e) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private void toggleBluetooth() {
        BluetoothAdapter a = bluetooth();
        if (a == null) return;
        boolean on = bluetoothOn();
        boolean ok;
        try {
            ok = on ? a.disable() : a.enable();
        } catch (SecurityException e) {
            ok = false;
        }
        if (!ok && !on) {
            // Pas le droit d'allumer directement : la petite fenêtre Android « Activer le Bluetooth ? »
            startSafely(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
        }
        handler.postDelayed(this::refreshPanel, 800);
        handler.postDelayed(this::refreshPanel, 2500);
    }

    /** Le propriétaire de l'appareil s'accorde lui-même le droit d'allumer le Bluetooth. */
    private void grantBluetooth() {
        if (android.os.Build.VERSION.SDK_INT < 31 || !Policy.isOwner(this)) return;
        try {
            Policy.dpm(this).setPermissionGrantState(Policy.admin(this), getPackageName(),
                    Manifest.permission.BLUETOOTH_CONNECT,
                    android.app.admin.DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED);
        } catch (RuntimeException ignored) {
        }
    }

    private void setupTorch() {
        CameraManager cm = getSystemService(CameraManager.class);
        if (cm == null) return;
        try {
            for (String id : cm.getCameraIdList()) {
                Boolean flash = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(flash)) {
                    torchId = id;
                    break;
                }
            }
            cm.registerTorchCallback(new CameraManager.TorchCallback() {
                @Override
                public void onTorchModeChanged(String cameraId, boolean enabled) {
                    if (cameraId.equals(torchId)) {
                        torchOn = enabled;
                        if (panelOpen()) refreshPanel();
                    }
                }
            }, handler);
        } catch (Exception ignored) {
        }
    }

    private void toggleTorch() {
        CameraManager cm = getSystemService(CameraManager.class);
        if (cm == null || torchId == null) return;
        try {
            cm.setTorchMode(torchId, !torchOn);
        } catch (Exception ignored) {
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        return gestures != null && gestures.onTouchEvent(e);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        // Les gestes marchent aussi par-dessus l'horloge et le volet.
        if (!menuOpen() && gestures != null) gestures.onTouchEvent(e);
        return super.dispatchTouchEvent(e);
    }

    // ------------------------------------------------------------ touches

    // Actions des touches sur l'accueil, comme un téléphone à touches.
    static final int KEY_NONE = 0, KEY_MENU = 1, KEY_DIAL = 2, KEY_CALL_LOG = 3, KEY_CONTACTS = 4, KEY_PANEL = 5;

    /** Que fait cette touche sur l'accueil ? (pur, testable) */
    static int homeAction(int keyCode) {
        if (opensMenu(keyCode)) return KEY_MENU;
        if (CallKeysService.digitFor(keyCode) != null) return KEY_DIAL;        // 0-9, * et #
        if (keyCode == KeyEvent.KEYCODE_CALL) return KEY_CALL_LOG;            // touche verte
        if (keyCode == KeyEvent.KEYCODE_MENU                                  // touche « chat » (haut gauche)
                || keyCode == KeyEvent.KEYCODE_SOFT_LEFT
                || keyCode == KeyEvent.KEYCODE_ASSIST
                || keyCode == KeyEvent.KEYCODE_VOICE_ASSIST) return KEY_CONTACTS;
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP) return KEY_PANEL;            // flèche haut = volet (lampe, Bluetooth…)
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) return KEY_CONTACTS;       // flèche bas = contacts
        return KEY_NONE;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (menuOpen()) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                onBackPressed();
                return true;
            }
            return super.onKeyDown(keyCode, event);
        }
        if (panelOpen()) {
            if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                showPanel(false);
                return true;
            }
            return super.onKeyDown(keyCode, event);   // flèches + OK dans le volet
        }
        if (keyCode == KeyEvent.KEYCODE_POUND) {
            // # : appui long = silencieux / sonnerie ; appui court = composer « # » (au relâchement).
            if (event.getRepeatCount() == 0) {
                event.startTracking();
                poundLong = false;
            }
            return true;
        }
        if (event.getRepeatCount() > 0) {
            if (heldDigit != null && event.isLongPress()) speedDial();
            return super.onKeyDown(keyCode, event);
        }
        // Appel en cours : ▲ choisit le bandeau vert « חזרה לשיחה », OK y retourne (sans toucher l'écran).
        if (callBanner != null && callBanner.getVisibility() == View.VISIBLE && Calls.ongoing() != null) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP && !callBanner.isSelected()) {
                callBanner.setSelected(true);
                return true;
            }
            if (callBanner.isSelected()) {
                if (opensMenu(keyCode)) {
                    callBanner.setSelected(false);
                    Calls.openCallScreen(this);
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_BACK) {
                    callBanner.setSelected(false);
                    return true;
                }
            }
        } else if (callBanner != null && callBanner.isSelected()) {
            callBanner.setSelected(false);
        }
        switch (homeAction(keyCode)) {
            case KEY_MENU:
                showMenu(true);
                return true;
            case KEY_PANEL:
                showPanel(true);
                return true;
            case KEY_DIAL:
                String digit = CallKeysService.digitFor(keyCode);
                if (heldDigit != null) {                // deux touches tapées très vite : on garde les deux
                    openDialer(releaseHeld() + digit);
                } else if (SpeedDial.isKey(digit) && Calls.ongoing() == null) {
                    // 1 à 9 : appui long = חיוג מהיר ; appui court = composer (au relâchement).
                    heldDigit = digit;
                    handler.postDelayed(holdTimer, SpeedDial.HOLD_MS);
                } else {
                    openDialer(digit);
                }
                return true;
            case KEY_CALL_LOG:
                // Touche verte : retour à l'appel en cours ; sinon le journal d'appels.
                if (Calls.ongoing() != null) {
                    Calls.openCallScreen(this);
                    return true;
                }
                startSafely(new Intent(this, CallLogActivity.class));
                return true;
            case KEY_CONTACTS:
                // Nos « אנשי קשר », faits pour les touches.
                startSafely(new Intent(this, ContactsActivity.class));
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    private boolean poundLong;

    /** Touche 1 à 9 encore appuyée sur l'accueil (ni courte ni longue pour l'instant). */
    private String heldDigit;
    private final Runnable holdTimer = this::speedDial;

    private String releaseHeld() {
        handler.removeCallbacks(holdTimer);
        String d = heldDigit;
        heldDigit = null;
        return d;
    }

    private void speedDial() {
        String key = releaseHeld();
        if (key != null) SpeedDial.run(this, key);
    }

    private void openDialer(String digits) {
        startSafely(new Intent(this, DialerActivity.class).setData(
                android.net.Uri.fromParts("tel", digits, null)));
    }

    @Override
    public boolean onKeyLongPress(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_POUND && !menuOpen() && !panelOpen()) {
            poundLong = true;
            toggleSilent();
            return true;
        }
        return super.onKeyLongPress(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_POUND && !menuOpen() && !panelOpen()) {
            if (!poundLong && !event.isCanceled()) {
                startSafely(new Intent(this, DialerActivity.class).setData(android.net.Uri.fromParts("tel", "#", null)));
            }
            poundLong = false;
            return true;
        }
        if (heldDigit != null && heldDigit.equals(CallKeysService.digitFor(keyCode))) {
            String digit = releaseHeld();
            if (!event.isCanceled()) openDialer(digit);
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    private boolean isSilent() {
        return ringer() == android.media.AudioManager.RINGER_MODE_SILENT;
    }

    private int ringer() {
        android.media.AudioManager am = getSystemService(android.media.AudioManager.class);
        return am == null ? android.media.AudioManager.RINGER_MODE_NORMAL : am.getRingerMode();
    }

    /** רטט (vibreur, pas de sonnerie) ⇄ sonnerie normale. */
    private void toggleVibrate() {
        android.media.AudioManager am = getSystemService(android.media.AudioManager.class);
        if (am == null) return;
        boolean toVibrate = ringer() != android.media.AudioManager.RINGER_MODE_VIBRATE;
        try {
            am.setRingerMode(toVibrate ? android.media.AudioManager.RINGER_MODE_VIBRATE
                    : android.media.AudioManager.RINGER_MODE_NORMAL);
        } catch (SecurityException ignored) {
        }
        if (Policy.touchLocked(this)) LockQuiet.apply(this, true);   // garder les notifications cachées
        Toast.makeText(this, toVibrate ? R.string.vibrate_on : R.string.silent_off, Toast.LENGTH_SHORT).show();
        if (panelOpen()) refreshPanel();
    }

    /** Silencieux (on n'entend plus rien) ⇄ sonnerie normale. */
    private void toggleSilent() {
        android.media.AudioManager am = getSystemService(android.media.AudioManager.class);
        if (am == null) return;
        boolean toSilent = !isSilent();
        try {
            am.setRingerMode(toSilent ? android.media.AudioManager.RINGER_MODE_SILENT
                    : android.media.AudioManager.RINGER_MODE_NORMAL);
        } catch (SecurityException e) {
            // sans l'accès « Ne pas déranger » : au moins le vibreur (aucun son)
            try {
                am.setRingerMode(toSilent ? android.media.AudioManager.RINGER_MODE_VIBRATE
                        : android.media.AudioManager.RINGER_MODE_NORMAL);
            } catch (SecurityException ignored) {
            }
        }
        if (Policy.touchLocked(this)) LockQuiet.apply(this, true);   // garder les notifications cachées
        Toast.makeText(this, isSilent() ? R.string.silent_on : R.string.silent_off, Toast.LENGTH_SHORT).show();
        if (panelOpen()) refreshPanel();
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
        if (menuOpen() && arrange) {
            if (adapter.picked >= 0) {           // annuler : l'appli revient à sa place
                adapter.picked = -1;
                if (arrangeOnce) endArrange();
                else arrangeBar.setText(R.string.arrange_hint);
                loadApps();
            } else {
                endArrange();                    // fin du rangement
                showMenu(false);
            }
            return;
        }
        if (menuOpen()) showMenu(false);
        else if (panelOpen()) showPanel(false);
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
        if (arrangeOnce) endArrange();          // rangement par appui long laissé en cours
        adapter.picked = -1;
        applyMenuBackground();
        loadApps();
        showPanel(false);
        showMenu(arrange);
        refreshHomeInfo();
        if (callLogWatcher == null) {
            callLogWatcher = new android.database.ContentObserver(handler) {
                @Override
                public void onChange(boolean selfChange) {
                    refreshHomeInfo();
                }
            };
            try {
                getContentResolver().registerContentObserver(android.provider.CallLog.Calls.CONTENT_URI, true, callLogWatcher);
            } catch (RuntimeException ignored) {
            }
        }
        // En arrière-plan : fermer les applis quittées, et réappliquer les interdictions.
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            Policy.closeBackgroundApps(app);
            Policy.enforceRotation(app);
            Policy.enforceStatusIcons(app);
            Policy.enforceQsTiles(app);
            Policy.enforceNow(app);
            Policy.migrateBuiltins(app);
        }, "home-cleanup").start();
    }

    /** « כ״ט כסלו תשפ״ז » : la date hébraïque du jour, sous la date civile. */
    static String hebrewDateToday() {
        try {
            com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter f =
                    new com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter();
            f.setHebrewFormat(true);
            return f.format(new com.kosherjava.zmanim.hebrewcalendar.JewishCalendar(new Date()));
        } catch (RuntimeException e) {
            return "";
        }
    }

    /** Accueil : appels manqués (en rouge) et prochain rendez-vous du jour. */
    private void refreshHomeInfo() {
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            Calls.Missed m = Calls.missed(app);
            String agenda = nextEventToday(app);
            handler.post(() -> {
                boolean hide = Policy.touchLocked(Launcher.this);   // tactile bloqué : rien ne se voit
                if (m.count > 0 && !hide) {
                    android.graphics.drawable.Drawable ic = getDrawable(R.drawable.ic_missed).mutate();
                    ic.setTint(Color.WHITE);
                    ic.setBounds(0, 0, dp(22), dp(22));
                    missedView.setCompoundDrawablesRelative(ic, null, null, null);
                    missedView.setText(m.count == 1 ? getString(R.string.missed_one, m.who)
                            : getString(R.string.missed_many, m.count));
                    missedView.setVisibility(View.VISIBLE);
                } else {
                    missedView.setVisibility(View.GONE);
                }
                agendaView.setText(agenda);
                agendaView.setVisibility(agenda == null || hide ? View.GONE : View.VISIBLE);
                int badge = hide ? 0 : m.count;
                for (AppGrid.Item it : adapter.items) {
                    if (ITEM_PHONE.equals(it.pkg) && it.badge != badge) {
                        it.badge = badge;
                        adapter.notifyDataSetChanged();
                    }
                }
                missedCount = badge;
            });
        }, "home-info").start();
    }

    private int missedCount;

    /** « 15:00 רופא » : le prochain rendez-vous d'aujourd'hui (ou null). */
    static String nextEventToday(android.content.Context c) {
        java.util.Calendar now = java.util.Calendar.getInstance();
        int minuteNow = now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE);
        for (Events.Event e : Events.on(Events.load(c), now.get(java.util.Calendar.YEAR),
                now.get(java.util.Calendar.MONTH), now.get(java.util.Calendar.DAY_OF_MONTH))) {
            if (e.allDay()) return "● " + e.title;
            if (e.minute >= minuteNow - 30) return "● " + Events.time(e.minute) + "  " + e.title;
        }
        return null;
    }

    @Override
    protected void onDestroy() {
        if (qsWatcher != null) getContentResolver().unregisterContentObserver(qsWatcher);
        if (callLogWatcher != null) getContentResolver().unregisterContentObserver(callLogWatcher);
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        releaseHeld();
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
        Set<String> inVault = Policy.getSet(this, "discreet");

        List<String> pkgs = new ArrayList<>();
        Set<String> base = Policy.alwaysVisible(this);
        base.addAll(allow);
        Set<String> settingsApps = Policy.settingsPackages(this);
        // Notre « טלפון » remplace l'appli Téléphone d'origine dans le menu.
        Set<String> otherDialers = Policy.dialerPackages(this);
        otherDialers.remove(getPackageName());
        for (String p : base) {
            if (otherDialers.contains(p)) continue;
            if (p.equals(getPackageName())) continue;
            if (settingsApps.contains(p)) continue;        // Paramètres Android : seulement dans מתקדם
            if (inVault.contains(p)) continue;             // rangées dans מתקדם, pas dans le menu
            if (Policy.isBlocked(this, p)) continue;       // Chrome, Play, YouTube… jamais
            if (!pkgs.contains(p)) pkgs.add(p);
        }

        List<AppGrid.Item> list = new ArrayList<>();
        for (String p : pkgs) {
            if (pm.getLaunchIntentForPackage(p) == null) continue;
            try {
                list.add(new AppGrid.Item(p, pm.getApplicationLabel(pm.getApplicationInfo(p, 0)),
                        pm.getApplicationIcon(p)));
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        Collections.sort(list, Comparator.comparing(a -> a.label.toString().toLowerCase(Locale.ROOT)));

        // Entrées spéciales, comme des applis : טלפון en premier par défaut, puis לוח עברי.
        AppGrid.Item phoneItem = new AppGrid.Item(ITEM_PHONE, getString(R.string.phone_app), getDrawable(R.drawable.ic_phone));
        phoneItem.badge = missedCount;
        list.add(0, phoneItem);
        list.add(1, new AppGrid.Item(ITEM_CONTACTS, getString(R.string.soft_contacts), getDrawable(R.drawable.ic_contacts)));
        if (Policy.luachInMenu(this)) {
            list.add(new AppGrid.Item(ITEM_CALENDAR, getString(R.string.luach_app), getDrawable(R.drawable.ic_calendar)));
            // « זמנים » est dans le לוח עברי (OK sur un jour) : pas de deuxième icône.
        }
        if (Policy.seferInMenu(this)) {
            list.add(new AppGrid.Item(ITEM_SIDDUR, getString(R.string.siddur_app), getDrawable(R.drawable.ic_book)));
            list.add(new AppGrid.Item(ITEM_TEHILLIM, getString(R.string.tehillim_app), getDrawable(R.drawable.ic_tehillim)));
        }
        // Caméra et galerie simples (celles d'origine sont cachées : elles permettaient de partager)
        list.add(new AppGrid.Item(ITEM_CAMERA, getString(R.string.camera_app), getDrawable(R.drawable.ic_camera_app)));
        list.add(new AppGrid.Item(ITEM_GALLERY, getString(R.string.gallery_app), getDrawable(R.drawable.ic_gallery_app)));
        if (Policy.notifInMenu(this)) {
            list.add(new AppGrid.Item(ITEM_NOTIFS, getString(R.string.notifications),
                    getDrawable(android.R.drawable.ic_popup_reminder)));
        }
        // Mode caché : pas d'icône מתקדם (on l'ouvre avec *#code# dans le téléphone).
        if (!Policy.advancedHidden(this)) {
            list.add(new AppGrid.Item(ITEM_MANAGER, getString(R.string.manager), getDrawable(R.drawable.ic_lock)));
        }

        // Ordre choisi par l'utilisateur (mode « bouger »).
        Map<String, AppGrid.Item> byKey = new HashMap<>();
        List<String> keys = new ArrayList<>();
        for (AppGrid.Item it : list) {
            byKey.put(it.pkg, it);
            keys.add(it.pkg);
        }
        List<AppGrid.Item> sorted = new ArrayList<>();
        for (String k : MenuOrder.ordered(keys, MenuOrder.load(this))) sorted.add(byKey.get(k));
        adapter.items = sorted;
        AppGrid.apply(grid, adapter, Policy.iconSize(this));
    }

    private void open(AppGrid.Item a) {
        if (ITEM_MANAGER.equals(a.pkg)) {
            askPinThenVault();
            return;
        }
        if (ITEM_PHONE.equals(a.pkg)) {
            startSafely(new Intent(this, DialerActivity.class));
            return;
        }
        if (ITEM_CONTACTS.equals(a.pkg)) {
            startSafely(new Intent(this, ContactsActivity.class));
            return;
        }
        if (ITEM_CAMERA.equals(a.pkg)) {
            startSafely(new Intent(this, CameraActivity.class));
            return;
        }
        if (ITEM_GALLERY.equals(a.pkg)) {
            startSafely(new Intent(this, GalleryActivity.class));
            return;
        }
        if (ITEM_SIDDUR.equals(a.pkg) || ITEM_TEHILLIM.equals(a.pkg)) {
            startSafely(new Intent(this, SeferActivity.class).putExtra(SeferActivity.EXTRA_MODE,
                    ITEM_TEHILLIM.equals(a.pkg) ? SeferActivity.MODE_TEHILLIM : SeferActivity.MODE_SIDDUR));
            return;
        }
        if (ITEM_CALENDAR.equals(a.pkg)) {
            startSafely(new Intent(this, HebrewCalendarActivity.class));
            return;
        }
        if (ITEM_LUACH.equals(a.pkg)) {
            startSafely(new Intent(this, LuachActivity.class));
            return;
        }
        if (ITEM_NOTIFS.equals(a.pkg)) {
            startActivity(new Intent(this, NotificationsActivity.class));
            return;
        }
        Intent i = getPackageManager().getLaunchIntentForPackage(a.pkg);
        if (i != null) startSafely(i);
    }

    // ---- taille d'icônes : fonctions pures, testables (petit = plus de colonnes) ----
    static int columnsFor(int size) { return size <= 0 ? 5 : size >= 2 ? 3 : 4; }
    static int iconDpFor(int size) { return size <= 0 ? 40 : size >= 2 ? 64 : 52; }

    // ------------------------------------------------------------ מתקדם (code PIN)

    private void askPinThenVault() {
        startActivity(new Intent(this, PinActivity.class)
                .putExtra(PinActivity.EXTRA_TARGET, PinActivity.TARGET_VAULT));
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
