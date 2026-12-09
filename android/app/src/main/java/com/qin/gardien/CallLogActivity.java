package com.qin.gardien;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Journal d'appels : reçus, composés, et en rouge « לא נענתה » (manqués).
 * OK / verte / toucher = rappeler ; appui long = modifier le numéro avant d'appeler.
 */
public class CallLogActivity extends Activity {

    static final class Entry {
        final String number;
        final String name;
        final int type;
        final long date;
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
                row.setPadding(dp(10), dp(12), dp(10), dp(12));
                TextView icon = new TextView(CallLogActivity.this);
                icon.setTextSize(22);
                icon.setGravity(Gravity.CENTER);
                row.addView(icon, new LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT));
                LinearLayout texts = new LinearLayout(CallLogActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(dp(10), 0, dp(10), 0);
                TextView who = new TextView(CallLogActivity.this);
                who.setTextSize(18);
                who.setSingleLine(true);
                texts.addView(who);
                TextView when = new TextView(CallLogActivity.this);
                when.setTextSize(13);
                when.setTextColor(Color.parseColor("#B9C4E0"));
                texts.addView(when);
                row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            Entry e = entries.get(pos);
            TextView icon = (TextView) row.getChildAt(0);
            LinearLayout texts = (LinearLayout) row.getChildAt(1);
            TextView who = (TextView) texts.getChildAt(0);
            TextView when = (TextView) texts.getChildAt(1);
            boolean missed = isMissed(e.type);
            icon.setText(symbol(e.type));
            icon.setTextColor(Color.parseColor(missed ? "#FF6B6B" : e.type == CallLog.Calls.OUTGOING_TYPE ? "#8FB4FF" : "#6FE3A1"));
            who.setText(e.name != null ? e.name : (e.number.isEmpty() ? getString(R.string.call_unknown) : e.number));
            who.setTextColor(missed ? Color.parseColor("#FF8A8A") : Color.WHITE);
            String time = DateUtils.formatDateTime(CallLogActivity.this, e.date,
                    DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_ABBREV_MONTH);
            when.setText((missed ? getString(R.string.call_missed) + " · " : "") + time);
            return row;
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(AppGrid.bg());
        root.setPadding(dp(10), dp(30), dp(10), dp(10));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(R.string.call_log);
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        title.setPadding(dp(8), 0, dp(8), 0);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button dial = Keypad.button(this, getString(R.string.call_dial_pad), "#2E9E62", 16);
        dial.setFocusable(false);
        dial.setOnClickListener(v -> startActivity(new Intent(this, DialerActivity.class)));
        top.addView(dial, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));
        root.addView(top);

        empty = new TextView(this);
        empty.setText(R.string.call_log_empty);
        empty.setTextColor(Color.parseColor("#B9C4E0"));
        empty.setTextSize(16);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(0, dp(40), 0, 0);
        root.addView(empty);

        list = new ListView(this);
        list.setSelector(AppGrid.selector(this));
        list.setDivider(null);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> Calls.placeCall(this, entries.get(pos).number));
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            startActivity(new Intent(this, DialerActivity.class)
                    .setData(Uri.fromParts("tel", entries.get(pos).number, null)));
            return true;
        });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
        markMissedSeen();
        list.requestFocus();
    }

    private void load() {
        entries.clear();
        Map<String, String> names = new HashMap<>();
        try (Cursor c = getContentResolver().query(CallLog.Calls.CONTENT_URI,
                new String[]{CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE},
                null, null, CallLog.Calls.DATE + " DESC")) {
            while (c != null && c.moveToNext() && entries.size() < 300) {
                String number = c.getString(0) == null ? "" : c.getString(0);
                String name = c.getString(1);
                if (name == null || name.isEmpty()) {
                    if (!names.containsKey(number)) names.put(number, Calls.contactName(this, number));
                    name = names.get(number);
                }
                entries.add(new Entry(number, name, c.getInt(2), c.getLong(3)));
            }
        } catch (RuntimeException ignored) {
            // pas encore la permission : liste vide
        }
        adapter.notifyDataSetChanged();
        empty.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);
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

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_CALL) {
            int pos = list.getSelectedItemPosition();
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
