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
 * grandes lignes avec icône ronde, titre et sous-titre, interrupteur ; cadre blanc
 * bien visible sur la ligne choisie avec les flèches ; fenêtres de choix en grand.
 */
final class Ui {

    // Palette « nuit de Jérusalem » : fond bleu nuit, surfaces un ton plus clair, or de la pierre.
    static final int WHITE = 0xFFFFFFFF;
    static final int TEXT = 0xFFF3F5FA;
    static final int SUB = 0xFFA6B0CB;
    static final int ACCENT = 0xFFF5C451;
    static final int ON_ACCENT = 0xFF2A1E00;
    static final int BG_TOP = 0xFF1B2440;
    static final int BG = 0xFF10162A;
    static final int SURFACE = 0xFF1C2439;
    static final int SURFACE_HI = 0xFF2A3454;
    static final int LINE = 0x17FFFFFF;
    static final int BLUE = 0xFF3D63C9;
    static final int GREEN = 0xFF2E9E62;
    static final int RED = 0xFFD64545;
    static final int PURPLE = 0xFF7B5BD6;
    static final int ORANGE = 0xFFE58A2E;
    static final int TEAL = 0xFF1E9AA0;
    static final int GREY = 0xFF6B7490;
    static final int CARD = 0x1FFFFFFF;
    static final int DIALOG = 0xFF1E2741;

    // ------------------------------------------------------------ fonds

    /** Fond d'une ligne : discret, et un vrai cadre blanc quand elle est choisie (flèches) ou touchée. */
    static Drawable rowBg(Context c) {
        return stateBg(c, SURFACE, 20);
    }

    /** Fond de page : bleu nuit, à peine plus clair en haut. */
    static Drawable pageBg() {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{BG_TOP, BG, BG});
    }

    /** Ligne choisie avec les flèches : un ton plus clair et un fin cadre doré. */
    static Drawable stateBg(Context c, int color, int radiusDp) {
        GradientDrawable on = new GradientDrawable();
        on.setColor(Color.alpha(color) < 0x30 ? blend(SURFACE_HI, color) : blend(color, 0x22FFFFFF));
        on.setCornerRadius(dp(c, radiusDp));
        on.setStroke(dp(c, 2), isGold(color) ? WHITE : ACCENT);
        GradientDrawable off = new GradientDrawable();
        off.setColor(color);
        off.setCornerRadius(dp(c, radiusDp));
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, on);
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{android.R.attr.state_selected}, on);
        s.addState(new int[]{}, off);
        return s;
    }

    private static boolean isGold(int color) {
        return Math.abs(Color.red(color) - Color.red(ACCENT)) < 24 && Math.abs(Color.green(color) - Color.green(ACCENT)) < 24
                && Math.abs(Color.blue(color) - Color.blue(ACCENT)) < 40 && Color.alpha(color) > 0xC0;
    }

    /** Fond « tonal » d'une couleur : la couleur fondue dans la nuit (icônes, pastilles). */
    static int container(int color) {
        return blend(0xFF161D31, (color & 0x00FFFFFF) | 0x5C000000);
    }

    /** Couleur claire de la même teinte, pour l'icône posée sur container(). */
    static int onContainer(int color) {
        return blend(color | 0xFF000000, 0x80FFFFFF);
    }

    /** Fond plat qui suit l'état (choisi = cadre doré), sans couleur au repos. */
    static Drawable flatBg(Context c, int radiusDp) {
        return stateBg(c, 0x00000000, radiusDp);
    }

    /** Sélecteur des listes : la ligne choisie s'éclaire avec un cadre doré. */
    static Drawable listSelector(Context c) {
        GradientDrawable on = new GradientDrawable();
        on.setColor(SURFACE_HI);
        on.setCornerRadius(dp(c, 18));
        on.setStroke(dp(c, 2), ACCENT);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, on);
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{android.R.attr.state_selected}, on);
        s.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return s;
    }

    /** Sélection d'une photo : seulement un cadre doré, l'intérieur reste transparent pour voir la photo. */
    static Drawable photoSelector(Context c) {
        GradientDrawable on = new GradientDrawable();
        on.setColor(Color.TRANSPARENT);
        on.setStroke(dp(c, 4), ACCENT);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, on);
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{android.R.attr.state_selected}, on);
        s.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return s;
    }

    /** Petite pastille arrondie (compteur, fête, paracha…). */
    static TextView pill(Context c, String text, int bg, int fg) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextColor(fg);
        t.setTextSize(13);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(dp(c, 10), dp(c, 3), dp(c, 10), dp(c, 3));
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(dp(c, 999));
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

    /** Icône claire dans un rond « tonal » de la même couleur (style Android moderne). */
    static Drawable roundIcon(Context c, int icon, int color) {
        Drawable ic = c.getDrawable(icon).mutate();
        ic.setTint(onContainer(color));
        LayerDrawable d = new LayerDrawable(new Drawable[]{circle(container(color)), ic});
        int pad = dp(c, 9);
        d.setLayerInset(1, pad, pad, pad, pad);
        return d;
    }

    /** Rond avec l'initiale du nom (contacts, appels). */
    static TextView avatar(Context c, String name, int sizeDp) {
        TextView t = new TextView(c);
        String n = name == null ? "" : name.trim();
        t.setText(n.isEmpty() ? "#" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase());
        t.setTextColor(AVATAR_TEXT);
        t.setTextSize(sizeDp * 0.40f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setGravity(Gravity.CENTER);
        t.setBackground(circle(avatarColor(n)));
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return t;
    }

    static final int[] AVATAR_COLORS = {0xFFA8C7FA, 0xFF9ED6B0, 0xFFD3BFFF, 0xFFFFC08A, 0xFF8ED7D2,
            0xFFF5A8C8, 0xFFC9DB8E, 0xFFE9C79B};
    static final int AVATAR_TEXT = 0xFF1A2033;

    /** Met à jour un rond d'initiale déjà affiché (listes). */
    static void setAvatar(TextView t, String name) {
        String n = name == null ? "" : name.trim();
        t.setText(n.isEmpty() ? "#" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase());
        t.setTextColor(AVATAR_TEXT);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setGravity(Gravity.CENTER);
        t.setBackground(circle(avatarColor(n)));
    }

    /** Rond gris avec une silhouette : numéro inconnu. */
    static void setUnknownAvatar(Context c, TextView t) {
        t.setText("");
        t.setBackground(roundIcon(c, R.drawable.ic_person, GREY));
    }

    /** Toujours la même couleur pour le même nom (pur, testable). */
    static int avatarColor(String name) {
        int h = name == null ? 0 : name.hashCode();
        return AVATAR_COLORS[Math.floorMod(h, AVATAR_COLORS.length)];
    }

    // ------------------------------------------------------------ pages

    /** Page avec défilement : grand titre en haut ; renvoie la colonne où ajouter les lignes. */
    static LinearLayout page(Activity a, String title, String subtitle) {
        ScrollView scroll = new ScrollView(a);
        scroll.setBackground(pageBg());
        scroll.setFillViewport(true);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(a, 12), dp(a, 22), dp(a, 12), dp(a, 18));
        scroll.addView(col);
        TextView t = title(a, title);
        t.setPadding(dp(a, 6), 0, dp(a, 6), subtitle == null ? dp(a, 12) : 0);
        col.addView(t);
        if (subtitle != null) {
            TextView s = new TextView(a);
            s.setText(subtitle);
            s.setTextColor(SUB);
            s.setTextSize(14);
            s.setPadding(dp(a, 6), dp(a, 2), dp(a, 6), dp(a, 12));
            col.addView(s);
        }
        a.setContentView(scroll);
        return col;
    }

    /** Grand titre de page (au début de la ligne, comme Android aujourd'hui). */
    static TextView title(Context c, String text) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextColor(TEXT);
        t.setTextSize(28);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    static TextView section(LinearLayout parent, String text) {
        TextView t = new TextView(parent.getContext());
        t.setText(text);
        t.setTextColor(ACCENT);
        t.setTextSize(14);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(dp(parent.getContext(), 10), dp(parent.getContext(), 16), dp(parent.getContext(), 10),
                dp(parent.getContext(), 6));
        parent.addView(t);
        return t;
    }

    static TextView note(LinearLayout parent, String text) {
        TextView t = new TextView(parent.getContext());
        t.setText(text);
        t.setTextColor(SUB);
        t.setTextSize(15);
        t.setPadding(dp(parent.getContext(), 8), dp(parent.getContext(), 4), dp(parent.getContext(), 8),
                dp(parent.getContext(), 4));
        parent.addView(t);
        return t;
    }

    /** Une ligne : [icône] titre / sous-titre [à droite : interrupteur, valeur ou ‹]. */
    static final class Row {
        final LinearLayout view;
        final TextView title;
        final TextView summary;
        final LinearLayout end;
        Toggle toggle;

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
            end.addView(iv, new LinearLayout.LayoutParams(dp(view.getContext(), 24), dp(view.getContext(), 24)));
            return this;
        }

        Row value(String text) {
            TextView v = new TextView(view.getContext());
            v.setText(text);
            v.setTextColor(ACCENT);
            v.setTextSize(15);
            end.addView(v);
            return this;
        }
    }

    static Row row(LinearLayout parent, Drawable icon, String title, CharSequence summary) {
        Context c = parent.getContext();
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setMinimumHeight(dp(c, 62));
        v.setPadding(dp(c, 14), dp(c, 9), dp(c, 14), dp(c, 9));
        v.setBackground(rowBg(c));
        v.setFocusable(true);
        v.setClickable(true);
        if (icon != null) {
            ImageView iv = new ImageView(c);
            iv.setImageDrawable(icon);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(c, 40), dp(c, 40));
            ip.setMarginEnd(dp(c, 14));
            v.addView(iv, ip);
        }
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextColor(TEXT);
        t.setTextSize(17);
        texts.addView(t);
        TextView s = new TextView(c);
        s.setTextColor(SUB);
        s.setTextSize(13.5f);
        texts.addView(s);
        v.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout end = new LinearLayout(c);
        end.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ep.setMarginStart(dp(c, 8));
        v.addView(end, ep);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(c, 6);
        parent.addView(v, lp);
        return new Row(v, t, s, end).summary(summary);
    }

    // ------------------------------------------------------------ fiches : boutons ronds, cartes groupées

    /** Bouton rond « tonal » avec son nom dessous (fiche contact, fiche d'appel). */
    static LinearLayout action(Context c, int icon, int color, String label, View.OnClickListener click) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setPadding(dp(c, 4), dp(c, 8), dp(c, 4), dp(c, 8));
        v.setBackground(flatBg(c, 20));
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnClickListener(click);
        ImageView iv = new ImageView(c);
        iv.setImageDrawable(roundIcon(c, icon, color));
        v.addView(iv, new LinearLayout.LayoutParams(dp(c, 52), dp(c, 52)));
        TextView t = new TextView(c);
        t.setText(label);
        t.setTextColor(TEXT);
        t.setTextSize(13.5f);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(0, dp(c, 6), 0, 0);
        v.addView(t);
        return v;
    }

    /** Rangée de boutons ronds, répartis sur la largeur. */
    static LinearLayout actions(LinearLayout parent, View... buttons) {
        LinearLayout row = new LinearLayout(parent.getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        for (View b : buttons) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(parent.getContext(), 3), 0, dp(parent.getContext(), 3), 0);
            row.addView(b, lp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(parent.getContext(), 10);
        parent.addView(row, lp);
        return row;
    }

    /** Carte qui regroupe plusieurs petites lignes (séparées par un trait fin). */
    static LinearLayout card(LinearLayout parent) {
        Context c = parent.getContext();
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 4));
        GradientDrawable g = new GradientDrawable();
        g.setColor(SURFACE);
        g.setCornerRadius(dp(c, 20));
        card.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(c, 8);
        parent.addView(card, lp);
        return card;
    }

    /** Petite ligne dans une carte : icône, titre, sous-titre, et à la fin une valeur. */
    static Row cardRow(LinearLayout card, Drawable icon, String title, CharSequence summary, String endText) {
        Context c = card.getContext();
        if (card.getChildCount() > 0) {
            View line = new View(c);
            line.setBackgroundColor(LINE);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
            ll.setMarginStart(dp(c, icon != null ? 54 : 14));
            ll.setMarginEnd(dp(c, 14));
            card.addView(line, ll);
        }
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setMinimumHeight(dp(c, 52));
        v.setPadding(dp(c, 10), dp(c, 7), dp(c, 12), dp(c, 7));
        v.setBackground(flatBg(c, 16));
        v.setFocusable(true);
        v.setClickable(true);
        if (icon != null) {
            ImageView iv = new ImageView(c);
            iv.setImageDrawable(icon);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(c, 32), dp(c, 32));
            ip.setMarginEnd(dp(c, 12));
            v.addView(iv, ip);
        }
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextColor(TEXT);
        t.setTextSize(16);
        texts.addView(t);
        TextView s = new TextView(c);
        s.setTextColor(SUB);
        s.setTextSize(13);
        texts.addView(s);
        v.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout end = new LinearLayout(c);
        end.setGravity(Gravity.CENTER_VERTICAL);
        if (endText != null) {
            TextView e = new TextView(c);
            e.setText(endText);
            e.setTextColor(SUB);
            e.setTextSize(14);
            end.addView(e);
        }
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ep.setMarginStart(dp(c, 8));
        v.addView(end, ep);
        card.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return new Row(v, t, s, end).summary(summary);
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
        r.end.addView(t, new LinearLayout.LayoutParams(dp(parent.getContext(), 50), dp(parent.getContext(), 30)));
        r.view.setOnClickListener(v -> {
            t.on = !t.on;
            t.invalidate();
            listener.onToggle(t.on);
        });
        return r;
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
            paint.setColor(on ? 0xFF34C46B : 0x55FFFFFF);
            canvas.drawRoundRect(0, 0, w, h, r, r, paint);
            paint.setColor(WHITE);
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            boolean right = on != rtl;
            float cx = right ? w - r : r;
            canvas.drawCircle(cx, r, r - dp(getContext(), 3), paint);
        }
    }

    // ------------------------------------------------------------ boutons

    static Button button(Context c, String text, int color) {
        Button b = new Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(17);
        b.setTextColor(isGold(color) ? ON_ACCENT : WHITE);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setBackground(stateBg(c, color, 999));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 52));
        return b;
    }

    static Button addButton(LinearLayout parent, String text, int color) {
        Button b = button(parent.getContext(), text, color);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(parent.getContext(), 54));
        lp.topMargin = dp(parent.getContext(), 14);
        parent.addView(b, lp);
        return b;
    }

    // ------------------------------------------------------------ champ de texte

    static EditText field(Context c, String hint, int inputType) {
        EditText e = new MultiTap.KeyField(c);
        e.setHint(hint);
        e.setHintTextColor(0x99A6B0CB);
        e.setTextColor(TEXT);
        e.setTextSize(19);
        e.setSingleLine(true);
        e.setInputType(inputType);
        e.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));
        e.setBackground(stateBg(c, SURFACE, 16));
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
        return textInput(c, hint, inputType, startMode, 0, 16);
    }

    /** Champ en forme de pilule : [icône] texte … [אב] [clavier] ; cadre doré quand on y écrit. */
    static TextInput textInput(Context c, String hint, int inputType, int startMode, int icon, int radiusDp) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(stateBg(c, SURFACE, radiusDp));
        row.setAddStatesFromChildren(true);
        row.setPadding(dp(c, icon != 0 ? 14 : 4), dp(c, 4), dp(c, 6), dp(c, 4));
        if (icon != 0) {
            ImageView iv = new ImageView(c);
            iv.setImageResource(icon);
            iv.setColorFilter(SUB);
            row.addView(iv, new LinearLayout.LayoutParams(dp(c, 22), dp(c, 22)));
        }
        EditText e = field(c, hint, inputType);
        e.setBackground(null);
        e.setPadding(dp(c, 10), dp(c, 10), dp(c, 8), dp(c, 10));
        row.addView(e, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView chip = new TextView(c);
        chip.setTextColor(ACCENT);
        chip.setTextSize(14);
        chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(c, 10), 0, dp(c, 10), 0);
        chip.setBackground(stateBg(c, container(ACCENT), 999));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(c, 34));
        cp.setMarginStart(dp(c, 4));
        row.addView(chip, cp);
        ImageView kb = new ImageView(c);
        kb.setImageResource(R.drawable.ic_keyboard);
        kb.setColorFilter(SUB);
        kb.setPadding(dp(c, 7), dp(c, 7), dp(c, 7), dp(c, 7));
        kb.setBackground(flatBg(c, 999));
        kb.setClickable(true);
        LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(dp(c, 38), dp(c, 38));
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

    static TextView label(LinearLayout parent, String text) {
        TextView t = new TextView(parent.getContext());
        t.setText(text);
        t.setTextColor(SUB);
        t.setTextSize(15);
        t.setPadding(dp(parent.getContext(), 6), dp(parent.getContext(), 14), dp(parent.getContext(), 6),
                dp(parent.getContext(), 6));
        parent.addView(t);
        return t;
    }

    // ------------------------------------------------------------ fenêtres

    interface OnPick {
        void onPick(int which);
    }

    private static Dialog dialog(Activity a, View content) {
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(DIALOG);
        bg.setCornerRadius(dp(a, 26));
        content.setBackground(bg);
        d.setContentView(content);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (a.getResources().getDisplayMetrics().widthPixels * 0.92f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        return d;
    }

    private static LinearLayout dialogColumn(Activity a, String title) {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(a, 14), dp(a, 18), dp(a, 14), dp(a, 14));
        if (title != null) {
            TextView t = new TextView(a);
            t.setText(title);
            t.setTextColor(WHITE);
            t.setTextSize(21);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            t.setPadding(dp(a, 8), 0, dp(a, 8), dp(a, 12));
            col.addView(t);
        }
        return col;
    }

    /** Grande fenêtre de choix (un rond plein = choix actuel). Flèches + OK, ou au doigt. */
    static Dialog choose(Activity a, String title, String[] items, int checked, OnPick onPick) {
        return choose(a, title, items, checked, null, onPick);
    }

    static Dialog choose(Activity a, String title, String[] items, int checked, boolean[] disabled, OnPick onPick) {
        LinearLayout col = dialogColumn(a, title);
        ListView list = new ListView(a);
        list.setDivider(null);
        list.setSelector(listSelector(a));
        list.setDrawSelectorOnTop(false);
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return items.length; }
            @Override public Object getItem(int i) { return items[i]; }
            @Override public long getItemId(int i) { return i; }
            @Override public boolean isEnabled(int i) { return disabled == null || !disabled[i]; }

            @Override
            public View getView(int i, View convert, ViewGroup parent) {
                LinearLayout r = new LinearLayout(a);
                r.setOrientation(LinearLayout.HORIZONTAL);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setMinimumHeight(dp(a, 56));
                r.setPadding(dp(a, 12), dp(a, 6), dp(a, 12), dp(a, 6));
                View dot = new View(a);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setStroke(dp(a, 2), i == checked ? ACCENT : SUB);
                g.setColor(i == checked ? ACCENT : Color.TRANSPARENT);
                dot.setBackground(g);
                LinearLayout.LayoutParams dp1 = new LinearLayout.LayoutParams(dp(a, 20), dp(a, 20));
                dp1.setMarginEnd(dp(a, 14));
                r.addView(dot, dp1);
                TextView t = new TextView(a);
                t.setText(items[i]);
                t.setTextSize(19);
                t.setTextColor(isEnabled(i) ? WHITE : 0x66FFFFFF);
                r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                return r;
            }
        });
        col.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        Dialog d = dialog(a, col);
        list.setOnItemClickListener((p, v, pos, id) -> {
            d.dismiss();
            onPick.onPick(pos);
        });
        d.show();
        list.requestFocus();
        list.setSelection(Math.max(0, checked));
        return d;
    }

    /** Question oui / non (ex. « למחוק? »). */
    static Dialog confirm(Activity a, String message, String ok, int okColor, Runnable onOk) {
        LinearLayout col = dialogColumn(a, null);
        TextView m = new TextView(a);
        m.setText(message);
        m.setTextColor(WHITE);
        m.setTextSize(20);
        m.setPadding(dp(a, 8), dp(a, 4), dp(a, 8), dp(a, 14));
        col.addView(m);
        Dialog d = dialog(a, col);
        Button yes = addButton(col, ok, okColor);
        Button no = addButton(col, a.getString(R.string.pin_cancel), 0x33FFFFFF);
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
        LinearLayout col = dialogColumn(a, title);
        TextInput in = textInput(a, "", InputType.TYPE_CLASS_TEXT, MultiTap.HEBREW);
        EditText e = in.edit;
        e.setText(initial);
        col.addView(in.view, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        Dialog d = dialog(a, col);
        Button save = addButton(col, a.getString(R.string.adv_save), BLUE);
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

    static boolean isOk(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER;
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    private Ui() {}
}
