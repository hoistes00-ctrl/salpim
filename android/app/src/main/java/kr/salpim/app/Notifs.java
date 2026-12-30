package kr.salpim.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;

/** 휴대폰 알림: 지켜보는 중 표시(조용히)와 움직임·카메라 멈춤 경보(소리·진동) */
final class Notifs {
    static final String CH_WATCH = "watch";
    static final String CH_ALERT = "alert3";   // 채널은 만든 뒤 진동을 바꿀 수 없어, 앱이 직접 진동하도록 바꾸며 새로 만듦
    static final int ID_WATCH = 1;

    private Notifs() {}

    static void ensureChannels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel w = new NotificationChannel(CH_WATCH, "지켜보는 중", NotificationManager.IMPORTANCE_LOW);
        w.setDescription("살핌이 화면이 꺼져도 계속 지켜보고 있다는 표시");
        w.setShowBadge(false);
        nm.createNotificationChannel(w);
        NotificationChannel a = new NotificationChannel(CH_ALERT, "움직임·카메라 경보", NotificationManager.IMPORTANCE_HIGH);
        a.setDescription("움직임이 감지되거나 카메라가 멈추면 울립니다");
        a.enableVibration(false);   // 고른 패턴·세기로 Buzz가 울린다
        a.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        a.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        a.setBypassDnd(true);
        nm.createNotificationChannel(a);
        nm.deleteNotificationChannel("alert2");
    }

    static boolean allowed(Context c) {
        if (Build.VERSION.SDK_INT >= 33
                && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        return nm != null && nm.areNotificationsEnabled();
    }

    static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static boolean alert(Context c, String title, String body, String tag) {
        if (!allowed(c)) return false;
        ensureChannels(c);
        Notification n = new Notification.Builder(c, CH_ALERT)
                .setSmallIcon(R.drawable.ic_stat_salpim)
                .setContentTitle(title)
                .setContentText(body)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(openApp(c))
                .build();
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.notify(tag == null ? "salpim" : tag, 2, n);
        NotificationChannel ch = nm.getNotificationChannel(CH_ALERT);
        if (ch == null || ch.getImportance() != NotificationManager.IMPORTANCE_NONE) Buzz.playAlert(c);   // 경보 알림을 꺼 두었으면 진동도 안 함
        return true;
    }

    static void clearAlerts(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        for (android.service.notification.StatusBarNotification s : nm.getActiveNotifications())
            if (s.getId() != ID_WATCH) nm.cancel(s.getTag(), s.getId());
    }
}
