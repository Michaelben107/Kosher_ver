package com.qin.gardien;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.widget.ScrollView;
import android.widget.TextView;

import com.kosherjava.zmanim.ComplexZmanimCalendar;
import com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter;
import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar;
import com.kosherjava.zmanim.util.GeoLocation;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * « לוח עברי » : date hébraïque, fêtes, paracha, omer, daf yomi et zmanim, en hébreu,
 * sans pub et sans Internet (calcul sur le téléphone, bibliothèque KosherJava).
 * Flèches gauche / droite = jour suivant / précédent, OK = aujourd'hui.
 */
public class LuachActivity extends KeyActivity {

    /** Villes : nom, latitude, longitude, altitude (m), minutes avant la chkia pour l'allumage. */
    static final Object[][] CITIES = {
            {"ירושלים", 31.7683, 35.2137, 754.0, 40},
            {"בני ברק", 32.0807, 34.8338, 40.0, 20},
            {"תל אביב", 32.0853, 34.7818, 20.0, 20},
            {"פתח תקווה", 32.0840, 34.8878, 50.0, 30},
            {"חיפה", 32.7940, 34.9896, 250.0, 30},
            {"באר שבע", 31.2518, 34.7913, 280.0, 20},
            {"אשדוד", 31.8014, 34.6435, 30.0, 20},
            {"אשקלון", 31.6688, 34.5743, 30.0, 20},
            {"נתניה", 32.3215, 34.8532, 30.0, 20},
            {"בית שמש", 31.7470, 34.9881, 300.0, 30},
            {"ביתר עילית", 31.6969, 35.1167, 750.0, 40},
            {"מודיעין עילית", 31.9330, 35.0410, 300.0, 20},
            {"אלעד", 32.0522, 34.9516, 150.0, 20},
            {"רחובות", 31.8928, 34.8113, 60.0, 20},
            {"ראשון לציון", 31.9730, 34.7925, 40.0, 20},
            {"חולון", 32.0158, 34.7874, 30.0, 20},
            {"רמת גן", 32.0684, 34.8248, 50.0, 20},
            {"קריית גת", 31.6100, 34.7642, 150.0, 20},
            {"נתיבות", 31.4210, 34.5885, 150.0, 20},
            {"עפולה", 32.6078, 35.2897, 60.0, 20},
            {"צפת", 32.9646, 35.4960, 850.0, 30},
            {"טבריה", 32.7959, 35.5310, 0.0, 20},
            {"אילת", 29.5577, 34.9519, 0.0, 20},
    };

    static final String EXTRA_DATE = "date";
    private static final TimeZone TZ = TimeZone.getTimeZone("Asia/Jerusalem");
    private final Calendar day = Calendar.getInstance(TZ);
    private LinearLayout content;
    private Button cityButton;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(Ui.pageBg());
        root.setPadding(dp(12), dp(22), dp(12), dp(10));

        // Navigation : יום קודם / היום / יום הבא
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        Button prev = pill("▶  אתמול", Ui.SURFACE);
        prev.setOnClickListener(v -> move(-1));
        Button today = pill("היום", Ui.ACCENT);
        today.setOnClickListener(v -> goToday());
        Button next = pill("מחר  ◀", Ui.SURFACE);
        next.setOnClickListener(v -> move(1));
        nav.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);   // placé à la main : אתמול à droite, מחר à gauche
        nav.addView(next, Keypad.cell(this));
        nav.addView(today, Keypad.cell(this));
        nav.addView(prev, Keypad.cell(this));
        root.addView(nav, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(8), 0, dp(8));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        cityButton = pill("", Ui.SURFACE);
        cityButton.setOnClickListener(v -> chooseCity());
        LinearLayout.LayoutParams cbl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        cbl.topMargin = dp(6);
        root.addView(cityButton, cbl);

        setContentView(root);
        long when = getIntent().getLongExtra(EXTRA_DATE, 0);
        if (when > 0) day.setTimeInMillis(when);
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        long when = intent.getLongExtra(EXTRA_DATE, 0);
        if (when > 0) day.setTimeInMillis(when);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();     // après avoir ajouté / modifié un événement
    }

    private int cityIndex() {
        int i = Policy.prefs(this).getInt("luach_city", 0);
        return i >= 0 && i < CITIES.length ? i : 0;
    }

    private void chooseCity() {
        String[] names = new String[CITIES.length];
        for (int i = 0; i < CITIES.length; i++) names[i] = (String) CITIES[i][0];
        new AlertDialog.Builder(this)
                .setTitle("עיר")
                .setItems(names, (d, which) -> {
                    Policy.prefs(this).edit().putInt("luach_city", which).apply();
                    render();
                })
                .show();
    }

    private void move(int days) {
        day.add(Calendar.DAY_OF_MONTH, days);
        render();
    }

    private void goToday() {
        day.setTimeInMillis(System.currentTimeMillis());
        render();
    }

    private void render() {
        content.removeAllViews();
        Object[] city = CITIES[cityIndex()];
        cityButton.setText("עיר: " + city[0]);

        JewishCalendar jc = new JewishCalendar(day);
        jc.setInIsrael(true);
        HebrewDateFormatter hdf = new HebrewDateFormatter();
        hdf.setHebrewFormat(true);

        String[] weekdays = {"", "ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת"};
        int dow = day.get(Calendar.DAY_OF_WEEK);
        TextView big = big(hdf.format(jc), 26);
        big.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        big.setPadding(0, dp(8), 0, 0);
        add(big);
        SimpleDateFormat greg = new SimpleDateFormat("d.M.yyyy", Locale.ROOT);
        greg.setTimeZone(TZ);
        add(line("יום " + weekdays[dow] + "  ·  " + greg.format(day.getTime()), 15, "#A6B0CB"));

        // Fêtes, Roch Hodech, paracha, omer, daf yomi
        String yomTov = safe(() -> hdf.formatYomTov(jc));
        if (yomTov.isEmpty() && jc.isRoshChodesh()) yomTov = safe(() -> hdf.formatRoshChodesh(jc));
        if (!yomTov.isEmpty()) {
            TextView chip = Ui.pill(this, yomTov, Ui.container(Ui.ACCENT), Ui.ACCENT);
            chip.setTextSize(15);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            cl.gravity = Gravity.CENTER_HORIZONTAL;
            cl.topMargin = dp(6);
            content.addView(chip, cl);
        }
        String parsha = upcomingParsha(hdf);
        if (!parsha.isEmpty()) add(line("פרשת השבוע: " + parsha, 16, "#FFFFFF"));
        int omer = jc.getDayOfOmer();
        if (omer > 0) add(line("ספירת העומר: היום " + omer + " יום לעומר", 16, "#FFFFFF"));
        String daf = safe(() -> hdf.formatDafYomiBavli(jc.getDafYomiBavli()));
        if (!daf.isEmpty()) add(line("דף יומי: " + daf, 15, "#B9C4E0"));

        // Rendez-vous et rappels de ce jour (le même calendrier pour tout)
        header(getString(R.string.events_header));
        java.util.List<Events.Event> events = Events.on(Events.load(this),
                day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH));
        for (Events.Event e : events) {
            String when = e.allDay() ? getString(R.string.event_all_day) : Events.time(e.minute);
            if (e.repeat != Events.REPEAT_NONE) when += "  ·  " + EventEditActivity.repeatTexts(this)[e.repeat];
            Ui.row(content, e.remind >= 0 ? R.drawable.ic_bell : R.drawable.ic_event, Ui.ORANGE, e.title, when)
                    .onClick(v -> startActivity(new android.content.Intent(this, EventEditActivity.class)
                            .putExtra(EventEditActivity.EXTRA_ID, e.id)));
        }
        Ui.Row add = Ui.row(content, R.drawable.ic_add, Ui.BLUE, getString(R.string.event_new), null)
                .onClick(v -> startActivity(new android.content.Intent(this, EventEditActivity.class)
                        .putExtra(EventEditActivity.EXTRA_DATE, day.getTimeInMillis())));
        add.view.setFocusedByDefault(true);
        add.view.requestFocus();

        // Zmanim
        GeoLocation geo = new GeoLocation((String) city[0], (Double) city[1], (Double) city[2], (Double) city[3], TZ);
        ComplexZmanimCalendar z = new ComplexZmanimCalendar(geo);
        z.setCalendar((Calendar) day.clone());
        z.setCandleLightingOffset((Integer) city[4]);

        header("זמני היום");
        zmanCard = Ui.card(content);
        zman("עלות השחר", z.getAlos72());
        zman("זמן טלית ותפילין", z.getMisheyakir10Point2Degrees());
        zman("הנץ החמה", z.getSunrise());
        zman("סוף זמן ק\"ש מג\"א", z.getSofZmanShmaMGA());
        zman("סוף זמן ק\"ש גר\"א", z.getSofZmanShmaGRA());
        zman("סוף זמן תפילה מג\"א", z.getSofZmanTfilaMGA());
        zman("סוף זמן תפילה גר\"א", z.getSofZmanTfilaGRA());
        zman("חצות היום", z.getChatzos());
        zman("מנחה גדולה", z.getMinchaGedola());
        zman("מנחה קטנה", z.getMinchaKetana());
        zman("פלג המנחה", z.getPlagHamincha());
        if (dow == Calendar.FRIDAY || jc.hasCandleLighting()) zman("הדלקת נרות", z.getCandleLighting());
        zman("שקיעה", z.getSunset());
        Date tzeit = tzeit(z.getSunset());
        zman("צאת הכוכבים", tzeit);
        if (dow == Calendar.SATURDAY || jc.isAssurBemelacha()) {
            // Jamais avant צאת הכוכבים affiché juste au-dessus.
            zman("מוצאי שבת / חג", later(tzeit, z.getTzaisGeonim8Point5Degrees()));
            zman("רבנו תם", z.getTzais72());
        }
    }

    /** צאת הכוכבים : 40 minutes après la chkia. */
    static final int TZEIT_MINUTES = 40;

    static Date tzeit(Date sunset) {
        return sunset == null ? null : new Date(sunset.getTime() + TZEIT_MINUTES * 60_000L);
    }

    /** La plus tardive des deux heures. */
    static Date later(Date a, Date b) {
        if (a == null) return b;
        return b == null || a.after(b) ? a : b;
    }

    private String upcomingParsha(HebrewDateFormatter hdf) {
        Calendar sat = (Calendar) day.clone();
        while (sat.get(Calendar.DAY_OF_WEEK) != Calendar.SATURDAY) sat.add(Calendar.DAY_OF_MONTH, 1);
        JewishCalendar s = new JewishCalendar(sat);
        s.setInIsrael(true);
        return safe(() -> hdf.formatParsha(s));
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

    private void header(String text) {
        Ui.section(content, text);
    }

    private LinearLayout zmanCard;

    /** Une ligne de זמנים dans la carte : le nom, et l'heure en or au bout. */
    private void zman(String label, Date time) {
        if (time == null) return;
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.ROOT);
        f.setTimeZone(TZ);
        Ui.Row r = Ui.cardRow(zmanCard, null, label, null, f.format(time));
        TextView t = (TextView) r.end.getChildAt(0);
        t.setTextColor(Ui.ACCENT);
        t.setTextSize(17);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        r.view.setMinimumHeight(dp(44));
    }

    private Button pill(String text, int color) {
        Button b = Ui.button(this, text, color);
        b.setTextSize(15);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(8), 0, dp(8), 0);
        return b;
    }

    private TextView big(String text, int sp) {
        return line(text, sp, "#FFFFFF");
    }

    private TextView line(String text, int sp, String color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(Color.parseColor(color));
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(2), 0, dp(2));
        return t;
    }

    private void add(View v) {
        content.addView(v);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:      // en hébreu, à gauche = le jour suivant
                move(1);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                move(-1);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                goToday();
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
