package com.qin.gardien;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar;

import java.util.ArrayList;
import java.util.List;

/**
 * « סידור » (Edot HaMizrah) : une liste en gros caractères, en hébreu.
 * « תהילים » : les chapitres du jour, puis les 150 chapitres en cases ; taper un numéro y saute.
 * OK / toucher = ouvrir ; Retour = remonter.
 */
public class SeferActivity extends KeyActivity {

    static final String EXTRA_MODE = "mode";
    static final String MODE_SIDDUR = "siddur";
    static final String MODE_TEHILLIM = "tehillim";
    private static final String SIDDUR_TITLE = "סידור עדות המזרח";
    private static final int PSALMS = 150;
    private static final int PSALM_COLUMNS = 5;

    // סידור
    private ListView list;
    private TextView parent;
    private TextView title;
    private TextView status;
    private final List<Sefaria.Node> nodes = new ArrayList<>();
    private final java.util.ArrayDeque<Sefaria.Node> stack = new java.util.ArrayDeque<>();
    /** Ligne ouverte à chaque niveau, pour la retrouver en revenant. */
    private final java.util.ArrayDeque<Integer> places = new java.util.ArrayDeque<>();

    // תהילים
    private GridView psalms;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String typed = "";
    private final Runnable forget = () -> typed = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = Ui.column(this);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(root);
        if (MODE_TEHILLIM.equals(getIntent().getStringExtra(EXTRA_MODE))) showTehillim(root);
        else showSiddur(root);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(forget);
        super.onDestroy();
    }

    // ------------------------------------------------------------------ Tehillim

    private void showTehillim(LinearLayout root) {
        root.addView(Ui.header(this, "תהילים", PSALMS + " פרקים"));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(dp(8), 0, dp(8), 0);
        JewishCalendar jc = new JewishCalendar();
        int day = jc.getJewishDayOfMonth();
        int[] r = Sefaria.tehillimForDay(day, jc.getDaysInJewishMonth());
        String dayName = Sefaria.punctuated(Sefaria.hebrewNumber(day));
        Ui.Row today = Ui.row(top, Ui.solidIcon(this, R.drawable.ic_book, Ui.TEAL), "תהילים ליום " + dayName + " בחודש",
                r[0] == r[1] ? "פרק " + Sefaria.hebrewNumber(r[0])
                        : "פרקים " + Sefaria.hebrewNumber(r[0]) + "–" + Sefaria.hebrewNumber(r[1])).chevron();
        today.view.setMinimumHeight(dp(52));
        today.onClick(v -> read("תהילים ליום " + dayName, "תהילים",
                r[0] == r[1] ? "Psalms " + r[0] : "Psalms " + r[0] + "-" + r[1], 0));
        LinearLayout all = new LinearLayout(this);
        all.setGravity(Gravity.CENTER_VERTICAL);
        TextView every = Ui.sectionText(this, "כל הפרקים");
        all.addView(every, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView jump = Ui.text(this, "הקישו מספר לקפיצה", 11.5f, Ui.SUB);
        jump.setPadding(dp(4), 0, dp(4), 0);
        all.addView(jump);
        top.addView(all);
        root.addView(top);

        psalms = new GridView(this);
        psalms.setNumColumns(PSALM_COLUMNS);
        psalms.setHorizontalSpacing(dp(4));
        psalms.setVerticalSpacing(dp(4));
        psalms.setPadding(dp(8), 0, dp(8), dp(8));
        psalms.setClipToPadding(false);
        psalms.setSelector(new ColorDrawable(Color.TRANSPARENT));       // chaque case dessine son anneau
        Ui.scrollBar(psalms);
        psalms.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return PSALMS; }
            @Override public Object getItem(int i) { return i + 1; }
            @Override public long getItemId(int i) { return i; }

            @Override
            public View getView(int i, View convert, ViewGroup parent) {
                TextView t = convert instanceof TextView ? (TextView) convert : psalmCell();
                t.setText(Sefaria.hebrewNumber(i + 1));
                t.setContentDescription("פרק " + Sefaria.hebrewNumber(i + 1));
                return t;
            }
        });
        psalms.setOnItemClickListener((p, v, pos, id) ->
                read("פרק " + Sefaria.hebrewNumber(pos + 1), "תהילים", "Psalms " + (pos + 1), pos + 1));
        root.addView(psalms, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        today.view.requestFocus();
    }

    private TextView psalmCell() {
        TextView t = Ui.text(this, "", 14.5f, Ui.TEXT);
        t.setTextColor(Ui.onSelect(Ui.TEXT));
        t.setTypeface(Ui.medium());
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setBackground(Ui.stateBg(this, Ui.SURFACE, 8));
        t.setLayoutParams(new GridView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(35)));
        return t;
    }

    /** « 1 », « 1 1 9 » : chaque chiffre précise le chapitre choisi. */
    private void jump(int digit) {
        int n = Sefaria.typedPsalm(typed, digit);
        handler.removeCallbacks(forget);
        handler.postDelayed(forget, 1500);
        if (n == 0) return;
        typed = String.valueOf(n);
        psalms.requestFocus();
        psalms.setSelection(n - 1);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (psalms != null && keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
            jump(keyCode - KeyEvent.KEYCODE_0);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // ------------------------------------------------------------------ Siddur

    private void showSiddur(LinearLayout root) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setMinimumHeight(dp(36));
        head.setPadding(dp(12), dp(2), dp(12), dp(4));
        parent = Ui.text(this, "", 11.5f, Ui.SUB);
        head.addView(parent);
        title = Ui.title(this, SIDDUR_TITLE);
        head.addView(title);
        root.addView(head);
        status = Ui.text(this, "", 13, Ui.SUB);
        status.setGravity(Gravity.CENTER);
        root.addView(status);

        list = new ListView(this);
        Ui.styleList(list);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> open(pos));
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        status.setText("טוען…");
        new Thread(() -> {
            try {
                Sefaria.Node index = Sefaria.siddurIndex(this);
                runOnUiThread(() -> {
                    stack.clear();
                    stack.push(index);
                    showNode(index, 0);
                });
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("הסידור לא נמצא בטלפון."));
            }
        }, "siddur").start();
    }

    /** Une carte : la lettre (א, ב, ג…) dans un carré violet, le titre, une flèche. */
    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return nodes.size(); }
        @Override public Object getItem(int i) { return nodes.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int i, View convert, ViewGroup box) {
            LinearLayout row = convert instanceof LinearLayout ? (LinearLayout) convert : siddurRow();
            ((TextView) row.getChildAt(0)).setText(Sefaria.hebrewNumber(i + 1));
            ((TextView) row.getChildAt(1)).setText(nodes.get(i).he);
            return row;
        }
    };

    private LinearLayout siddurRow() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(45));
        row.setPadding(dp(8), dp(4), dp(8), dp(4));
        row.setBackground(Ui.shape(this, Ui.SURFACE, 12));
        TextView letter = Ui.text(this, "", 12, Ui.onContainer(Ui.PURPLE));
        letter.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        letter.setGravity(Gravity.CENTER);
        letter.setBackground(Ui.shape(this, Ui.container(Ui.PURPLE), 8));
        row.addView(letter, new LinearLayout.LayoutParams(dp(27), dp(27)));
        TextView t = Ui.text(this, "", 15, Ui.TEXT);
        t.setTypeface(Ui.medium());
        t.setTextColor(Ui.onSelect(Ui.TEXT));
        t.setMaxLines(2);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(8), 0, dp(8), 0);
        row.addView(t, lp);
        ImageView go = new ImageView(this);
        go.setImageResource(R.drawable.ic_chevron);
        go.setColorFilter(Ui.SUB);
        row.addView(go, new LinearLayout.LayoutParams(dp(15), dp(15)));
        return row;
    }

    private void showNode(Sefaria.Node n, int place) {
        boolean top = stack.size() <= 1;
        status.setVisibility(View.GONE);
        title.setText(top ? SIDDUR_TITLE : n.he);
        parent.setVisibility(top ? View.GONE : View.VISIBLE);
        if (!top) {
            java.util.Iterator<Sefaria.Node> up = stack.iterator();
            up.next();
            Sefaria.Node above = up.next();
            parent.setText(up.hasNext() ? above.he : SIDDUR_TITLE);
        }
        nodes.clear();
        nodes.addAll(n.children);
        adapter.notifyDataSetChanged();
        list.requestFocus();
        list.setSelection(place);
    }

    private void open(int pos) {
        Sefaria.Node c = nodes.get(pos);
        if (!c.leaf()) {
            places.push(pos);
            stack.push(c);
            showNode(c, 0);
            return;
        }
        // Les passages voisins, pour passer de l'un à l'autre avec ◀ ▶.
        ArrayList<String> titles = new ArrayList<>(), refs = new ArrayList<>();
        int index = 0;
        for (Sefaria.Node n : nodes) {
            if (!n.leaf()) continue;
            if (n == c) index = refs.size();
            titles.add(n.he);
            refs.add(n.ref);
        }
        startActivity(new Intent(this, ReaderActivity.class)
                .putExtra(ReaderActivity.EXTRA_SECTION, title.getText().toString())
                .putStringArrayListExtra(ReaderActivity.EXTRA_TITLES, titles)
                .putStringArrayListExtra(ReaderActivity.EXTRA_REFS, refs)
                .putExtra(ReaderActivity.EXTRA_INDEX, index));
    }

    private void read(String heTitle, String section, String ref, int psalm) {
        startActivity(new Intent(this, ReaderActivity.class)
                .putExtra(ReaderActivity.EXTRA_TITLE, heTitle)
                .putExtra(ReaderActivity.EXTRA_SECTION, section)
                .putExtra(ReaderActivity.EXTRA_REF, ref)
                .putExtra(ReaderActivity.EXTRA_PSALM, psalm));
    }

    @Override
    public void onBackPressed() {
        if (stack.size() > 1) {
            stack.pop();
            showNode(stack.peek(), places.isEmpty() ? 0 : places.pop());
            return;
        }
        super.onBackPressed();
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
