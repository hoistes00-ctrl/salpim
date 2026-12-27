package kr.salpim.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.ArrayList;
import java.util.List;

/**
 * 살핌 설치형 앱.
 * 화면(index.html)은 앱에 넣지 않고 GitHub Pages 주소를 그대로 연다.
 * 그래서 저장소에 올린 변경은 앱을 다시 설치하지 않아도 다음 실행 때 바로 적용된다.
 * 앱 쪽은 웹만으로는 안 되는 일(화면이 꺼져도 계속 돌기, 휴대폰 알림, 화면 켜 두기)만 맡는다.
 */
public class MainActivity extends Activity {
    static final String HOME = "https://hoistes00-ctrl.github.io/salpim/";
    static final String HOST = "hoistes00-ctrl.github.io";
    private static final int REQ_MEDIA = 1, REQ_NOTI = 2;

    static volatile boolean inFront = false;

    private StayWebView web;
    private ViewGroup root;
    private PermissionRequest pendingWebPerm;
    private String watchingRole = "";
    private boolean stopped = false;
    private Saver saver;

    /* 감시 멈춤 감지: 웹 화면이 3초마다 alive()를 부른다. 지켜보는 중인데 오래 소식이 없으면
       휴대폰이 웹 화면을 재운 것이므로 알림으로 알리고(조용히 멈춰 있지 않게) 깨워 본다. */
    private static final long STALL_MS = 150_000;
    private volatile long lastAlive = 0;
    private boolean stallNotified = false;
    private final Handler loop = new Handler(Looper.getMainLooper());
    private final Runnable stallCheck = new Runnable() {
        @Override public void run() {
            long t = lastAlive;
            if (!watchingRole.isEmpty() && t > 0 && SystemClock.elapsedRealtime() - t > STALL_MS) {
                if (!stallNotified) {
                    stallNotified = true;
                    Notifs.alert(MainActivity.this, "살핌 · 감시가 멈췄습니다",
                            "cam".equals(watchingRole) ? "휴대폰이 살핌을 잠재워 카메라가 멈췄습니다. 탭해서 다시 열어 주세요."
                                    : "휴대폰이 살핌을 잠재워 알림을 받을 수 없습니다. 탭해서 다시 열어 주세요.", "salpim-stall");
                }
                if (web != null) web.evaluateJavascript("window.dispatchEvent(new Event('salpimwake'))", null);   // 깨워 보기
            }
            loop.postDelayed(this, 30_000);
        }
    };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Color.parseColor("#101114"));
        getWindow().setNavigationBarColor(Color.parseColor("#101114"));
        root = new android.widget.FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#101114"));
        setContentView(root);
        Notifs.ensureChannels(this);
        saver = new Saver(this);
        makeWebView();
        // 매번 새로 받아오도록 시각을 붙인다(GitHub Pages는 10분 동안 예전 화면을 캐시하기도 함)
        openHome(saved != null && "cam".equals(saved.getString("role")));
        askNotificationPermission();
        loop.postDelayed(stallCheck, 30_000);
    }

    private void openHome(boolean resumeCam) {
        web.loadUrl(HOME + "?app=android&t=" + System.currentTimeMillis() + (resumeCam ? "&resume=cam" : ""));
    }

    /**
     * 카메라로 쓰는 동안에는 다른 앱으로 넘어가거나 화면이 꺼져도 웹 화면에 '보이는 중'이라고 알린다.
     * 웹 화면은 안 보인다고 여기면 영상을 정지 화면으로 굳히고 타이머를 늦춰서 감지·녹화가 멈춘다.
     */
    private class StayWebView extends WebView {
        private int real = View.GONE;
        StayWebView() { super(MainActivity.this); }

        @Override protected void onWindowVisibilityChanged(int v) {
            real = v;
            super.onWindowVisibilityChanged("cam".equals(watchingRole) ? View.VISIBLE : v);
        }

        /** 역할이 바뀌면(카메라 시작·끄기) 실제 상태에 맞춰 다시 알린다 */
        void sync() { onWindowVisibilityChanged(real); }
    }

    private void tellBackground(boolean bg) {
        if (web != null) web.evaluateJavascript("window.dispatchEvent(new CustomEvent('salpimbg',{detail:" + bg + "}))", null);
    }

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    private void makeWebView() {
        web = new StayWebView();
        web.setBackgroundColor(Color.parseColor("#101114"));
        root.addView(web, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setUserAgentString(s.getUserAgentString() + " SalpimApp/" + appVersion());
        // 화면이 안 보일 때도 웹 화면 처리(영상 연결·감지)가 낮은 순위로 밀려나지 않게
        web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false);
        web.addJavascriptInterface(new Bridge(), "SalpimAndroid");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) {}
                return true;
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail detail) {
                // 웹 화면 처리가 죽으면 새로 만들어 다시 연다(카메라로 쓰던 중이면 카메라까지 이어서)
                root.removeView(web);
                web.destroy();
                makeWebView();
                openHome("cam".equals(watchingRole));
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest req) {
                runOnUiThread(() -> handleWebPermission(req));
            }
        });
    }

    /* ---- 카메라·마이크 권한: 웹이 달라고 하면 안드로이드 권한을 먼저 받고 넘겨준다 ---- */
    private void handleWebPermission(PermissionRequest req) {
        if (req.getOrigin() == null || !HOST.equals(req.getOrigin().getHost())) { req.deny(); return; }
        List<String> need = new ArrayList<>();
        for (String r : req.getResources()) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r) && !has(Manifest.permission.CAMERA)) need.add(Manifest.permission.CAMERA);
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r) && !has(Manifest.permission.RECORD_AUDIO)) need.add(Manifest.permission.RECORD_AUDIO);
        }
        if (need.isEmpty()) { req.grant(req.getResources()); return; }
        if (pendingWebPerm != null) pendingWebPerm.deny();
        pendingWebPerm = req;
        requestPermissions(need.toArray(new String[0]), REQ_MEDIA);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code == REQ_MEDIA && pendingWebPerm != null) {
            PermissionRequest req = pendingWebPerm;
            pendingWebPerm = null;
            List<String> ok = new ArrayList<>();
            for (String r : req.getResources()) {
                if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r) && has(Manifest.permission.CAMERA)) ok.add(r);
                if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r) && has(Manifest.permission.RECORD_AUDIO)) ok.add(r);
            }
            if (ok.isEmpty()) req.deny(); else req.grant(ok.toArray(new String[0]));
            // 권한이 바뀌었으니 지켜보기 알림의 종류(카메라·마이크)도 다시 맞춘다
            if (!watchingRole.isEmpty()) WatchService.start(this, watchingRole);
        }
        if (code == REQ_NOTI) web.evaluateJavascript("window.dispatchEvent(new Event('salpimnative'))", null);
    }

    private boolean has(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS))
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTI);
    }

    private void askBatteryExemption() {
        PowerManager pm = getSystemService(PowerManager.class);
        if (pm == null || pm.isIgnoringBatteryOptimizations(getPackageName())) return;
        if (getPreferences(MODE_PRIVATE).getBoolean("askedBattery", false)) return;
        getPreferences(MODE_PRIVATE).edit().putBoolean("askedBattery", true).apply();
        try {
            @SuppressLint("BatteryLife")
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception ignored) {}
    }

    private String appVersion() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (Exception e) { return "?"; }
    }

    /* ---- 웹 화면(index.html)에서 부르는 것들: window.SalpimAndroid ---- */
    class Bridge {
        /** role: 'cam'(카메라 기기) · 'view'(보는 기기) · ''(끝) */
        @JavascriptInterface public void setWatching(String role) {
            runOnUiThread(() -> {
                watchingRole = role == null ? "" : role;
                lastAlive = 0; stallNotified = false;
                if (web != null) web.sync();
                if (stopped) tellBackground(true);   // 뒤에서 다시 열린 경우
                if (watchingRole.isEmpty()) WatchService.stop(MainActivity.this);
                else { WatchService.start(MainActivity.this, watchingRole); askBatteryExemption(); }
            });
        }

        /** 앱이 화면에 안 보일 때만 휴대폰 알림을 띄운다. 띄웠으면 true */
        @JavascriptInterface public boolean notify(String title, String body, String tag) {
            if (inFront) return false;
            return Notifs.alert(MainActivity.this, title, body, tag);
        }

        @JavascriptInterface public boolean canNotify() { return Notifs.allowed(MainActivity.this); }

        @JavascriptInterface public void requestNotify() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)
                        && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
                        && getPreferences(MODE_PRIVATE).getBoolean("askedNoti", false)) {
                    openAppSettings();   // 이미 거절했으면 설정 화면으로
                    return;
                }
                getPreferences(MODE_PRIVATE).edit().putBoolean("askedNoti", true).apply();
                if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS))
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTI);
                else openAppSettings();
            });
        }

        /** 화면 꺼짐 방지 (웹의 wakeLock 대신) */
        @JavascriptInterface public void keepScreenOn(boolean on) {
            runOnUiThread(() -> {
                if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            });
        }

        @JavascriptInterface public String version() { return appVersion(); }

        /** 웹 화면이 살아 있다는 신호 (지켜보는 동안 3초마다) */
        @JavascriptInterface public void alive() { lastAlive = SystemClock.elapsedRealtime(); stallNotified = false; }

        /** 카메라 기기 진동: "울림,쉼,울림"(밀리초). 웹 진동은 화면이 꺼지면 막히므로 앱이 직접 울린다 */
        @JavascriptInterface public boolean vibrate(String pattern) {
            try {
                Vibrator v = getSystemService(Vibrator.class);
                if (v == null || !v.hasVibrator()) return false;
                String[] p = pattern.split(",");
                long[] t = new long[p.length + 1];   // 맨 앞은 울리기 전 기다리는 시간(0)
                for (int i = 0; i < p.length; i++) t[i + 1] = Long.parseLong(p[i].trim());
                v.vibrate(VibrationEffect.createWaveform(t, -1), new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
                return true;
            } catch (Exception e) { return false; }
        }

        /** 사진·녹화 저장: 시작 → 조각(base64) 여러 번 → 끝. 실패하면 ''/false */
        @JavascriptInterface public String saveBegin(String name, String mime) { return saver.begin(name, mime); }
        @JavascriptInterface public boolean saveChunk(String id, String b64) { return saver.chunk(id, b64); }
        @JavascriptInterface public boolean saveEnd(String id) { return saver.end(id); }
    }

    private void openAppSettings() {
        try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
        catch (Exception ignored) {}
    }

    /* ---- 생명주기: 다른 화면으로 가도 웹은 멈추지 않는다(web.onPause를 부르지 않음) ---- */
    @Override protected void onResume() {
        super.onResume();
        inFront = true;
        Notifs.clearAlerts(this);
    }

    @Override protected void onStart() { super.onStart(); stopped = false; tellBackground(false); }

    @Override protected void onStop() { stopped = true; tellBackground(true); super.onStop(); }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("role", watchingRole);   // 폰을 접고 펴는 등으로 화면이 새로 만들어져도 카메라를 이어서 켠다
    }

    @Override protected void onPause() {
        inFront = false;
        super.onPause();
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) { web.goBack(); return; }
        // 지켜보는 중에는 앱을 끝내지 않고 뒤로 보내기만 한다(감시 유지)
        if (!watchingRole.isEmpty()) { moveTaskToBack(true); return; }
        super.onBackPressed();
    }

    @Override protected void onDestroy() {
        loop.removeCallbacks(stallCheck);
        WatchService.stop(this);
        if (web != null) { root.removeView(web); web.destroy(); web = null; }
        super.onDestroy();
    }
}
