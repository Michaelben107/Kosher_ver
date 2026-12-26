package com.qin.gardien;

import android.app.Activity;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Écran « Notifications » du menu.
 *
 * Remplace le volet du haut (bloqué sur le téléphone cachère) : on y lit les
 * notifications en cours (WhatsApp, SMS…) et on les ouvre d'un appui.
 * Les applis discrètes n'y apparaissent que sous leur forme neutre.
 */
public class NotificationsActivity extends KeyActivity {

    private LinearLayout list;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        list = Ui.page(this, getString(R.string.notifications), " ", null);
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
        list.removeViews(1, list.getChildCount() - 1);        // le titre reste
        PackageManager pm = getPackageManager();
        int shown = 0;
        for (StatusBarNotification sbn : NotifHider.current()) {
            Notification n = sbn.getNotification();
            if (n == null || !listable(n.flags, sbn.getPackageName())) continue;
            CharSequence t = n.extras == null ? null : n.extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence x = n.extras == null ? null : n.extras.getCharSequence(Notification.EXTRA_TEXT);
            Ui.Row row = row(pm, sbn.getPackageName(), Notification.CATEGORY_MISSED_CALL.equals(n.category), t, x,
                    n.contentIntent);
            if (shown++ == 0) row.view.requestFocus();
        }
        TextView count = (TextView) ((LinearLayout) list.getChildAt(0)).getChildAt(1);
        count.setText(shown == 0 ? "" : shown == 1 ? getString(R.string.notif_count_one)
                : getString(R.string.notif_count, shown));
        TextView end = Ui.text(this, getString(shown == 0 ? R.string.notif_empty : R.string.notif_no_more), 12, Ui.FAINT);
        end.setGravity(Gravity.CENTER);
        end.setPadding(0, Ui.dp(this, shown == 0 ? 60 : 12), 0, 0);
        list.addView(end);
    }

    private Ui.Row row(PackageManager pm, String pkg, boolean missed, CharSequence title, CharSequence text,
                       PendingIntent open) {
        android.graphics.drawable.Drawable icon = null;
        if (missed) {
            icon = Ui.solidIcon(this, R.drawable.ic_missed, Ui.RED);
        } else {
            try {
                icon = pm.getApplicationIcon(pkg);
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        Ui.Row row = Ui.row(list, icon, String.valueOf(title != null ? title : label(pm, pkg)), text).chevron();
        row.view.setMinimumHeight(Ui.dp(this, 56));
        row.title.setMaxLines(1);
        row.title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.summary.setMaxLines(2);
        row.summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.onClick(v -> {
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
}
