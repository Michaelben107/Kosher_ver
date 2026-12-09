package com.qin.gardien;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Html;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Lecture en gros caractères. Flèches haut/bas = défiler ; * plus petit, # plus grand ;
 * Tehillim : flèche gauche = chapitre suivant, droite = précédent.
 */
public class ReaderActivity extends Activity {

    static final String EXTRA_TITLE = "title";
    static final String EXTRA_REF = "ref";
    static final String EXTRA_PSALM = "psalm";

    private TextView title;
    private TextView body;
    private ScrollView scroll;
    private int psalm;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(Color.parseColor("#FBF8F1"));
        root.setPadding(dp(14), dp(30), dp(14), dp(6));

        title = new TextView(this);
        title.setTextColor(Color.parseColor("#16233F"));
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, dp(8));
        root.addView(title);

        scroll = new ScrollView(this);
        body = new TextView(this);
        body.setTextColor(Color.parseColor("#1B1B1B"));
        body.setTextSize(Policy.prefs(this).getInt("reader_size", 22));
        body.setLineSpacing(0, 1.25f);
        body.setGravity(Gravity.START);
        body.setTextDirection(View.TEXT_DIRECTION_RTL);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        psalm = getIntent().getIntExtra(EXTRA_PSALM, 0);
        load(getIntent().getStringExtra(EXTRA_TITLE), getIntent().getStringExtra(EXTRA_REF));
    }

    private void load(String heTitle, String ref) {
        title.setText(heTitle);
        body.setText("טוען…");
        new Thread(() -> {
            try {
                List<String> paras = Sefaria.hebrewText(this, ref);
                StringBuilder html = new StringBuilder();
                for (String p : paras) html.append(p).append("<br><br>");
                CharSequence text = Html.fromHtml(html.toString(), Html.FROM_HTML_MODE_LEGACY);
                runOnUiThread(() -> {
                    body.setText(text);
                    scroll.scrollTo(0, 0);
                });
            } catch (Exception e) {
                runOnUiThread(() -> body.setText("אין חיבור לאינטרנט. בפעם הבאה שיש רשת, הטקסט יישמר בטלפון."));
            }
        }, "reader").start();
    }

    private void size(int delta) {
        int s = Math.max(16, Math.min(40, Policy.prefs(this).getInt("reader_size", 22) + delta));
        Policy.prefs(this).edit().putInt("reader_size", s).apply();
        body.setTextSize(s);
    }

    private void goPsalm(int n) {
        if (psalm <= 0 || n < 1 || n > 150) return;
        psalm = n;
        load("תהילים פרק " + Sefaria.hebrewNumber(n), "Psalms " + n);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_DOWN:
                scroll.smoothScrollBy(0, scroll.getHeight() * 3 / 4);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                scroll.smoothScrollBy(0, -scroll.getHeight() * 3 / 4);
                return true;
            case KeyEvent.KEYCODE_STAR:
                size(-2);
                return true;
            case KeyEvent.KEYCODE_POUND:
                size(2);
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                goPsalm(psalm + 1);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                goPsalm(psalm - 1);
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
