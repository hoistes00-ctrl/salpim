package kr.salpim.app;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/**
 * 지켜보는 동안 들리지 않을 만큼 작은 30Hz 저음을 앱 안에서 계속 재생한다.
 * 화면이 꺼진 채 몇 분이 지나면 갤럭시 등은 소리를 내지 않는 앱(특히 웹 화면 처리)을 재워 버려
 * 움직임 알림이 끊긴다. 소리를 재생 중인 앱은 재우지 않는다.
 * 웹 화면에서 소리를 트는 것과 달리 '오디오 포커스'를 요청하지 않으므로
 * 다른 앱(동영상·음악)의 소리를 끊지 않고 함께 섞여 나온다.
 */
final class KeepTone {
    private static final int RATE = 8000;
    private AudioTrack track;

    synchronized void start() {
        if (track != null) return;
        try {
            int n = RATE;   // 1초 = 30Hz 정확히 30번 → 반복해도 이음매가 없다
            short[] pcm = new short[n];
            for (int i = 0; i < n; i++) pcm[i] = (short) Math.round(Math.sin(2 * Math.PI * 30 * i / RATE) * 40);   // 아주 작은 소리
            AudioTrack t = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(n * 2)
                    .build();
            t.write(pcm, 0, n);
            t.setLoopPoints(0, n, -1);
            t.play();
            track = t;
        } catch (Exception ignored) { stop(); }
    }

    synchronized void stop() {
        AudioTrack t = track;
        track = null;
        if (t == null) return;
        try { t.stop(); } catch (Exception ignored) {}
        try { t.release(); } catch (Exception ignored) {}
    }
}
