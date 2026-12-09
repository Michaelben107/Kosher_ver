package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar;

import java.util.ArrayList;
import java.util.List;

/**
 * « סידור » (Edot HaMizrah) et « תהילים » : une liste en gros caractères, en hébreu.
 * OK / toucher = ouvrir ; Retour = remonter.
 */
public class SeferActivity extends Activity {

    static final String EXTRA_MODE = "mode";
    static final String MODE_SIDDUR = "siddur";
    static final String MODE_TEHILLIM = "tehillim";

    private ListView list;
    private TextView title;
    private TextView status;
    private final List<String> labels = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private final java.util.ArrayDeque<Sefaria.Node> stack = new java.util.ArrayDeque<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(AppGrid.bg());
        root.setPadding(dp(10), dp(30), dp(10), dp(10));

        title = new TextView(this);
        title.setTextColor(Color.WHITE);
        title.setTextSize(24);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, dp(8));
        root.addView(title);

        status = new TextView(this);
        status.setTextColor(Color.parseColor("#B9C4E0"));
        status.setTextSize(16);
        status.setGravity(Gravity.CENTER);
        root.addView(status);

        list = new ListView(this);
        list.setSelector(AppGrid.selector(this));
        list.setDivider(null);
        adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels) {
            @Override
            public View getView(int pos, View convert, ViewGroup parent) {
                TextView t = (TextView) super.getView(pos, convert, parent);
                t.setTextColor(Color.WHITE);
                t.setTextSize(20);
                t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                t.setPadding(dp(14), dp(12), dp(14), dp(12));
                return t;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> actions.get(pos).run());
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        if (MODE_TEHILLIM.equals(getIntent().getStringExtra(EXTRA_MODE))) showTehillim();
        else loadSiddur();
    }

    // ------------------------------------------------------------------ Tehillim

    private void showTehillim() {
        title.setText("תהילים");
        status.setText("");
        labels.clear();
        actions.clear();
        JewishCalendar jc = new JewishCalendar();
        int day = jc.getJewishDayOfMonth();
        int[] r = Sefaria.tehillimForDay(day, jc.getDaysInJewishMonth());
        labels.add("תהילים ליום " + Sefaria.hebrewNumber(day) + " בחודש  (" + Sefaria.hebrewNumber(r[0])
                + (r[1] != r[0] ? "–" + Sefaria.hebrewNumber(r[1]) : "") + ")");
        actions.add(() -> read("תהילים ליום " + Sefaria.hebrewNumber(day),
                r[0] == r[1] ? "Psalms " + r[0] : "Psalms " + r[0] + "-" + r[1], 0));
        for (int i = 1; i <= 150; i++) {
            final int ch = i;
            labels.add("פרק " + Sefaria.hebrewNumber(i));
            actions.add(() -> read("תהילים פרק " + Sefaria.hebrewNumber(ch), "Psalms " + ch, ch));
        }
        adapter.notifyDataSetChanged();
        list.requestFocus();
    }

    // ------------------------------------------------------------------ Siddur

    private void loadSiddur() {
        title.setText("סידור עדות המזרח");
        status.setText("טוען…");
        new Thread(() -> {
            try {
                Sefaria.Node root = Sefaria.siddurIndex(this);
                runOnUiThread(() -> {
                    status.setText("");
                    stack.clear();
                    stack.push(root);
                    showNode(root);
                });
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("אין חיבור לאינטרנט. נסי שוב כשיש רשת."));
            }
        }, "siddur").start();
    }

    private void showNode(Sefaria.Node n) {
        title.setText(stack.size() <= 1 ? "סידור עדות המזרח" : n.he);
        labels.clear();
        actions.clear();
        for (Sefaria.Node c : n.children) {
            labels.add(c.leaf() ? c.he : c.he + "  ›");
            actions.add(() -> {
                if (c.leaf()) {
                    read(c.he, c.ref, 0);
                } else {
                    stack.push(c);
                    showNode(c);
                }
            });
        }
        adapter.notifyDataSetChanged();
        list.setSelection(0);
        list.requestFocus();
    }

    private void read(String heTitle, String ref, int psalm) {
        startActivity(new Intent(this, ReaderActivity.class)
                .putExtra(ReaderActivity.EXTRA_TITLE, heTitle)
                .putExtra(ReaderActivity.EXTRA_REF, ref)
                .putExtra(ReaderActivity.EXTRA_PSALM, psalm));
    }

    @Override
    public void onBackPressed() {
        if (stack.size() > 1) {
            stack.pop();
            showNode(stack.peek());
            return;
        }
        super.onBackPressed();
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
