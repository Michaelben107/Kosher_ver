package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter;
import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * « לוח עברי » : le seul calendrier du téléphone. Le mois en grille, chaque jour avec sa date
 * civile (gros) et hébraïque (petit), Chabbat et fêtes en or, aujourd'hui en rond doré plein,
 * le jour choisi entouré d'or, un point corail les jours avec un rendez-vous. En bas, la carte
 * du jour choisi. Flèches = changer de jour, OK = le jour (rendez-vous + זמנים).
 */
public class HebrewCalendarActivity extends KeyActivity {

    private static final TimeZone TZ = TimeZone.getTimeZone("Asia/Jerusalem");
    private static final String[] WEEK = {"א", "ב", "ג", "ד", "ה", "ו", "ש"};
    private static final String[] MONTHS = {"ינואר", "פברואר", "מרץ", "אפריל", "מאי", "יוני", "יולי",
            "אוגוסט", "ספטמבר", "אוקטובר", "נובמבר", "דצמבר"};

    private final Calendar selected = Calendar.getInstance(TZ);
    private TextView monthTitle;
    private TextView hebrewTitle;
    private TextView dayHebrew;
    private TextView dayCivil;
    private TextView dayChip;
    private TextView dayEvents;
    private final TextView[] cells = new TextView[42];
    private final DayBg[] cellBgs = new DayBg[42];
    private final LinearLayout[] rows = new LinearLayout[6];
    private final long[] cellDates = new long[42];
    private final HebrewDateFormatter hdf = new HebrewDateFormatter();

    /** Fond d'une case : aujourd'hui = plein doré, jour choisi = anneau doré, point = rendez-vous. */
    private static final class DayBg extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final float radius, stroke, dotR, inset;
        int fill, ring, dot;
        boolean solid;

        DayBg(float radius, float stroke, float dotR, float inset) {
            this.radius = radius;
            this.stroke = stroke;
            this.dotR = dotR;
            this.inset = inset;
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            float in0 = inset + (ring != 0 && solid ? stroke * 2 : 0);      // aujourd'hui choisi : anneau à part
            r.set(b.left + in0, b.top + in0, b.right - in0, b.bottom - in0);
            float rad = Math.min(radius, Math.min(r.width(), r.height()) / 2f);
            if (fill != 0) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(fill);
                c.drawRoundRect(r, rad, rad, paint);
            }
            if (ring != 0) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(stroke);
                paint.setColor(ring);
                r.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
                RectF in = new RectF(r.left + stroke / 2, r.top + stroke / 2, r.right - stroke / 2, r.bottom - stroke / 2);
                c.drawRoundRect(in, rad, rad, paint);
            }
            if (dot != 0) {                       // point dans le coin = rendez-vous ce jour-là
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(dot);
                c.drawCircle(r.left + dotR * 2.1f, r.top + dotR * 2.1f, dotR, paint);
            }
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Page pleine, déjà écrite en grand : au-delà, les boutons du bas sortiraient de l'écran. */
    @Override
    protected float maxTextScale() {
        return Ui.TEXT_SCALES[1];
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        hdf.setHebrewFormat(true);
        LinearLayout root = Ui.column(this);
        root.setPadding(dp(5), 0, dp(5), dp(5));

        // En-tête : « דצמבר 2026 » / « כסלו – טבת תשפ״ז » à droite, flèches rondes à gauche.
        // (placé à la main : la rangée reste de gauche à droite)
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        ImageView plus = new ImageView(this);              // « + » doré : nouveau rendez-vous (touche menu)
        plus.setImageResource(R.drawable.ic_add);
        plus.setColorFilter(Ui.ON_ACCENT);
        plus.setPadding(dp(8), dp(8), dp(8), dp(8));
        plus.setBackground(Ui.circle(Ui.ACCENT));
        plus.setFocusable(false);
        plus.setClickable(true);
        plus.setOnClickListener(v -> newEvent());
        head.addView(plus, new LinearLayout.LayoutParams(dp(35), dp(35)));
        LinearLayout.LayoutParams gap0 = new LinearLayout.LayoutParams(dp(35), dp(35));
        gap0.leftMargin = dp(5);
        head.addView(arrow(true), gap0);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(dp(35), dp(35));
        gap.leftMargin = dp(5);
        head.addView(arrow(false), gap);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setGravity(Gravity.RIGHT);
        monthTitle = text(19, Ui.TEXT);
        monthTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        monthTitle.setGravity(Gravity.RIGHT);
        hebrewTitle = text(13.5f, Ui.ACCENT);
        hebrewTitle.setGravity(Gravity.RIGHT);
        titles.addView(monthTitle);
        titles.addView(hebrewTitle);
        head.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.setPadding(dp(3), dp(4), dp(3), dp(3));
        root.addView(head);

        // Jours de la semaine (א … ש), de droite à gauche
        LinearLayout week = new LinearLayout(this);
        week.setOrientation(LinearLayout.HORIZONTAL);
        week.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        for (int k = WEEK.length - 1; k >= 0; k--) {   // ש à gauche … א à droite
            String w = WEEK[k];
            TextView t = text(14, w.equals("ש") ? Ui.ACCENT : Ui.SUB);
            t.setText(w);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            week.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        week.setPadding(0, dp(1), 0, dp(1));
        root.addView(week);

        // Grille (4 à 6 semaines selon le mois). Les cases ne prennent jamais le « focus » :
        // les flèches et OK sont gérés ici, pour que OK ouvre bien le jour choisi.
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
                t.setTextSize(14.5f);
                t.setIncludeFontPadding(false);
                t.setLineSpacing(0, 0.92f);
                t.setOnClickListener(v -> tap(i));
                t.setFocusable(false);
                t.setFocusableInTouchMode(false);
                DayBg bg = new DayBg(dp(8f), dp(2f), dp(2f), dp(1f));
                t.setBackground(bg);
                cells[i] = t;
                cellBgs[i] = bg;
                row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            }
            rows[r] = row;
            grid.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        grid.addOnLayoutChangeListener((v, l, t, r, btm, ol, ot, or, ob) -> v.post(this::fitCells));
        gridBox = grid;
        // La grille prend toute la place entre l'en-tête et la carte du jour.
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Carte du jour choisi : date hébraïque, date civile, fête / paracha, rendez-vous, boutons
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setMinimumHeight(dp(50));
        card.setPadding(dp(10), dp(4), dp(8), dp(4));
        card.setBackground(Ui.rowBg(this));
        card.setFocusable(false);
        card.setClickable(true);
        card.setOnClickListener(v -> openDay());           // toucher la carte = ouvrir le jour (OK)
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout dates = new LinearLayout(this);
        dates.setOrientation(LinearLayout.VERTICAL);
        dayHebrew = text(17, Ui.TEXT);
        dayHebrew.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        dayHebrew.setGravity(Gravity.START);
        dayHebrew.setSingleLine(true);
        dayHebrew.setEllipsize(android.text.TextUtils.TruncateAt.END);
        dayCivil = text(13, Ui.SUB);
        dayCivil.setGravity(Gravity.START);
        dates.addView(dayHebrew);
        dates.addView(dayCivil);
        top.addView(dates, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dayChip = Ui.pill(this, "", Ui.container(Ui.ACCENT), Ui.ACCENT);
        LinearLayout.LayoutParams chl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        chl.setMarginStart(dp(8));
        top.addView(dayChip, chl);
        ImageView go = new ImageView(this);
        go.setImageResource(R.drawable.ic_chevron);
        go.setColorFilter(Ui.SUB);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(15), dp(15));
        gl.setMarginStart(dp(4));
        top.addView(go, gl);
        card.addView(top);
        dayEvents = text(12.5f, Ui.TEXT);
        dayEvents.setGravity(Gravity.START);
        dayEvents.setPadding(0, dp(1), 0, 0);
        dayEvents.setMaxLines(2);
        dayEvents.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(dayEvents);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        cl.setMargins(dp(2), dp(4), dp(2), 0);
        root.addView(card, cl);

        setContentView(root);
    }

    /** Flèche ronde : vers la gauche = mois suivant (on lit de droite à gauche). */
    private View arrow(boolean next) {
        ImageView v = new ImageView(this);
        v.setImageResource(R.drawable.ic_chevron);
        v.setColorFilter(Ui.TEXT);
        v.setPadding(dp(8), dp(8), dp(8), dp(8));
        v.setBackground(Ui.stateBg(this, Ui.SURFACE, 999));
        v.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        if (next) v.setScaleX(-1f);                  // ‹ : mois suivant
        v.setFocusable(false);
        v.setClickable(true);
        v.setOnClickListener(x -> moveMonth(next ? 1 : -1));
        return v;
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
        int weeks = weeksShown(offset, first.getActualMaximum(Calendar.DAY_OF_MONTH));
        for (int r = 0; r < 6; r++) rows[r].setVisibility(r < weeks ? View.VISIBLE : View.GONE);
        weeksNow = weeks;
        fitCells();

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
            boolean has = !Events.on(events, day.get(Calendar.YEAR), day.get(Calendar.MONTH),
                    day.get(Calendar.DAY_OF_MONTH)).isEmpty();

            int number = !inMonth ? Ui.alpha(Ui.FAINT, 0xA0) : (shabbat || holiday) ? Ui.ACCENT : Ui.TEXT;
            int small = !inMonth ? Ui.alpha(Ui.FAINT, 0xA0) : (shabbat || holiday) ? Ui.ACCENT : Ui.SUB;
            if (isToday) {
                number = Ui.ON_ACCENT;
                small = Ui.ON_ACCENT;
            }
            String heb = Sefaria.hebrewNumber(jc.getJewishDayOfMonth());
            android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
            sb.append(String.valueOf(day.get(Calendar.DAY_OF_MONTH)));
            sb.setSpan(new android.text.style.ForegroundColorSpan(number), 0, sb.length(), 0);
            sb.setSpan(new android.text.style.TypefaceSpan("sans-serif-medium"), 0, sb.length(), 0);
            int at = sb.length();
            sb.append("\n").append(heb);
            sb.setSpan(new android.text.style.RelativeSizeSpan(0.66f), at, sb.length(), 0);
            sb.setSpan(new android.text.style.ForegroundColorSpan(small), at, sb.length(), 0);
            cells[i].setText(sb);

            DayBg bg = cellBgs[i];
            bg.fill = isToday ? Ui.ACCENT : isSelected ? Ui.SURFACE_HI
                    : (inMonth && (shabbat || holiday)) ? 0x1FF5C451 : 0;
            bg.ring = isSelected ? Ui.ACCENT : 0;
            bg.solid = isToday;
            bg.dot = has ? (isToday ? Ui.ON_ACCENT : Ui.onContainer(Ui.ORANGE)) : 0;
            bg.invalidateSelf();
            cellDates[i] = day.getTimeInMillis();
            day.add(Calendar.DAY_OF_MONTH, 1);
        }

        JewishCalendar sel = new JewishCalendar(selected);
        sel.setInIsrael(true);
        dayHebrew.setText(hdf.format(sel));
        String[] weekdays = {"", "ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת"};
        dayCivil.setText("יום " + weekdays[selected.get(Calendar.DAY_OF_WEEK)] + ", "
                + selected.get(Calendar.DAY_OF_MONTH) + " ב" + MONTHS[selected.get(Calendar.MONTH)]
                + (Events.on(events, selected.get(Calendar.YEAR), selected.get(Calendar.MONTH),
                selected.get(Calendar.DAY_OF_MONTH)).isEmpty() ? " · " + getString(R.string.events_none) : ""));
        String yt = safe(() -> hdf.formatYomTov(sel));
        if (yt.isEmpty() && sel.isRoshChodesh()) yt = safe(() -> hdf.formatRoshChodesh(sel));
        if (yt.isEmpty() && selected.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY) {
            String p = safe(() -> hdf.formatParsha(sel));
            if (!p.isEmpty()) yt = "פרשת " + p;
        }
        dayChip.setText(yt);
        dayChip.setVisibility(yt.isEmpty() ? View.GONE : View.VISIBLE);

        java.util.List<Events.Event> list = Events.on(events, selected.get(Calendar.YEAR),
                selected.get(Calendar.MONTH), selected.get(Calendar.DAY_OF_MONTH));
        android.text.SpannableStringBuilder ev = new android.text.SpannableStringBuilder();
        int shown = 0;
        for (Events.Event e : list) {
            if (shown == 1 && list.size() > 2) {
                ev.append("\n").append(getString(R.string.events_more, list.size() - 1));
                break;
            }
            if (ev.length() > 0) ev.append("\n");
            int d0 = ev.length();
            ev.append("●  ");
            ev.setSpan(new android.text.style.ForegroundColorSpan(Ui.onContainer(Ui.ORANGE)), d0, d0 + 1, 0);
            if (!e.allDay()) {
                int t0 = ev.length();
                ev.append(Events.time(e.minute)).append("  ");
                ev.setSpan(new android.text.style.ForegroundColorSpan(Ui.SUB), t0, ev.length(), 0);
            }
            ev.append(e.title);
            shown++;
        }
        dayEvents.setText(ev);
        dayEvents.setVisibility(ev.length() == 0 ? View.GONE : View.VISIBLE);
    }

    private LinearLayout gridBox;
    private int weeksNow = 5;
    private float cellPx;

    /** Chiffres aussi grands que la case le permet, sans toucher le cadre doré (la hauteur change avec la carte du bas). */
    private void fitCells() {
        float px = Math.round(gridBox.getHeight() / (float) weeksNow * 0.41f);
        if (px <= 0 || px == cellPx) return;
        cellPx = px;
        for (TextView t : cells) t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px);
    }

    /** Nombre de semaines à montrer pour un mois (4 à 6) (pur, testable). */
    static int weeksShown(int offset, int days) {
        return (offset + days + 6) / 7;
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

    private TextView text(float sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
