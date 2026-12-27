package com.qin.gardien;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Bandeau rouge d'une ligne : « שיחה שלא נענתה · אבא   23:34 ». OK ou toucher = journal d'appels. */
final class MissedBanner extends LinearLayout {

    private final TextView who;
    private final TextView time;

    MissedBanner(Context c) {
        super(c);
        CallBanner.style(this, Ui.RED);
        who = CallBanner.text(this, R.drawable.ic_missed);
        time = Ui.text(c, "", 12, Ui.WHITE);
        time.setTextDirection(View.TEXT_DIRECTION_LTR);
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(Ui.dp(c, 8));
        addView(time, lp);
        setFocusable(true);
        setClickable(true);
        setOnClickListener(v -> getContext().startActivity(new Intent(getContext(), CallLogActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        setVisibility(GONE);
    }

    private boolean big;

    /** Accueil : en grand, pour le voir tout de suite, avec le nom seul sur sa ligne. */
    void big() {
        Context c = getContext();
        big = true;
        who.setSingleLine(false);
        who.setMaxLines(2);
        time.setTextSize(16);
        int icon = Ui.dp(c, 28);
        getChildAt(0).getLayoutParams().width = icon;
        getChildAt(0).getLayoutParams().height = icon;
        setMinimumHeight(Ui.dp(c, 60 + 2 * Ui.RING));
        setPadding(getPaddingLeft(), Ui.dp(c, 4 + Ui.RING), getPaddingRight(), Ui.dp(c, 4 + Ui.RING));
    }

    void show(Calls.Missed m) {
        if (m == null || m.count <= 0) {
            setVisibility(GONE);
            return;
        }
        who.setText(m.count == 1 ? getContext().getString(R.string.missed_one, m.who)
                : getContext().getString(R.string.missed_many, m.count));
        time.setText(m.when > 0 ? CallHistory.time(m.when) : "");
        if (big) twoLines();
        setVisibility(VISIBLE);
    }

    /** « שיחה שלא נענתה », aussi grand que la largeur le permet, puis le nom dessous. */
    private void twoLines() {
        String[] lines = who.getText().toString().split(" · ", 2);
        int room = getResources().getDisplayMetrics().widthPixels - Ui.dp(getContext(), 2 * 8 + 28 + 2 * 8)
                - getPaddingLeft() - getPaddingRight() - (int) Math.ceil(time.getPaint().measureText(time.getText().toString()));
        who.setText(lines[0]);
        Ui.fit(who, 20, room);
        who.setText(android.text.TextUtils.join("\n", lines));
    }
}
