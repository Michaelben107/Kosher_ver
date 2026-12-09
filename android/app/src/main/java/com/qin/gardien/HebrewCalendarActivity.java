package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter;
import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * « לוח עברי » : le seul calendrier du téléphone. Le mois en grille, chaque jour avec sa date
 * civile (gros) et hébraïque (petit), Chabbat et fêtes en couleur, un point orange les jours
 * avec un rendez-vous. Flèches = changer de jour, OK = le jour (rendez-vous + זמנים).
 */
public class HebrewCalendarActivity extends Activity {

    private static final TimeZone TZ = TimeZone.getTimeZone("Asia/Jerusalem");
    private static final String[] WEEK = {"א", "ב", "ג", "ד", "ה", "ו", "ש"};
    private static final String[] MONTHS = {"ינואר", "פברואר", "מרץ", "אפריל", "מאי", "יוני", "יולי",
            "אוגוסט", "ספטמבר", "אוקטובר", "נובמבר", "דצמבר"};

    private final Calendar selected = Calendar.getInstance(TZ);
    private TextView monthTitle;
    private TextView hebrewTitle;
    private TextView details;
    private final TextView[] cells = new TextView[42];
    private final long[] cellDates = new long[42];
    private final HebrewDateFormatter hdf = new HebrewDateFormatter();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        hdf.setHebrewFormat(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(AppGrid.bg());
        root.setPadding(dp(8), dp(28), dp(8), dp(8));

        // Mois : ‹ décembre 2026 › + mois hébreux
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        Button prev = Keypad.button(this, "›", "#00000000", 26);
        prev.setFocusable(false);
        prev.setOnClickListener(v -> moveMonth(-1));
        Button next = Keypad.button(this, "‹", "#00000000", 26);
        next.setFocusable(false);
        next.setOnClickListener(v -> moveMonth(1));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        monthTitle = text(19, "#FFFFFF");
        monthTitle.setTypeface(Typeface.DEFAULT_BOLD);
        hebrewTitle = text(14, "#FFD54F");
        titles.addView(monthTitle);
        titles.addView(hebrewTitle);
        // L'appli ne bascule pas l'écran en RTL : on place tout nous-mêmes, de droite à gauche
        // (mois précédent à droite, mois suivant à gauche).
        head.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        head.addView(next, new LinearLayout.LayoutParams(dp(48), dp(48)));
        head.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(prev, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(head);

        // Jours de la semaine (א ... ש), de droite à gauche
        LinearLayout week = new LinearLayout(this);
        week.setOrientation(LinearLayout.HORIZONTAL);
        week.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        for (int k = WEEK.length - 1; k >= 0; k--) {   // ש à gauche … א à droite
            String w = WEEK[k];
            TextView t = text(13, w.equals("ש") ? "#FFD54F" : "#B9C4E0");
            week.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(week);

        // Grille 6 x 7
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        for (int r = 0; r < 6; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            for (int c = 6; c >= 0; c--) {                 // dimanche à droite, chabbat à gauche
                final int i = r * 7 + c;
                TextView t = new TextView(this);
                t.setGravity(Gravity.CENTER);
                t.setTextSize(15);
                t.setLineSpacing(0, 0.9f);
                t.setOnClickListener(v -> tap(i));
                cells[i] = t;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                lp.setMargins(dp(1), dp(1), dp(1), dp(1));
                row.addView(t, lp);
            }
            grid.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Le jour choisi : date hébraïque complète, fête, paracha — et le bouton זמנים
        details = text(15, "#FFFFFF");
        details.setPadding(0, dp(6), 0, dp(4));
        details.setMaxLines(4);
        details.setEllipsize(android.text.TextUtils.TruncateAt.END);
        root.addView(details);
        // En bas : « + אירוע חדש » et « פתיחת היום » (zmanim + rendez-vous du jour)
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button add = Keypad.button(this, "+  " + getString(R.string.event_new), "#2E9E62", 16);
        add.setFocusable(false);
        add.setOnClickListener(v -> newEvent());
        Button open = Keypad.button(this, getString(R.string.day_open), "#3D63C9", 16);
        open.setFocusable(false);
        open.setOnClickListener(v -> openDay());
        actions.addView(add, Keypad.cell(this));
        actions.addView(open, Keypad.cell(this));
        root.addView(actions, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        events = Events.load(this);
        render();
    }

    private java.util.List<Events.Event> events = new java.util.ArrayList<>();

    private void render() {
        Calendar first = (Calendar) selected.clone();
        first.set(Calendar.DAY_OF_MONTH, 1);
        int offset = first.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY;     // 0 = dimanche
        Calendar day = (Calendar) first.clone();
        day.add(Calendar.DAY_OF_MONTH, -offset);
        Calendar today = Calendar.getInstance(TZ);
        int month = selected.get(Calendar.MONTH);

        monthTitle.setText(MONTHS[month] + " " + selected.get(Calendar.YEAR));
        // Mois hébreux couverts par ce mois civil : « כסלו – טבת תשפ״ז »
        Calendar last = (Calendar) first.clone();
        last.set(Calendar.DAY_OF_MONTH, first.getActualMaximum(Calendar.DAY_OF_MONTH));
        JewishCalendar j1 = new JewishCalendar(first), j2 = new JewishCalendar(last);
        String m1 = hdf.formatMonth(j1), m2 = hdf.formatMonth(j2);
        hebrewTitle.setText((m1.equals(m2) ? m1 : m1 + " – " + m2) + " " + hdf.formatHebrewNumber(j2.getJewishYear()));

        for (int i = 0; i < 42; i++) {
            JewishCalendar jc = new JewishCalendar(day);
            jc.setInIsrael(true);
            boolean inMonth = day.get(Calendar.MONTH) == month;
            boolean isSelected = sameDay(day, selected);
            boolean isToday = sameDay(day, today);
            boolean shabbat = day.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY;
            boolean holiday = jc.isYomTov() || jc.isRoshChodesh() || jc.isChanukah() || jc.isTaanis()
                    || jc.getYomTovIndex() == JewishCalendar.PURIM;

            String heb = Sefaria.hebrewNumber(jc.getJewishDayOfMonth());
            boolean has = !Events.on(events, day.get(Calendar.YEAR), day.get(Calendar.MONTH),
                    day.get(Calendar.DAY_OF_MONTH)).isEmpty();
            android.text.SpannableStringBuilder sb0 = new android.text.SpannableStringBuilder(
                    day.get(Calendar.DAY_OF_MONTH) + "\n" + heb);
            if (has) {                               // un point orange = il y a un rendez-vous ce jour-là
                int at = sb0.length();
                sb0.append("•");
                sb0.setSpan(new android.text.style.ForegroundColorSpan(Color.parseColor("#FF8A3D")), at, sb0.length(), 0);
                sb0.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), at, sb0.length(), 0);
            }
            cells[i].setText(sb0);
            int color = !inMonth ? Color.parseColor("#667AA6")
                    : (shabbat || holiday) ? Color.parseColor("#FFD54F") : Color.WHITE;
            cells[i].setTextColor(isSelected ? Color.parseColor("#16233F") : color);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(10));
            if (isSelected) g.setColor(Color.parseColor("#E8EEFF"));
            else if (isToday) g.setStroke(dp(2), Color.parseColor("#FFD54F"));
            else g.setColor(Color.TRANSPARENT);
            cells[i].setBackground(g);
            cellDates[i] = day.getTimeInMillis();
            day.add(Calendar.DAY_OF_MONTH, 1);
        }

        JewishCalendar sel = new JewishCalendar(selected);
        sel.setInIsrael(true);
        StringBuilder sb = new StringBuilder(hdf.format(sel));
        String yt = safe(() -> hdf.formatYomTov(sel));
        if (yt.isEmpty() && sel.isRoshChodesh()) yt = safe(() -> hdf.formatRoshChodesh(sel));
        if (!yt.isEmpty()) sb.append("  ·  ").append(yt);
        if (selected.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY) {
            String p = safe(() -> hdf.formatParsha(sel));
            if (!p.isEmpty()) sb.append("  ·  פרשת ").append(p);
        }
        for (Events.Event e : Events.on(events, selected.get(Calendar.YEAR), selected.get(Calendar.MONTH),
                selected.get(Calendar.DAY_OF_MONTH))) {
            sb.append("\n● ").append(e.allDay() ? "" : Events.time(e.minute) + "  ").append(e.title);
        }
        details.setText(sb.toString());
    }

    private interface Text {
        String get();
    }

    private static String safe(Text t) {
        try {
            String s = t.get();
            return s == null ? "" : s.trim();
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    private void tap(int i) {
        Calendar c = Calendar.getInstance(TZ);
        c.setTimeInMillis(cellDates[i]);
        if (sameDay(c, selected)) {
            openDay();
            return;
        }
        selected.setTimeInMillis(cellDates[i]);
        render();
    }

    private void moveDays(int n) {
        selected.add(Calendar.DAY_OF_MONTH, n);
        render();
    }

    private void moveMonth(int n) {
        selected.add(Calendar.MONTH, n);
        render();
    }

    /** Le jour choisi : date hébraïque, fêtes, rendez-vous et zmanim. */
    private void openDay() {
        startActivity(new Intent(this, LuachActivity.class).putExtra(LuachActivity.EXTRA_DATE, selected.getTimeInMillis()));
    }

    private void newEvent() {
        startActivity(new Intent(this, EventEditActivity.class)
                .putExtra(EventEditActivity.EXTRA_DATE, selected.getTimeInMillis()));
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:   // en hébreu, la semaine avance vers la gauche
                moveDays(1);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                moveDays(-1);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                moveDays(7);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                moveDays(-7);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                openDay();
                return true;
            case KeyEvent.KEYCODE_MENU:          // touche « chat » : nouveau rendez-vous ce jour-là
            case KeyEvent.KEYCODE_SOFT_LEFT:
                newEvent();
                return true;
            case KeyEvent.KEYCODE_STAR:          // * = mois précédent, # = mois suivant
                moveMonth(-1);
                return true;
            case KeyEvent.KEYCODE_POUND:
                moveMonth(1);
                return true;
            case KeyEvent.KEYCODE_0:            // 0 = aujourd'hui
                selected.setTimeInMillis(System.currentTimeMillis());
                render();
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    private TextView text(int sp, String color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(Color.parseColor(color));
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
