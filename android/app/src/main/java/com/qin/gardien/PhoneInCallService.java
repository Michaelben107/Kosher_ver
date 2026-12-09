package com.qin.gardien;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.InCallService;

/**
 * Écran d'appel du téléphone (appli « Téléphone » par défaut) : Android nous donne chaque
 * appel ; on affiche notre grand écran d'appel et les touches envoient les tonalités directement.
 */
public class PhoneInCallService extends InCallService {

    static final String CHANNEL = "calls";
    static final int NOTIF_ID = 4242;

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
        NotificationChannel ch = new NotificationChannel(CHANNEL, getString(R.string.call_channel),
                NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null);               // la sonnerie est jouée par Android
        nm.createNotificationChannel(ch);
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
        showScreen();
        notifyCall();
        Calls.changed();
    }

    @Override
    public void onCallRemoved(Call call) {
        call.unregisterCallback(callback);
        Calls.calls.remove(call);
        if (Calls.calls.isEmpty()) {
            getSystemService(NotificationManager.class).cancel(NOTIF_ID);
        } else {
            notifyCall();
        }
        Calls.changed();
    }

    @Override
    public void onCallAudioStateChanged(CallAudioState audioState) {
        Calls.changed();
    }

    private void showScreen() {
        try {
            startActivity(new Intent(this, InCallActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        } catch (RuntimeException ignored) {
            // la notification plein écran prend le relais
        }
    }

    /** Notification d'appel : plein écran quand ça sonne, pour revenir à l'appel ensuite. */
    private void notifyCall() {
        Call c = Calls.primary();
        if (c == null) return;
        boolean ringing = Calls.state(c) == Call.STATE_RINGING;
        String number = Calls.number(c);
        String name = Calls.contactName(this, number);
        Intent open = new Intent(this, InCallActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_phone)
                .setContentTitle(name != null ? name : number)
                .setContentText(getString(ringing ? R.string.call_incoming : R.string.call_ongoing))
                .setCategory(Notification.CATEGORY_CALL)
                .setOngoing(true)
                .setContentIntent(pi);
        if (ringing) {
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
            getSystemService(NotificationManager.class).notify(NOTIF_ID, b.build());
        } catch (RuntimeException ignored) {
        }
    }
}
