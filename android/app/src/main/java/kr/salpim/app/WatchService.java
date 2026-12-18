package kr.salpim.app;

import android.Manifest;
import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/**
 * 지켜보는 동안 켜 두는 '포그라운드 서비스'.
 * 이게 돌고 있으면 화면이 꺼지거나 다른 앱을 써도 안드로이드가 살핌을 멈추거나 끄지 않는다.
 * 사용자가 살핌에서 직접 끄기(카메라 끄기·보기 끝내기)를 누를 때까지 유지된다.
 */
public class WatchService extends Service {
    private static final String EXTRA_ROLE = "role";
    private PowerManager.WakeLock cpu;
    private WifiManager.WifiLock wifi;
    private final KeepTone tone = new KeepTone();

    static void start(Context c, String role) {
        Intent i = new Intent(c, WatchService.class).putExtra(EXTRA_ROLE, role);
        try { c.startForegroundService(i); } catch (Exception ignored) {}
    }

    static void stop(Context c) { c.stopService(new Intent(c, WatchService.class)); }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String role = intent == null ? "view" : intent.getStringExtra(EXTRA_ROLE);
        boolean cam = "cam".equals(role);
        Notifs.ensureChannels(this);
        Notification n = new Notification.Builder(this, Notifs.CH_WATCH)
                .setSmallIcon(R.drawable.ic_stat_salpim)
                .setContentTitle(cam ? "살핌 · 카메라 켜짐" : "살핌 · 지켜보는 중")
                .setContentText(cam ? "화면이 꺼져도 영상을 계속 보냅니다" : "화면이 꺼져도 움직임 알림을 받습니다")
                .setOngoing(true)
                .setContentIntent(Notifs.openApp(this))
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(Notifs.ID_WATCH, n, types(cam));
            else startForeground(Notifs.ID_WATCH, n);
        } catch (Exception e) {
            // 권한이 아직 없으면 미디어 재생 종류만으로라도 유지
            try {
                if (Build.VERSION.SDK_INT >= 29) startForeground(Notifs.ID_WATCH, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } catch (Exception ignored) { stopSelf(); return START_NOT_STICKY; }
        }
        holdLocks();
        tone.start();   // 화면이 꺼진 채 오래 지나도 휴대폰이 살핌을 재우지 않게
        return START_NOT_STICKY;   // 앱이 완전히 꺼졌으면 다시 살리지 않는다(웹 화면이 없으면 의미 없음)
    }

    private int types(boolean cam) {
        int t = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK;
        if (Build.VERSION.SDK_INT >= 30) {
            if (cam && has(Manifest.permission.CAMERA)) t |= ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
            if (has(Manifest.permission.RECORD_AUDIO)) t |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        }
        return t;
    }

    private boolean has(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }

    private void holdLocks() {
        if (cpu == null) {
            PowerManager pm = getSystemService(PowerManager.class);
            if (pm != null) { cpu = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "salpim:watch"); cpu.setReferenceCounted(false); }
        }
        if (cpu != null && !cpu.isHeld()) cpu.acquire();
        if (wifi == null) {
            WifiManager wm = getApplicationContext().getSystemService(WifiManager.class);
            if (wm != null) {
                int mode = Build.VERSION.SDK_INT >= 29 ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY : WifiManager.WIFI_MODE_FULL_HIGH_PERF;
                wifi = wm.createWifiLock(mode, "salpim:watch");
                wifi.setReferenceCounted(false);
            }
        }
        if (wifi != null && !wifi.isHeld()) wifi.acquire();
    }

    @Override
    public void onDestroy() {
        tone.stop();
        if (cpu != null && cpu.isHeld()) cpu.release();
        if (wifi != null && wifi.isHeld()) wifi.release();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
