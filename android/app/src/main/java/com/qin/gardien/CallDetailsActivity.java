package com.qin.gardien;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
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
import android.widget.Button;
import android.widget.LinearLayout;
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
public class CallDetailsActivity extends KeyActivity {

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
        LinearLayout col = Ui.page(this, "", null);

        // En-tête : rond, nom, numéro, et le résumé dans une pastille dorée
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(3), dp(8), dp(3), dp(5));
        TextView avatar = Ui.avatar(this, name, 42);
        if (name == null) Ui.setUnknownAvatar(this, avatar);
        head.addView(avatar);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.title(this, name != null ? name
                : (number.isEmpty() ? getString(R.string.call_unknown) : "\u200E" + Ui.phone(number) + "\u200E"));
        title.setTextSize(name != null ? 20 : 18);
        texts.addView(title);
        if (name != null && !number.isEmpty()) {
            TextView num = Ui.text(this, Ui.phone(number), 13, Ui.SUB);
            num.setTextDirection(View.TEXT_DIRECTION_LTR);
            num.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            texts.addView(num);
        }
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tl.setMarginStart(dp(9));
        head.addView(texts, tl);
        col.addView(head);
        String summary = summary(d.calls);
        if (!summary.isEmpty()) {
            col.addView(Ui.pill(this, summary, Ui.container(Ui.ACCENT), Ui.ACCENT), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        // Boutons : חייג · כרטיס איש קשר (ou הוספה)
        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        Button call = Ui.button(this, getString(R.string.call_dial), Ui.GREEN);
        call.setTextSize(18);
        Ui.iconText(call, R.drawable.ic_call, Ui.WHITE, 24);
        call.setOnClickListener(v -> Calls.placeCall(this, number));
        buttons.addView(call, new LinearLayout.LayoutParams(0, Ui.tall(this, 48 + 2 * Ui.RING), 1f));
        if (!number.isEmpty()) {
            boolean known = d.contactId > 0;
            Button second = Ui.button(this, getString(known ? R.string.contact_open : R.string.contact_add), Ui.SURFACE_HI);
            second.setTextSize(14);
            second.setPadding(dp(4), 0, dp(4), 0);
            Ui.iconText(second, known ? R.drawable.ic_person : R.drawable.ic_add, Ui.TEXT, 22);
            second.setOnClickListener(v -> startActivity(known
                    ? new Intent(this, ContactActivity.class).putExtra(ContactActivity.EXTRA_ID, d.contactId)
                    : new Intent(this, ContactEditActivity.class).putExtra(ContactEditActivity.EXTRA_NUMBER, number)));
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, Ui.tall(this, 48), 1.3f);
            sl.setMarginStart(dp(4));
            buttons.addView(second, sl);
        }
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        bl.topMargin = dp(4);
        col.addView(buttons, bl);

        // Enregistrements sans appel correspondant (rare)
        if (!d.loose.isEmpty()) {
            Ui.section(col, getString(R.string.recordings));
            for (File f : d.loose) recordingRow(col, f, d.lengths.get(f), CallRecorder.startOf(f.getName()));
        }

        // Chaque appel, jour par jour, puis les enregistrements de ce jour
        for (int i = 0; i < d.calls.size(); ) {
            long day = CallHistory.dayStart(d.calls.get(i).date);
            int to = i;
            while (to < d.calls.size() && CallHistory.dayStart(d.calls.get(to).date) == day) to++;
            Ui.section(col, CallHistory.dayLabel(this, day)
                    + (to - i > 1 ? " · " + getString(R.string.calls_count, to - i) : ""));
            boolean recorded = false;
            for (int k = i; k < to; k++) {
                CallHistory.Item it = d.calls.get(k);
                Ui.Row r = line(col, callIcon(it.type), kind(it.type));
                if (it.missed()) r.title.setTextColor(Ui.RED_TEXT);
                else if (it.duration > 0) end(r, Calls.duration(it.duration));
                end(r, CallHistory.time(it.date));
                recorded |= d.recs.get(k) != null;
            }
            if (recorded) {
                Ui.section(col, getString(R.string.recordings));
                for (int k = i; k < to; k++) {
                    List<File> recs = d.recs.get(k);
                    if (recs != null) for (File f : recs) recordingRow(col, f, d.lengths.get(f), d.calls.get(k).date);
                }
            }
            i = to;
        }
        call.setFocusedByDefault(true);
        call.requestFocus();
    }

    private Ui.Row line(LinearLayout col, android.graphics.drawable.Drawable icon, String title) {
        Ui.Row r = Ui.row(col, icon, title, null);
        r.view.setMinimumHeight(dp(50));
        r.view.setPadding(dp(8), dp(3), dp(8), dp(3));
        r.title.setTextSize(16);
        r.view.getChildAt(0).getLayoutParams().width = dp(40);      // l'icône
        r.view.getChildAt(0).getLayoutParams().height = dp(40);
        return r;
    }

    private void end(Ui.Row r, String text) {
        TextView t = Ui.text(this, text, 15, Ui.SUB);
        t.setTextDirection(View.TEXT_DIRECTION_LTR);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(dp(9));
        r.end.addView(t, lp);
    }

    private android.graphics.drawable.Drawable callIcon(int type) {
        return Ui.tintedIcon(this, CallLogActivity.icon(type), Ui.SURFACE_HI, CallLogActivity.color(type));
    }

    /** « 5 שיחות היום · שיחה אחרונה: לפני 2 שעות ». */
    private String summary(List<CallHistory.Item> calls) {
        if (calls.isEmpty()) return "";
        long now = System.currentTimeMillis();
        long start = CallHistory.dayStart(now);
        int today = 0;
        for (CallHistory.Item i : calls) if (i.date >= start) today++;
        String last = getString(R.string.call_last, CallHistory.ago(this, calls.get(0).date, now));
        return today > 1 ? getString(R.string.calls_today, today) + " · " + last : last;
    }

    /** Enregistrement : ▶ durée et heure ; OK = écouter, appui long = effacer. */
    private void recordingRow(LinearLayout col, File f, Long seconds, long date) {
        Ui.Row r = line(col, Ui.roundIcon(this, R.drawable.ic_play, Ui.ACCENT), getString(R.string.rec_channel));
        if (seconds != null && seconds > 0) end(r, Calls.duration(seconds));
        if (date > 0) end(r, CallHistory.time(date));
        r.onClick(v -> togglePlay(f, r));
        r.view.setOnLongClickListener(v -> {
            Ui.confirm(this, getString(R.string.rec_delete_q), getString(R.string.rec_delete), Ui.RED, () -> {
                if (f.equals(playing)) stopPlaying();
                f.delete();
                reload();
            });
            return true;
        });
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
        if (playingRow != null) playingRow.summary(null);
        playingRow = null;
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
