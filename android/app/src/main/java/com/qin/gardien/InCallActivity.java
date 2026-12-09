package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * Grand écran d'appel : nom, durée, « ענה » / « דחה », puis רמקול, השתק, מקלדת et « נתק ».
 * Pendant l'appel, les chiffres (touches ou écran) partent directement au serveur vocal.
 */
public class InCallActivity extends Activity implements Calls.Listener {

    static final String EXTRA_DO = "do";
    static final String DO_ANSWER = "answer";
    static final String DO_REJECT = "reject";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView status;
    private TextView avatar;
    private TextView name;
    private TextView numberLine;
    private TextView typed;
    private LinearLayout ringingBox;
    private LinearLayout activeBox;
    private LinearLayout simBox;
    private LinearLayout keypad;
    private View spacer;
    private ImageButton speaker;
    private ImageButton mute;
    private ImageButton keys;
    private ImageButton record;
    private TextView recordLabel;
    private TextView lastLine;
    private String lastLineFor;
    private Call autoRecorded;
    private ImageButton answerButton;
    private android.animation.ObjectAnimator pulse;
    private PowerManager.WakeLock proximity;
    private final StringBuilder sent = new StringBuilder();

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refreshStatus();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setShowWhenLocked(true);
        setTurnScreenOn(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor("#1F3B80"), Color.parseColor("#0C1530")}));
        root.setPadding(dp(12), dp(26), dp(12), dp(12));

        status = text(16, "#B9C4E0");
        root.addView(status);
        avatar = Ui.avatar(this, "", 92);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(dp(92), dp(92));
        al.topMargin = dp(14);
        root.addView(avatar, al);
        name = text(28, "#FFFFFF");
        name.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        name.setPadding(0, dp(10), 0, 0);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        root.addView(name, matchWrap());
        numberLine = text(17, "#B9C4E0");
        numberLine.setTextDirection(View.TEXT_DIRECTION_LTR);
        root.addView(numberLine);
        // « שיחה אחרונה: לפני 3 שעות · 3 שיחות היום »
        lastLine = text(15, "#FFD54F");
        lastLine.setPadding(0, dp(4), 0, 0);
        root.addView(lastLine, matchWrap());
        typed = text(24, "#FFFFFF");
        typed.setTextDirection(View.TEXT_DIRECTION_LTR);
        typed.setSingleLine(true);
        root.addView(typed);

        spacer = new View(this);
        root.addView(spacer, new LinearLayout.LayoutParams(0, 0, 1f));

        // Choix de la carte SIM (deux cartes, pas de carte par défaut)
        simBox = new LinearLayout(this);
        simBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(simBox, matchWrap());

        // Clavier pendant l'appel
        keypad = Keypad.buildHold(this, ch -> Calls.startDtmf(ch), Calls::stopDtmf);
        keypad.setVisibility(View.GONE);
        root.addView(keypad, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Ça sonne : ענה à gauche (comme la touche verte), דחה à droite (comme la touche rouge)
        ringingBox = new LinearLayout(this);
        ringingBox.setOrientation(LinearLayout.HORIZONTAL);
        ringingBox.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        ringingBox.setPadding(0, 0, 0, dp(8));
        answerButton = round(R.drawable.ic_call, Ui.GREEN, 78);
        answerButton.setOnClickListener(v -> answer());
        ImageButton reject = round(R.drawable.ic_call_end, Ui.RED, 78);
        reject.setOnClickListener(v -> hangUp());
        ringingBox.addView(column(answerButton, 78, getString(R.string.call_answer)),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ringingBox.addView(column(reject, 78, getString(R.string.call_reject)),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(ringingBox, matchWrap());

        // En appel : רמקול / השתק / מקלדת (ronds), puis le grand bouton rouge « נתק »
        activeBox = new LinearLayout(this);
        activeBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        speaker = round(R.drawable.ic_speaker, 0x33FFFFFF, 54);
        speaker.setOnClickListener(v -> toggleSpeaker());
        mute = round(R.drawable.ic_mic_off, 0x33FFFFFF, 54);
        mute.setOnClickListener(v -> toggleMute());
        keys = round(R.drawable.ic_dialpad, 0x33FFFFFF, 54);
        keys.setOnClickListener(v -> showKeypad(keypad.getVisibility() != View.VISIBLE));
        record = round(R.drawable.ic_record, 0x33FFFFFF, 54);
        record.setOnClickListener(v -> toggleRecord());
        tools.addView(column(speaker, 54, getString(R.string.call_speaker)),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tools.addView(column(mute, 54, getString(R.string.call_mute)),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tools.addView(column(keys, 54, getString(R.string.call_keypad)),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout recCol = column(record, 54, getString(R.string.call_record));
        recordLabel = (TextView) recCol.getChildAt(1);
        tools.addView(recCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        activeBox.addView(tools, matchWrap());
        android.widget.Button end = Ui.button(this, getString(R.string.call_end), Ui.RED);
        android.graphics.drawable.Drawable endIcon = getDrawable(R.drawable.ic_call_end).mutate();
        endIcon.setTint(Color.WHITE);
        endIcon.setBounds(0, 0, dp(28), dp(28));
        end.setCompoundDrawablesRelative(endIcon, null, null, null);
        end.setCompoundDrawablePadding(dp(10));
        end.setPadding(dp(40), 0, dp(40), 0);
        end.setTextSize(21);
        end.setOnClickListener(v -> hangUp());
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58));
        el.topMargin = dp(8);
        activeBox.addView(end, el);
        root.addView(activeBox, matchWrap());

        setContentView(root);

        PowerManager pm = getSystemService(PowerManager.class);
        if (pm != null && pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
            proximity = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "gardien:call");
        }
        handleAction(getIntent());
    }

    /** Bouton rond avec une icône blanche ; cadre blanc quand il est choisi avec les flèches. */
    private ImageButton round(int icon, int color, int sizeDp) {
        ImageButton b = new ImageButton(this);
        b.setImageResource(icon);
        b.setColorFilter(Color.WHITE);
        b.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        int p = dp(sizeDp / 4);
        b.setPadding(p, p, p, p);
        b.setBackground(roundBg(color));
        return b;
    }

    private android.graphics.drawable.StateListDrawable roundBg(int color) {
        android.graphics.drawable.GradientDrawable on = Ui.circle(color);
        on.setStroke(dp(3), Color.WHITE);
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, on);
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{}, Ui.circle(color));
        return s;
    }

    /** Le rond + son nom dessous, centrés dans leur colonne. */
    private LinearLayout column(View button, int sizeDp, String label) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.addView(button, new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        TextView t = text(sizeDp >= 70 ? 17 : 13, "#FFFFFF");
        t.setText(label);
        t.setPadding(0, dp(5), 0, 0);
        c.addView(t);
        return c;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleAction(intent);
    }

    private void handleAction(Intent i) {
        String what = i == null ? null : i.getStringExtra(EXTRA_DO);
        if (DO_ANSWER.equals(what)) answer();
        else if (DO_REJECT.equals(what)) hangUp();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Calls.screenShown = true;
        PhoneInCallService svc = Calls.service;
        if (svc != null) svc.notifyCall();         // plus de bandeau en haut : notre écran est là
        Calls.add(this);
        handler.post(tick);
        onCallsChanged();
    }

    @Override
    protected void onPause() {
        super.onPause();
        Calls.screenShown = false;
        PhoneInCallService svc = Calls.service;
        if (svc != null) svc.notifyCall();
        Calls.remove(this);
        handler.removeCallbacks(tick);
        if (pulse != null) pulse.cancel();
    }

    @Override
    protected void onDestroy() {
        releaseProximity();
        super.onDestroy();
    }

    // ------------------------------------------------------------------ état

    @Override
    public void onCallsChanged() {
        Call c = Calls.primary();
        if (c == null) {
            status.setText(R.string.call_ended);
            releaseProximity();
            handler.postDelayed(this::finish, 1200);
            return;
        }
        int st = Calls.state(c);
        String number = Calls.number(c);
        String contact = Calls.contactName(this, number);
        String shownName = contact != null ? contact : (number.isEmpty() ? getString(R.string.call_unknown) : number);
        name.setText(shownName);
        numberLine.setText(contact != null ? number : "");
        if (!number.equals(lastLineFor)) {
            lastLineFor = number;
            lastLine.setText("");
            final String n = number;
            new Thread(() -> {
                String line = CallHistory.lastCallLine(getApplicationContext(), n);
                runOnUiThread(() -> { if (n.equals(lastLineFor)) lastLine.setText(line); });
            }, "last-call").start();
        }
        // « להקליט כל שיחה » : l'enregistrement démarre dès que l'appel est en cours.
        if (st == Call.STATE_ACTIVE && autoRecorded != c && Policy.pref(this, "auto_record", false)
                && !CallRecorder.isRecording()) {
            autoRecorded = c;
            startRecording();
        }
        if (contact != null) {
            avatar.setText(contact.trim().isEmpty() ? "#" : contact.trim().substring(0, contact.trim().offsetByCodePoints(0, 1)));
            avatar.setBackground(Ui.circle(Ui.avatarColor(contact.trim())));
            avatar.setCompoundDrawables(null, null, null, null);
        } else {
            avatar.setText("");
            avatar.setBackground(Ui.roundIcon(this, R.drawable.ic_person, Ui.GREY));
        }

        boolean ringing = st == Call.STATE_RINGING;
        boolean selecting = st == Call.STATE_SELECT_PHONE_ACCOUNT;
        ringingBox.setVisibility(ringing ? View.VISIBLE : View.GONE);
        if (ringing && (pulse == null || !pulse.isRunning())) {
            // Le bouton vert « respire » doucement tant que ça sonne.
            pulse = android.animation.ObjectAnimator.ofPropertyValuesHolder(answerButton,
                    android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.1f),
                    android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.1f));
            pulse.setDuration(700);
            pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            pulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            pulse.start();
        } else if (!ringing && pulse != null) {
            pulse.cancel();
            answerButton.setScaleX(1f);
            answerButton.setScaleY(1f);
        }
        activeBox.setVisibility(ringing || selecting ? View.GONE : View.VISIBLE);
        if (ringing || selecting) showKeypad(false);
        showSims(selecting ? c : null);

        if (st == Call.STATE_DISCONNECTED) {
            releaseProximity();
            handler.postDelayed(() -> { if (Calls.primary() == null || Calls.state(Calls.primary()) == Call.STATE_DISCONNECTED) finish(); }, 1200);
        } else if (!ringing && keypad.getVisibility() != View.VISIBLE && !speakerOn()) {
            acquireProximity();
        } else {
            releaseProximity();
        }
        refreshStatus();
        refreshTools();
    }

    @Override
    public void onDigit(char c) {
        sent.append(c);
        String t = sent.toString();
        typed.setText(t.length() > 14 ? "…" + t.substring(t.length() - 14) : t);
    }

    private void refreshStatus() {
        Call c = Calls.primary();
        if (c == null) return;
        switch (Calls.state(c)) {
            case Call.STATE_RINGING:
                status.setText(R.string.call_incoming);
                break;
            case Call.STATE_DIALING:
            case Call.STATE_CONNECTING:
                status.setText(R.string.call_dialing);
                break;
            case Call.STATE_SELECT_PHONE_ACCOUNT:
                status.setText(R.string.call_choose_sim);
                break;
            case Call.STATE_HOLDING:
                status.setText(R.string.call_holding);
                break;
            case Call.STATE_DISCONNECTED:
            case Call.STATE_DISCONNECTING:
                status.setText(R.string.call_ended);
                break;
            default:
                long start = c.getDetails() == null ? 0 : c.getDetails().getConnectTimeMillis();
                status.setText(start > 0 ? Calls.duration((System.currentTimeMillis() - start) / 1000) : "");
        }
        if (CallRecorder.isRecording() && recordLabel != null) {
            recordLabel.setText("● " + Calls.duration(CallRecorder.seconds()));
        }
    }

    private void showSims(Call c) {
        simBox.removeAllViews();
        if (c == null) return;
        List<PhoneAccountHandle> accounts = null;
        try {
            accounts = c.getDetails().getIntentExtras()
                    .getParcelableArrayList(Call.AVAILABLE_PHONE_ACCOUNTS);
        } catch (RuntimeException ignored) {
        }
        if (accounts == null || accounts.isEmpty()) {
            try {
                accounts = getSystemService(TelecomManager.class).getCallCapablePhoneAccounts();
            } catch (RuntimeException ignored) {
            }
        }
        if (accounts == null) return;
        TelecomManager tm = getSystemService(TelecomManager.class);
        int n = 1;
        for (PhoneAccountHandle h : accounts) {
            String label = "SIM " + n++;
            try {
                PhoneAccount pa = tm.getPhoneAccount(h);
                if (pa != null && pa.getLabel() != null) label = pa.getLabel().toString();
            } catch (RuntimeException ignored) {
            }
            Button b = Keypad.button(this, label, "#3D63C9", 20);
            b.setOnClickListener(v -> c.phoneAccountSelected(h, false));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(62));
            lp.bottomMargin = dp(8);
            simBox.addView(b, lp);
        }
        Button cancel = Keypad.button(this, getString(R.string.pin_cancel), "#D64545", 18);
        cancel.setOnClickListener(v -> c.disconnect());
        simBox.addView(cancel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));
    }

    // ------------------------------------------------------------------ actions

    private void answer() {
        for (Call c : Calls.calls) {
            if (Calls.state(c) == Call.STATE_RINGING) {
                c.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY);
                return;
            }
        }
    }

    private void hangUp() {
        Call c = Calls.primary();
        if (c == null) {
            finish();
            return;
        }
        if (Calls.state(c) == Call.STATE_RINGING) c.reject(false, null);
        else c.disconnect();
    }

    /** Clavier ouvert : il prend la place libre, le bouton « נתק » reste toujours visible. */
    private void showKeypad(boolean show) {
        keypad.setVisibility(show ? View.VISIBLE : View.GONE);
        spacer.setVisibility(show ? View.GONE : View.VISIBLE);
        numberLine.setVisibility(show ? View.GONE : View.VISIBLE);
        lastLine.setVisibility(show ? View.GONE : View.VISIBLE);
        avatar.setVisibility(show ? View.GONE : View.VISIBLE);
        if (show) releaseProximity();
        refreshTools();
    }

    private void dtmf(char ch) {
        Calls.sendDtmf(ch);
    }

    private boolean speakerOn() {
        PhoneInCallService s = Calls.service;
        CallAudioState a = s == null ? null : s.getCallAudioState();
        return a != null && a.getRoute() == CallAudioState.ROUTE_SPEAKER;
    }

    private void toggleSpeaker() {
        PhoneInCallService s = Calls.service;
        if (s == null) return;
        s.setAudioRoute(speakerOn() ? CallAudioState.ROUTE_WIRED_OR_EARPIECE : CallAudioState.ROUTE_SPEAKER);
        handler.postDelayed(this::onCallsChanged, 300);
    }

    private void toggleMute() {
        PhoneInCallService s = Calls.service;
        if (s == null) return;
        CallAudioState a = s.getCallAudioState();
        s.setMuted(a == null || !a.isMuted());
        handler.postDelayed(this::refreshTools, 300);
    }

    private void refreshTools() {
        PhoneInCallService s = Calls.service;
        CallAudioState a = s == null ? null : s.getCallAudioState();
        paint(speaker, a != null && a.getRoute() == CallAudioState.ROUTE_SPEAKER);
        paint(mute, a != null && a.isMuted());
        paint(keys, keypad.getVisibility() == View.VISIBLE);
        boolean rec = CallRecorder.isRecording();
        record.setBackground(roundBg(rec ? Ui.RED : 0x33FFFFFF));
        record.setColorFilter(Color.WHITE);
        recordLabel.setText(rec ? "● " + Calls.duration(CallRecorder.seconds()) : getString(R.string.call_record));
        recordLabel.setTextColor(rec ? Color.parseColor("#FF8A8A") : Color.WHITE);
    }

    private static final int REQ_MIC = 21;

    private void toggleRecord() {
        if (CallRecorder.isRecording()) {
            CallRecorder.stop(this);
        } else {
            startRecording();
        }
        handler.postDelayed(this::refreshTools, 400);
    }

    private void startRecording() {
        Call c = Calls.primary();
        if (c == null) return;
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Policy.grantPhonePermissions(this);
        }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        CallRecorder.start(this, Calls.number(c));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_MIC && results.length > 0
                && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Call c = Calls.primary();
            if (c != null) CallRecorder.start(this, Calls.number(c));
        }
    }

    private void paint(ImageButton b, boolean on) {
        b.setBackground(roundBg(on ? Color.parseColor("#E8EEFF") : 0x33FFFFFF));
        b.setColorFilter(on ? Color.parseColor("#16233F") : Color.WHITE);
    }

    private void acquireProximity() {
        if (proximity != null && !proximity.isHeld()) proximity.acquire(4 * 60 * 60 * 1000L);
    }

    private void releaseProximity() {
        if (proximity != null && proximity.isHeld()) proximity.release();
    }

    // ------------------------------------------------------------------ touches

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (CallKeysService.digitFor(keyCode) != null) {
            Calls.stopDtmf();
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        Call c = Calls.primary();
        boolean ringing = c != null && Calls.state(c) == Call.STATE_RINGING;
        if (keyCode == KeyEvent.KEYCODE_CALL || (ringing && keyCode == KeyEvent.KEYCODE_DPAD_CENTER)) {
            if (ringing) answer();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_ENDCALL) {
            hangUp();
            return true;
        }
        String d = CallKeysService.digitFor(keyCode);
        if (d != null && !ringing) {
            if (event.getRepeatCount() == 0) {
                releaseProximity();
                Calls.startDtmf(d.charAt(0));
            }
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            moveTaskToBack(true);          // l'appel continue ; la notification permet de revenir
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // ------------------------------------------------------------------ outils

    private TextView text(int sp, String color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(Color.parseColor(color));
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
