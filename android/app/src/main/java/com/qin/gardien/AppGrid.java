package com.qin.gardien;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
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
        /** Petit chiffre rouge sur l'icône (ex. appels manqués), 0 = rien. */
        int badge;
        Item(String p, CharSequence l, Drawable i) { pkg = p; label = l; icon = i; }
        /** Entrée spéciale (pas une vraie appli) : icône ronde claire. */
        boolean special() { return pkg.startsWith("@"); }
    }

    static final class Adapter extends BaseAdapter {
        private final Context ctx;
        List<Item> items = new ArrayList<>();
        int iconDp = 52;
        /** Mode « bouger » : appli choisie, encadrée en jaune (-1 = aucune). */
        int picked = -1;

        Adapter(Context c) { ctx = c; }

        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            LinearLayout cell;
            if (convert instanceof LinearLayout) {
                cell = (LinearLayout) convert;
            } else {
                cell = new LinearLayout(ctx);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(dp(ctx, 4), dp(ctx, 10), dp(ctx, 4), dp(ctx, 10));
                android.widget.FrameLayout holder = new android.widget.FrameLayout(ctx);
                holder.addView(new ImageView(ctx));
                TextView count = new TextView(ctx);
                count.setTextColor(Color.WHITE);
                count.setTextSize(12);
                count.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                count.setGravity(Gravity.CENTER);
                GradientDrawable dot = new GradientDrawable();
                dot.setColor(Color.parseColor("#E53935"));
                dot.setCornerRadius(dp(ctx, 12));
                dot.setStroke(dp(ctx, 2), Color.WHITE);
                count.setBackground(dot);
                count.setMinWidth(dp(ctx, 22));
                count.setPadding(dp(ctx, 5), 0, dp(ctx, 5), 0);
                holder.addView(count, new android.widget.FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, dp(ctx, 22), Gravity.TOP | Gravity.END));
                // Taille de l'icône seulement (sinon, en hébreu, l'icône part sur le côté droit)
                cell.addView(holder, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                TextView label = new TextView(ctx);
                label.setTextColor(Color.WHITE);
                label.setTextSize(14);
                label.setGravity(Gravity.CENTER);
                label.setMaxLines(2);
                label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                label.setShadowLayer(6, 0, 1, 0xCC000000);   // lisible sur les beaux fonds
                label.setPadding(0, dp(ctx, 8), 0, 0);
                // Nom toujours centré sous l'icône, même en hébreu ou s'il est long.
                label.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
                label.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_RTL);
                label.setHorizontallyScrolling(false);
                cell.addView(label, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            android.widget.FrameLayout holder = (android.widget.FrameLayout) cell.getChildAt(0);
            ImageView icon = (ImageView) holder.getChildAt(0);
            TextView count = (TextView) holder.getChildAt(1);
            int pad = dp(ctx, 6);                    // place pour la pastille en haut
            icon.setLayoutParams(new android.widget.FrameLayout.LayoutParams(dp(ctx, iconDp), dp(ctx, iconDp)));
            ((android.widget.FrameLayout.LayoutParams) icon.getLayoutParams()).setMargins(pad, pad, pad, 0);
            Item a = items.get(pos);
            count.setText(a.badge > 9 ? "9+" : String.valueOf(a.badge));
            count.setVisibility(a.badge > 0 ? View.VISIBLE : View.GONE);
            icon.setImageDrawable(a.icon);
            if (a.special()) {
                GradientDrawable round = new GradientDrawable();
                round.setShape(GradientDrawable.OVAL);
                round.setColor(Color.parseColor("#E8EEFF"));
                icon.setBackground(round);
                int p = dp(ctx, iconDp / 5);
                icon.setPadding(p, p, p, p);
            } else {
                icon.setBackground(null);
                icon.setPadding(0, 0, 0, 0);
            }
            if (pos == picked) {
                GradientDrawable mark = new GradientDrawable();
                mark.setColor(Color.parseColor("#33FFD54F"));
                mark.setCornerRadius(dp(ctx, 18));
                mark.setStroke(dp(ctx, 3), Color.parseColor("#FFD54F"));
                cell.setBackground(mark);
            } else {
                cell.setBackground(selector(ctx));    // cadre quand l'appli est choisie (flèches) ou touchée
            }
            ((TextView) cell.getChildAt(1)).setText(a.label);
            cell.setContentDescription(a.label);
            return cell;
        }
    }

    /**
     * Grille dont la dernière ligne, si elle n'est pas pleine, est centrée au milieu de l'écran
     * (au lieu d'être collée à droite ou à gauche).
     */
    static final class CenteredGrid extends GridView {
        CenteredGrid(Context c) {
            super(c);
        }

        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            centerLastRow();
        }

        private void centerLastRow() {
            android.widget.ListAdapter a = getAdapter();
            int n = a == null ? 0 : a.getCount(), cols = getNumColumns();
            if (cols <= 1 || n == 0) return;
            int k = lastRowCount(n, cols);
            if (k == cols) return;
            int first = n - k, cw = getColumnWidth(), hs = getHorizontalSpacing();
            int shift = (cols - k) * (cw + hs) / 2;
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            for (int i = 0; i < getChildCount(); i++) {
                int pos = getFirstVisiblePosition() + i;
                if (pos < first) continue;
                int j = pos - first;
                int target = rtl ? getWidth() - getPaddingRight() - (j + 1) * cw - j * hs - shift
                        : getPaddingLeft() + j * (cw + hs) + shift;
                View v = getChildAt(i);
                v.offsetLeftAndRight(target - v.getLeft());
            }
        }
    }

    /** Nombre d'applis sur la dernière ligne (pur, testable). */
    static int lastRowCount(int n, int cols) {
        int k = n % cols;
        return k == 0 ? cols : k;
    }

    static GridView make(Context c) {
        GridView grid = new CenteredGrid(c);
        grid.setVerticalSpacing(dp(c, 20));
        grid.setPadding(dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 6));
        // Le cadre de l'appli choisie est dessiné par la case elle-même (suit la case centrée).
        grid.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        grid.setDrawSelectorOnTop(false);
        grid.setFocusable(true);
        grid.setVerticalScrollBarEnabled(false);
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

    static GradientDrawable bg() {
        // Bleu nuit, à peine plus clair en haut (même fond que les pages de réglages).
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Ui.BG_TOP, Ui.BG, Ui.BG});
    }

    static StateListDrawable selector(Context c) {
        GradientDrawable on = new GradientDrawable();
        on.setColor(Color.parseColor("#40FFFFFF"));
        on.setCornerRadius(dp(c, 18));
        on.setStroke(dp(c, 2), Color.parseColor("#CCFFFFFF"));
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, on);
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{android.R.attr.state_selected}, on);
        s.addState(new int[]{}, new GradientDrawable());
        return s;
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
