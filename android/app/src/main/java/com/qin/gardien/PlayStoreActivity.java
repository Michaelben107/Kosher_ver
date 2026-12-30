package com.qin.gardien;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.Toast;

/**
 * Le Play Store pendant quelques minutes (dans הגדרות כשר, après le code), pour installer les vraies
 * applis ChatGPT et Claude, s'y connecter, et mettre à jour le composant qui affiche les sites.
 * Il se referme seul (RelockReceiver).
 */
public class PlayStoreActivity extends KeyActivity {

    static final String CHATGPT = "com.openai.chatgpt", CLAUDE = "com.anthropic.claude";

    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Policy.healIfExpired(this);
        build();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void build() {
        boolean open = Policy.playOpen(this);
        LinearLayout col = Ui.page(this, getString(R.string.play_title), null);
        int left = (int) ((Policy.playUntil(this) - System.currentTimeMillis()) / 60_000L) + 1;
        Ui.note(col, open ? getString(R.string.play_open_note, left)
                : getString(R.string.play_note, (int) (Policy.PLAY_MS / 60_000L)));
        Ui.Row first = app(col, R.drawable.ic_message, Ui.TEAL, "ChatGPT", CHATGPT);
        app(col, R.drawable.ic_spark, Ui.ORANGE, "Claude", CLAUDE);
        app(col, R.drawable.ic_download, Ui.BLUE, getString(R.string.play_webview), Policy.WEBVIEW);
        if (open) {
            Ui.row(col, R.drawable.ic_lock, Ui.RED, getString(R.string.play_close), null).onClick(v -> {
                Policy.lock(this);
                build();
            });
        }
        first.view.requestFocus();
    }

    private Ui.Row app(LinearLayout col, int icon, int color, String name, String pkg) {
        String version = null;
        try {
            version = getPackageManager().getPackageInfo(pkg, 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        return Ui.row(col, icon, color, name, version == null ? getString(R.string.play_missing)
                : getString(R.string.play_installed, version)).chevron().onClick(v -> open(pkg));
    }

    private void open(String pkg) {
        // Dans מתקדם si elle n'est pas déjà dans le menu ; elle reste permise après la fermeture.
        if (!Policy.WEBVIEW.equals(pkg) && !Policy.appVisible(this, pkg)) Policy.setAppDiscreet(this, pkg, true);
        Policy.openPlay(this);
        show(pkg, 3);
    }

    /** Le Play Store vient d'être remis : Android peut mettre un instant à le voir. */
    private void show(String pkg, int tries) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg))
                    .setPackage(Policy.PLAY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            if (tries > 0) {
                handler.postDelayed(() -> show(pkg, tries - 1), 700);
                return;
            }
            Toast.makeText(this, R.string.play_absent, Toast.LENGTH_LONG).show();
            build();
        }
    }
}
