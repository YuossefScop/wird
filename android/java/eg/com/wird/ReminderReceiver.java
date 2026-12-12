package eg.com.wird;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class ReminderReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String id = intent.getStringExtra("id");
        String title = intent.getStringExtra("title");
        String body = intent.getStringExtra("body");
        String tab = intent.getStringExtra("tab");
        String kind = intent.getStringExtra("kind");
        show(ctx, id, title, body, tab);
        if (isPrayer(kind) && AdhanService.enabled(ctx)) {
            AdhanService.start(ctx, kind);
        }
        AlarmScheduler.scheduleFromPrefs(ctx);
    }

    private static boolean isPrayer(String kind) {
        return "fajr".equals(kind) || "dhuhr".equals(kind) || "asr".equals(kind)
                || "maghrib".equals(kind) || "isha".equals(kind);
    }

    public static void show(Context ctx, String id, String title, String body, String tab) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            Intent open = new Intent(ctx, MainActivity.class);
            open.putExtra("tab", tab == null ? "az" : tab);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(ctx, 7, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                b = new Notification.Builder(ctx, MainActivity.CHANNEL_ID);
            } else {
                b = new Notification.Builder(ctx);
            }
            b.setContentTitle(title == null ? "وِرد" : title)
             .setContentText(body == null ? "" : body)
             .setStyle(new Notification.BigTextStyle().bigText(body == null ? "" : body))
             .setSmallIcon(R.drawable.ic_stat)
             .setAutoCancel(true)
             .setContentIntent(pi)
             .setShowWhen(true)
             .setWhen(System.currentTimeMillis());
            if (Build.VERSION.SDK_INT < 26) {
                b.setPriority(Notification.PRIORITY_HIGH);
                b.setDefaults(Notification.DEFAULT_ALL);
            }
            int nid = (id == null ? "wird" : id).hashCode();
            nm.notify(nid, b.build());
        } catch (Exception e) {
            // never crash on a reminder
        }
    }
}
