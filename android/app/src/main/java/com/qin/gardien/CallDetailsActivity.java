package com.qin.gardien;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fiche d'une personne dans le journal : combien de fois elle a appelé, à quelle heure, combien
 * de temps on a parlé, et les enregistrements (OK = écouter). En haut : appeler, message, contact.
 */
public class CallDetailsActivity extends Activity {

    static final String EXTRA_NUMBER = "number";
    static final String EXTRA_NAME = "name";

    private String number;
    private String name;
    private String key;
    private MediaPlayer player;
    private File playing;
    private Ui.Row playingRow;

    /** Ce qu'on lit en arrière-plan avant d'afficher. */
    private static final class Data {
        List<CallHistory.Item> calls;
        Map<Integer, List<File>> recs = new HashMap<>();
        List<File> loose = new ArrayList<>();
        Map<File, Long> lengths = new HashMap<>();
        long contactId;
        String contactName;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        number = getIntent().getStringExtra(EXTRA_NUMBER);
        if (number == null) number = "";
        name = getIntent().getStringExtra(EXTRA_NAME);
        key = CallHistory.key(number);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopPlaying();
    }

    private void reload() {
        final Context app = getApplicationContext();
        new Thread(() -> {
            Data d = load(app);
            runOnUiThread(() -> build(d));
        }, "call-details").start();
    }

    private Data load(Context c) {
        Data d = new Data();
        d.calls = CallHistory.load(c, key, 300);
        long[] dates = new long[d.calls.size()];
        for (int i = 0; i < dates.length; i++) dates[i] = d.calls.get(i).date;
        for (File f : CallRecorder.list(c, key)) {
            int i = CallRecorder.callFor(CallRecorder.startOf(f.getName()), dates);
            if (i < 0) d.loose.add(f);
            else d.recs.computeIfAbsent(i, k -> new ArrayList<>()).add(f);
            d.lengths.put(f, lengthOf(f));
        }
        Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
        try (Cursor cur = c.getContentResolver().query(uri,
                new String[]{ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.DISPLAY_NAME},
                null, null, null)) {
            if (cur != null && cur.moveToFirst()) {
                d.contactId = cur.getLong(0);
                d.contactName = cur.getString(1);
            }
        } catch (RuntimeException ignored) {
        }
        return d;
    }

    private static long lengthOf(File f) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(f.getPath());
            String ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return ms == null ? 0 : Long.parseLong(ms) / 1000;
        } catch (RuntimeException e) {
            return 0;
        } finally {
            try {
                r.release();
            } catch (Exception ignored) {
            }
        }
    }

    // ------------------------------------------------------------------ écran

    private void build(Data d) {
        if (d.contactName != null) name = d.contactName;
        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(AppGrid.bg());
        scroll.setFillViewport(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), dp(24), dp(12), dp(18));
        scroll.addView(col);

        // En-tête : rond, nom, numéro, et le résumé du jour
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView avatar = name != null ? Ui.avatar(this, name, 80) : new TextView(this);
        if (name == null) avatar.setBackground(Ui.roundIcon(this, R.drawable.ic_person, Ui.GREY));
        head.addView(avatar, new LinearLayout.LayoutParams(dp(80), dp(80)));
        TextView title = new TextView(this);
        title.setText(name != null ? name : (number.isEmpty() ? getString(R.string.call_unknown) : number));
        title.setTextColor(Color.WHITE);
        title.setTextSize(26);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(8), 0, 0);
        head.addView(title);
        if (name != null && !number.isEmpty()) {
            TextView num = new TextView(this);
            num.setText(number);
            num.setTextDirection(View.TEXT_DIRECTION_LTR);
            num.setTextColor(Ui.SUB);
            num.setTextSize(16);
            num.setGravity(Gravity.CENTER);
            head.addView(num);
        }
        String summary = summary(d.calls);
        if (!summary.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(summary);
            s.setTextColor(Ui.ACCENT);
            s.setTextSize(15);
            s.setGravity(Gravity.CENTER);
            s.setPadding(0, dp(6), 0, 0);
            head.addView(s);
        }
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        hl.bottomMargin = dp(14);
        col.addView(head, hl);

        // Actions
        Ui.Row call = Ui.row(col, R.drawable.ic_call, Ui.GREEN, getString(R.string.contact_call), null)
                .onClick(v -> Calls.placeCall(this, number));
        Ui.row(col, R.drawable.ic_message, Ui.BLUE, getString(R.string.contact_message), null)
                .onClick(v -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)));
                    } catch (RuntimeException ignored) {
                    }
                });
        if (d.contactId > 0) {
            long id = d.contactId;
            Ui.row(col, R.drawable.ic_person, Ui.PURPLE, getString(R.string.contact_open), null).chevron()
                    .onClick(v -> startActivity(new Intent(this, ContactActivity.class)
                            .putExtra(ContactActivity.EXTRA_ID, id)));
        } else if (!number.isEmpty()) {
            Ui.row(col, R.drawable.ic_add, Ui.PURPLE, getString(R.string.contact_add), null)
                    .onClick(v -> startActivity(new Intent(this, ContactEditActivity.class)
                            .putExtra(ContactEditActivity.EXTRA_NUMBER, number)));
        }

        // Enregistrements sans appel correspondant (rare)
        if (!d.loose.isEmpty()) {
            Ui.section(col, getString(R.string.rec_channel));
            for (File f : d.loose) recordingRow(col, f, d.lengths.get(f), null);
        }

        // Chaque appel, jour par jour
        long day = -1;
        for (int i = 0; i < d.calls.size(); i++) {
            CallHistory.Item it = d.calls.get(i);
            long dd = CallHistory.dayStart(it.date);
            if (dd != day) {
                day = dd;
                int n = 0;
                for (CallHistory.Item o : d.calls) if (CallHistory.dayStart(o.date) == dd) n++;
                Ui.section(col, CallHistory.dayLabel(this, dd) + (n > 1 ? "  ·  " + getString(R.string.calls_count, n) : ""));
            }
            String t = kind(it.type) + "  " + CallHistory.time(it.date);
            String sub = it.missed() ? getString(R.string.call_not_answered)
                    : it.duration > 0 ? getString(R.string.call_duration, Calls.duration(it.duration)) : null;
            Ui.row(col, Ui.roundIcon(this, CallLogActivity.icon(it.type), colorOf(it.type)), t, sub);
            List<File> recs = d.recs.get(i);
            if (recs != null) for (File f : recs) recordingRow(col, f, d.lengths.get(f), it);
        }
        setContentView(scroll);
        call.view.requestFocus();
    }

    /** « 5 שיחות היום · שיחה אחרונה: לפני 2 שעות ». */
    private String summary(List<CallHistory.Item> calls) {
        if (calls.isEmpty()) return "";
        long now = System.currentTimeMillis();
        long start = CallHistory.dayStart(now);
        int today = 0;
        for (CallHistory.Item i : calls) if (i.date >= start) today++;
        String last = getString(R.string.call_last, CallHistory.ago(this, calls.get(0).date, now));
        return today > 1 ? getString(R.string.calls_today, today) + "  ·  " + last : last;
    }

    private void recordingRow(LinearLayout col, File f, Long seconds, CallHistory.Item call) {
        String len = seconds == null || seconds <= 0 ? "" : Calls.duration(seconds);
        Ui.Row r = Ui.row(col, R.drawable.ic_play, Ui.TEAL, getString(R.string.rec_row, len).trim(),
                getString(R.string.rec_play));
        r.onClick(v -> togglePlay(f, r));
        r.view.setOnLongClickListener(v -> {
            Ui.confirm(this, getString(R.string.rec_delete_q), getString(R.string.rec_delete), Ui.RED, () -> {
                if (f.equals(playing)) stopPlaying();
                f.delete();
                reload();
            });
            return true;
        });
        // un peu en retrait sous l'appel
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) r.view.getLayoutParams();
        lp.setMarginStart(dp(call == null ? 0 : 28));
        r.view.setLayoutParams(lp);
    }

    private void togglePlay(File f, Ui.Row row) {
        boolean same = f.equals(playing);
        stopPlaying();
        if (same) return;
        try {
            MediaPlayer p = new MediaPlayer();
            p.setDataSource(f.getPath());
            p.prepare();
            p.setOnCompletionListener(mp -> stopPlaying());
            p.start();
            player = p;
            playing = f;
            playingRow = row;
            row.summary(getString(R.string.rec_playing));
        } catch (Exception e) {
            stopPlaying();
        }
    }

    private void stopPlaying() {
        if (player != null) {
            try {
                player.stop();
            } catch (RuntimeException ignored) {
            }
            player.release();
        }
        player = null;
        playing = null;
        if (playingRow != null) playingRow.summary(getString(R.string.rec_play));
        playingRow = null;
    }

    private int colorOf(int type) {
        if (CallLogActivity.isMissed(type)) return Ui.RED;
        if (type == CallLog.Calls.OUTGOING_TYPE) return Ui.BLUE;
        return Ui.GREEN;
    }

    private String kind(int type) {
        if (CallLogActivity.isMissed(type)) return getString(R.string.call_missed);
        if (type == CallLog.Calls.OUTGOING_TYPE) return getString(R.string.call_outgoing);
        return getString(R.string.call_incoming_short);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_CALL) {
            if (Calls.ongoing() != null) Calls.openCallScreen(this);
            else Calls.placeCall(this, number);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
