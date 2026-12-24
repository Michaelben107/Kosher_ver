package com.qin.gardien;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.InCallService;

/**
 * Écran d'appel du téléphone (appli « Téléphone » par défaut) : Android nous donne chaque
 * appel ; on affiche notre grand écran d'appel et les touches envoient les tonalités directement.
 * Quand notre écran est affiché, la notification reste discrète (pas de bandeau par-dessus) ;
 * le bandeau / plein écran ne sert que si l'écran d'appel n'a pas pu s'ouvrir.
 */
public class PhoneInCallService extends InCallService {

    static final String CHANNEL_ALERT = "call_alert";
    static final String CHANNEL_QUIET = "call_quiet";
    static final int NOTIF_ID = 4242;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean postedLoud;

    private final Call.Callback callback = new Call.Callback() {
        @Override
        public void onStateChanged(Call call, int state) {
            Calls.diag("appel : état " + state);
            notifyCall();
            Calls.changed();
        }

        @Override
        public void onDetailsChanged(Call call, Call.Details details) {
            Calls.changed();
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        Calls.service = this;
        NotificationManager nm = getSystemService(NotificationManager.class);
        try {
            nm.deleteNotificationChannel("calls");        // ancien canal (bandeau à chaque appel)
        } catch (RuntimeException ignored) {
        }
        NotificationChannel alert = new NotificationChannel(CHANNEL_ALERT, getString(R.string.call_channel),
                NotificationManager.IMPORTANCE_HIGH);
        alert.setSound(null, null);               // la sonnerie est jouée par Android
        nm.createNotificationChannel(alert);
        NotificationChannel quiet = new NotificationChannel(CHANNEL_QUIET, getString(R.string.call_channel_quiet),
                NotificationManager.IMPORTANCE_LOW);
        quiet.setSound(null, null);
        nm.createNotificationChannel(quiet);
    }

    @Override
    public void onDestroy() {
        if (Calls.service == this) Calls.service = null;
        super.onDestroy();
    }

    @Override
    public void onCallAdded(Call call) {
        Calls.diag("appel ajouté (état " + Calls.state(call) + ")");
        Calls.calls.add(call);
        call.registerCallback(callback);
        boolean shown = showScreen();
        // Ça sonne : on laisse à notre écran le temps de s'ouvrir avant de décider du bandeau.
        if (shown && Calls.state(call) == Call.STATE_RINGING) handler.postDelayed(this::notifyCall, 1500);
        else notifyCall();
        Calls.changed();
    }

    @Override
    public void onCallRemoved(Call call) {
        call.unregisterCallback(callback);
        Calls.calls.remove(call);
        if (Calls.calls.isEmpty()) {
            CallRecorder.stop(this);
            getSystemService(NotificationManager.class).cancel(NOTIF_ID);
            postedLoud = false;
        } else {
            notifyCall();
        }
        Calls.changed();
    }

    @Override
    public void onCallAudioStateChanged(CallAudioState audioState) {
        Calls.changed();
    }

    private boolean showScreen() {
        try {
            startActivity(new Intent(this, InCallActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            return true;
        } catch (RuntimeException e) {
            return false;            // la notification plein écran prend le relais
        }
    }

    /** Notification d'appel : discrète si notre écran est là ; sinon plein écran quand ça sonne. */
    void notifyCall() {
        Call c = Calls.primary();
        if (c == null) return;
        boolean ringing = Calls.state(c) == Call.STATE_RINGING;
        boolean loud = ringing && !Calls.screenShown;
        String number = Calls.number(c);
        String name = Calls.contactName(this, number);
        Intent open = new Intent(this, InCallActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(this, loud ? CHANNEL_ALERT : CHANNEL_QUIET)
                .setSmallIcon(R.drawable.ic_phone)
                .setContentTitle(name != null ? name : number)
                .setContentText(getString(ringing ? R.string.call_incoming : R.string.call_ongoing))
                .setCategory(Notification.CATEGORY_CALL)
                .setOngoing(true)
                .setShowWhen(false)
                .setGroup(NotifHider.group("appel", 0))
                .setContentIntent(pi);
        if (loud) {
            b.setFullScreenIntent(pi, true);
            PendingIntent answer = PendingIntent.getActivity(this, 2,
                    new Intent(open).putExtra(InCallActivity.EXTRA_DO, InCallActivity.DO_ANSWER),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            PendingIntent reject = PendingIntent.getActivity(this, 3,
                    new Intent(open).putExtra(InCallActivity.EXTRA_DO, InCallActivity.DO_REJECT),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            b.addAction(new Notification.Action.Builder(null, getString(R.string.call_answer), answer).build());
            b.addAction(new Notification.Action.Builder(null, getString(R.string.call_reject), reject).build());
        }
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (postedLoud && !loud) nm.cancel(NOTIF_ID);      // fait disparaître le bandeau du haut
            nm.notify(NOTIF_ID, b.build());
            postedLoud = loud;
        } catch (RuntimeException ignored) {
        }
    }
}
