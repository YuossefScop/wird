package eg.com.wird;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

public class AlarmScheduler {

    public static final String PREFS = "wird_prefs";
    private static final String KEY_JSON = "schedule_json";
    private static final String KEY_IDS = "schedule_ids";

    public static void saveAndSchedule(Context ctx, String json) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        sp.edit().putString(KEY_JSON, json).apply();
        cancelAll(ctx);
        scheduleFromPrefs(ctx);
    }

    public static void scheduleFromPrefs(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String json = sp.getString(KEY_JSON, "[]");
        StringBuilder ids = new StringBuilder();
        try {
            JSONArray arr = new JSONArray(json);
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            long now = System.currentTimeMillis();
            int count = 0;
            for (int i = 0; i < arr.length() && count < 150; i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                long at = o.optLong("at", 0);
                if (at <= now + 20000L) continue;
                String id = o.optString("id", "r" + i);
                Intent it = new Intent(ctx, ReminderReceiver.class);
                it.setAction("eg.com.wird.REMINDER");
                it.putExtra("id", id);
                it.putExtra("title", o.optString("title", "وِرد"));
                it.putExtra("body", o.optString("body", ""));
                it.putExtra("tab", o.optString("tab", "az"));
                int dash = id.indexOf('-');
                it.putExtra("kind", dash > 0 ? id.substring(0, dash) : id);
                int code = id.hashCode();
                PendingIntent pi = PendingIntent.getBroadcast(ctx, code, it,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                try {
                    boolean exact = true;
                    if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) exact = false;
                    if (exact) {
                        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                    } else {
                        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                    }
                } catch (SecurityException se) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                }
                if (ids.length() > 0) ids.append(',');
                ids.append(id);
                count++;
            }
        } catch (Exception e) {
            // keep whatever was scheduled before
        }
        sp.edit().putString(KEY_IDS, ids.toString()).apply();
    }

    public static void cancelAll(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String ids = sp.getString(KEY_IDS, "");
        if (ids == null || ids.isEmpty()) return;
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        for (String id : ids.split(",")) {
            if (id.isEmpty()) continue;
            Intent it = new Intent(ctx, ReminderReceiver.class);
            it.setAction("eg.com.wird.REMINDER");
            PendingIntent pi = PendingIntent.getBroadcast(ctx, id.hashCode(), it,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.cancel(pi);
        }
    }
}
