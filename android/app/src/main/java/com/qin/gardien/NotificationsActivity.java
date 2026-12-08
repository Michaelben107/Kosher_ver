package com.qin.gardien;

import android.app.Activity;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Écran « Notifications » du menu.
 *
 * Remplace le volet du haut (bloqué sur le téléphone cachère) : on y lit les
 * notifications en cours (WhatsApp, SMS…) et on les ouvre d'un appui.
 * Les applis discrètes n'y apparaissent que sous leur forme neutre.
 */
public class NotificationsActivity extends Activity {

    private LinearLayout list;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#23408E"), Color.parseColor("#16233F")}));
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(40), dp(16), dp(16));
        scroll.addView(root);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(14));
        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextColor(Color.WHITE);
        close.setTextSize(22);
        close.setPadding(dp(6), dp(6), dp(16), dp(6));
        close.setOnClickListener(v -> finish());
        header.addView(close);
        TextView title = new TextView(this);
        title.setText(R.string.notifications);
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        header.addView(title);
        root.addView(header);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    /** Une notification est listée si elle a un paquet et n'est ni permanente ni un résumé de groupe (pur, testable). */
    static boolean listable(int flags, String pkg) {
        return pkg != null
                && (flags & Notification.FLAG_ONGOING_EVENT) == 0
                && (flags & Notification.FLAG_GROUP_SUMMARY) == 0;
    }

    private void refresh() {
        list.removeAllViews();
        PackageManager pm = getPackageManager();
        int shown = 0;
        for (StatusBarNotification sbn : NotifHider.current()) {
            Notification n = sbn.getNotification();
            if (n == null || !listable(n.flags, sbn.getPackageName())) continue;
            CharSequence t = n.extras == null ? null : n.extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence x = n.extras == null ? null : n.extras.getCharSequence(Notification.EXTRA_TEXT);
            list.addView(row(pm, sbn.getPackageName(), t, x, n.contentIntent));
            shown++;
        }
        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText(R.string.notif_empty);
            empty.setTextColor(Color.parseColor("#B9C4E0"));
            empty.setTextSize(16);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(60), 0, 0);
            list.addView(empty);
        }
    }

    private LinearLayout row(PackageManager pm, String pkg, CharSequence title, CharSequence text,
                             PendingIntent open) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable card = new GradientDrawable();
        card.setColor(Color.parseColor("#26FFFFFF"));
        card.setCornerRadius(dp(14));
        row.setBackground(card);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        row.setLayoutParams(lp);

        ImageView icon = new ImageView(this);
        try {
            icon.setImageDrawable(pm.getApplicationIcon(pkg));
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        row.addView(icon, new LinearLayout.LayoutParams(dp(36), dp(36)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, 0, 0);
        TextView t = new TextView(this);
        t.setText(title != null ? title : label(pm, pkg));
        t.setTextColor(Color.WHITE);
        t.setTextSize(16);
        t.setMaxLines(1);
        texts.addView(t);
        if (text != null) {
            TextView x = new TextView(this);
            x.setText(text);
            x.setTextColor(Color.parseColor("#C8D2EA"));
            x.setTextSize(14);
            x.setMaxLines(2);
            texts.addView(x);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnClickListener(v -> {
            try {
                if (open != null) {
                    open.send();
                } else {
                    Intent i = pm.getLaunchIntentForPackage(pkg);
                    if (i != null) startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                }
            } catch (Exception ignored) {
            }
            finish();
        });
        return row;
    }

    private static CharSequence label(PackageManager pm, String pkg) {
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
