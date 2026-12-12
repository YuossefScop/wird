package eg.com.wird;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.JavascriptInterface;

import org.json.JSONObject;
import android.webkit.WebSettings;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.DownloadListener;
import android.app.DownloadManager;
import android.net.Uri;
import android.os.Environment;
import android.widget.Toast;
import android.content.ContentValues;
import android.provider.MediaStore;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;

public class MainActivity extends Activity {

    public static final String CHANNEL_ID = "wird_reminders";
    private static final int REQ_NOTIF = 1001;
    private static final int REQ_LOC = 1002;

    private WebView web;
    private String pendingTab = null;
    private static final int REQ_FILE = 1003;
    private ValueCallback<Uri[]> filePathCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        createChannel();

        web = new WebView(this);
        web.setBackgroundColor(0xFFF6F2E8);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setSavePassword(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setGeolocationEnabled(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setTextZoom(100);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                return blockRemoteNavigation(req.getUrl());
            }
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return blockRemoteNavigation(Uri.parse(url));
            }
        });
        web.addJavascriptInterface(new Bridge(), "AndroidBridge");
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (filePathCallback != null) { filePathCallback.onReceiveValue(null); }
                filePathCallback = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                try {
                    startActivityForResult(Intent.createChooser(i, "اختار ملف النسخة الاحتياطية"), REQ_FILE);
                } catch (Exception e) {
                    filePathCallback = null;
                    Toast.makeText(MainActivity.this, "مفيش تطبيق يفتح الملفات", Toast.LENGTH_SHORT).show();
                    return false;
                }
                return true;
            }
        });
        web.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition, String mimeType, long contentLength) {
                enqueueDownload(url, contentDisposition, mimeType, userAgent);
            }
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }

        handleIntent(getIntent());
        AlarmScheduler.scheduleFromPrefs(this);
    }

    // the page must stay inside the app: anything that is not one of our own files is refused
    private boolean blockRemoteNavigation(Uri u) {
        if (u == null) return true;
        String scheme = u.getScheme() == null ? "" : u.getScheme();
        if ("file".equals(scheme)) {
            String p = u.getPath() == null ? "" : u.getPath();
            return !p.startsWith("/android_asset/");
        }
        return true;
    }

    private void enqueueDownload(String url, String contentDisposition, String mimeType, String userAgent) {
        try {
            String name = android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType);
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            if (mimeType != null && mimeType.length() > 0) r.setMimeType(mimeType);
            if (userAgent != null) r.addRequestHeader("User-Agent", userAgent);
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            dm.enqueue(r);
            Toast.makeText(MainActivity.this, "بينزل في مجلد التنزيلات", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(MainActivity.this, "مقدرتش أنزّل الملف ده", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean saveAssetToDownloads(String relPath, String name) {
        try {
            java.io.InputStream in = getAssets().open(relPath);
            byte[] buf = new byte[8192];
            OutputStream os;
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                cv.put(MediaStore.MediaColumns.MIME_TYPE, "audio/mpeg");
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) return false;
                os = getContentResolver().openOutputStream(uri);
            } else {
                java.io.File f = new java.io.File(getExternalFilesDir(null), name);
                os = new java.io.FileOutputStream(f);
            }
            if (os == null) return false;
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            os.close();
            in.close();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean saveToDownloads(String name, String text) {
        try {
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                cv.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) return false;
                OutputStream os = getContentResolver().openOutputStream(uri);
                if (os == null) return false;
                os.write(bytes);
                os.close();
                return true;
            }
            java.io.File f = new java.io.File(getExternalFilesDir(null), name);
            java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
            fo.write(bytes);
            fo.close();
            Toast.makeText(MainActivity.this, "اتحفظ في " + f.getAbsolutePath(), Toast.LENGTH_LONG).show();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            if (filePathCallback != null) {
                Uri[] res = null;
                if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                    res = new Uri[]{ data.getData() };
                }
                filePathCallback.onReceiveValue(res);
                filePathCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public void onBackPressed() {
        if (web == null) { super.onBackPressed(); return; }
        web.evaluateJavascript(
            "(function(){try{return window.wirdBack ? window.wirdBack() : 'exit';}catch(e){return 'exit';}})()",
            new ValueCallback<String>() {
                @Override
                public void onReceiveValue(String value) {
                    if (value == null || value.indexOf("exit") >= 0) {
                        MainActivity.super.onBackPressed();
                    }
                }
            });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String tab = intent.getStringExtra("tab");
        if (tab != null && !tab.isEmpty()) {
            pendingTab = tab;
            openPendingTab();
        }
    }

    private void openPendingTab() {
        if (pendingTab == null || web == null) return;
        final String tab = pendingTab;
        pendingTab = null;
        web.postDelayed(new Runnable() {
            public void run() {
                web.evaluateJavascript("window.openReminder && window.openReminder('" + tab + "')", null);
            }
        }, 600);
    }

    @Override
    protected void onResume() {
        super.onResume();
        AlarmScheduler.scheduleFromPrefs(this);
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "تذكيرات ورد",
                    NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("أذكار، ورد القرآن، الصلوات، القيام والصيام");
            ch.enableVibration(true);
            nm.createNotificationChannel(ch);
        }
    }

    private boolean notifEnabled() {
        if (Build.VERSION.SDK_INT >= 33) {
            return checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        return nm.areNotificationsEnabled();
    }

    private void askLocation() {
        requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION}, REQ_LOC);
    }

    private void sendLocation() {
        try {
            if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
            Location best = null;
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l == null) continue;
                if (best == null || l.getTime() > best.getTime()) best = l;
            }
            if (best == null) return;
            final double lat = best.getLatitude(), lon = best.getLongitude();
            web.post(new Runnable() {
                public void run() {
                    web.evaluateJavascript("window.setLocation && window.setLocation(" + lat + "," + lon + ")", null);
                }
            });
        } catch (Exception e) {
            // ignore: the city picker still works
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == REQ_LOC) sendLocation();
    }

    public static String prayerName(String key) {
        if ("fajr".equals(key)) return "الفجر";
        if ("dhuhr".equals(key)) return "الظهر";
        if ("asr".equals(key)) return "العصر";
        if ("maghrib".equals(key)) return "المغرب";
        if ("isha".equals(key)) return "العشاء";
        return "";
    }

    public class Bridge {

        @JavascriptInterface
        public void downloadFile(String url, String name) {
            enqueueDownload(url, name, null, null);
        }

        @JavascriptInterface
        public boolean saveAsset(final String relPath, final String name) {
            final boolean ok = saveAssetToDownloads(relPath, name);
            runOnUiThread(new Runnable() {
                public void run() {
                    Toast.makeText(MainActivity.this, ok ? "الملف اتحفظ في مجلد التنزيلات" : "مقدرتش أحفظ الملف ده", Toast.LENGTH_SHORT).show();
                }
            });
            return ok;
        }

        @JavascriptInterface
        public boolean saveBackup(String name, String text) {
            boolean ok = saveToDownloads(name, text);
            if (!ok) {
                runOnUiThread(new Runnable() {
                    public void run() { Toast.makeText(MainActivity.this, "مقدرتش أحفظ الملف", Toast.LENGTH_SHORT).show(); }
                });
            }
            return ok;
        }

        @JavascriptInterface
        public void testAdhan() {
            runOnUiThread(new Runnable() {
                public void run() {
                    AdhanService.start(MainActivity.this, "");
                }
            });
        }

        @JavascriptInterface
        public void stopAdhan() {
            runOnUiThread(new Runnable() {
                public void run() {
                    Intent i = new Intent(MainActivity.this, AdhanService.class);
                    i.setAction(AdhanService.ACTION_STOP);
                    startService(i);
                }
            });
        }

        @JavascriptInterface
        public void setAdhan(String json) {
            try {
                JSONObject o = new JSONObject(json);
                getSharedPreferences(AlarmScheduler.PREFS, MODE_PRIVATE).edit()
                        .putBoolean("adhan_on", o.optBoolean("on", true))
                        .putString("adhan_reciter", o.optString("reciter", "azan-refat"))
                        .apply();
            } catch (Exception e) { }
        }

        @JavascriptInterface
        public void setSchedule(String json) {
            AlarmScheduler.saveAndSchedule(MainActivity.this, json);
        }

        @JavascriptInterface
        public boolean notificationsEnabled() {
            return notifEnabled();
        }

        @JavascriptInterface
        public void askNotifications() {
            if (Build.VERSION.SDK_INT >= 33) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
                    }
                });
            } else {
                runOnUiThread(new Runnable() {
                    public void run() {
                        try {
                            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                            i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                            startActivity(i);
                        } catch (Exception e) { }
                    }
                });
            }
        }

        @JavascriptInterface
        public boolean exactAlarmsOk() {
            if (Build.VERSION.SDK_INT >= 31) {
                android.app.AlarmManager am =
                        (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
                return am.canScheduleExactAlarms();
            }
            return true;
        }

        @JavascriptInterface
        public void openExactAlarmSettings() {
            runOnUiThread(new Runnable() {
                public void run() {
                    if (Build.VERSION.SDK_INT >= 31) {
                        try {
                            Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                            i.setData(Uri.parse("package:" + getPackageName()));
                            startActivity(i);
                        } catch (Exception e) { }
                    }
                }
            });
        }

        @JavascriptInterface
        public void getLocation() {
            runOnUiThread(new Runnable() {
                public void run() {
                    if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                        sendLocation();
                    } else {
                        askLocation();
                    }
                }
            });
        }

        @JavascriptInterface
        public void testNotification() {
            runOnUiThread(new Runnable() {
                public void run() {
                    ReminderReceiver.show(MainActivity.this, "test-" + System.currentTimeMillis(),
                            "وِرد", "كده الإشعارات شغالة على تليفونك ✓", "az");
                }
            });
        }
    }
}
