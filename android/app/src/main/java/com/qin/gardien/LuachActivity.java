package com.qin.gardien;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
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

    /** Villes : nom, latitude, longitude, minutes avant la chkia pour l'allumage. */
    static final Object[][] CITIES = {
            {"ירושלים", 31.7683, 35.2137, 40},
            {"בני ברק", 32.0807, 34.8338, 20},
            {"תל אביב", 32.0853, 34.7818, 20},
            {"פתח תקווה", 32.0840, 34.8878, 30},
            {"חיפה", 32.7940, 34.9896, 30},
            {"באר שבע", 31.2518, 34.7913, 20},
            {"אשדוד", 31.8014, 34.6435, 20},
            {"אשקלון", 31.6688, 34.5743, 20},
            {"נתניה", 32.3215, 34.8532, 20},
            {"בית שמש", 31.7470, 34.9881, 30},
            {"ביתר עילית", 31.6969, 35.1167, 40},
            {"מודיעין עילית", 31.9330, 35.0410, 20},
            {"אלעד", 32.0522, 34.9516, 20},
            {"רחובות", 31.8928, 34.8113, 20},
            {"ראשון לציון", 31.9730, 34.7925, 20},
            {"חולון", 32.0158, 34.7874, 20},
            {"רמת גן", 32.0684, 34.8248, 20},
            {"קריית גת", 31.6100, 34.7642, 20},
            {"נתיבות", 31.4210, 34.5885, 20},
            {"עפולה", 32.6078, 35.2897, 20},
            {"צפת", 32.9646, 35.4960, 30},
            {"טבריה", 32.7959, 35.5310, 20},
            {"אילת", 29.5577, 34.9519, 20},
    };

    static final String EXTRA_DATE = "date";
    private static final TimeZone TZ = TimeZone.getTimeZone("Asia/Jerusalem");
    private final Calendar day = Calendar.getInstance(TZ);
    private LinearLayout content;
    private Ui.Row cityRow;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = Ui.column(this);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        // Onglets : אתמול / היום / מחר (◀ ▶ changent de jour)
        tabs = new LinearLayout(this);
        tabs.setPadding(dp(8), dp(3), dp(8), 0);
        tab("אתמול", v -> move(-1), 1);
        tab("היום", v -> goToday(), 0);
        tab("מחר", v -> move(1), -1);
        root.addView(tabs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.tall(this, 34)));

        ScrollView scroll = new ScrollView(this);
        Ui.scrollBar(scroll);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(8), dp(5), dp(8), dp(6));
        scroll.addView(content);
        scroll.setFillViewport(true);              // les heures s'étirent jusqu'en bas de l'écran
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // La ville, en bas de « כל הזמנים »
        LinearLayout foot = new LinearLayout(this);
        foot.setPadding(dp(8), 0, dp(8), dp(4));
        cityRow = Ui.row(foot, R.drawable.ic_place, Ui.TEAL, "", null).chevron();
        cityRow.view.setMinimumHeight(dp(37));
        cityRow.view.setPadding(dp(8), dp(3), dp(8), dp(3));
        cityRow.onClick(v -> chooseCity());
        root.addView(foot);

        setContentView(root);
        long when = getIntent().getLongExtra(EXTRA_DATE, 0);
        if (when > 0) day.setTimeInMillis(when);
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        long when = intent.getLongExtra(EXTRA_DATE, 0);
        if (when > 0) day.setTimeInMillis(when);
        allZmanim = false;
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
        Ui.choose(this, "עיר", names, cityIndex(), which -> {
            Policy.prefs(this).edit().putInt("luach_city", which).apply();
            render();
            cityRow.view.requestFocus();
        });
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
        cityRow.title.setText("עיר: " + city[0]);
        cityRow.view.setVisibility(allZmanim ? View.VISIBLE : View.GONE);
        tabs.setVisibility(allZmanim ? View.GONE : View.VISIBLE);

        JewishCalendar jc = new JewishCalendar(day);
        jc.setInIsrael(true);
        HebrewDateFormatter hdf = new HebrewDateFormatter();
        hdf.setHebrewFormat(true);
        SimpleDateFormat greg = new SimpleDateFormat("d.M.yyyy", Locale.ROOT);
        greg.setTimeZone(TZ);

        ComplexZmanimCalendar z = zmanim(city, day);
        if (allZmanim) {
            renderZmanim(z, jc, hdf.format(jc) + " · " + greg.format(day.getTime()));
            return;
        }
        paintTabs();

        // Date hébraïque, date civile, puis fête, paracha, omer et daf yomi en pastilles
        LinearLayout head = Ui.header(this, hdf.format(jc), greg.format(day.getTime()));
        head.setPadding(dp(3), 0, dp(3), 0);
        head.setMinimumHeight(dp(28));
        content.addView(head);
        java.util.List<TextView> chips = new java.util.ArrayList<>();
        String yomTov = safe(() -> hdf.formatYomTov(jc));
        if (yomTov.isEmpty() && jc.isRoshChodesh()) yomTov = safe(() -> hdf.formatRoshChodesh(jc));
        if (!yomTov.isEmpty()) chips.add(Ui.pill(this, yomTov, Ui.container(Ui.ACCENT), Ui.ACCENT));
        String parsha = upcomingParsha(hdf);
        if (!parsha.isEmpty()) chips.add(Ui.pill(this, "פרשת " + parsha, Ui.container(Ui.ACCENT), Ui.ACCENT));
        int omer = jc.getDayOfOmer();
        if (omer > 0) chips.add(Ui.pill(this, omer + " לעומר", Ui.container(Ui.ACCENT), Ui.ACCENT));
        String daf = safe(() -> hdf.formatDafYomiBavli(jc.getDafYomiBavli()));
        if (!daf.isEmpty()) chips.add(Ui.pill(this, "דף יומי: " + daf, Ui.SURFACE, Ui.TEXT));
        LinearLayout line = null;
        for (int i = 0; i < chips.size(); i++) {
            if (i % 2 == 0) {
                line = new LinearLayout(this);
                line.setPadding(0, 0, 0, dp(5));
                content.addView(line);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.tall(this, 23));
            if (i % 2 == 1) lp.setMarginStart(dp(5));
            line.addView(chips.get(i), lp);
        }

        // Rendez-vous et rappels de ce jour (le même calendrier pour tout)
        java.util.List<Events.Event> events = Events.on(Events.load(this),
                day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH));
        for (Events.Event e : events) {
            String when = e.allDay() ? getString(R.string.event_all_day) : Events.time(e.minute);
            if (e.repeat != Events.REPEAT_NONE) when += " · " + EventEditActivity.repeatTexts(this)[e.repeat];
            Ui.row(content, e.remind >= 0 ? R.drawable.ic_bell : R.drawable.ic_event, Ui.ORANGE, e.title, when)
                    .onClick(v -> startActivity(new android.content.Intent(this, EventEditActivity.class)
                            .putExtra(EventEditActivity.EXTRA_ID, e.id)));
        }
        Ui.Row add = Ui.row(content, Ui.solidIcon(this, R.drawable.ic_add, Ui.BLUE), getString(R.string.event_new), null)
                .onClick(v -> startActivity(new android.content.Intent(this, EventEditActivity.class)
                        .putExtra(EventEditActivity.EXTRA_DATE, day.getTimeInMillis())));
        add.view.setMinimumHeight(dp(41));
        if (events.isEmpty()) add.value(getString(R.string.events_none));

        // Les six heures principales ; OK sur « כל הזמנים » = la liste complète et la ville
        LinearLayout all = new LinearLayout(this);
        all.setGravity(Gravity.CENTER_VERTICAL);
        all.setPadding(dp(4), dp(3), dp(4), dp(3));
        all.setBackground(Ui.flatBg(this, 8));
        all.setFocusable(true);
        all.setClickable(true);
        all.setOnClickListener(v -> showAll(true));
        TextView t = Ui.text(this, "זמני היום · " + city[0], 12, Ui.ACCENT);
        t.setTypeface(Ui.medium());
        all.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView more = Ui.text(this, "כל הזמנים", 12, Ui.SUB);
        more.setDuplicateParentStateEnabled(true);
        more.setTextColor(Ui.onSelect(Ui.SUB));
        all.addView(more);
        ImageView go = new ImageView(this);
        go.setImageResource(R.drawable.ic_chevron);
        go.setColorFilter(Ui.SUB);
        all.addView(go, new LinearLayout.LayoutParams(dp(13), dp(13)));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        al.bottomMargin = dp(4);
        content.addView(all, al);

        int dow = day.get(Calendar.DAY_OF_WEEK);
        boolean candles = dow == Calendar.FRIDAY || jc.hasCandleLighting();
        boolean out = dow == Calendar.SATURDAY || jc.isAssurBemelacha();
        Date tzeit = tzeit(z.getSunset());
        pair(tile("הנץ החמה", z.getSunrise()), tile("סוף ק״ש (גר״א)", z.getSofZmanShmaGRA()));
        pair(tile("חצות היום", z.getChatzos()), candles ? tile("הדלקת נרות", z.getCandleLighting())
                : tile("מנחה גדולה", z.getMinchaGedola()));
        pair(tile("שקיעה", z.getSunset()), out ? tile("מוצאי שבת / חג", later(tzeit, z.getTzaisGeonim8Point5Degrees()))
                : tile("צאת הכוכבים", tzeit));
        View first = backToAll ? all : add.view;
        backToAll = false;
        first.setFocusedByDefault(true);
        first.requestFocus();
    }

    /** « כל הזמנים » : toutes les heures du jour dans une seule carte, et la ville en bas. */
    private void renderZmanim(ComplexZmanimCalendar z, JewishCalendar jc, String date) {
        LinearLayout head = Ui.header(this, "זמני היום", date);
        head.setPadding(dp(3), 0, dp(3), 0);
        head.setMinimumHeight(dp(24));
        ((TextView) head.getChildAt(0)).setTextSize(15);
        content.addView(head);
        zmanCard = new LinearLayout(this);
        zmanCard.setOrientation(LinearLayout.VERTICAL);
        zmanCard.setBackground(Ui.shape(this, Ui.SURFACE, 11));
        content.addView(zmanCard);
        int dow = day.get(Calendar.DAY_OF_WEEK);
        zman("עלות השחר", z.getAlos72());
        zman("משיכיר (טלית ותפילין)", z.getMisheyakir10Point2Degrees());
        zman("הנץ החמה", z.getSunrise());
        zman("סוף ק״ש (מג״א)", z.getSofZmanShmaMGA());
        zman("סוף ק״ש (גר״א)", z.getSofZmanShmaGRA());
        zman("סוף תפילה (מג״א)", z.getSofZmanTfilaMGA());
        zman("סוף תפילה (גר״א)", z.getSofZmanTfilaGRA());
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
        cityRow.view.requestFocus();
    }

    private boolean allZmanim;
    private boolean backToAll;

    private void showAll(boolean all) {
        allZmanim = all;
        backToAll = !all;
        render();
    }

    private LinearLayout tabs;

    /** Onglet : le jour affiché est doré et souligné. arrow : 1 = flèche avant, -1 = flèche après. */
    private void tab(String text, View.OnClickListener click, int arrow) {
        TextView t = Ui.text(this, text, 13, Ui.TEXT);
        t.setTypeface(Ui.medium());
        t.setGravity(Gravity.CENTER);
        t.setText(arrow > 0 ? "›  " + text : arrow < 0 ? text + "  ‹" : text);
        t.setFocusable(true);
        t.setOnClickListener(click);
        tabs.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
    }

    private void paintTabs() {
        Calendar now = Calendar.getInstance(TZ);
        boolean today = now.get(Calendar.YEAR) == day.get(Calendar.YEAR)
                && now.get(Calendar.DAY_OF_YEAR) == day.get(Calendar.DAY_OF_YEAR);
        TextView t = (TextView) tabs.getChildAt(1);
        t.setTextColor(today ? Ui.ACCENT : Ui.TEXT);
        for (int i = 0; i < 3; i++) {
            android.graphics.drawable.Drawable line = Ui.shape(this, i == 1 && today ? Ui.ACCENT : Ui.LINE, 0);
            android.graphics.drawable.LayerDrawable off = new android.graphics.drawable.LayerDrawable(
                    new android.graphics.drawable.Drawable[]{line});
            off.setLayerGravity(0, Gravity.BOTTOM);
            off.setLayerHeight(0, dp(i == 1 && today ? 2 : 1));
            android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
            s.addState(new int[]{android.R.attr.state_focused}, Ui.focusRing(this, 8));
            s.addState(new int[]{}, off);
            tabs.getChildAt(i).setBackground(s);
        }
    }

    /** Petite carte d'une heure : le nom, et l'heure en doré. */
    private View tile(String label, Date time) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(dp(8), dp(2), dp(8), dp(2));
        v.setBackground(Ui.shape(this, Ui.SURFACE, 10));
        TextView l = Ui.text(this, label, 13, Ui.SUB);
        l.setSingleLine(true);
        v.addView(l);
        TextView t = Ui.text(this, time == null ? "–" : clock(time), 20, Ui.ACCENT);
        t.setTypeface(Ui.medium());
        t.setIncludeFontPadding(false);
        v.addView(t);
        return v;
    }

    private void pair(View a, View b) {
        LinearLayout row = new LinearLayout(this);
        row.addView(a, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        bl.setMarginStart(dp(4));
        row.addView(b, bl);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.tall(this, 52), 1f);
        lp.bottomMargin = dp(4);
        content.addView(row, lp);
    }

    private static String clock(Date time) {
        SimpleDateFormat f = new SimpleDateFormat("H:mm", Locale.ROOT);
        f.setTimeZone(TZ);
        return f.format(time);
    }

    /**
     * Les heures d'une ville pour un jour. La chkia et le lever sont ceux « au niveau de la mer »
     * (שקיעה מישורית), comme dans les louhot courants et comme l'allumage des bougies : avec
     * l'altitude, Jérusalem avait 4 à 5 minutes d'écart.
     */
    static ComplexZmanimCalendar zmanim(Object[] city, Calendar day) {
        ComplexZmanimCalendar z = new ComplexZmanimCalendar(
                new GeoLocation((String) city[0], (Double) city[1], (Double) city[2], 0.0, TZ));
        z.setCalendar((Calendar) day.clone());
        z.setCandleLightingOffset((Integer) city[3]);
        return z;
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

    private LinearLayout zmanCard;

    /** Une ligne de זמנים dans la carte : le nom, et l'heure en or au bout. */
    private void zman(String label, Date time) {
        if (time == null) return;
        LinearLayout v = new LinearLayout(this);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(dp(9), 0, dp(9), 0);
        TextView l = Ui.text(this, label, 12.5f, Ui.TEXT);
        l.setIncludeFontPadding(false);
        v.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView t = Ui.text(this, clock(time), 13.5f, Ui.ACCENT);
        t.setTypeface(Ui.medium());
        t.setIncludeFontPadding(false);
        v.addView(t);
        zmanCard.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.tall(this, 23)));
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
            case KeyEvent.KEYCODE_BACK:
                if (!allZmanim) return super.onKeyDown(keyCode, event);
                showAll(false);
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
