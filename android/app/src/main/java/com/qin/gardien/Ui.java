package com.qin.gardien;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Petite boîte à outils d'interface, pour que tous les écrans se ressemblent :
 * cartes arrondies avec icône ronde, titre et sous-titre ; anneau doré bien visible sur ce
 * qui est choisi avec les flèches ; fenêtres de choix en grand. Deux thèmes : nuit et jour.
 */
final class Ui {

    // ------------------------------------------------------------ les deux thèmes

    /** Toutes les couleurs d'un thème. */
    static final class Palette {
        final int bgTop, bg, bar, line, card, cardOn, pressed, gold, onGold, text, sub, faint, greenText, redText;

        Palette(int bgTop, int bg, int bar, int line, int card, int cardOn, int pressed, int gold, int onGold,
                int text, int sub, int faint, int greenText, int redText) {
            this.bgTop = bgTop;
            this.bg = bg;
            this.bar = bar;
            this.line = line;
            this.card = card;
            this.cardOn = cardOn;
            this.pressed = pressed;
            this.gold = gold;
            this.onGold = onGold;
            this.text = text;
            this.sub = sub;
            this.faint = faint;
            this.greenText = greenText;
            this.redText = redText;
        }
    }

    /** Nuit de Jérusalem : bleu nuit et or. */
    static final Palette NIGHT = new Palette(0xFF1A2342, 0xFF0F1529, 0xFF0A0E1C, 0xFF2A3352, 0xFF1E2742, 0xFF2B3658,
            0xFF3A4670, 0xFFF5C451, 0xFF0F1529, 0xFFF3F5FA, 0xFFA6B0CB, 0xFF7C86A6, 0xFF6FE0A2, 0xFFFF8A8A);
    /** Pierre de Jérusalem : crème et brun doré. */
    static final Palette DAY = new Palette(0xFFF6F1E6, 0xFFEDE5D3, 0xFFE2D8C3, 0xFFDDD3BE, 0xFFFFFFFF, 0xFFFFF4D6,
            0xFFD5D9E3, 0xFF8F5C00, 0xFFFFFFFF, 0xFF1B2440, 0xFF5A6380, 0xFF6E7590, 0xFF1D7A45, 0xFFB42F2F);

    static final String THEME = "theme";
    static final String THEME_NIGHT = "night";
    static final String THEME_DAY = "day";

    // Couleurs du thème affiché (posées par use(), avant de construire une page).
    static boolean day;
    static int TEXT, SUB, FAINT, ACCENT, ON_ACCENT, BG_TOP, BG, BAR, SURFACE, SURFACE_HI, PRESSED, LINE,
            GREEN_TEXT, RED_TEXT, DIALOG;

    // Couleurs pleines, les mêmes dans les deux thèmes (texte blanc dessus).
    static final int WHITE = 0xFFFFFFFF;
    static final int BLUE = 0xFF3D63C9;
    static final int GREEN = 0xFF23874F;
    static final int RED = 0xFFC93B3B;
    static final int PURPLE = 0xFF7B5BD6;
    static final int ORANGE = 0xFFE58A2E;
    static final int TEAL = 0xFF1E9AA0;
    static final int PINK = 0xFFC2507A;
    static final int SKY = 0xFF2F86C9;
    static final int GREY = 0xFF6B7490;

    static {
        use(false);
    }

    static boolean isDay(Context c) {
        return THEME_DAY.equals(Policy.prefs(c).getString(THEME, THEME_NIGHT));
    }

    static void setTheme(Context c, boolean toDay) {
        Policy.prefs(c).edit().putString(THEME, toDay ? THEME_DAY : THEME_NIGHT).apply();
        use(toDay);
    }

    /** Prend le thème choisi dans les réglages. */
    static void theme(Context c) {
        use(isDay(c));
    }

    static void use(boolean toDay) {
        day = toDay;
        Palette p = toDay ? DAY : NIGHT;
        TEXT = p.text;
        SUB = p.sub;
        FAINT = p.faint;
        ACCENT = p.gold;
        ON_ACCENT = p.onGold;
        BG_TOP = p.bgTop;
        BG = p.bg;
        BAR = p.bar;
        SURFACE = p.card;
        SURFACE_HI = p.cardOn;
        PRESSED = p.pressed;
        LINE = p.line;
        GREEN_TEXT = p.greenText;
        RED_TEXT = p.redText;
        DIALOG = p.bgTop;
    }

    static Palette palette() {
        return day ? DAY : NIGHT;
    }

    /** Barre d'état et fond de la fenêtre dans le thème. */
    @SuppressWarnings("deprecation")
    static void bars(Activity a) {
        Window w = a.getWindow();
        w.setStatusBarColor(BAR);
        w.setNavigationBarColor(day ? BG : BAR);
        View v = w.getDecorView();
        int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        int f = v.getSystemUiVisibility();
        v.setSystemUiVisibility(day ? f | light : f & ~light);
    }

    // ------------------------------------------------------------ fonds

    static GradientDrawable shape(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    private static StateListDrawable states(Drawable pressed, Drawable on, Drawable off) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, pressed);
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{android.R.attr.state_selected}, on);
        s.addState(new int[]{}, off);
        return s;
    }

    /** Fond d'une ligne : une carte, avec l'anneau doré quand elle est choisie. */
    static Drawable rowBg(Context c) {
        return stateBg(c, SURFACE, 12);
    }

    /** Fond de page : à peine plus clair en haut. */
    static Drawable pageBg() {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{BG_TOP, BG});
    }

    /** Carte (ou fond transparent) : choisie avec les flèches = plus claire, avec un anneau doré. */
    static Drawable stateBg(Context c, int color, float radiusDp) {
        return stateBg(c, color, radiusDp, palette());
    }

    static Drawable stateBg(Context c, int color, float radiusDp, Palette p) {
        GradientDrawable on = shape(c, p.cardOn, radiusDp);
        on.setStroke(dp(c, 2), p.gold);
        GradientDrawable down = shape(c, p.pressed, radiusDp);
        down.setStroke(dp(c, 2), p.gold);
        return states(down, on, shape(c, color, radiusDp));
    }

    /** L'anneau doré seul, sur une carte choisie. */
    static Drawable focusRing(Context c, float radiusDp) {
        GradientDrawable on = shape(c, SURFACE_HI, radiusDp);
        on.setStroke(dp(c, 2), ACCENT);
        return on;
    }

    /** Place prise autour d'un bouton plein par son anneau (2 dp de vide, 2 dp d'or). */
    static final int RING = 4;

    /** Bouton plein (vert, rouge, or…) : choisi = un anneau doré autour, séparé du bouton. */
    static Drawable solidBg(Context c, int color, float radiusDp) {
        return solidBg(c, shape(c, color, radiusDp), shape(c, blend(color, day ? 0x33000000 : 0x33FFFFFF), radiusDp),
                radiusDp);
    }

    private static Drawable solidBg(Context c, Drawable fill, Drawable down, float radiusDp) {
        return states(ringed(c, down, radiusDp, ACCENT), ringed(c, fill, radiusDp, ACCENT),
                ringed(c, fill, radiusDp, Color.TRANSPARENT));
    }

    private static Drawable ringed(Context c, Drawable fill, float radiusDp, int ring) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, radiusDp > 100 ? radiusDp : radiusDp + RING));
        g.setStroke(dp(c, 2), ring);
        LayerDrawable d = new LayerDrawable(new Drawable[]{g, fill});
        int in = dp(c, RING);
        d.setLayerInset(1, in, in, in, in);
        return d;
    }

    /** Bouton de suppression : contour rouge, sans remplissage plein. */
    static Drawable dangerBg(Context c, float radiusDp) {
        GradientDrawable off = shape(c, alpha(RED, 0x2E), radiusDp);
        off.setStroke(dp(c, 1.5f), alpha(RED_TEXT, 0x99));
        GradientDrawable down = shape(c, alpha(RED, 0x66), radiusDp);
        return solidBg(c, off, down, radiusDp);
    }

    static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | (a << 24);
    }

    /** Fond « tonal » d'une couleur : la couleur en transparence (icônes, pastilles). */
    static int container(int color) {
        if (color == ACCENT) return alpha(0xF5C451, 0x2B);
        if (color == GREY) return day ? 0xFFD5D9E3 : 0xFF3A4670;
        return alpha(color, 0x4D);
    }

    /** Couleur lisible de la même teinte, pour l'icône ou le texte posé sur container(). */
    static int onContainer(int color) {
        switch (color) {
            case BLUE: case SKY: return day ? 0xFF2F55B8 : 0xFF9DB4F0;
            case GREEN: return GREEN_TEXT;
            case RED: return RED_TEXT;
            case PURPLE: return day ? 0xFF5B3DB5 : 0xFFC3A8F0;
            case ORANGE: return day ? 0xFFA85A14 : 0xFFF2B47A;
            case TEAL: return day ? 0xFF137C81 : 0xFF7FD6DA;
            case PINK: return day ? 0xFF9C3059 : 0xFFF0A8B8;
            case GREY: return SUB;
            default: return color == ACCENT ? ACCENT : blend(color | 0xFF000000, day ? 0x66000000 : 0x80FFFFFF);
        }
    }

    /** Fond plat qui suit l'état (choisi = anneau doré), sans couleur au repos. */
    static Drawable flatBg(Context c, float radiusDp) {
        return stateBg(c, Color.TRANSPARENT, radiusDp);
    }

    /** Anneau posé par-dessus la carte choisie dans une liste. */
    static Drawable listSelector(Context c) {
        GradientDrawable on = shape(c, day ? 0x1FF5C451 : 0x12A6B0CB, 12);
        on.setStroke(dp(c, 2), ACCENT);
        GradientDrawable down = shape(c, day ? 0x33F5C451 : 0x33A6B0CB, 12);
        down.setStroke(dp(c, 2), ACCENT);
        return states(down, on, new ColorDrawable(Color.TRANSPARENT));
    }

    /** Liste de cartes : petits espaces, anneau doré sur la ligne choisie, fine barre de défilement. */
    static void styleList(ListView list) {
        Context c = list.getContext();
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(dp(c, 4));
        list.setSelector(listSelector(c));
        list.setDrawSelectorOnTop(true);
        list.setCacheColorHint(Color.TRANSPARENT);
        list.setClipToPadding(false);
        list.setPadding(dp(c, 8), 0, dp(c, 8), dp(c, 8));
        scrollBar(list);
        // La liste n'a plus les flèches : le nom de la ligne quittée redevient normal.
        list.setOnFocusChangeListener((v, has) -> {
            if (!has) for (int i = 0; i < list.getChildCount(); i++) list.getChildAt(i).setSelected(false);
        });
    }

    /** Fine barre de défilement, dans la couleur du thème. */
    static void scrollBar(View v) {
        Context c = v.getContext();
        GradientDrawable thumb = shape(c, alpha(SUB, 0x73), 2);
        thumb.setSize(dp(c, 3), 0);
        v.setVerticalScrollBarEnabled(true);
        v.setScrollbarFadingEnabled(false);
        v.setScrollBarSize(dp(c, 3));
        v.setScrollBarStyle(View.SCROLLBARS_OUTSIDE_OVERLAY);
        v.setVerticalScrollbarThumbDrawable(thumb);
        v.setVerticalScrollbarTrackDrawable(null);
    }

    /** Texte qui devient doré quand sa ligne est choisie. */
    static android.content.res.ColorStateList onSelect(int normal) {
        return new android.content.res.ColorStateList(new int[][]{
                {android.R.attr.state_focused}, {android.R.attr.state_selected}, {}}, new int[]{ACCENT, ACCENT, normal});
    }

    /** Sélection d'une photo : seulement un cadre doré, l'intérieur reste transparent pour voir la photo. */
    static Drawable photoSelector(Context c) {
        GradientDrawable on = new GradientDrawable();
        on.setColor(Color.TRANSPARENT);
        on.setStroke(dp(c, 2), ACCENT);
        on.setCornerRadius(dp(c, 9));
        return states(on, on, new ColorDrawable(Color.TRANSPARENT));
    }

    static Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    /** Texte simple, dans la couleur et la taille voulues. */
    static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    /** Petite pastille arrondie (compteur, fête, paracha…). */
    static TextView pill(Context c, String text, int bg, int fg) {
        TextView t = text(c, text, 12, fg);
        t.setTypeface(medium());
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(dp(c, 8), dp(c, 2), dp(c, 8), dp(c, 2));
        t.setBackground(shape(c, bg, 999));
        return t;
    }

    /** Petite touche dessinée (« OK », « ▼ », « # »…) pour les aides en bas des écrans. */
    static TextView keyCap(Context c, String key, Palette p) {
        TextView t = text(c, key, 11, p.text);
        t.setTypeface(medium());
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setSingleLine(true);
        t.setMinWidth(dp(c, 24));
        t.setPadding(dp(c, 4), 0, dp(c, 4), 0);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, 5));
        g.setStroke(dp(c, 1), p.sub);
        t.setBackground(g);
        return t;
    }

    /** Pastille dans un texte : « חנה  3 ». */
    static final class PillSpan extends android.text.style.ReplacementSpan {
        private final int bg;
        private final int fg;
        private final float pad;
        private final float scale;

        PillSpan(Context c, int bg, int fg) {
            this.bg = bg;
            this.fg = fg;
            this.pad = dp(c, 7);
            this.scale = 0.78f;
        }

        @Override
        public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            float old = paint.getTextSize();
            paint.setTextSize(old * scale);
            float w = paint.measureText(text, start, end);
            paint.setTextSize(old);
            return Math.round(w + 2 * pad);
        }

        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom,
                         Paint paint) {
            float old = paint.getTextSize();
            int oldColor = paint.getColor();
            paint.setTextSize(old * scale);
            float w = paint.measureText(text, start, end);
            Paint.FontMetrics m = paint.getFontMetrics();
            float h = (m.descent - m.ascent) + pad * 0.6f;
            float cy = y + (m.ascent + m.descent) / 2f;
            paint.setColor(bg);
            canvas.drawRoundRect(x, cy - h / 2f, x + w + 2 * pad, cy + h / 2f, h / 2f, h / 2f, paint);
            paint.setColor(fg);
            canvas.drawText(text, start, end, x + pad, y, paint);
            paint.setTextSize(old);
            paint.setColor(oldColor);
        }
    }

    /** Superpose une couleur transparente sur une autre (pour éclaircir un fond). */
    static int blend(int base, int overlay) {
        float a = Color.alpha(overlay) / 255f;
        int r = Math.round(Color.red(base) * (1 - a) + Color.red(overlay) * a);
        int g = Math.round(Color.green(base) * (1 - a) + Color.green(overlay) * a);
        int b = Math.round(Color.blue(base) * (1 - a) + Color.blue(overlay) * a);
        return Color.argb(Math.max(Color.alpha(base), Color.alpha(overlay)), r, g, b);
    }

    static GradientDrawable circle(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    private static Drawable iconOn(Context c, Drawable back, int icon, int tint) {
        Drawable ic = c.getDrawable(icon).mutate();
        ic.setTint(tint);
        return new IconDrawable(back, ic);
    }

    /** Icône dans un rond : l'icône prend la moitié du rond, quelle que soit la taille. */
    private static final class IconDrawable extends LayerDrawable {
        IconDrawable(Drawable back, Drawable icon) {
            super(new Drawable[]{back, icon});
        }

        @Override
        protected void onBoundsChange(android.graphics.Rect r) {
            int in = r.width() / 4;
            setLayerInset(1, in, in, in, in);
            super.onBoundsChange(r);
        }

        @Override public int getIntrinsicWidth() { return -1; }
        @Override public int getIntrinsicHeight() { return -1; }
    }

    /** Icône dans un rond doux de la même teinte. */
    static Drawable roundIcon(Context c, int icon, int color) {
        return iconOn(c, circle(container(color)), icon, onContainer(color));
    }

    /** Icône d'une couleur au choix, dans un rond d'une autre couleur. */
    static Drawable tintedIcon(Context c, int icon, int back, int tint) {
        return iconOn(c, circle(back), icon, tint);
    }

    /** Icône blanche dans un rond plein. */
    static Drawable solidIcon(Context c, int icon, int color) {
        return iconOn(c, circle(color), icon, color == ACCENT ? ON_ACCENT : WHITE);
    }

    /** Rond avec l'initiale du nom (contacts, appels). */
    static TextView avatar(Context c, String name, int sizeDp) {
        TextView t = new TextView(c);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, sizeDp * 0.48f);   // suit le rond, pas le texte
        t.setIncludeFontPadding(false);
        setAvatar(t, name);
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return t;
    }

    static final int[] AVATAR_COLORS = {0xFFE8A15C, 0xFF8FD3A8, 0xFF9DB4F0, 0xFFC3A8F0, 0xFF7FD6DA, 0xFFF0A8B8};
    /** Les mêmes teintes, plus foncées, pour le thème de jour. */
    private static final int[] AVATAR_DAY = {0xFFB8661A, 0xFF2E7D50, 0xFF2F55B8, 0xFF5B3DB5, 0xFF137C81, 0xFF9C3059};

    /** Met à jour un rond d'initiale déjà affiché (listes). */
    static void setAvatar(TextView t, String name) {
        String n = name == null ? "" : name.trim();
        t.setText(n.isEmpty() ? "#" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase());
        t.setTextColor(day ? WHITE : 0xFF0F1529);
        t.setTypeface(medium());
        t.setGravity(Gravity.CENTER);
        int i = avatarIndex(n);
        t.setBackground(circle(day ? AVATAR_DAY[i] : AVATAR_COLORS[i]));
    }

    /** Rond gris avec une silhouette : numéro inconnu. */
    static void setUnknownAvatar(Context c, TextView t) {
        t.setText("");
        t.setBackground(roundIcon(c, R.drawable.ic_person, GREY));
    }

    private static int avatarIndex(String name) {
        return Math.floorMod(name == null ? 0 : name.hashCode(), AVATAR_COLORS.length);
    }

    /** Toujours la même couleur pour le même nom (pur, testable). */
    static int avatarColor(String name) {
        return AVATAR_COLORS[avatarIndex(name)];
    }

    // ------------------------------------------------------------ pages

    /** Page avec défilement : titre en haut ; renvoie la colonne où ajouter les lignes. */
    static LinearLayout page(Activity a, String title, String subtitle) {
        return page(a, title, null, subtitle);
    }

    /** Même page, avec un petit texte au bout du titre (version, nombre…). */
    static LinearLayout page(Activity a, String title, String end, String subtitle) {
        ScrollView scroll = new ScrollView(a);
        scroll.setBackground(pageBg());
        scroll.setFillViewport(true);
        scrollBar(scroll);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(a, 8), 0, dp(a, 8), dp(a, 8));
        scroll.addView(col);
        if (!TextUtils.isEmpty(title)) {
            LinearLayout h = header(a, title, end);
            h.setPadding(dp(a, 4), 0, dp(a, 4), 0);
            col.addView(h, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, tall(a, 36)));
        }
        if (subtitle != null) note(col, subtitle);
        a.setContentView(scroll);
        return col;
    }

    /** Bandeau du haut : titre, et à l'autre bout un petit texte (l'enfant n° 1). */
    static LinearLayout header(Context c, String title, CharSequence end) {
        LinearLayout h = new LinearLayout(c);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        h.setMinimumHeight(tall(c, 36));
        h.addView(title(c, title), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView e = text(c, end == null ? "" : end, 12, SUB);
        e.setSingleLine(true);
        h.addView(e);
        return h;
    }

    static TextView title(Context c, String text) {
        TextView t = text(c, text, 18, TEXT);
        t.setTypeface(medium());
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        t.setTextDirection(View.TEXT_DIRECTION_LOCALE);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    static TextView sectionText(Context c, String text) {
        TextView t = text(c, text, 12, ACCENT);
        t.setTypeface(medium());
        t.setPadding(dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 3));
        return t;
    }

    static TextView section(LinearLayout parent, String text) {
        TextView t = sectionText(parent.getContext(), text);
        parent.addView(t);
        return t;
    }

    static TextView note(LinearLayout parent, String text) {
        Context c = parent.getContext();
        TextView t = text(c, text, 12, SUB);
        t.setPadding(dp(c, 4), 0, dp(c, 4), dp(c, 5));
        parent.addView(t);
        return t;
    }

    /** Place libre : ce qui suit reste collé en bas de la page. */
    static void push(LinearLayout parent) {
        parent.addView(new View(parent.getContext()), new LinearLayout.LayoutParams(0, 0, 1f));
    }

    /** Une ligne : [icône] titre / sous-titre [à droite : interrupteur, valeur ou ‹]. */
    static final class Row {
        final LinearLayout view;
        final TextView title;
        final TextView summary;
        final LinearLayout end;
        Toggle toggle;
        Check check;

        Row(LinearLayout v, TextView t, TextView s, LinearLayout e) {
            view = v;
            title = t;
            summary = s;
            end = e;
        }

        Row summary(CharSequence text) {
            summary.setText(text);
            summary.setVisibility(text == null || text.length() == 0 ? View.GONE : View.VISIBLE);
            return this;
        }

        Row onClick(View.OnClickListener l) {
            view.setOnClickListener(l);
            return this;
        }

        Row chevron() {
            ImageView iv = new ImageView(view.getContext());
            iv.setImageResource(R.drawable.ic_chevron);
            iv.setColorFilter(SUB);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(view.getContext(), 15), dp(view.getContext(), 15));
            lp.setMarginStart(dp(view.getContext(), 6));
            end.addView(iv, lp);
            return this;
        }

        Row value(String text) {
            end.addView(text(view.getContext(), text, 12, SUB));
            return this;
        }

        /** Pastille de couleur au bout de la ligne (« בתפריט », « תמיד פעיל »…). */
        Row pill(String text, int bg, int fg) {
            end.addView(Ui.pill(view.getContext(), text, bg, fg));
            return this;
        }

        /** Rond avec une icône au bout de la ligne. */
        Row endIcon(int icon, int color) {
            ImageView iv = new ImageView(view.getContext());
            iv.setImageDrawable(roundIcon(view.getContext(), icon, color));
            end.addView(iv, new LinearLayout.LayoutParams(dp(view.getContext(), 28), dp(view.getContext(), 28)));
            return this;
        }

        /** Ligne qu'on ne peut pas choisir : grisée. */
        Row off() {
            title.setTextColor(FAINT);
            summary.setTextColor(FAINT);
            end.setAlpha(0.38f);
            view.setFocusable(false);
            view.setClickable(false);
            view.setEnabled(false);
            return this;
        }
    }

    static Row row(LinearLayout parent, Drawable icon, String title, CharSequence summary) {
        Context c = parent.getContext();
        LinearLayout v = new LinearLayout(c);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setMinimumHeight(dp(c, 46));
        v.setPadding(dp(c, 8), dp(c, 5), dp(c, 8), dp(c, 5));
        v.setBackground(rowBg(c));
        v.setFocusable(true);
        v.setClickable(true);
        if (icon != null) {
            ImageView iv = new ImageView(c);
            iv.setImageDrawable(icon);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(c, 30), dp(c, 30));
            ip.setMarginEnd(dp(c, 8));
            v.addView(iv, ip);
        }
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setDuplicateParentStateEnabled(true);
        TextView t = text(c, title, 14.5f, TEXT);
        t.setTextColor(onSelect(TEXT));
        t.setTypeface(medium());
        t.setDuplicateParentStateEnabled(true);
        texts.addView(t);
        TextView s = text(c, "", 12, SUB);
        // « Wi-Fi », « WhatsApp »… : alignés avec les autres lignes, même dans un écran en hébreu
        for (TextView line : new TextView[]{t, s}) {
            line.setTextDirection(View.TEXT_DIRECTION_LOCALE);
            line.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        texts.addView(s);
        v.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout end = new LinearLayout(c);
        end.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ep.setMarginStart(dp(c, 6));
        v.addView(end, ep);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(c, 4);
        parent.addView(v, lp);
        return new Row(v, t, s, end).summary(summary);
    }

    // ------------------------------------------------------------ fiches : boutons ronds

    /** Bouton rond plein avec son nom dessous (fiche contact) ; choisi = anneau et nom dorés. */
    static LinearLayout action(Context c, int icon, int color, String label, View.OnClickListener click) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnClickListener(click);
        ImageView iv = new ImageView(c);
        iv.setImageResource(icon);
        int pad = dp(c, 11 + RING);
        iv.setPadding(pad, pad, pad, pad);
        iv.setColorFilter(color == RED ? RED_TEXT : WHITE);
        iv.setBackground(color == RED ? dangerBg(c, 999) : solidBg(c, color, 999));
        iv.setDuplicateParentStateEnabled(true);
        v.addView(iv, new LinearLayout.LayoutParams(dp(c, 52 + 2 * RING), dp(c, 52 + 2 * RING)));
        TextView t = text(c, label, 14, SUB);
        t.setTextColor(onSelect(SUB));
        t.setTypeface(medium());
        t.setDuplicateParentStateEnabled(true);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(0, dp(c, 1), 0, 0);
        v.addView(t);
        return v;
    }

    /** Rangée de boutons ronds, répartis sur la largeur ; le rouge (effacer) est à part, après un trait. */
    static LinearLayout actions(LinearLayout parent, View... buttons) {
        Context c = parent.getContext();
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < buttons.length; i++) {
            if (i > 0 && i == buttons.length - 1) {
                View line = new View(c);
                line.setBackgroundColor(LINE);
                LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(dp(c, 1), dp(c, 40));
                ll.bottomMargin = dp(c, 16);
                row.addView(line, ll);
            }
            row.addView(buttons[i], new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(c, 10);
        parent.addView(row, lp);
        return row;
    }

    static Row row(LinearLayout parent, int icon, int color, String title, CharSequence summary) {
        return row(parent, icon == 0 ? null : roundIcon(parent.getContext(), icon, color), title, summary);
    }

    interface OnToggle {
        void onToggle(boolean on);
    }

    /** Ligne avec interrupteur : OK (ou toucher) change l'état. */
    static Row switchRow(LinearLayout parent, int icon, int color, String title, CharSequence summary,
                         boolean on, OnToggle listener) {
        Row r = row(parent, icon, color, title, summary);
        Toggle t = new Toggle(parent.getContext());
        t.on = on;
        r.toggle = t;
        r.end.addView(t, new LinearLayout.LayoutParams(dp(parent.getContext(), 37), dp(parent.getContext(), 21)));
        r.view.setOnClickListener(v -> {
            t.on = !t.on;
            t.invalidate();
            listener.onToggle(t.on);
        });
        return r;
    }

    /** Ligne avec une case à cocher : OK (ou toucher) coche ou décoche. */
    static Row checkRow(LinearLayout parent, Drawable icon, String title, CharSequence summary, boolean on) {
        Row r = row(parent, icon, title, summary);
        Check c = new Check(parent.getContext());
        c.on = on;
        r.check = c;
        r.end.addView(c, new LinearLayout.LayoutParams(dp(parent.getContext(), 21), dp(parent.getContext(), 21)));
        r.view.setContentDescription(title);
        r.view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View v, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(v, info);
                info.setCheckable(true);
                info.setChecked(c.on);
            }
        });
        r.view.setOnClickListener(v -> {
            c.on = !c.on;
            c.invalidate();
        });
        return r;
    }

    /** Case à cocher dessinée (verte = cochée). */
    static final class Check extends View {
        boolean on;
        private final Drawable tick;

        Check(Context c) {
            super(c);
            tick = c.getDrawable(R.drawable.ic_check).mutate();
            tick.setTint(WHITE);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            GradientDrawable box = shape(getContext(), on ? GREEN : Color.TRANSPARENT, 5);
            if (!on) box.setStroke(dp(getContext(), 1.7f), SUB);
            box.setBounds(0, 0, getWidth(), getHeight());
            box.draw(canvas);
            if (!on) return;
            int in = getWidth() / 6;
            tick.setBounds(in, in, getWidth() - in, getHeight() - in);
            tick.draw(canvas);
        }
    }

    /** Interrupteur dessiné (vert = allumé). */
    static final class Toggle extends View {
        boolean on;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Toggle(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            paint.setColor(on ? GREEN : day ? 0xFFB9BFCE : PRESSED);
            canvas.drawRoundRect(0, 0, w, h, r, r, paint);
            paint.setColor(WHITE);
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            boolean right = on != rtl;
            float cx = right ? w - r : r;
            canvas.drawCircle(cx, r, r - dp(getContext(), 2), paint);
        }
    }

    // ------------------------------------------------------------ boutons

    /** Bouton en pilule. Couleur pleine = anneau doré à part ; SURFACE ou SURFACE_HI = carte simple. */
    static Button button(Context c, String text, int color) {
        boolean plain = color == SURFACE || color == SURFACE_HI;
        Button b = new Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(plain ? onSelect(TEXT) : android.content.res.ColorStateList.valueOf(
                color == ACCENT ? ON_ACCENT : WHITE));
        b.setTypeface(medium());
        b.setBackground(plain ? stateBg(c, color, 999) : solidBg(c, color, 999));
        b.setStateListAnimator(null);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setIncludeFontPadding(false);
        b.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        return b;
    }

    /** Petite icône devant le texte d'un bouton, les deux ensemble au milieu. */
    static void iconText(TextView b, int icon, int color, int sizeDp) {
        Context c = b.getContext();
        Drawable d = c.getDrawable(icon).mutate();
        d.setTint(color);
        d.setBounds(0, 0, dp(c, sizeDp), dp(c, sizeDp));
        SpannableStringBuilder s = new SpannableStringBuilder("\u00A0\u00A0\u00A0");
        s.setSpan(new CenteredIcon(d), 0, 1, 0);
        b.setText(s.append(b.getText().toString()));
        b.setContentDescription(s.toString().trim());
    }

    /** Icône au milieu de la hauteur du texte. */
    private static final class CenteredIcon extends android.text.style.ReplacementSpan {
        private final Drawable d;

        CenteredIcon(Drawable d) {
            this.d = d;
        }

        @Override
        public int getSize(Paint p, CharSequence t, int start, int end, Paint.FontMetricsInt fm) {
            return d.getBounds().width();
        }

        @Override
        public void draw(Canvas canvas, CharSequence t, int start, int end, float x, int top, int y, int bottom,
                         Paint p) {
            Paint.FontMetrics m = p.getFontMetrics();
            canvas.save();
            canvas.translate(x, y + (m.ascent + m.descent) / 2f - d.getBounds().height() / 2f);
            d.draw(canvas);
            canvas.restore();
        }
    }

    static Button addButton(LinearLayout parent, String text, int color) {
        Context c = parent.getContext();
        Button b = button(c, text, color);
        boolean plain = color == SURFACE || color == SURFACE_HI;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                tall(c, plain ? 40 : 40 + 2 * RING));
        lp.topMargin = dp(c, plain ? 6 : 2);
        parent.addView(b, lp);
        return b;
    }

    // ------------------------------------------------------------ champ de texte

    static EditText field(Context c, String hint, int inputType) {
        EditText e = new MultiTap.KeyField(c);
        e.setHint(hint);
        e.setHintTextColor(FAINT);
        e.setTextColor(TEXT);
        e.setTextSize(14.5f);
        e.setSingleLine(true);
        e.setInputType(inputType);
        e.setPadding(dp(c, 10), dp(c, 10), dp(c, 10), dp(c, 10));
        e.setBackground(stateBg(c, SURFACE, 11));
        e.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        MultiTap.keysOnly(e);                          // clavier à l'écran : seulement sur demande (* ou bouton)
        return e;
    }

    /**
     * Champ de texte complet : écrire avec les touches (# = אבג / abc / 123), petit bouton
     * « clavier » pour le clavier tactile (ou la touche *).
     */
    static final class TextInput {
        final LinearLayout view;
        final EditText edit;
        final MultiTap tap;
        final TextView chip;

        TextInput(LinearLayout v, EditText e, MultiTap t, TextView c) {
            view = v;
            edit = e;
            tap = t;
            chip = c;
        }
    }

    static TextInput textInput(Context c, String hint, int inputType, int startMode) {
        return textInput(c, hint, inputType, startMode, 0, 11);
    }

    /** Champ en forme de pilule : [icône] texte … [אב] [clavier] ; cadre doré quand on y écrit. */
    static TextInput textInput(Context c, String hint, int inputType, int startMode, int icon, int radiusDp) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(stateBg(c, SURFACE, radiusDp));
        row.setAddStatesFromChildren(true);
        row.setMinimumHeight(dp(c, 40));
        row.setPadding(dp(c, icon != 0 ? 10 : 2), dp(c, 2), dp(c, 6), dp(c, 2));
        if (icon != 0) {
            ImageView iv = new ImageView(c);
            iv.setImageResource(icon);
            iv.setColorFilter(SUB);
            row.addView(iv, new LinearLayout.LayoutParams(dp(c, 16), dp(c, 16)));
        }
        EditText e = field(c, hint, inputType);
        e.setBackground(null);
        e.setPadding(dp(c, 8), dp(c, 6), dp(c, 6), dp(c, 6));
        row.addView(e, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView chip = pill(c, "", container(ACCENT), ACCENT);
        chip.setPadding(dp(c, 8), 0, dp(c, 8), 0);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, tall(c, 22));
        cp.setMarginStart(dp(c, 4));
        row.addView(chip, cp);
        ImageView kb = new ImageView(c);
        kb.setImageResource(R.drawable.ic_keyboard);
        kb.setColorFilter(SUB);
        kb.setPadding(dp(c, 6), dp(c, 6), dp(c, 6), dp(c, 6));
        kb.setBackground(flatBg(c, 999));
        kb.setClickable(true);
        LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(dp(c, 32), dp(c, 32));
        kp.setMarginStart(dp(c, 2));
        row.addView(kb, kp);
        MultiTap tap = MultiTap.attach(e, startMode);
        tap.listener = mode -> chip.setText(MultiTap.modeName(mode));
        chip.setText(MultiTap.modeName(startMode));
        chip.setOnClickListener(v -> tap.nextMode());
        kb.setOnClickListener(v -> MultiTap.showKeyboard(e));
        if (Policy.touchLocked(c)) kb.setVisibility(View.GONE);   // tactile bloqué : pas de bouton clavier
        return new TextInput(row, e, tap, chip);
    }

    /** Champ en plus grand : recherche et fiche des contacts. */
    static void bigInput(TextInput in) {
        Context c = in.view.getContext();
        in.view.setMinimumHeight(dp(c, 50));
        in.edit.setTextSize(20);
        // L'indication reste entière dans le champ, même quand le texte tapé est très grand.
        float scale = Math.min(1f, 1.1f / c.getResources().getConfiguration().fontScale);
        android.text.SpannableString hint = new android.text.SpannableString(in.edit.getHint());
        hint.setSpan(new android.text.style.RelativeSizeSpan(scale), 0, hint.length(), 0);
        in.edit.setHint(hint);
        in.chip.setTextSize(16);
        in.chip.getLayoutParams().height = tall(c, 28);
        for (int i = 0; i < in.view.getChildCount(); i++) {
            View v = in.view.getChildAt(i);
            if (!(v instanceof ImageView)) continue;
            int size = dp(c, i == 0 ? 23 : 38);          // la loupe, et le bouton clavier
            v.getLayoutParams().width = size;
            v.getLayoutParams().height = size;
        }
    }

    static TextView label(LinearLayout parent, String text) {
        Context c = parent.getContext();
        TextView t = text(c, text, 12, SUB);
        t.setTypeface(medium());
        t.setPadding(dp(c, 4), dp(c, 3), dp(c, 4), dp(c, 3));
        parent.addView(t);
        return t;
    }

    /** Le nom d'un champ devient doré quand on écrit dedans. */
    static void linkLabel(TextView label, EditText field) {
        field.setOnFocusChangeListener((v, has) -> label.setTextColor(has ? ACCENT : SUB));
        label.setTextColor(field.hasFocus() ? ACCENT : SUB);
    }

    // ------------------------------------------------------------ fenêtres

    interface OnPick {
        void onPick(int which);
    }

    /** Petite fenêtre au milieu, ou feuille collée en bas de l'écran. */
    private static Dialog dialog(Activity a, View content, boolean sheet) {
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        GradientDrawable bg = shape(a, DIALOG, 15);
        float r = dp(a, 15);
        if (sheet) bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        content.setBackground(bg);
        d.setContentView(content);
        Window w = d.getWindow();
        if (w != null) {
            int width = a.getResources().getDisplayMetrics().widthPixels;
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(sheet ? width : width - 2 * dp(a, 11), ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(sheet ? Gravity.BOTTOM : Gravity.CENTER);
            w.setDimAmount(0.7f);
        }
        return d;
    }

    private static LinearLayout dialogColumn(Activity a, String title) {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(a, 8), dp(a, 11), dp(a, 8), dp(a, 11));
        if (title != null) {
            TextView t = text(a, title, 17, TEXT);
            t.setTypeface(medium());
            t.setPadding(dp(a, 4), 0, dp(a, 4), dp(a, 6));
            t.setTextDirection(View.TEXT_DIRECTION_LOCALE);
            col.addView(t);
        }
        return col;
    }

    /** Fenêtre de choix, en bas de l'écran (un rond plein = choix actuel). Flèches + OK, ou au doigt. */
    static Dialog choose(Activity a, String title, String[] items, int checked, OnPick onPick) {
        return choose(a, title, items, checked, null, onPick);
    }

    static Dialog choose(Activity a, String title, String[] items, int checked, boolean[] disabled, OnPick onPick) {
        return choose(a, title, items, checked, disabled, null, onPick);
    }

    /** icons : icône au lieu du rond, pour une ligne à part (0 = un choix normal). */
    static Dialog choose(Activity a, String title, String[] items, int checked, boolean[] disabled, int[] icons,
                         OnPick onPick) {
        LinearLayout col = dialogColumn(a, title);
        ListView list = new ListView(a);
        list.setDivider(null);
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return items.length; }
            @Override public Object getItem(int i) { return items[i]; }
            @Override public long getItemId(int i) { return i; }
            @Override public boolean isEnabled(int i) { return disabled == null || !disabled[i]; }

            @Override
            public View getView(int i, View convert, ViewGroup parent) {
                boolean special = icons != null && icons[i] != 0;
                LinearLayout r = new LinearLayout(a);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setMinimumHeight(dp(a, 41));
                r.setPadding(dp(a, 9), dp(a, 4), dp(a, 9), dp(a, 4));
                r.setBackground(flatBg(a, 11));
                ImageView dot = new ImageView(a);
                if (special) {
                    dot.setImageResource(icons[i]);
                    dot.setColorFilter(SUB);
                } else {
                    dot.setImageDrawable(radio(a, i == checked));
                }
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(a, 20), dp(a, 20));
                dl.setMarginEnd(dp(a, 10));
                r.addView(dot, dl);
                TextView t = text(a, items[i], 14.5f, FAINT);
                t.setTextDirection(View.TEXT_DIRECTION_LOCALE);
                if (isEnabled(i)) t.setTextColor(onSelect(TEXT));
                t.setTypeface(medium());
                r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (!special) return r;
                LinearLayout apart = new LinearLayout(a);          // un trait fin avant la ligne à part
                apart.setOrientation(LinearLayout.VERTICAL);
                View line = new View(a);
                line.setBackgroundColor(LINE);
                LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 1));
                ll.setMargins(dp(a, 4), dp(a, 3), dp(a, 4), dp(a, 3));
                apart.addView(line, ll);
                r.setDuplicateParentStateEnabled(true);
                apart.addView(r);
                return apart;
            }
        });
        col.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Dialog d = dialog(a, col, true);
        list.setOnItemClickListener((p, v, pos, id) -> {
            d.dismiss();
            onPick.onPick(pos);
        });
        d.show();
        list.requestFocus();
        list.setSelection(Math.max(0, checked));
        return d;
    }

    private static Drawable radio(Context c, boolean on) {
        GradientDrawable ring = circle(Color.TRANSPARENT);
        ring.setStroke(dp(c, 1.7f), on ? TEXT : SUB);
        LayerDrawable d = new LayerDrawable(new Drawable[]{ring, circle(on ? TEXT : Color.TRANSPARENT)});
        int in = dp(c, 5);
        d.setLayerInset(1, in, in, in, in);
        return d;
    }

    /** Question oui / non : le choix sans danger (ביטול) est en haut et choisi d'avance. */
    static Dialog confirm(Activity a, String message, String ok, int okColor, Runnable onOk) {
        return confirm(a, message, null, ok, okColor, onOk);
    }

    static Dialog confirm(Activity a, String message, String detail, String ok, int okColor, Runnable onOk) {
        LinearLayout col = dialogColumn(a, null);
        col.setPadding(dp(a, 12), dp(a, 14), dp(a, 12), dp(a, 10));
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(a);
        iv.setImageDrawable(roundIcon(a, okColor == RED ? R.drawable.ic_delete : R.drawable.ic_info, okColor));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(a, 30), dp(a, 30));
        il.setMarginEnd(dp(a, 8));
        head.addView(iv, il);
        TextView m = text(a, message, detail == null && message.length() > 40 ? 14.5f : 17, TEXT);
        m.setTypeface(medium());
        head.addView(m, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(head);
        if (detail != null) {
            TextView t = text(a, detail, 13, SUB);
            t.setPadding(0, dp(a, 6), 0, 0);
            col.addView(t);
        }
        Dialog d = dialog(a, col, false);
        Button no = addButton(col, a.getString(R.string.pin_cancel), SURFACE_HI);
        ((LinearLayout.LayoutParams) no.getLayoutParams()).setMargins(dp(a, RING), dp(a, 10), dp(a, RING), 0);
        Button yes = addButton(col, ok, okColor);
        yes.setOnClickListener(v -> {
            d.dismiss();
            onOk.run();
        });
        no.setOnClickListener(v -> d.dismiss());
        d.show();
        no.requestFocus();
        return d;
    }

    interface OnText {
        void onText(String text);
    }

    /** Taper un texte (ex. le texte du badge). */
    static Dialog prompt(Activity a, String title, String initial, OnText onText) {
        return prompt(a, title, initial, MultiTap.HEBREW, onText);
    }

    static Dialog prompt(Activity a, String title, String initial, int mode, OnText onText) {
        LinearLayout col = dialogColumn(a, title);
        TextInput in = textInput(a, "", InputType.TYPE_CLASS_TEXT, mode);
        EditText e = in.edit;
        e.setText(initial);
        col.addView(in.view, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        Dialog d = dialog(a, col, false);
        Button save = addButton(col, a.getString(R.string.adv_save), GREEN);
        save.setOnClickListener(v -> {
            d.dismiss();
            onText.onText(e.getText().toString());
        });
        e.setOnEditorActionListener((v, actionId, ev) -> {
            save.performClick();
            return true;
        });
        d.show();
        e.requestFocus();
        if (!TextUtils.isEmpty(initial)) e.setSelection(initial.length());
        return d;
    }

    // ------------------------------------------------------------ divers

    /** Numéro facile à lire : 050-123-4567 (inchangé s'il n'est pas complet ou contient * ou #). */
    static String phone(String number) {
        if (number == null) return "";
        if (number.indexOf('*') >= 0 || number.indexOf('#') >= 0) return number;
        String digits = number.replaceAll("[^0-9+]", "");
        if (digits.length() < 9) return number;
        String f = android.telephony.PhoneNumberUtils.formatNumber(digits, "IL");
        return f == null ? number : f;
    }

    /** Le numéro, avec les chiffres tapés en doré. */
    static CharSequence markDigits(String number, String typed) {
        String shown = phone(number);
        android.text.SpannableString s = new android.text.SpannableString(shown);
        if (typed.isEmpty()) return s;
        for (int i = 0; i < shown.length(); i++) {
            int k = 0, j = i;
            while (j < shown.length() && k < typed.length()) {
                if (shown.charAt(j) == typed.charAt(k)) k++;
                else if (k == 0 || Character.isDigit(shown.charAt(j))) break;
                j++;
            }
            if (k < typed.length()) continue;
            s.setSpan(new android.text.style.ForegroundColorSpan(ACCENT), i, j, 0);
            s.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), i, j, 0);
            break;
        }
        return s;
    }

    /** Carte de liste d'une personne : rond de l'initiale, nom, ligne du dessous. */
    static LinearLayout personRow(Context c, int avatarDp) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 8), dp(c, 4), dp(c, 8), dp(c, 4));
        row.setMinimumHeight(dp(c, 48));
        row.setBackground(shape(c, SURFACE, 12));
        row.addView(avatar(c, "", avatarDp));
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView who = text(c, "", 15, TEXT);
        who.setTypeface(medium());
        who.setTextColor(onSelect(TEXT));
        who.setSingleLine(true);
        who.setEllipsize(TextUtils.TruncateAt.END);
        who.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        texts.addView(who);
        TextView under = text(c, "", 12, SUB);
        under.setSingleLine(true);
        under.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        texts.addView(under);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tl.setMarginStart(dp(c, 8));
        row.addView(texts, tl);
        return row;
    }

    /** Ligne de personne en grand : nom et numéro bien lisibles. */
    static LinearLayout bigRow(LinearLayout personRow) {
        personRow.setMinimumHeight(dp(personRow.getContext(), 62));
        rowTitle(personRow).setTextSize(20);
        rowUnder(personRow).setTextSize(17);
        return personRow;
    }

    static TextView rowTitle(LinearLayout personRow) {
        return (TextView) ((LinearLayout) personRow.getChildAt(1)).getChildAt(0);
    }

    static TextView rowUnder(LinearLayout personRow) {
        return (TextView) ((LinearLayout) personRow.getChildAt(1)).getChildAt(1);
    }

    static LinearLayout column(Context c) {
        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(pageBg());
        return root;
    }

    static boolean isOk(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER;
    }

    /** Agrandissement du texte : petit, moyen, grand. */
    static final float[] TEXT_SCALES = {1f, 1.15f, 1.35f};
    /** Taille de texte du téléphone pour laquelle les hauteurs en dp ont été dessinées. */
    private static final float DESIGN_FONT_SCALE = 1.15f;

    static float textScale(int size) {
        return TEXT_SCALES[Math.max(0, Math.min(TEXT_SCALES.length - 1, size))];
    }

    /** Hauteur en dp d'une ligne de texte : elle grandit avec le texte, pour ne jamais le couper. */
    static int tall(Context c, float v) {
        return dp(c, v * Math.max(1f, c.getResources().getConfiguration().fontScale / DESIGN_FONT_SCALE));
    }

    /** Écrit en « sp », ou plus petit si le texte ne tient pas dans la largeur. */
    static void fit(TextView t, float sp, int widthPx) {
        t.setTextSize(sp);
        float w = t.getPaint().measureText(t.getText().toString());
        if (widthPx > 0 && w > widthPx) {
            t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, t.getTextSize() * widthPx / w * 0.98f);
        }
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    private Ui() {}
}
