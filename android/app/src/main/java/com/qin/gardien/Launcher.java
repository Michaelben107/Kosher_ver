package com.qin.gardien;

import android.Manifest;
import android.app.Activity;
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
    static final String ITEM_CLAUDE = "@claude";
    static final String ITEM_CHATGPT = "@chatgpt";
    /** Extra : ouvrir le menu en mode « bouger ». */
    static final String EXTRA_ARRANGE = "arrange";
    /** Répertoire sans Google, ouvert par la touche « chat ». */
    static final String CONTACTS_APP = "org.fossify.contacts";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView clock;
    private TextView date;
    private TextView badge;
    private FrameLayout softKeys;
    private GridView grid;
    private final AppGrid.Adapter adapter = new AppGrid.Adapter(this);
    private LinearLayout homeView;
    private FrameLayout menuFrame;
    private ImageView menuPhoto;
    private View menuScrim;
    private LinearLayout menuView;
    private MissedBanner missedView;
    private ImageView homeArt;
    private View panelScrim;
    private TextView hebrewDate;
    private TextView menuTitle;
    private TextView menuCount;
    private FrameLayout menuFoot;
    private CallBanner callBanner;
    private TextView agendaView;
    private android.database.ContentObserver callLogWatcher;
    /** Rangement lancé par un appui long dans le menu (fini dès qu'on pose l'appli). */
    private boolean arrangeOnce;
    private TextView arrangeBar;
    private LinearLayout panel;
    private LinearLayout torchButton;
    private LinearLayout silentButton;
    private GestureDetector gestures;
    private boolean arrange;
    private boolean torchOn;
    private String torchId;
    private android.database.ContentObserver qsWatcher;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            clock.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
            date.setText(new SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(
                    Locale.getDefault(), "EEEEdMMMM"), Locale.getDefault()).format(new Date()));
            hebrewDate.setText(hebrewDateToday());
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

    @Override
    protected boolean showsWallpaper() {
        return true;
    }

    private void buildHome(FrameLayout parent) {
        // Le dessin de Jérusalem du thème, tant qu'aucun autre fond n'a été choisi.
        homeArt = new ImageView(this);
        homeArt.setScaleType(ImageView.ScaleType.FIT_XY);
        parent.addView(homeArt, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        homeView = new LinearLayout(this);
        homeView.setOrientation(LinearLayout.VERTICAL);
        homeView.setGravity(Gravity.CENTER_HORIZONTAL);
        float textScale = Ui.textScale(Policy.textSize(this));
        homeView.setPadding(dp(8), Ui.dp(this, 30 / textScale), dp(8), dp(8));
        parent.addView(homeView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        clock = Ui.text(this, "", 60 / textScale, Ui.TEXT);       // déjà géante : elle ne grandit pas
        clock.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        clock.setIncludeFontPadding(false);
        clock.setTextDirection(View.TEXT_DIRECTION_LTR);
        homeView.addView(clock);
        date = Ui.text(this, "", 15, Ui.TEXT);
        date.setTypeface(Ui.medium());
        date.setPadding(0, dp(8), 0, 0);
        homeView.addView(date);
        hebrewDate = Ui.text(this, "", 15, Ui.ACCENT);
        hebrewDate.setTypeface(Ui.medium());
        homeView.addView(hebrewDate);
        for (TextView t : new TextView[]{clock, date, hebrewDate}) t.setGravity(Gravity.CENTER);

        // Appel en cours : bandeau vert pour revenir à l'appel (toucher ou touche verte)
        callBanner = new CallBanner(this);
        callBanner.setFocusable(false);
        homeView.addView(callBanner, bannerParams());
        // Appel manqué : au milieu de l'accueil, sous la date (touche verte ou toucher = journal d'appels)
        missedView = new MissedBanner(this);
        missedView.big();
        missedView.setFocusable(false);
        homeView.addView(missedView, bannerParams());

        badge = homePill(13);
        homeView.addView(badge, pillParams(9));
        // Prochain rendez-vous d'aujourd'hui (לוח עברי)
        agendaView = homePill(13);
        agendaView.setVisibility(View.GONE);
        agendaView.setOnClickListener(v -> startSafely(new Intent(this, LuachActivity.class)));
        agendaView.setFocusable(false);   // la touche OK reste au menu
        homeView.addView(agendaView, pillParams(7));

        homeView.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1f));

        // Rappel des touches, tout en bas (comme un Nokia).
        softKeys = new FrameLayout(this);
        homeView.addView(softKeys, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private LinearLayout.LayoutParams bannerParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        return lp;
    }

    private LinearLayout.LayoutParams pillParams(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.tall(this, 26));
        lp.topMargin = dp(top);
        return lp;
    }

    private TextView homePill(float sp) {
        TextView t = Ui.text(this, "", sp, Ui.TEXT);
        t.setTypeface(Ui.medium());
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(dp(10), 0, dp(10), 0);
        return t;
    }

    /** Couleurs de l'accueil : celles du thème sur son dessin, ou du blanc ombré sur un autre fond. */
    private void paintHome() {
        boolean art = Backgrounds.homeIsThemeArt(this);
        Ui.Palette p = art ? Ui.palette() : Ui.NIGHT;
        if (art && homeArt.getDrawable() == null) {
            android.util.DisplayMetrics m = getResources().getDisplayMetrics();
            homeArt.setImageBitmap(WallpaperArt.theme(m.widthPixels, m.widthPixels * 604 / 480, Ui.day));
        }
        homeArt.setVisibility(art ? View.VISIBLE : View.GONE);
        int glass = Ui.alpha(p == Ui.DAY ? Ui.WHITE : Ui.NIGHT.bar, 0xC7);
        clock.setTextColor(p.text);
        date.setTextColor(p.text);
        hebrewDate.setTextColor(p.gold);
        for (TextView t : new TextView[]{clock, date, hebrewDate}) {
            t.setShadowLayer(art ? 0 : 6, 0, art ? 0 : 1, 0x99000000);
        }
        for (TextView t : new TextView[]{badge, agendaView}) {
            GradientDrawable g = Ui.shape(this, glass, 999);
            g.setStroke(dp(1), Ui.alpha(p.sub, 0x66));
            t.setBackground(g);
            t.setTextColor(p.text);
        }
        softKeys.removeAllViews();
        LinearLayout help = new LinearLayout(this);
        help.setOrientation(LinearLayout.VERTICAL);
        help.setBackground(Ui.shape(this, glass, 12));
        help.setPadding(dp(9), dp(7), dp(9), dp(7));
        help.addView(helpRow(p, helpItem(p, 0, R.string.menu_open, v -> showMenu(true)),
                helpItem(p, R.drawable.ic_down, R.string.soft_contacts,
                        v -> startSafely(new Intent(this, ContactsActivity.class)))));
        LinearLayout second = helpRow(p, helpItem(p, R.drawable.ic_up, R.string.soft_quick, v -> showPanel(true)),
                helpItem(p, R.drawable.ic_call, R.string.call_log,
                        v -> startSafely(new Intent(this, CallLogActivity.class))));
        second.setPadding(0, dp(6), 0, 0);
        help.addView(second);
        softKeys.addView(help);
    }

    private LinearLayout helpRow(Ui.Palette p, View a, View b) {
        LinearLayout r = new LinearLayout(this);
        r.addView(a, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return r;
    }

    /** [touche] ce qu'elle fait (icon 0 = la touche OK). */
    private View helpItem(Ui.Palette p, int icon, int label, View.OnClickListener click) {
        LinearLayout item = new LinearLayout(this);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setOnClickListener(click);
        item.setFocusable(false);
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.tall(this, 27), Ui.tall(this, 20));
        kl.setMarginEnd(dp(6));
        if (icon == 0) {
            item.addView(Ui.keyCap(this, "OK", p), kl);
        } else {
            ImageView iv = new ImageView(this);
            iv.setImageResource(icon);
            iv.setColorFilter(icon == R.drawable.ic_call ? p.greenText : p.text);
            iv.setPadding(0, dp(4), 0, dp(4));
            iv.setBackground(Ui.keyCap(this, "", p).getBackground());
            item.addView(iv, kl);
        }
        TextView t = Ui.text(this, getString(label), 12, p.text);
        // Deux aides par ligne : la moitié de la largeur, moins les marges et la touche dessinée.
        Ui.fit(t, 12, getResources().getDisplayMetrics().widthPixels / 2 - Ui.tall(this, 27) - dp(8 + 9 + 6 + 2));
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        item.addView(t);
        return item;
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

        menuFrame.addView(menuView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // En haut : le titre et le nombre d'applis ; en mode « bouger », l'explication en doré.
        FrameLayout top = new FrameLayout(this);
        menuHead = Ui.header(this, getString(R.string.menu_open), "");
        menuTitle = (TextView) menuHead.getChildAt(0);
        menuCount = (TextView) menuHead.getChildAt(1);
        top.addView(menuHead, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        arrangeBar = Ui.text(this, "", 13, Ui.ACCENT);
        arrangeBar.setTypeface(Ui.medium());
        arrangeBar.setGravity(Gravity.CENTER);
        arrangeBar.setVisibility(View.GONE);
        top.addView(arrangeBar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        menuView.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.tall(this, 36)));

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
            showArrangeBar(true);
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
        menuView.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        menuFoot = new FrameLayout(this);
        menuView.addView(menuFoot);
    }

    private LinearLayout menuHead;

    /** Haut et bas du menu : le titre et l'aide, ou l'explication du déplacement. */
    private void showArrangeBar(boolean on) {
        Ui.Palette p = adapter.colors;
        menuTitle.setTextColor(p.text);
        menuCount.setTextColor(p.sub);
        menuHead.setVisibility(on ? View.INVISIBLE : View.VISIBLE);
        arrangeBar.setVisibility(on ? View.VISIBLE : View.GONE);
        arrangeBar.setTextColor(p.gold);
        boolean moving = on && adapter.picked >= 0;
        if (on) {
            arrangeBar.setText(moving ? R.string.arrange_move_hint : R.string.arrange_hint);
            Ui.iconText(arrangeBar, R.drawable.ic_move, p.gold, 14);
        }
        menuFoot.removeAllViews();
        if (moving) menuFoot.addView(AppGrid.hint(this, null, getString(R.string.arrange_cancel_hint), p));
        else if (!on) menuFoot.addView(AppGrid.hint(this, "OK", getString(R.string.menu_hold_hint), p));
    }

    private boolean menuOpen() {
        return menuFrame != null && menuFrame.getVisibility() == View.VISIBLE;
    }

    private String menuBgKey;
    private android.graphics.Bitmap menuBgBitmap;

    /** Applique le fond choisi pour le menu (couleur, fond d'écran du téléphone, photo). */
    private void applyMenuBackground() {
        String key = Backgrounds.menuKey(this);
        adapter.colors = Backgrounds.menuPalette(this);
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
        homeArt.setVisibility(!open && Backgrounds.homeIsThemeArt(this) ? View.VISIBLE : View.GONE);
        showArrangeBar(open && arrange);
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
            showArrangeBar(true);
            adapter.notifyDataSetChanged();
            return;
        }
        List<String> keys = new ArrayList<>();
        for (AppGrid.Item it : adapter.items) keys.add(it.pkg);
        List<String> order = MenuOrder.moved(keys, adapter.picked, pos);
        MenuOrder.save(this, order);
        adapter.picked = -1;
        if (arrangeOnce) endArrange();
        else showArrangeBar(true);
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
        showArrangeBar(false);
        adapter.notifyDataSetChanged();
    }

    // ------------------------------------------------------------ volet du haut : Bluetooth + lampe

    private void buildPanel(FrameLayout parent) {
        panelScrim = new View(this);
        panelScrim.setBackgroundColor(0x8C0A0E1C);
        panelScrim.setVisibility(View.GONE);
        parent.addView(panelScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable card = new GradientDrawable();
        card.setColor(Ui.BG_TOP);
        float r = dp(15);
        card.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        panel.setBackground(card);
        panel.setPadding(dp(8), dp(9), dp(8), dp(8));
        panel.setVisibility(View.GONE);

        // רטט · שקט · פנס (le Bluetooth n'y est plus : on ne pouvait rien y faire)
        LinearLayout row = new LinearLayout(this);
        vibrateButton = panelButton(R.drawable.ic_vibrate, getString(R.string.panel_vibrate));
        vibrateButton.setOnClickListener(v -> toggleVibrate());
        silentButton = panelButton(R.drawable.ic_silent, getString(R.string.panel_silent));
        silentButton.setOnClickListener(v -> toggleSilent());
        torchButton = panelButton(R.drawable.ic_torch, getString(R.string.panel_torch));
        torchButton.setOnClickListener(v -> toggleTorch());
        // Les notifications (le volet d'Android est fermé : on les lit ici)
        notifButton = panelButton(R.drawable.ic_bell, getString(R.string.notifications));
        notifButton.setOnClickListener(v -> {
            showPanel(false);
            startSafely(new Intent(this, NotificationsActivity.class));
        });
        for (LinearLayout b : new LinearLayout[]{vibrateButton, silentButton, torchButton, notifButton}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.tall(this, 91), 1f);
            if (row.getChildCount() > 0) lp.setMarginStart(dp(6));
            row.addView(b, lp);
        }
        panel.addView(row);
        View handle = new View(this);
        handle.setBackground(Ui.shape(this, Ui.FAINT, 2));
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(dp(36), dp(3));
        hl.gravity = Gravity.CENTER_HORIZONTAL;
        hl.topMargin = dp(7);
        panel.addView(handle, hl);
        parent.addView(panel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
    }

    private LinearLayout notifButton;
    private LinearLayout vibrateButton;

    /** Carte du volet : icône ronde, nom, et « פעיל » ou « כבוי » dessous. */
    private LinearLayout panelButton(int icon, String label) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        v.setFocusable(true);
        v.setClickable(true);
        v.setBackground(Ui.rowBg(this));
        ImageView iv = new ImageView(this);
        v.addView(iv, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView t = Ui.text(this, label, 13, Ui.TEXT);
        t.setTextColor(Ui.onSelect(Ui.TEXT));
        t.setDuplicateParentStateEnabled(true);
        t.setTypeface(Ui.medium());
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(5), 0, 0);
        v.addView(t);
        TextView state = Ui.text(this, "", 11, Ui.SUB);
        state.setGravity(Gravity.CENTER);
        v.addView(state);
        v.setTag(icon);
        return v;
    }

    /** Icône ronde : allumée = dorée, éteinte = discrète. */
    private void paintPanelButton(LinearLayout v, boolean on) {
        ImageView iv = (ImageView) v.getChildAt(0);
        iv.setImageDrawable(on ? Ui.solidIcon(this, (Integer) v.getTag(), Ui.ACCENT)
                : Ui.roundIcon(this, (Integer) v.getTag(), Ui.GREY));
        ((TextView) v.getChildAt(2)).setText(on ? R.string.state_on : R.string.state_off);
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
            panelScrim.setVisibility(View.VISIBLE);
            vibrateButton.requestFocus();
        } else {
            panel.setVisibility(View.GONE);
            panelScrim.setVisibility(View.GONE);
        }
    }

    private void refreshPanel() {
        paintPanelButton(torchButton, torchOn);
        paintPanelButton(silentButton, ringer() == android.media.AudioManager.RINGER_MODE_SILENT);
        paintPanelButton(vibrateButton, ringer() == android.media.AudioManager.RINGER_MODE_VIBRATE);
        paintPanelButton(notifButton, false);
        ((TextView) notifButton.getChildAt(2)).setText("");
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
                else showArrangeBar(true);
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
        paintHome();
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
                missedView.show(hide ? null : m);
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
        AppGrid.Item phoneItem = new AppGrid.Item(ITEM_PHONE, getString(R.string.phone_app), getDrawable(R.drawable.ic_phone), Ui.GREEN);
        phoneItem.badge = missedCount;
        list.add(0, phoneItem);
        list.add(1, new AppGrid.Item(ITEM_CONTACTS, getString(R.string.soft_contacts), getDrawable(R.drawable.ic_contacts), Ui.BLUE));
        if (Policy.luachInMenu(this)) {
            list.add(new AppGrid.Item(ITEM_CALENDAR, getString(R.string.luach_app), getDrawable(R.drawable.ic_calendar), Ui.ORANGE));
            // « זמנים » est dans le לוח עברי (OK sur un jour) : pas de deuxième icône.
        }
        if (Policy.seferInMenu(this)) {
            list.add(new AppGrid.Item(ITEM_SIDDUR, getString(R.string.siddur_app), getDrawable(R.drawable.ic_book), Ui.PURPLE));
            list.add(new AppGrid.Item(ITEM_TEHILLIM, getString(R.string.tehillim_app), getDrawable(R.drawable.ic_tehillim), Ui.TEAL));
        }
        // Caméra et galerie simples (celles d'origine sont cachées : elles permettaient de partager)
        list.add(new AppGrid.Item(ITEM_CAMERA, getString(R.string.camera_app), getDrawable(R.drawable.ic_camera_app), Ui.PINK));
        list.add(new AppGrid.Item(ITEM_GALLERY, getString(R.string.gallery_app), getDrawable(R.drawable.ic_gallery_app), Ui.SKY));
        if (Policy.claudeInMenu(this)) {
            list.add(new AppGrid.Item(ITEM_CLAUDE, getString(R.string.claude_app), getDrawable(R.drawable.ic_spark), Ui.ORANGE));
        }
        if (Policy.notifInMenu(this)) {
            list.add(new AppGrid.Item(ITEM_NOTIFS, getString(R.string.notifications),
                    getDrawable(R.drawable.ic_bell), Ui.RED));
        }
        // Mode caché : pas d'icône מתקדם (on l'ouvre avec *#code# dans le téléphone).
        if (!Policy.advancedHidden(this)) {
            list.add(new AppGrid.Item(ITEM_MANAGER, getString(R.string.manager), getDrawable(R.drawable.ic_lock), Ui.GREY));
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
        menuCount.setText(getString(R.string.menu_count, sorted.size()));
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
        if (ITEM_CLAUDE.equals(a.pkg)) {
            startSafely(new Intent(this, ClaudeActivity.class));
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

    // ---- taille d'icônes : fonctions pures, testables (trois par ligne ; deux quand elles sont très grandes) ----
    static int columnsFor(int size) { return size >= 2 ? 2 : 3; }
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
