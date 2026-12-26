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

    void show(Calls.Missed m) {
        if (m == null || m.count <= 0) {
            setVisibility(GONE);
            return;
        }
        who.setText(m.count == 1 ? getContext().getString(R.string.missed_one, m.who)
                : getContext().getString(R.string.missed_many, m.count));
        time.setText(m.when > 0 ? CallHistory.time(m.when) : "");
        setVisibility(VISIBLE);
    }
}
