package com.qin.gardien;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter;
import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar;

import java.util.Calendar;

/**
 * Nouvel événement / modifier un événement du לוח עברי : quoi, quel jour, à quelle heure,
 * rappel, répétition (y compris « chaque année, date hébraïque »).
 * Sur la ligne « jour » : flèches = jour avant / après. Sur « heure » : taper 0930 = 09:30.
 */
public class EventEditActivity extends KeyActivity {

    static final String EXTRA_ID = "event_id";
    static final String EXTRA_DATE = "date";

    private Events.Event event;
    private boolean isNew;
    private EditText title;
    private Ui.Row dateRow;
    private Ui.Row timeRow;
    private Ui.Row remindRow;
    private Ui.Row repeatRow;
    private final StringBuilder typedTime = new StringBuilder();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        long id = getIntent().getLongExtra(EXTRA_ID, 0);
        event = id == 0 ? null : Events.find(Events.load(this), id);
        isNew = event == null;
        if (isNew) {
            event = new Events.Event();
            event.id = System.currentTimeMillis();
            Calendar c = Calendar.getInstance();
            long when = getIntent().getLongExtra(EXTRA_DATE, 0);
            if (when > 0) c.setTimeInMillis(when);
            event.year = c.get(Calendar.YEAR);
            event.month = c.get(Calendar.MONTH);
            event.day = c.get(Calendar.DAY_OF_MONTH);
            event.minute = -1;
            event.remind = 0;
        }

        LinearLayout col = Ui.page(this, getString(isNew ? R.string.event_new : R.string.event_edit), null);

        android.widget.TextView what = Ui.label(col, getString(R.string.event_what));
        Ui.TextInput titleIn = Ui.textInput(this, getString(R.string.event_what_hint),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, MultiTap.HEBREW);
        title = titleIn.edit;
        title.setText(event.title);
        col.addView(titleIn.view, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) titleIn.view.getLayoutParams()).bottomMargin = AppGrid.dp(this, 5);
        Ui.linkLabel(what, title);

        dateRow = Ui.row(col, R.drawable.ic_event, Ui.BLUE, "", null).chevron();
        dateRow.onClick(v -> pickDate());
        dateRow.view.setOnKeyListener((v, code, ev) -> {
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;
            boolean rtl = v.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) moveDay(rtl ? 1 : -1);
            else if (code == KeyEvent.KEYCODE_DPAD_RIGHT) moveDay(rtl ? -1 : 1);
            else return false;
            return true;
        });

        timeRow = Ui.row(col, R.drawable.ic_clock, Ui.TEAL, "", getString(R.string.event_time_hint)).chevron();
        timeRow.onClick(v -> pickTime());
        timeRow.view.setOnKeyListener((v, code, ev) -> {
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;
            String d = CallKeysService.digitFor(code);
            if (d != null && Character.isDigit(d.charAt(0))) {
                typeTime(d.charAt(0));
                return true;
            }
            if (code == KeyEvent.KEYCODE_DEL || code == KeyEvent.KEYCODE_STAR) {
                typedTime.setLength(0);
                event.minute = -1;
                render();
                return true;
            }
            return false;
        });

        remindRow = Ui.row(col, R.drawable.ic_bell, Ui.ORANGE, getString(R.string.event_remind), "").chevron();
        remindRow.onClick(v -> pickRemind());
        repeatRow = Ui.row(col, R.drawable.ic_repeat, Ui.PURPLE, getString(R.string.event_repeat), "").chevron();
        repeatRow.onClick(v -> pickRepeat());

        Ui.push(col);
        Button save = Ui.addButton(col, getString(R.string.adv_save), Ui.GREEN);
        save.setOnClickListener(v -> save());
        if (!isNew) {
            Button del = Ui.addButton(col, getString(R.string.event_delete), Ui.SURFACE);
            del.setTextColor(Ui.RED_TEXT);
            del.setOnClickListener(v -> Ui.confirm(this, getString(R.string.event_delete_q),
                    getString(R.string.event_delete), Ui.RED, () -> {
                        Events.delete(this, event.id);
                        finish();
                    }));
        }
        render();
        title.requestFocus();
    }

    private void render() {
        Calendar c = Events.dayOf(event.year, event.month, event.day);
        JewishCalendar jc = new JewishCalendar(c);
        jc.setInIsrael(true);
        HebrewDateFormatter hdf = new HebrewDateFormatter();
        hdf.setHebrewFormat(true);
        String weekday = new java.text.SimpleDateFormat("EEEE", java.util.Locale.getDefault()).format(c.getTime());
        dateRow.title.setText(weekday + "  " + event.day + "." + (event.month + 1) + "." + event.year);
        dateRow.summary(hdf.format(jc));
        timeRow.title.setText(event.allDay() ? getString(R.string.event_all_day) : Events.time(event.minute));
        remindRow.summary(remindText(this, event.remind));
        repeatRow.summary(repeatTexts(this)[event.repeat]);
    }

    static String remindText(android.content.Context c, int remind) {
        if (remind < 0) return c.getString(R.string.event_remind_none);
        if (remind == 0) return c.getString(R.string.event_remind_at);
        if (remind < 60) return c.getString(R.string.event_remind_min, remind);
        if (remind == 60) return c.getString(R.string.event_remind_hour);
        if (remind == 120) return c.getString(R.string.event_remind_2h);
        if (remind < 1440) return c.getString(R.string.event_remind_hours, remind / 60);
        return c.getString(R.string.event_remind_day);
    }

    static String[] repeatTexts(android.content.Context c) {
        return new String[]{c.getString(R.string.event_repeat_none), c.getString(R.string.event_repeat_week),
                c.getString(R.string.event_repeat_month), c.getString(R.string.event_repeat_year),
                c.getString(R.string.event_repeat_hebrew)};
    }

    private void moveDay(int n) {
        Calendar c = Events.dayOf(event.year, event.month, event.day);
        c.add(Calendar.DAY_OF_MONTH, n);
        event.year = c.get(Calendar.YEAR);
        event.month = c.get(Calendar.MONTH);
        event.day = c.get(Calendar.DAY_OF_MONTH);
        render();
    }

    private static int pickerTheme() {
        return Ui.day ? android.R.style.Theme_Holo_Light_Dialog_NoActionBar : android.R.style.Theme_Holo_Dialog_NoActionBar;
    }

    private void pickDate() {
        DatePickerDialog d = new DatePickerDialog(this, pickerTheme(),
                (v, y, m, day) -> {
                    event.year = y;
                    event.month = m;
                    event.day = day;
                    render();
                }, event.year, event.month, event.day);
        d.show();
    }

    private void pickTime() {
        int m = event.allDay() ? 9 * 60 : event.minute;
        new TimePickerDialog(this, pickerTheme(),
                (v, h, min) -> {
                    event.minute = h * 60 + min;
                    render();
                }, m / 60, m % 60, true).show();
    }

    /** Heure tapée avec les touches : 0930 → 09:30 (après 4 chiffres). */
    private void typeTime(char d) {
        if (typedTime.length() >= 4) typedTime.setLength(0);
        typedTime.append(d);
        int minute = parseTime(typedTime.toString());
        if (minute >= 0) event.minute = minute;
        timeRow.title.setText(typedTime.length() < 4 ? formatPartial(typedTime.toString())
                : (event.allDay() ? getString(R.string.event_all_day) : Events.time(event.minute)));
        if (typedTime.length() >= 4) typedTime.setLength(0);
    }

    /** « 0930 » → 570 minutes ; -1 si pas encore une heure valable (pur, testable). */
    static int parseTime(String digits) {
        if (digits == null || digits.length() != 4) return -1;
        int h = Integer.parseInt(digits.substring(0, 2)), m = Integer.parseInt(digits.substring(2));
        if (h > 23 || m > 59) return -1;
        return h * 60 + m;
    }

    static String formatPartial(String digits) {
        String s = (digits + "____").substring(0, 4);
        return s.substring(0, 2) + ":" + s.substring(2);
    }

    private void pickRemind() {
        int[] opts = Events.REMIND_OPTIONS;
        String[] names = new String[opts.length];
        int checked = 0;
        for (int i = 0; i < opts.length; i++) {
            names[i] = remindText(this, opts[i]);
            if (opts[i] == event.remind) checked = i;
        }
        Ui.choose(this, getString(R.string.event_remind), names, checked, which -> {
            event.remind = opts[which];
            render();
        });
    }

    private void pickRepeat() {
        Ui.choose(this, getString(R.string.event_repeat), repeatTexts(this), event.repeat, which -> {
            event.repeat = which;
            render();
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        MultiTap.hideKeyboardMode(this);
    }

    private void save() {
        event.title = Events.clean(title.getText().toString());
        if (event.title.isEmpty()) event.title = getString(R.string.event_untitled);
        Events.put(this, event);
        finish();
    }
}
