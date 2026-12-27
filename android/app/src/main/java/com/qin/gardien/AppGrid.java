package com.qin.gardien;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Grille d'icônes partagée par le menu et par « מתקדם » (même look, mêmes touches). */
final class AppGrid {

    static final class Item {
        final String pkg;
        final CharSequence label;
        final Drawable icon;
        /** Couleur du rond (nos entrées), ou 0 : une vraie appli, avec sa propre icône. */
        final int color;
        /** Petit chiffre rouge sur l'icône (ex. appels manqués), 0 = rien. */
        int badge;
        Item(String p, CharSequence l, Drawable i) { this(p, l, i, 0); }
        Item(String p, CharSequence l, Drawable i, int c) { pkg = p; label = l; icon = i; color = c; }
        /** Nos entrées : icône blanche dans un rond de couleur. */
        boolean special() { return color != 0; }
    }

    static final class Adapter extends BaseAdapter {
        private final Context ctx;
        List<Item> items = new ArrayList<>();
        int iconDp = 40;
        /** Mode « bouger » : appli choisie, encadrée en doré (-1 = aucune). */
        int picked = -1;
        /** Couleurs des cases : celles du thème, ou de la nuit sur une photo. */
        Ui.Palette colors = Ui.palette();

        Adapter(Context c) { ctx = c; }

        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            FrameLayout cell = convert instanceof FrameLayout ? (FrameLayout) convert : newCell();
            LinearLayout col = (LinearLayout) cell.getChildAt(0);
            ImageView move = (ImageView) cell.getChildAt(1);
            FrameLayout holder = (FrameLayout) col.getChildAt(0);
            ImageView icon = (ImageView) holder.getChildAt(0);
            TextView count = (TextView) holder.getChildAt(1);
            TextView label = (TextView) col.getChildAt(1);
            Item a = items.get(pos);
            boolean moving = pos == picked;

            int side = dp(ctx, 6);                    // place pour la pastille en haut
            FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(dp(ctx, iconDp), dp(ctx, iconDp));
            il.setMargins(side, 0, side, 0);
            icon.setLayoutParams(il);
            count.setText(a.badge > 9 ? "9+" : String.valueOf(a.badge));
            count.setVisibility(a.badge > 0 ? View.VISIBLE : View.GONE);
            icon.setImageDrawable(a.icon);
            int p = a.special() ? dp(ctx, iconDp / 4) : 0;
            icon.setPadding(p, p, p, p);
            icon.setBackground(a.special() ? Ui.circle(a.color) : null);
            icon.setColorFilter(!a.special() ? null : new android.graphics.PorterDuffColorFilter(
                    a.color == colors.gold ? colors.onGold : Ui.WHITE, android.graphics.PorterDuff.Mode.SRC_IN));

            if (moving) {
                GradientDrawable mark = Ui.shape(ctx, Ui.blend(colors.card, 0x33F5C451), 12);
                mark.setStroke(dp(ctx, 2), colors.gold);
                cell.setBackground(mark);
            } else {
                cell.setBackground(Ui.stateBg(ctx, colors.card, 12, colors));
            }
            move.setVisibility(moving ? View.VISIBLE : View.GONE);
            move.setBackground(Ui.circle(colors.gold));
            move.setColorFilter(colors.onGold);
            label.setText(a.label);
            label.setTextColor(moving ? android.content.res.ColorStateList.valueOf(colors.gold)
                    : new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_selected}, {}},
                    new int[]{colors.gold, colors.text}));
            cell.setContentDescription(a.label);
            return cell;
        }

        private FrameLayout newCell() {
            FrameLayout cell = new FrameLayout(ctx);
            cell.setMinimumHeight(dp(ctx, 96));
            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setPadding(dp(ctx, 4), dp(ctx, 8), dp(ctx, 4), dp(ctx, 6));
            cell.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            FrameLayout holder = new FrameLayout(ctx);
            holder.addView(new ImageView(ctx));
            TextView count = Ui.text(ctx, "", 10, Ui.WHITE);
            count.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            count.setGravity(Gravity.CENTER);
            count.setIncludeFontPadding(false);
            count.setBackground(Ui.shape(ctx, Ui.RED, 12));
            count.setMinWidth(dp(ctx, 18));
            count.setPadding(dp(ctx, 4), 0, dp(ctx, 4), 0);
            holder.addView(count, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(ctx, 18),
                    Gravity.TOP | Gravity.END));
            col.addView(holder, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView label = Ui.text(ctx, "", 13, colors.text);
            label.setTypeface(Ui.medium());
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(2);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            label.setPadding(0, dp(ctx, 6), 0, 0);
            // Nom toujours centré sous l'icône, même en hébreu ou s'il est long.
            label.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            label.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_RTL);
            col.addView(label, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            ImageView move = new ImageView(ctx);
            move.setImageResource(R.drawable.ic_move);
            int in = dp(ctx, 4);
            move.setPadding(in, in, in, in);
            FrameLayout.LayoutParams ml = new FrameLayout.LayoutParams(dp(ctx, 20), dp(ctx, 20), Gravity.TOP | Gravity.END);
            ml.setMargins(in, in, in, in);
            cell.addView(move, ml);
            return cell;
        }
    }

    static GridView make(Context c) {
        GridView grid = new GridView(c);
        grid.setVerticalSpacing(dp(c, 6));
        grid.setHorizontalSpacing(dp(c, 6));
        grid.setPadding(dp(c, 8), 0, dp(c, 8), dp(c, 6));
        grid.setClipToPadding(false);
        // L'anneau de l'appli choisie est dessiné par la case elle-même.
        grid.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        grid.setDrawSelectorOnTop(false);
        grid.setFocusable(true);
        Ui.scrollBar(grid);
        // Le menu se lit de droite à gauche (hébreu) : la 1re appli en haut à droite.
        if (rtl(c)) grid.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return grid;
    }

    static void apply(GridView grid, Adapter adapter, int size) {
        grid.setNumColumns(Launcher.columnsFor(size));
        adapter.iconDp = Launcher.iconDpFor(size);
        if (grid.getAdapter() != adapter) grid.setAdapter(adapter);
        else adapter.notifyDataSetChanged();
    }

    /** Aide du bas de page : [OK] texte. */
    static LinearLayout hint(Context c, String key, String text, Ui.Palette p) {
        LinearLayout h = new LinearLayout(c);
        h.setGravity(Gravity.CENTER);
        h.setPadding(dp(c, 8), dp(c, 4), dp(c, 8), dp(c, 9));
        if (key != null) {
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.tall(c, 19));
            kl.setMarginEnd(dp(c, 6));
            h.addView(Ui.keyCap(c, key, p), kl);
        }
        h.addView(Ui.text(c, text, 12, p.sub));
        return h;
    }

    /** Téléphone en hébreu (ou arabe…) → écrans de droite à gauche. */
    static boolean rtl(Context c) {
        String lang = c.getResources().getConfiguration().getLocales().get(0).getLanguage();
        return lang.equals("iw") || lang.equals("he") || lang.equals("ar") || lang.equals("fa") || lang.equals("yi")
                || android.text.TextUtils.getLayoutDirectionFromLocale(java.util.Locale.getDefault()) == View.LAYOUT_DIRECTION_RTL;
    }

    static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    private AppGrid() {}
}
