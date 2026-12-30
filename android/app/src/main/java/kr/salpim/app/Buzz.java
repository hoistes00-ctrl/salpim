package kr.salpim.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** 진동 울리기: 고른 패턴과 세기(1~10)로. 화면이 꺼져 있어도 울린다 */
final class Buzz {
    private static final String PREFS = "buzz";
    private static final String DEF = "120,100,300,350,120,100,300";   // 두근두근 (index.html의 VIBES.heart와 같게)

    private Buzz() {}

    /** pattern: "울림,쉼,울림"(밀리초). soft: 세기를 조절할 수 없는 기기에서 대신 쓸 잘게 끊은 패턴 */
    static boolean play(Context c, String pattern, int level, String soft) {
        try {
            Vibrator v = c.getSystemService(Vibrator.class);
            if (v == null || !v.hasVibrator()) return false;
            VibrationEffect e;
            if (v.hasAmplitudeControl()) {
                long[] t = parse(pattern);
                int amp = Math.max(1, Math.min(255, Math.round(Math.max(1, Math.min(10, level)) * 25.5f)));
                int[] a = new int[t.length];
                for (int i = 1; i < t.length; i += 2) a[i] = amp;   // 홀수 칸이 울림
                e = VibrationEffect.createWaveform(t, a, -1);
            } else e = VibrationEffect.createWaveform(parse(soft), -1);
            v.vibrate(e, new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            return true;
        } catch (Exception e) { return false; }
    }

    private static long[] parse(String s) {
        String[] p = s.split(",");
        long[] t = new long[p.length + 1];   // 맨 앞은 울리기 전 기다리는 시간(0)
        for (int i = 0; i < p.length; i++) t[i + 1] = Long.parseLong(p[i].trim());
        return t;
    }

    /** 휴대폰 알림이 올 때 쓸 진동을 기억해 둔다 */
    static void saveAlert(Context c, String pattern, int level, String soft) {
        prefs(c).edit().putString("p", pattern).putInt("l", level).putString("s", soft).apply();
    }
    static void playAlert(Context c) {
        SharedPreferences p = prefs(c);
        play(c, p.getString("p", DEF), p.getInt("l", 10), p.getString("s", DEF));
    }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
}
