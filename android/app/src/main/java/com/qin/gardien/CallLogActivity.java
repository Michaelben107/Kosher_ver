package com.qin.gardien;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CallLog;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Journal d'appels, lisible d'un coup d'œil : une pastille de couleur (vert reçu, bleu composé,
 * rouge manqué), le nom en gros, « היום 8:26 » dessous. Les appels qui se suivent au même
 * numéro sont regroupés « (4) ». OK / verte / toucher = rappeler ; appui long = modifier.
 */
public class CallLogActivity extends Activity {

    static final class Entry {
        final String number;
        final String name;
        final int type;
        final long date;
        int count = 1;
        Entry(String n, String nm, int t, long d) { number = n; name = nm; type = t; date = d; }
    }

    private final List<Entry> entries = new ArrayList<>();
    private ListView list;
    private TextView empty;

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return entries.size(); }
        @Override public Object getItem(int i) { return entries.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            LinearLayout row;
            if (convert instanceof LinearLayout) {
                row = (LinearLayout) convert;
            } else {
                row = new LinearLayout(CallLogActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(10), dp(10), dp(10));
                TextView badge = new TextView(CallLogActivity.this);
                badge.setTextSize(20);
                badge.setTextColor(Color.WHITE);
                badge.setGravity(Gravity.CENTER);
                row.addView(badge, new LinearLayout.LayoutParams(dp(42), dp(42)));
                LinearLayout texts = new LinearLayout(CallLogActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(dp(12), 0, dp(4), 0);
                TextView who = new TextView(CallLogActivity.this);
                who.setTextSize(19);
                who.setSingleLine(true);
                who.setEllipsize(android.text.TextUtils.TruncateAt.END);
                texts.addView(who);
                TextView when = new TextView(CallLogActivity.this);
                when.setTextSize(14);
                when.setSingleLine(true);
                texts.addView(when);
                row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            Entry e = entries.get(pos);
            TextView badge = (TextView) row.getChildAt(0);
            LinearLayout texts = (LinearLayout) row.getChildAt(1);
            TextView who = (TextView) texts.getChildAt(0);
            TextView when = (TextView) texts.getChildAt(1);

            boolean missed = isMissed(e.type);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(Color.parseColor(color(e.type)));
            badge.setBackground(circle);
            badge.setText(symbol(e.type));

            String label = e.name != null ? e.name : (e.number.isEmpty() ? getString(R.string.call_unknown) : e.number);
            who.setText(e.count > 1 ? label + "  (" + e.count + ")" : label);
            who.setTextColor(missed ? Color.parseColor("#FF9A9A") : Color.WHITE);
            when.setText(kind(e.type) + "  ·  " + when(e.date));
            when.setTextColor(missed ? Color.parseColor("#FFB4B4") : Color.parseColor("#C9D3EE"));
            return row;
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(AppGrid.bg());
        root.setPadding(dp(8), dp(28), dp(8), dp(8));

        TextView title = new TextView(this);
        title.setText(R.string.call_log);
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, dp(6));
        root.addView(title);

        empty = new TextView(this);
        empty.setText(R.string.call_log_empty);
        empty.setTextColor(Color.parseColor("#B9C4E0"));
        empty.setTextSize(17);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(0, dp(40), 0, 0);
        root.addView(empty);

        list = new ListView(this);
        list.setSelector(AppGrid.selector(this));
        list.setDivider(null);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> Calls.placeCall(this, entries.get(pos).number));
        // Appui long (OK ou doigt) : appeler, message, ajouter aux contacts, modifier le numéro.
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            actions(entries.get(pos));
            return true;
        });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // En bas, discret : le clavier (au doigt). Avec les touches, taper un chiffre suffit.
        Button dial = Keypad.button(this, getString(R.string.call_dial_pad), "#26FFFFFF", 16);
        dial.setFocusable(false);
        dial.setOnClickListener(v -> startActivity(new Intent(this, DialerActivity.class)));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        dl.topMargin = dp(6);
        root.addView(dial, dl);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
        markMissedSeen();
        list.requestFocus();
        list.setSelection(0);
    }

    private void load() {
        List<Entry> raw = new ArrayList<>();
        Map<String, String> names = new HashMap<>();
        try (Cursor c = getContentResolver().query(CallLog.Calls.CONTENT_URI,
                new String[]{CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE},
                null, null, CallLog.Calls.DATE + " DESC")) {
            while (c != null && c.moveToNext() && raw.size() < 400) {
                String number = c.getString(0) == null ? "" : c.getString(0);
                String name = c.getString(1);
                if (name == null || name.isEmpty()) {
                    if (!names.containsKey(number)) names.put(number, Calls.contactName(this, number));
                    name = names.get(number);
                }
                raw.add(new Entry(number, name, c.getInt(2), c.getLong(3)));
            }
        } catch (RuntimeException ignored) {
            // pas encore la permission : liste vide
        }
        entries.clear();
        entries.addAll(group(raw));
        adapter.notifyDataSetChanged();
        empty.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void actions(Entry e) {
        boolean known = e.name != null;
        java.util.List<String> names = new java.util.ArrayList<>();
        names.add(getString(R.string.contact_call));
        names.add(getString(R.string.contact_message));
        if (!known) names.add(getString(R.string.contact_add));
        names.add(getString(R.string.call_edit_number));
        String title = known ? e.name : e.number;
        Ui.choose(this, title, names.toArray(new String[0]), -1, w -> {
            String n = names.get(w);
            if (n.equals(getString(R.string.contact_call))) {
                Calls.placeCall(this, e.number);
            } else if (n.equals(getString(R.string.contact_message))) {
                try {
                    startActivity(new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", e.number, null)));
                } catch (RuntimeException ignored) {
                }
            } else if (n.equals(getString(R.string.contact_add))) {
                startActivity(new Intent(this, ContactEditActivity.class).putExtra(ContactEditActivity.EXTRA_NUMBER, e.number));
            } else {
                startActivity(new Intent(this, DialerActivity.class).setData(Uri.fromParts("tel", e.number, null)));
            }
        });
    }

    /** Regroupe les appels qui se suivent au même numéro et du même genre (pur, testable). */
    static List<Entry> group(List<Entry> raw) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : raw) {
            Entry last = out.isEmpty() ? null : out.get(out.size() - 1);
            if (last != null && last.number.equals(e.number) && isMissed(last.type) == isMissed(e.type)
                    && (isMissed(e.type) || last.type == e.type)) {
                last.count++;
            } else {
                out.add(e);
            }
        }
        return out;
    }

    /** Les appels manqués sont « vus » : la notification d'appel manqué disparaît. */
    private void markMissedSeen() {
        try {
            ContentValues v = new ContentValues();
            v.put(CallLog.Calls.NEW, 0);
            v.put(CallLog.Calls.IS_READ, 1);
            getContentResolver().update(CallLog.Calls.CONTENT_URI, v,
                    CallLog.Calls.TYPE + "=" + CallLog.Calls.MISSED_TYPE + " AND " + CallLog.Calls.NEW + "=1", null);
        } catch (RuntimeException ignored) {
        }
        try {
            getSystemService(android.telecom.TelecomManager.class).cancelMissedCallsNotification();
        } catch (RuntimeException ignored) {
        }
    }

    static boolean isMissed(int type) {
        return type == CallLog.Calls.MISSED_TYPE || type == CallLog.Calls.REJECTED_TYPE;
    }

    /** ↙ reçu, ↗ composé, ✕ manqué (pur, testable). */
    static String symbol(int type) {
        if (isMissed(type)) return "✕";
        if (type == CallLog.Calls.OUTGOING_TYPE) return "↗";
        return "↙";
    }

    static String color(int type) {
        if (isMissed(type)) return "#D64545";
        if (type == CallLog.Calls.OUTGOING_TYPE) return "#3D7BE0";
        return "#2E9E62";
    }

    private String kind(int type) {
        if (isMissed(type)) return getString(R.string.call_missed);
        if (type == CallLog.Calls.OUTGOING_TYPE) return getString(R.string.call_outgoing);
        return getString(R.string.call_incoming_short);
    }

    /** « היום 8:26 », « אתמול 19:02 », sinon « 3.12 8:26 ». */
    private String when(long date) {
        String time = new SimpleDateFormat("H:mm", Locale.ROOT).format(new java.util.Date(date));
        if (DateUtils.isToday(date)) return getString(R.string.day_today) + " " + time;
        if (DateUtils.isToday(date + DateUtils.DAY_IN_MILLIS)) return getString(R.string.day_yesterday) + " " + time;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(date);
        return c.get(Calendar.DAY_OF_MONTH) + "." + (c.get(Calendar.MONTH) + 1) + "  " + time;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_CALL) {
            int pos = list.getSelectedItemPosition();
            if (pos < 0 && !entries.isEmpty()) pos = 0;
            if (pos >= 0 && pos < entries.size()) Calls.placeCall(this, entries.get(pos).number);
            return true;
        }
        String d = CallKeysService.digitFor(keyCode);
        if (d != null) {           // taper un chiffre : on passe au clavier avec ce chiffre
            startActivity(new Intent(this, DialerActivity.class).setData(Uri.fromParts("tel", d, null)));
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
