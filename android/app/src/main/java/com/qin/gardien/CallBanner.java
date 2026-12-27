package com.qin.gardien;

import android.content.Context;
import android.telecom.Call;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Bandeau vert « חזרה לשיחה · חנה  2:14 » : tant qu'un appel est en cours, on revient à l'écran
 * d'appel d'un toucher (ou avec la touche verte), sans passer par le volet du haut.
 */
final class CallBanner extends LinearLayout {

    private final TextView who;
    private final TextView time;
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
        style(this, Ui.GREEN);
        who = text(this, R.drawable.ic_call);
        time = Ui.pill(c, "", 0x38000000, Ui.WHITE);
        time.setTextDirection(View.TEXT_DIRECTION_LTR);
        addView(time, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.tall(c, 22)));
        setFocusable(true);
        setClickable(true);
        setOnClickListener(v -> Calls.openCallScreen(getContext()));
        setVisibility(GONE);
    }

    /** Bandeau d'une seule ligne, sur toute la largeur : [icône] texte … [fin]. */
    static void style(LinearLayout v, int color) {
        Context c = v.getContext();
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setMinimumHeight(Ui.dp(c, 38 + 2 * Ui.RING));
        v.setBackground(Ui.solidBg(c, color, 11));
        v.setPadding(Ui.dp(c, 9 + Ui.RING), 0, Ui.dp(c, 9 + Ui.RING), 0);
    }

    static TextView text(LinearLayout v, int icon) {
        Context c = v.getContext();
        ImageView iv = new ImageView(c);
        iv.setImageResource(icon);
        iv.setColorFilter(Ui.WHITE);
        LayoutParams ip = new LayoutParams(Ui.dp(c, 17), Ui.dp(c, 17));
        ip.setMarginEnd(Ui.dp(c, 8));
        v.addView(iv, ip);
        TextView t = Ui.text(c, "", 13.5f, Ui.WHITE);
        t.setTypeface(Ui.medium());
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        v.addView(t, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return t;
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
        boolean counting = start > 0 && Calls.state(c) == Call.STATE_ACTIVE;
        if (counting) time.setText(Calls.duration((System.currentTimeMillis() - start) / 1000));
        time.setVisibility(counting ? VISIBLE : GONE);
        who.setText(getContext().getString(R.string.call_return, shownWho));
        if (getVisibility() != VISIBLE) setVisibility(VISIBLE);
    }
}
