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
                cell.addView(new ImageView(ctx));
                TextView label = new TextView(ctx);
                label.setTextColor(Color.WHITE);
                label.setTextSize(13);
                label.setGravity(Gravity.CENTER);
                label.setMaxLines(1);
                label.setPadding(0, dp(ctx, 8), 0, 0);
                cell.addView(label);
            }
            ImageView icon = (ImageView) cell.getChildAt(0);
            icon.setLayoutParams(new LinearLayout.LayoutParams(dp(ctx, iconDp), dp(ctx, iconDp)));
            Item a = items.get(pos);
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
                cell.setBackground(null);
            }
            ((TextView) cell.getChildAt(1)).setText(a.label);
            cell.setContentDescription(a.label);
            return cell;
        }
    }

    static GridView make(Context c) {
        GridView grid = new GridView(c);
        grid.setVerticalSpacing(dp(c, 20));
        grid.setPadding(dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 6));
        grid.setSelector(selector(c));      // cadre lumineux = appli sélectionnée (touches)
        grid.setDrawSelectorOnTop(false);
        grid.setFocusable(true);
        grid.setVerticalScrollBarEnabled(false);
        return grid;
    }

    static void apply(GridView grid, Adapter adapter, int size) {
        grid.setNumColumns(Launcher.columnsFor(size));
        adapter.iconDp = Launcher.iconDpFor(size);
        if (grid.getAdapter() != adapter) grid.setAdapter(adapter);
        else adapter.notifyDataSetChanged();
    }

    static GradientDrawable bg() {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#23408E"), Color.parseColor("#16233F")});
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

    static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    private AppGrid() {}
}
