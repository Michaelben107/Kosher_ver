package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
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
public class InCallActivity extends KeyActivity implements Calls.Listener {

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
    private android.widget.Button answerButton;
    private android.widget.Button end;
    private LinearLayout tools;
    private LinearLayout compact;
    private TextView compactAvatar;
    private TextView compactName;
    private TextView compactTime;
    private View keypadSpace;
    private int shownPhase;
    private android.animation.ObjectAnimator pulse;
    private PowerManager.WakeLock proximity;
    private final StringBuilder sent = new StringBuilder();

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refreshStatus();
            handler.postDelayed(this, 1000);
        }
    };

    /** Page pleine, déjà écrite en grand : au-delà, les boutons du bas sortiraient de l'écran. */
    @Override
    protected float maxTextScale() {
        return Ui.TEXT_SCALES[1];
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setShowWhenLocked(true);
        setTurnScreenOn(true);

        LinearLayout root = Ui.column(this);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(8), dp(8), dp(8), dp(5));

        // Clavier ouvert : une seule petite ligne en haut, « חנה … 1:36 »
        compact = new LinearLayout(this);
        compact.setGravity(Gravity.CENTER_VERTICAL);
        compact.setPadding(dp(3), 0, dp(3), 0);
        compact.setVisibility(View.GONE);
        compactAvatar = Ui.avatar(this, "", 24);
        compact.addView(compactAvatar);
        compactName = Ui.text(this, "", 19, Ui.TEXT);
        compactName.setTypeface(Ui.medium());
        compactName.setSingleLine(true);
        compactName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        compactName.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nl.setMarginStart(dp(6));
        compact.addView(compactName, nl);
        compactTime = Ui.text(this, "", 16, Ui.GREEN_TEXT);
        compactTime.setTypeface(Ui.medium());
        compactTime.setTextDirection(View.TEXT_DIRECTION_LTR);
        compact.addView(compactTime);
        root.addView(compact, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32)));

        status = text(14, Ui.SUB);
        status.setTypeface(Ui.medium());
        status.setPadding(dp(10), dp(2), dp(10), dp(2));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(status, sl);
        avatar = Ui.avatar(this, "", 56);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(dp(56), dp(56));
        al.topMargin = dp(6);
        root.addView(avatar, al);
        name = text(31, Ui.TEXT);
        name.setTypeface(Ui.medium());
        name.setPadding(0, dp(3), 0, 0);
        name.setIncludeFontPadding(false);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        root.addView(name, matchWrap());
        numberLine = text(25, Ui.TEXT);
        numberLine.setTypeface(Ui.medium());
        numberLine.setSingleLine(true);
        numberLine.setIncludeFontPadding(false);
        numberLine.setPadding(0, dp(4), 0, 0);
        numberLine.setTextDirection(View.TEXT_DIRECTION_LTR);
        root.addView(numberLine);
        // « 3 שיחות היום · אחרונה לפני 3 שעות »
        lastLine = Ui.pill(this, "", Ui.container(Ui.ACCENT), Ui.ACCENT);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ll.topMargin = dp(6);
        root.addView(lastLine, ll);
        typed = text(28, Ui.TEXT);
        typed.setVisibility(View.GONE);            // seulement quand on tape des chiffres
        typed.setTextDirection(View.TEXT_DIRECTION_LTR);
        typed.setSingleLine(true);
        root.addView(typed);

        spacer = new View(this);
        root.addView(spacer, new LinearLayout.LayoutParams(0, 0, 1f));

        // Choix de la carte SIM (deux cartes, pas de carte par défaut)
        simBox = new LinearLayout(this);
        simBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(simBox, matchWrap());

        // Clavier pendant l'appel (hauteur fixe : « נתק » reste toujours visible)
        keypad = Keypad.buildHold(this, ch -> Calls.startDtmf(ch), Calls::stopDtmf);
        keypad.setVisibility(View.GONE);
        root.addView(keypad);
        keypadSpace = new View(this);
        keypadSpace.setVisibility(View.GONE);
        root.addView(keypadSpace, new LinearLayout.LayoutParams(0, 0, 1f));

        // Ça sonne : ענה à gauche (comme la touche verte), דחה à droite (comme la touche rouge)
        ringingBox = new LinearLayout(this);
        ringingBox.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        answerButton = Ui.button(this, getString(R.string.call_answer), Ui.GREEN);
        answerButton.setOnClickListener(v -> answer());
        android.widget.Button reject = Ui.button(this, getString(R.string.call_reject), Ui.RED);
        reject.setOnClickListener(v -> hangUp());
        ringingBox.addView(ringColumn(answerButton, R.drawable.ic_call, R.string.key_green),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ringingBox.addView(ringColumn(reject, R.drawable.ic_call_end, R.string.key_red),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(ringingBox, matchWrap());

        // En appel : רמקול / השתק / מקלדת / הקלטה (ronds), puis le grand bouton rouge « נתק »
        activeBox = new LinearLayout(this);
        activeBox.setOrientation(LinearLayout.VERTICAL);
        tools = new LinearLayout(this);
        speaker = tool(R.drawable.ic_speaker, R.string.call_speaker);
        speaker.setOnClickListener(v -> toggleSpeaker());
        mute = tool(R.drawable.ic_mic_off, R.string.call_mute);
        mute.setOnClickListener(v -> toggleMute());
        keys = tool(R.drawable.ic_dialpad, R.string.call_keypad);
        keys.setOnClickListener(v -> showKeypad(keypad.getVisibility() != View.VISIBLE));
        record = tool(R.drawable.ic_record, R.string.call_record);
        record.setOnClickListener(v -> toggleRecord());
        recordLabel = label(record);
        activeBox.addView(tools, matchWrap());
        end = Ui.button(this, getString(R.string.call_end), Ui.RED);
        end.setTextSize(19);
        Ui.iconText(end, R.drawable.ic_call_end, Ui.WHITE, 28);
        end.setOnClickListener(v -> hangUp());
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(48 + 2 * Ui.RING));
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

    /** ענה / דחה : grande pilule, et dessous la touche du téléphone qui fait pareil. */
    private LinearLayout ringColumn(android.widget.Button b, int icon, int hint) {
        b.setTextSize(19);
        Ui.iconText(b, icon, Ui.WHITE, 28);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(56 + 2 * Ui.RING));
        bl.setMargins(dp(2), 0, dp(2), 0);
        c.addView(b, bl);
        TextView t = text(12, Ui.SUB);
        t.setText(hint);
        t.setPadding(0, dp(2), 0, 0);
        c.addView(t, matchWrap());
        return c;
    }

    /** Bouton rond d'appel avec son nom dessous. */
    private ImageButton tool(int icon, int label) {
        ImageButton b = new ImageButton(this);
        b.setImageResource(icon);
        b.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        b.setContentDescription(getString(label));
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.addView(b);
        TextView t = text(14, Ui.SUB);
        t.setText(label);
        t.setTypeface(Ui.medium());
        t.setSingleLine(true);
        c.addView(t);
        b.setOnFocusChangeListener((v, has) -> paintLabel(t, b));
        tools.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        toolSize(b, 58);
        return b;
    }

    private static TextView label(ImageButton b) {
        return (TextView) ((LinearLayout) b.getParent()).getChildAt(1);
    }

    private void paintLabel(TextView t, ImageButton b) {
        boolean rec = t == recordLabel && CallRecorder.isRecording();
        t.setTextColor(b.isFocused() ? Ui.ACCENT : rec ? Ui.RED_TEXT : Ui.SUB);
    }

    private void toolSize(ImageButton b, int sizeDp) {
        int p = dp(Ui.RING) + dp(sizeDp) * 9 / 40;
        b.setPadding(p, p, p, p);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp + 2 * Ui.RING), dp(sizeDp + 2 * Ui.RING)));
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
        name.setText(contact != null ? shownName : Ui.phone(shownName));
        // Le nom (ou le numéro inconnu) aussi grand que la largeur le permet.
        int width = getResources().getDisplayMetrics().widthPixels - dp(2 * 8);
        if (name.length() > 16) name.setTextSize(23);
        else Ui.fit(name, name.length() > 12 ? 27 : 31, width);
        compactName.setText(name.getText());
        numberLine.setText(contact != null ? Ui.phone(number) : "");
        Ui.fit(numberLine, numberLine.length() > 14 ? 20 : 25, width);
        numberLine.setVisibility(contact == null || keypad.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        if (!number.equals(lastLineFor)) {
            lastLineFor = number;
            lastLine.setText("");
            showLastLine();
            final String n = number;
            new Thread(() -> {
                String line = CallHistory.lastCallLine(getApplicationContext(), n);
                runOnUiThread(() -> { 
                    if (!n.equals(lastLineFor)) return;
                    lastLine.setText(line);
                    showLastLine();
                });
            }, "last-call").start();
        }
        // « להקליט כל שיחה » : l'enregistrement démarre dès que l'appel est en cours.
        if (st == Call.STATE_ACTIVE && autoRecorded != c && Policy.pref(this, "auto_record", false)
                && !CallRecorder.isRecording()) {
            autoRecorded = c;
            startRecording();
        }
        if (contact != null) {
            Ui.setAvatar(avatar, contact);
            Ui.setAvatar(compactAvatar, contact);
        } else {
            Ui.setUnknownAvatar(this, avatar);
            Ui.setUnknownAvatar(this, compactAvatar);
        }

        boolean ringing = st == Call.STATE_RINGING;
        boolean selecting = st == Call.STATE_SELECT_PHONE_ACCOUNT;
        ringingBox.setVisibility(ringing ? View.VISIBLE : View.GONE);
        if (ringing && (pulse == null || !pulse.isRunning())) {
            // Le bouton vert « respire » doucement tant que ça sonne.
            pulse = android.animation.ObjectAnimator.ofPropertyValuesHolder(answerButton,
                    android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.03f),
                    android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.03f));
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
        // Ce que fait OK au départ : répondre quand ça sonne, raccrocher pendant que ça compose, puis רמקול.
        int phase = ringing ? 1 : selecting ? 2 : st == Call.STATE_DIALING || st == Call.STATE_CONNECTING ? 3 : 4;
        if (phase != shownPhase) {
            shownPhase = phase;
            View first = phase == 1 ? answerButton : phase == 2 ? simBox.getChildAt(0) : phase == 3 ? end : speaker;
            if (first != null) first.requestFocus();
        }
    }

    private void showLastLine() {
        lastLine.setVisibility(lastLine.length() == 0 || keypad.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onDigit(char c) {
        sent.append(c);
        typed.setVisibility(View.VISIBLE);
        String t = sent.toString();
        typed.setText(t.length() > 14 ? "…" + t.substring(t.length() - 14) : t);
    }

    private void refreshStatus() {
        Call c = Calls.primary();
        if (c == null) return;
        int icon = 0;
        boolean talking = false;
        switch (Calls.state(c)) {
            case Call.STATE_RINGING:
                status.setText(R.string.call_incoming);
                icon = R.drawable.ic_call_in;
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
                talking = start > 0;
        }
        compactTime.setText(status.getText());
        // Pastille verte avec le temps pendant la conversation ; discrète le reste du temps.
        status.setTextColor(talking ? Ui.GREEN_TEXT : Ui.SUB);
        status.setTextDirection(talking ? View.TEXT_DIRECTION_LTR : View.TEXT_DIRECTION_LOCALE);
        status.setBackground(icon != 0 || status.length() == 0 ? null
                : Ui.shape(this, talking ? Ui.container(Ui.GREEN) : Ui.SURFACE, 999));
        if (talking) status.setText("●  " + status.getText());
        if (icon != 0) Ui.iconText(status, icon, Ui.GREEN_TEXT, 15);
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
            Button b = Ui.addButton(simBox, label, Ui.BLUE);
            Ui.iconText(b, R.drawable.ic_sim, Ui.WHITE, 17);
            b.setOnClickListener(v -> c.phoneAccountSelected(h, false));
        }
        Button cancel = Ui.addButton(simBox, getString(R.string.pin_cancel), Ui.SURFACE_HI);
        cancel.setOnClickListener(v -> c.disconnect());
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
        if (Calls.primary() == null) finish();
        else Calls.hangUp();
    }

    /** Clavier ouvert : il prend la place libre, le bouton « נתק » reste toujours visible. */
    private void showKeypad(boolean show) {
        keypad.setVisibility(show ? View.VISIBLE : View.GONE);
        keypadSpace.setVisibility(show ? View.VISIBLE : View.GONE);
        spacer.setVisibility(show ? View.GONE : View.VISIBLE);
        compact.setVisibility(show ? View.VISIBLE : View.GONE);
        status.setVisibility(show ? View.GONE : View.VISIBLE);
        name.setVisibility(show ? View.GONE : View.VISIBLE);
        for (ImageButton b : new ImageButton[]{speaker, mute, keys, record}) toolSize(b, show ? 46 : 58);
        numberLine.setVisibility(show || numberLine.length() == 0 ? View.GONE : View.VISIBLE);
        showLastLine();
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
        record.setBackground(Ui.solidBg(this, rec ? Ui.RED : Ui.day ? Ui.PRESSED : Ui.SURFACE_HI, 999));
        record.setColorFilter(rec ? Ui.WHITE : Ui.TEXT);
        recordLabel.setText(rec ? "● " + Calls.duration(CallRecorder.seconds()) : getString(R.string.call_record));
        paintLabel(recordLabel, record);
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
        b.setBackground(Ui.solidBg(this, on ? Ui.TEXT : Ui.day ? Ui.PRESSED : Ui.SURFACE_HI, 999));
        b.setColorFilter(on ? Ui.BG : Ui.TEXT);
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
            if (event.getRepeatCount() == 0) hangUp();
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

    private TextView text(int sp, int color) {
        TextView t = Ui.text(this, "", sp, color);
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
