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
    private TextView name;
    private TextView numberLine;
    private TextView typed;
    private LinearLayout ringingBox;
    private LinearLayout activeBox;
    private LinearLayout simBox;
    private LinearLayout keypad;
    private View spacer;
    private Button speaker;
    private Button mute;
    private Button keys;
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
        root.setBackground(AppGrid.bg());
        root.setPadding(dp(12), dp(28), dp(12), dp(10));

        status = text(16, "#B9C4E0");
        root.addView(status);
        name = text(26, "#FFFFFF");
        name.setPadding(0, dp(6), 0, 0);
        root.addView(name);
        numberLine = text(16, "#B9C4E0");
        numberLine.setTextDirection(View.TEXT_DIRECTION_LTR);
        root.addView(numberLine);
        typed = text(22, "#FFFFFF");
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

        // Ça sonne : ענה / דחה
        ringingBox = new LinearLayout(this);
        ringingBox.setOrientation(LinearLayout.HORIZONTAL);
        Button answer = Keypad.button(this, getString(R.string.call_answer), "#2E9E62", 22);
        answer.setOnClickListener(v -> answer());
        Button reject = Keypad.button(this, getString(R.string.call_reject), "#D64545", 22);
        reject.setOnClickListener(v -> hangUp());
        ringingBox.addView(reject, Keypad.cell(this));
        ringingBox.addView(answer, Keypad.cell(this));
        root.addView(ringingBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(74)));

        // En appel : רמקול / השתק / מקלדת, puis נתק
        activeBox = new LinearLayout(this);
        activeBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        speaker = Keypad.button(this, getString(R.string.call_speaker), "#33FFFFFF", 16);
        speaker.setOnClickListener(v -> toggleSpeaker());
        mute = Keypad.button(this, getString(R.string.call_mute), "#33FFFFFF", 16);
        mute.setOnClickListener(v -> toggleMute());
        keys = Keypad.button(this, getString(R.string.call_keypad), "#33FFFFFF", 16);
        keys.setOnClickListener(v -> showKeypad(keypad.getVisibility() != View.VISIBLE));
        tools.addView(speaker, Keypad.cell(this));
        tools.addView(mute, Keypad.cell(this));
        tools.addView(keys, Keypad.cell(this));
        activeBox.addView(tools, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        Button end = Keypad.button(this, getString(R.string.call_end), "#D64545", 22);
        end.setOnClickListener(v -> hangUp());
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        el.topMargin = dp(4);
        activeBox.addView(end, el);
        root.addView(activeBox, matchWrap());

        setContentView(root);

        PowerManager pm = getSystemService(PowerManager.class);
        if (pm != null && pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
            proximity = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "gardien:call");
        }
        handleAction(getIntent());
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
        Calls.add(this);
        handler.post(tick);
        onCallsChanged();
    }

    @Override
    protected void onPause() {
        super.onPause();
        Calls.remove(this);
        handler.removeCallbacks(tick);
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
        name.setText(contact != null ? contact : (number.isEmpty() ? getString(R.string.call_unknown) : number));
        numberLine.setText(contact != null ? number : "");

        boolean ringing = st == Call.STATE_RINGING;
        boolean selecting = st == Call.STATE_SELECT_PHONE_ACCOUNT;
        ringingBox.setVisibility(ringing ? View.VISIBLE : View.GONE);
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
    }

    private void paint(Button b, boolean on) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(Color.parseColor(on ? "#E8EEFF" : "#33FFFFFF"));
        g.setCornerRadius(dp(16));
        b.setBackground(g);
        b.setTextColor(on ? Color.parseColor("#16233F") : Color.WHITE);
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
