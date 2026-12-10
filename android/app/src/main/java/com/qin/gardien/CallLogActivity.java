package com.qin.gardien;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CallLog;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Journal d'appels : par jour (« היום », « אתמול »…), une ligne par personne et par jour
 * (« חנה (5) », dernier appel et son heure). OK ou toucher = la fiche de la personne avec chaque
 * appel (heure, durée, enregistrement). Touche verte = rappeler ; appui long = autres actions.
 */
public class CallLogActivity extends Activity {

    /** Une ligne de la liste : un titre de jour, ou une personne ce jour-là. */
    private static final class Line {
        final String header;
        final CallHistory.Group group;

        Line(String header, CallHistory.Group group) {
            this.header = header;
            this.group = group;
        }
    }

    private final List<Line> lines = new ArrayList<>();
    private ListView list;
    private TextView empty;
    private TextView subtitle;

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return lines.size(); }
        @Override public Object getItem(int i) { return lines.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int i) { return lines.get(i).header != null ? 0 : 1; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int i) { return lines.get(i).group != null; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            Line l = lines.get(pos);
            if (l.header != null) {
                TextView h = convert instanceof TextView ? (TextView) convert : header();
                h.setText(l.header);
                return h;
            }
            LinearLayout row = convert instanceof LinearLayout ? (LinearLayout) convert : newRow();
            bind(row, l.group);
            return row;
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.pageBg());
        root.setPadding(dp(10), dp(22), dp(10), dp(8));

        TextView title = Ui.title(this, getString(R.string.call_log));
        title.setPadding(dp(6), 0, dp(6), 0);
        root.addView(title);
        subtitle = new TextView(this);
        subtitle.setTextColor(Ui.SUB);
        subtitle.setTextSize(14);
        subtitle.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        subtitle.setPadding(dp(6), dp(2), dp(6), 0);
        root.addView(subtitle);
        View space = new View(this);
        root.addView(space, new LinearLayout.LayoutParams(1, dp(10)));

        CallBanner back = new CallBanner(this);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        bl.bottomMargin = dp(8);
        root.addView(back, bl);

        empty = new TextView(this);
        empty.setText(R.string.call_log_empty);
        empty.setTextColor(Ui.SUB);
        empty.setTextSize(17);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(0, dp(40), 0, 0);
        root.addView(empty);

        list = new ListView(this);
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(dp(2));
        list.setSelector(Ui.listSelector(this));
        list.setDrawSelectorOnTop(false);
        list.setItemsCanFocus(false);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> open(lines.get(pos).group));
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            if (lines.get(pos).group != null) actions(lines.get(pos).group);
            return true;
        });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // En bas, discret : le clavier (au doigt). Avec les touches, taper un chiffre suffit.
        Button dial = Ui.button(this, getString(R.string.call_dial_pad), Ui.SURFACE);
        dial.setTextSize(15);
        dial.setMinHeight(0);
        dial.setMinimumHeight(0);
        Drawable pad = getDrawable(R.drawable.ic_dialpad).mutate();
        pad.setTint(Ui.ACCENT);
        pad.setBounds(0, 0, dp(20), dp(20));
        dial.setCompoundDrawablesRelative(pad, null, null, null);
        dial.setCompoundDrawablePadding(dp(8));
        dial.setPadding(dp(18), 0, dp(18), 0);
        dial.setFocusable(false);
        dial.setOnClickListener(v -> startActivity(new Intent(this, DialerActivity.class)));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
        dl.topMargin = dp(6);
        dl.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(dial, dl);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            List<CallHistory.Group> groups = CallHistory.group(CallHistory.load(app, null, 500));
            runOnUiThread(() -> show(groups));
        }, "call-log").start();
        markMissedSeen();
    }

    private void show(List<CallHistory.Group> groups) {
        lines.clear();
        long day = -1;
        int today = 0;
        long todayStart = CallHistory.dayStart(System.currentTimeMillis());
        for (CallHistory.Group g : groups) {
            if (g.day != day) {
                day = g.day;
                lines.add(new Line(CallHistory.dayLabel(this, day), null));
            }
            lines.add(new Line(null, g));
            if (g.day == todayStart) today += g.count();
        }
        adapter.notifyDataSetChanged();
        empty.setVisibility(lines.isEmpty() ? View.VISIBLE : View.GONE);
        subtitle.setText(today > 0 ? getString(R.string.calls_today, today) : "");
        subtitle.setVisibility(today > 0 ? View.VISIBLE : View.GONE);
        list.requestFocus();
        int first = firstGroup();
        if (backPos >= 0 && backPos < lines.size() && lines.get(backPos).group != null) list.setSelection(backPos);
        else if (first >= 0) list.setSelection(first);
        backPos = -1;
    }

    private int firstGroup() {
        for (int i = 0; i < lines.size(); i++) if (lines.get(i).group != null) return i;
        return -1;
    }

    // ------------------------------------------------------------------ lignes

    private TextView header() {
        TextView h = new TextView(this);
        h.setTextColor(Ui.ACCENT);
        h.setTextSize(14);
        h.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        h.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        h.setPadding(dp(14), dp(12), dp(14), dp(4));
        return h;
    }

    /** Carte : rond (initiale ou silhouette), nom (nombre d'appels), dernier appel ; bouton vert à la fin. */
    private LinearLayout newRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(8), dp(10), dp(8));
        row.setMinimumHeight(dp(62));

        TextView avatar = new TextView(this);
        avatar.setTextSize(17);
        row.addView(avatar, new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(14), 0, dp(6), 0);
        TextView who = new TextView(this);
        who.setTextSize(17);
        who.setSingleLine(true);
        who.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(who);
        TextView when = new TextView(this);
        when.setTextSize(13.5f);
        when.setSingleLine(true);
        when.setCompoundDrawablePadding(dp(5));
        texts.addView(when);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView call = new ImageView(this);
        call.setImageDrawable(Ui.roundIcon(this, R.drawable.ic_call, Ui.GREEN));
        call.setFocusable(false);           // au doigt seulement ; avec les touches : la touche verte
        row.addView(call, new LinearLayout.LayoutParams(dp(40), dp(40)));
        return row;
    }

    private void bind(LinearLayout row, CallHistory.Group g) {
        TextView avatar = (TextView) row.getChildAt(0);
        LinearLayout texts = (LinearLayout) row.getChildAt(1);
        TextView who = (TextView) texts.getChildAt(0);
        TextView when = (TextView) texts.getChildAt(1);
        View call = row.getChildAt(2);

        CallHistory.Item last = g.last();
        String name = g.name();
        if (name != null) Ui.setAvatar(avatar, name);
        else Ui.setUnknownAvatar(this, avatar);
        String label = name != null ? name : (last.number.isEmpty() ? getString(R.string.call_unknown) : last.number);
        android.text.SpannableStringBuilder sb0 = new android.text.SpannableStringBuilder(label);
        if (g.count() > 1) {                 // « חנה  3 » : combien de fois aujourd'hui
            sb0.append("  ");
            int at = sb0.length();
            sb0.append(String.valueOf(g.count()));
            sb0.setSpan(new Ui.PillSpan(this, last.missed() ? Ui.container(Ui.RED) : Ui.SURFACE_HI,
                    last.missed() ? 0xFFFFB4B4 : Ui.TEXT), at, sb0.length(), 0);
        }
        who.setText(sb0);
        who.setTextColor(last.missed() ? 0xFFFF9A9A : Ui.TEXT);
        who.setTextDirection(name == null ? View.TEXT_DIRECTION_LTR : View.TEXT_DIRECTION_FIRST_STRONG);

        StringBuilder sb = new StringBuilder(kind(last.type)).append("  ").append(CallHistory.time(last.date));
        if (!last.missed() && last.duration > 0) sb.append("  ·  ").append(Calls.duration(last.duration));
        int missed = g.missed();
        if (missed > 0 && missed < g.count()) sb.append("  ·  ").append(missed).append(" ✕");
        when.setText(sb);
        when.setTextColor(last.missed() ? 0xFFFFB4B4 : Ui.SUB);
        Drawable ic = getDrawable(icon(last.type)).mutate();
        ic.setTint(Color.parseColor(color(last.type)));
        ic.setBounds(0, 0, dp(16), dp(16));
        when.setCompoundDrawablesRelative(ic, null, null, null);
        call.setOnClickListener(v -> Calls.placeCall(this, last.number));
    }

    // ------------------------------------------------------------------ actions

    /** Ligne choisie avant d'ouvrir une fiche : on y revient au retour. */
    private int backPos = -1;

    private void open(CallHistory.Group g) {
        if (g == null) return;
        backPos = list.getSelectedItemPosition();
        CallHistory.Item last = g.last();
        startActivity(new Intent(this, CallDetailsActivity.class)
                .putExtra(CallDetailsActivity.EXTRA_NUMBER, last.number)
                .putExtra(CallDetailsActivity.EXTRA_NAME, g.name()));
    }

    private CallHistory.Group selected() {
        int pos = list.getSelectedItemPosition();
        if (pos < 0 || pos >= lines.size() || lines.get(pos).group == null) {
            pos = firstGroup();
        }
        return pos < 0 ? null : lines.get(pos).group;
    }

    private void actions(CallHistory.Group g) {
        String number = g.last().number;
        String name = g.name();
        List<String> names = new ArrayList<>();
        names.add(getString(R.string.contact_call));
        names.add(getString(R.string.call_history));
        if (name == null) names.add(getString(R.string.contact_add));
        names.add(getString(R.string.call_edit_number));
        Ui.choose(this, name != null ? name : number, names.toArray(new String[0]), -1, w -> {
            String n = names.get(w);
            if (n.equals(getString(R.string.contact_call))) {
                Calls.placeCall(this, number);
            } else if (n.equals(getString(R.string.call_history))) {
                open(g);
            } else if (n.equals(getString(R.string.contact_add))) {
                startActivity(new Intent(this, ContactEditActivity.class).putExtra(ContactEditActivity.EXTRA_NUMBER, number));
            } else {
                startActivity(new Intent(this, DialerActivity.class).setData(Uri.fromParts("tel", number, null)));
            }
        });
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

    static int icon(int type) {
        if (isMissed(type)) return R.drawable.ic_missed;
        if (type == CallLog.Calls.OUTGOING_TYPE) return R.drawable.ic_call_out;
        return R.drawable.ic_call_in;
    }

    static String color(int type) {
        if (isMissed(type)) return "#FF6B6B";
        if (type == CallLog.Calls.OUTGOING_TYPE) return "#7FB0FF";
        return "#5FD18F";
    }

    String kind(int type) {
        if (isMissed(type)) return getString(R.string.call_missed);
        if (type == CallLog.Calls.OUTGOING_TYPE) return getString(R.string.call_outgoing);
        return getString(R.string.call_incoming_short);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_CALL) {
            if (Calls.ongoing() != null) {
                Calls.openCallScreen(this);
                return true;
            }
            CallHistory.Group g = selected();
            if (g != null) Calls.placeCall(this, g.last().number);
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
