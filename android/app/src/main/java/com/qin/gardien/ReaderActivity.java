package com.qin.gardien;

import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Html;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Lecture en gros caractères, sur une page crème. Flèches haut/bas = défiler ; * plus petit,
 * # plus grand ; flèche gauche = chapitre ou passage suivant, droite = précédent.
 */
public class ReaderActivity extends KeyActivity {

    static final String EXTRA_TITLE = "title";
    static final String EXTRA_REF = "ref";
    static final String EXTRA_PSALM = "psalm";
    /** Petit texte en haut : le livre ou le chapitre où on se trouve. */
    static final String EXTRA_SECTION = "section";
    /** Passages voisins du Siddour, et celui à ouvrir. */
    static final String EXTRA_TITLES = "titles";
    static final String EXTRA_REFS = "refs";
    static final String EXTRA_INDEX = "index";

    // La page est crème dans les deux thèmes : on lit mieux.
    private static final int PAGE = 0xFFFBF6EA, INK = 0xFF1D1A16, SOFT = 0xFF6B6152, NUMBER = 0xFF8F5C00,
            BOTTOM = 0xFFEFE6D3, LINE = 0xFFE6DCC8, THUMB = 0xFFB89A5A;
    private static final int DEFAULT_SIZE = 18;

    private TextView title;
    private TextView place;
    private TextView body;
    private ScrollView scroll;
    private int psalm;
    private ArrayList<String> titles;
    private ArrayList<String> refs;
    private int index;
    /** Demande la plus récente : un texte arrivé trop tard est ignoré. */
    private int request;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        psalm = getIntent().getIntExtra(EXTRA_PSALM, 0);
        titles = getIntent().getStringArrayListExtra(EXTRA_TITLES);
        refs = getIntent().getStringArrayListExtra(EXTRA_REFS);
        index = getIntent().getIntExtra(EXTRA_INDEX, 0);
        if (b != null) {                     // page reconstruite : on reste au même endroit
            psalm = b.getInt(EXTRA_PSALM, psalm);
            index = b.getInt(EXTRA_INDEX, index);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(PAGE);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(11), 0, dp(11), 0);
        TextView section = Ui.text(this, getIntent().getStringExtra(EXTRA_SECTION), 11.5f, SOFT);
        section.setSingleLine(true);
        section.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(section, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        place = Ui.text(this, "", 11.5f, SOFT);
        top.addView(place);
        root.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.tall(this, 28)));
        View line = new View(this);
        line.setBackgroundColor(LINE);
        root.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        scroll = new ScrollView(this);
        Ui.scrollBar(scroll);
        scroll.setVerticalScrollbarTrackDrawable(bar(LINE));
        scroll.setVerticalScrollbarThumbDrawable(bar(THUMB));
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setPadding(dp(13), dp(7), dp(13), dp(12));
        title = Ui.text(this, "", 21, INK);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        text.addView(title);
        body = Ui.text(this, "", Policy.prefs(this).getInt("reader_size", DEFAULT_SIZE), INK);
        body.setLineSpacing(0, 1.2f);
        body.setGravity(Gravity.START);
        body.setTextDirection(View.TEXT_DIRECTION_RTL);
        body.setPadding(0, dp(5), 0, 0);
        text.addView(body);
        scroll.addView(text);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout keys = new LinearLayout(this);
        keys.setGravity(Gravity.CENTER_VERTICAL);
        keys.setBackgroundColor(BOTTOM);
        keys.setPadding(dp(5), 0, dp(5), 0);
        hint(keys, "▲▼ גלילה");
        hint(keys, "\u200E* / #\u200E גודל");
        if (psalm > 0) hint(keys, "◀ ▶ פרק");
        else if (refs != null && refs.size() > 1) hint(keys, "◀ ▶ קטע");
        root.addView(keys, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.tall(this, 29)));
        setContentView(root);

        if (psalm > 0) showPsalm();
        else if (refs != null) showPassage();
        else load(getIntent().getStringExtra(EXTRA_TITLE), getIntent().getStringExtra(EXTRA_REF));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(EXTRA_PSALM, psalm);
        out.putInt(EXTRA_INDEX, index);
    }

    private android.graphics.drawable.Drawable bar(int color) {
        android.graphics.drawable.GradientDrawable g = Ui.shape(this, color, 2);
        g.setSize(dp(3), 0);
        return g;
    }

    private void hint(LinearLayout row, String text) {
        TextView t = Ui.text(this, text, 11.5f, SOFT);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    private void load(String heTitle, String ref) {
        title.setText(heTitle);
        body.setText("טוען…");
        int mine = ++request;
        new Thread(() -> {
            CharSequence text;
            try {
                text = format(Sefaria.hebrewText(this, ref), Sefaria.psalmRange(ref) != null);
            } catch (Exception e) {
                text = "הטקסט הזה לא נמצא בטלפון.";
            }
            CharSequence shown = text;
            runOnUiThread(() -> {
                if (mine != request) return;
                body.setText(shown);
                scroll.scrollTo(0, 0);
            });
        }, "reader").start();
    }

    /** Les paragraphes ; les consignes (petites lettres) en gris, le numéro des versets en doré. */
    private static CharSequence format(List<String> paras, boolean verses) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        int verse = 0;
        for (int i = 0; i < paras.size(); i++) {
            String p = paras.get(i);
            boolean heading = verses && p.startsWith("<b>פרק ");
            boolean source = i == paras.size() - 1;
            if (heading) verse = 0;
            if (verses && !heading && !source) {
                int from = out.length();
                out.append(Sefaria.hebrewNumber(++verse));
                out.setSpan(new ForegroundColorSpan(NUMBER), from, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new RelativeSizeSpan(0.75f), from, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.append("  ");
            }
            Spanned s = Html.fromHtml(p, Html.FROM_HTML_MODE_LEGACY);
            int from = out.length();
            out.append(s);
            for (RelativeSizeSpan small : s.getSpans(0, s.length(), RelativeSizeSpan.class)) {
                if (small.getSizeChange() >= 1f) continue;
                out.setSpan(new ForegroundColorSpan(SOFT), from + s.getSpanStart(small), from + s.getSpanEnd(small),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (source) {
                out.setSpan(new ForegroundColorSpan(SOFT), from, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new RelativeSizeSpan(0.65f), from, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else {
                out.append(verses ? "\n" : "\n\n");
            }
        }
        return out;
    }

    private void size(int delta) {
        int s = Math.max(14, Math.min(40, Policy.prefs(this).getInt("reader_size", DEFAULT_SIZE) + delta));
        Policy.prefs(this).edit().putInt("reader_size", s).apply();
        body.setTextSize(s);
    }

    /** Chapitre ou passage voisin (+1 = suivant). */
    private void go(int step) {
        if (psalm > 0) {
            if (psalm + step < 1 || psalm + step > 150) return;
            psalm += step;
            showPsalm();
        } else if (refs != null && index + step >= 0 && index + step < refs.size()) {
            index += step;
            showPassage();
        }
    }

    private void showPsalm() {
        String name = "פרק " + Sefaria.hebrewNumber(psalm);
        place.setText(name + " מתוך קנ");
        load(name, "Psalms " + psalm);
    }

    private void showPassage() {
        if (refs.size() > 1) place.setText("\u200E" + (index + 1) + " / " + refs.size());
        load(titles.get(index), refs.get(index));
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
                go(1);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                go(-1);
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
