package com.qin.gardien;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.telecom.Call;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

/**
 * Bandeau vert « חזרה לשיחה · חנה  2:14 » : tant qu'un appel est en cours, on revient à l'écran
 * d'appel d'un toucher (ou avec la touche verte), sans passer par le volet du haut.
 */
final class CallBanner extends TextView {

    private String shownNumber;
    private String shownWho;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            if (isAttachedToWindow()) postDelayed(this, 1000);
        }
    };

    CallBanner(Context c) {
        super(c);
        setTextColor(Color.WHITE);
        setTextSize(18);
        setGravity(Gravity.CENTER);
        setSingleLine(true);
        setEllipsize(android.text.TextUtils.TruncateAt.END);
        setCompoundDrawablePadding(Ui.dp(c, 10));
        Drawable ic = c.getDrawable(R.drawable.ic_call).mutate();
        ic.setTint(Color.WHITE);
        ic.setBounds(0, 0, Ui.dp(c, 24), Ui.dp(c, 24));
        setCompoundDrawablesRelative(ic, null, null, null);
        setBackground(Ui.stateBg(c, 0xF22E9E62, 999));
        setPadding(Ui.dp(c, 18), Ui.dp(c, 11), Ui.dp(c, 18), Ui.dp(c, 11));
        setFocusable(true);
        setClickable(true);
        setOnClickListener(v -> Calls.openCallScreen(getContext()));
        setVisibility(GONE);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        post(tick);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    void refresh() {
        Call c = Calls.ongoing();
        if (c == null) {
            if (isSelected()) setSelected(false);
            if (getVisibility() != GONE) setVisibility(GONE);
            return;
        }
        String number = Calls.number(c);
        if (!number.equals(shownNumber)) {
            shownNumber = number;
            String name = Calls.contactName(getContext(), number);
            shownWho = name != null ? name : (number.isEmpty() ? getContext().getString(R.string.call_unknown) : number);
        }
        long start = c.getDetails() == null ? 0 : c.getDetails().getConnectTimeMillis();
        String time = start > 0 && Calls.state(c) == Call.STATE_ACTIVE
                ? "  " + Calls.duration((System.currentTimeMillis() - start) / 1000) : "";
        setText(getContext().getString(R.string.call_return, shownWho) + time);
        if (getVisibility() != VISIBLE) setVisibility(VISIBLE);
    }
}
