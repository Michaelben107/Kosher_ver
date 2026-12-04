package com.qin.gardien;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInstaller;
import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.io.OutputStream;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Installe une appli en silence, sans demander « sources inconnues » à
 * l'utilisateur (possible parce que le Gardien est propriétaire de l'appareil).
 *
 * On télécharge l'APK depuis la source officielle (URL du catalogue), on écrit
 * les octets dans une session PackageInstaller et on valide.
 */
final class Installer {

    private static final String ACTION = "com.qin.gardien.INSTALL_RESULT";

    interface Callback {
        void onResult(String pkg, boolean ok, String message);
    }

    private final Context c;
    private final Handler main = new Handler(Looper.getMainLooper());

    Installer(Context c) {
        this.c = c.getApplicationContext();
    }

    /** Télécharge et installe en arrière-plan ; le résultat revient sur le thread principal. */
    void install(Catalog.Entry app, Callback cb) {
        new Thread(() -> {
            try {
                byte[] apk = Catalog.download(app.url);
                String msg = installBytes(app.pkg, apk);
                reply(cb, app.pkg, msg == null, msg == null ? "ok" : msg);
            } catch (Exception e) {
                reply(cb, app.pkg, false, String.valueOf(e.getMessage()));
            }
        }, "install-" + app.pkg).start();
    }

    /** Retourne null si l'installation a réussi, sinon le message d'erreur. */
    private String installBytes(String pkg, byte[] apk) throws IOException, InterruptedException {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(pkg);
        int sessionId = pi.createSession(params);
        PackageInstaller.Session session = pi.openSession(sessionId);

        final BlockingQueue<String> result = new ArrayBlockingQueue<>(1);
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS,
                        PackageInstaller.STATUS_FAILURE);
                String out;
                if (status == PackageInstaller.STATUS_SUCCESS) {
                    out = "OK";
                } else {
                    String m = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                    out = "ERR:" + status + (m != null ? " " + m : "");
                }
                result.offer(out);
            }
        };
        c.registerReceiver(receiver, new IntentFilter(ACTION + sessionId),
                Context.RECEIVER_NOT_EXPORTED);
        try {
            try (OutputStream out = session.openWrite(pkg, 0, apk.length)) {
                out.write(apk);
                session.fsync(out);
            }
            PendingIntent pending = PendingIntent.getBroadcast(c, sessionId,
                    new Intent(ACTION + sessionId).setPackage(c.getPackageName()),
                    PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            session.commit(pending.getIntentSender());

            String r = result.poll(120, TimeUnit.SECONDS);
            if (r == null) return "délai dépassé";
            return r.startsWith("OK") ? null : r;
        } catch (RuntimeException e) {
            session.abandon();
            return String.valueOf(e.getMessage());
        } finally {
            try {
                c.unregisterReceiver(receiver);
            } catch (RuntimeException ignored) {
            }
            session.close();
        }
    }

    private void reply(Callback cb, String pkg, boolean ok, String msg) {
        main.post(() -> cb.onResult(pkg, ok, msg));
    }
}
