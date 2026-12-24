package com.qin.gardien;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.IBinder;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Enregistrement d'un appel (bouton « הקלטה » de l'écran d'appel, ou tous les appels si demandé).
 * Le fichier reste dans le téléphone (dossier privé de l'appli) ; on l'écoute depuis le journal
 * d'appels, sur la fiche de la personne. Plusieurs sources sont essayées : la ligne d'appel
 * (les deux voix) si le téléphone le permet, sinon le micro.
 */
public class CallRecorder extends Service {

    static final String ACTION_START = "com.qin.gardien.REC_START";
    static final String EXTRA_NUMBER = "number";
    static final String CHANNEL = "recording";
    static final int NOTIF_ID = 4343;

    private static volatile CallRecorder instance;
    private static volatile MediaRecorder recorder;
    private static volatile long startedAt;
    private static volatile File current;

    static boolean isRecording() {
        return recorder != null;
    }

    static long seconds() {
        return startedAt == 0 ? 0 : (System.currentTimeMillis() - startedAt) / 1000;
    }

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "recordings");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** « rec_1733750000000_501234567.m4a » : début de l'enregistrement + numéro (pur). */
    static String fileName(long start, String number) {
        return "rec_" + start + "_" + CallHistory.key(number).replaceAll("[^0-9]", "") + ".m4a";
    }

    /** Début d'un enregistrement d'après son nom, -1 si ce n'en est pas un (pur). */
    static long startOf(String name) {
        if (name == null || !name.startsWith("rec_") || !name.endsWith(".m4a")) return -1;
        String[] p = name.substring(4, name.length() - 4).split("_");
        try {
            return Long.parseLong(p[0]);
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /** Numéro (9 derniers chiffres) d'un enregistrement d'après son nom (pur). */
    static String keyOf(String name) {
        if (startOf(name) < 0) return "";
        String[] p = name.substring(4, name.length() - 4).split("_");
        return p.length > 1 ? p[1] : "";
    }

    /** Les enregistrements de ce numéro, du plus récent au plus ancien. */
    static List<File> list(Context c, String key) {
        File[] all = dir(c).listFiles();
        List<File> out = new ArrayList<>();
        if (all == null) return out;
        for (File f : all) {
            if (startOf(f.getName()) > 0 && (key == null || key.equals(keyOf(f.getName())))) out.add(f);
        }
        out.sort((a, b) -> Long.compare(startOf(b.getName()), startOf(a.getName())));
        return out;
    }

    /**
     * Quel appel a été enregistré ? Le dernier appel commencé avant l'enregistrement (pur).
     * dates : débuts des appels du même numéro, du plus récent au plus ancien. → index, ou -1.
     */
    static int callFor(long recStart, long[] dates) {
        for (int i = 0; i < dates.length; i++) {
            if (dates[i] <= recStart + 3000) return i;
        }
        return -1;
    }

    static void start(Context c, String number) {
        if (isRecording()) return;
        Intent i = new Intent(c, CallRecorder.class).setAction(ACTION_START).putExtra(EXTRA_NUMBER, number);
        try {
            c.startForegroundService(i);
        } catch (RuntimeException e) {
            Calls.diag("enregistrement : service refusé " + e.getClass().getSimpleName());
            Toast.makeText(c, R.string.rec_failed, Toast.LENGTH_LONG).show();
        }
    }

    /** Fin de l'appel ou bouton : on arrête et on garde le fichier. */
    static void stop(Context c) {
        CallRecorder s = instance;
        if (s != null) s.finish(true);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
    }

    @Override
    public void onDestroy() {
        if (recorder != null) finish(false);
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(NOTIF_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTIF_ID, notification());
            }
        } catch (RuntimeException e) {
            Calls.diag("enregistrement : premier plan refusé " + e.getClass().getSimpleName());
        }
        String number = intent == null ? "" : intent.getStringExtra(EXTRA_NUMBER);
        if (recorder == null && !begin(number == null ? "" : number)) {
            Toast.makeText(this, R.string.rec_failed, Toast.LENGTH_LONG).show();
            stopForeground(true);
            stopSelf();
        } else {
            Toast.makeText(this, R.string.rec_started, Toast.LENGTH_SHORT).show();
        }
        Calls.changed();
        return START_NOT_STICKY;
    }

    /** Ordre d'essai : ligne d'appel (deux voix), reconnaissance vocale, micro, communication. */
    static final List<Integer> SOURCES = Arrays.asList(
            MediaRecorder.AudioSource.VOICE_CALL,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION);

    private boolean begin(String number) {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Policy.grantPhonePermissions(this);
        }
        long now = System.currentTimeMillis();
        File f = new File(dir(this), fileName(now, number));
        for (int source : SOURCES) {
            MediaRecorder r = new MediaRecorder();
            try {
                r.setAudioSource(source);
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                r.setAudioChannels(1);
                r.setAudioSamplingRate(44100);
                r.setAudioEncodingBitRate(96000);
                r.setOutputFile(f.getPath());
                r.prepare();
                r.start();
                recorder = r;
                current = f;
                startedAt = now;
                Calls.diag("enregistrement : source " + source);
                return true;
            } catch (Exception e) {
                Calls.diag("enregistrement : source " + source + " refusée");
                try {
                    r.release();
                } catch (RuntimeException ignored) {
                }
                f.delete();
            }
        }
        return false;
    }

    private void finish(boolean announce) {
        MediaRecorder r = recorder;
        File f = current;
        recorder = null;
        current = null;
        startedAt = 0;
        boolean kept = false;
        if (r != null) {
            try {
                r.stop();
                kept = true;
            } catch (RuntimeException e) {
                // rien d'enregistré
            }
            try {
                r.release();
            } catch (RuntimeException ignored) {
            }
        }
        if (f != null && (!kept || f.length() < 1024)) {
            f.delete();
            kept = false;
        }
        if (announce && kept) Toast.makeText(this, R.string.rec_saved, Toast.LENGTH_SHORT).show();
        stopForeground(true);
        stopSelf();
        Calls.changed();
    }

    private Notification notification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL, getString(R.string.rec_channel),
                NotificationManager.IMPORTANCE_LOW);
        ch.setSound(null, null);
        nm.createNotificationChannel(ch);
        PendingIntent open = PendingIntent.getActivity(this, 7,
                new Intent(this, InCallActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_record)
                .setContentTitle(getString(R.string.rec_started))
                .setOngoing(true)
                .setUsesChronometer(true)
                .setGroup(NotifHider.group("enregistrement", 0))
                .setContentIntent(open)
                .build();
    }
}
