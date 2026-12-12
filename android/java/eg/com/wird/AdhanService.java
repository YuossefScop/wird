package eg.com.wird;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.IBinder;

public class AdhanService extends Service {

    public static final String ACTION_START = "eg.com.wird.ADHAN_START";
    public static final String ACTION_STOP = "eg.com.wird.ADHAN_STOP";
    public static final String CHANNEL_ID = "wird_adhan";
    private static final int NOTIF_ID = 4102;

    private MediaPlayer player;

    public static boolean enabled(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(AlarmScheduler.PREFS, Context.MODE_PRIVATE);
        return sp.getBoolean("adhan_on", true);
    }

    private static final String[] VOICES = {
            "azan-refat", "azan-tobar", "azan-alimahmoud", "azan-ramadan"
    };

    public static String file(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(AlarmScheduler.PREFS, Context.MODE_PRIVATE);
        String r = sp.getString("adhan_reciter", "azan-refat");
        boolean ok = false;
        for (String v : VOICES) if (v.equals(r)) ok = true;
        if (!ok) r = "azan-refat";
        return r + ".mp3";
    }

    public static void start(Context ctx, String prayer) {
        Intent i = new Intent(ctx, AdhanService.class);
        i.setAction(ACTION_START);
        i.putExtra("prayer", prayer);
        try {
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
            else ctx.startService(i);
        } catch (Exception e) {
            // ignore: the reminder notification is still shown
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopPlayback();
            return START_NOT_STICKY;
        }
        String prayer = intent == null ? "" : intent.getStringExtra("prayer");
        startInForeground(prayer);
        play();
        return START_NOT_STICKY;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "الأذان",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setSound(null, null);
            ch.enableVibration(false);
            nm.createNotificationChannel(ch);
        }
    }

    private void startInForeground(String prayer) {
        createChannel();
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 11, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, AdhanService.class).setAction(ACTION_STOP);
        PendingIntent spi = PendingIntent.getService(this, 12, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(this, CHANNEL_ID);
        else b = new Notification.Builder(this);
        String title = prayer == null || prayer.isEmpty() ? "الأذان" : "أذان " + MainActivity.prayerName(prayer);
        b.setContentTitle(title)
         .setContentText("اضغط لإيقاف الأذان")
         .setSmallIcon(R.drawable.ic_stat)
         .setContentIntent(pi)
         .addAction(new Notification.Action.Builder(null, "إيقاف", spi).build())
         .setOngoing(true);
        try {
            startForeground(NOTIF_ID, b.build());
        } catch (Exception e) {
            // foreground refused (rare); playback still attempted
        }
    }

    private void play() {
        stopPlayer();
        try {
            player = new MediaPlayer();
            AssetFileDescriptor afd = getAssets().openFd("adhan/" + file(this));
            player.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            if (Build.VERSION.SDK_INT >= 21) {
                player.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build());
            }
            player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                public void onCompletion(MediaPlayer mp) { stopPlayback(); }
            });
            player.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                public boolean onError(MediaPlayer mp, int what, int extra) { stopPlayback(); return true; }
            });
            player.prepare();
            player.start();
        } catch (Exception e) {
            stopPlayback();
        }
    }

    private void stopPlayer() {
        if (player != null) {
            try { player.stop(); } catch (Exception e) { }
            try { player.release(); } catch (Exception e) { }
            player = null;
        }
    }

    private void stopPlayback() {
        stopPlayer();
        try {
            if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
            else stopForeground(true);
        } catch (Exception e) { }
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stopPlayer();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
