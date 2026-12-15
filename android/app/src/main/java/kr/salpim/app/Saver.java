package kr.salpim.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;

/** 사진·녹화 파일을 '다운로드/살핌' 폴더에 저장 (웹에서 조각으로 나눠 넘겨받음) */
final class Saver {
    private static final class Job { OutputStream out; Uri uri; }
    private final Context ctx;
    private final Map<String, Job> jobs = new HashMap<>();
    private int seq = 0;

    Saver(Context c) { ctx = c.getApplicationContext(); }

    synchronized String begin(String name, String mime) {
        String safe = name == null ? "salpim" : name.replaceAll("[\\\\/:*?\"<>|]", "_");
        try {
            Job j = new Job();
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, safe);
                v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/살핌");
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
                ContentResolver cr = ctx.getContentResolver();
                j.uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (j.uri == null) return "";
                j.out = cr.openOutputStream(j.uri);
            } else {
                File dir = new File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "살핌");
                if (!dir.exists() && !dir.mkdirs()) return "";
                j.out = new FileOutputStream(new File(dir, safe));
            }
            String id = "s" + (++seq);
            jobs.put(id, j);
            return id;
        } catch (Exception e) { return ""; }
    }

    synchronized boolean chunk(String id, String b64) {
        Job j = jobs.get(id);
        if (j == null) return false;
        try { j.out.write(Base64.decode(b64, Base64.DEFAULT)); return true; }
        catch (Exception e) { abort(id); return false; }
    }

    synchronized boolean end(String id) {
        Job j = jobs.remove(id);
        if (j == null) return false;
        try {
            j.out.close();
            if (j.uri != null && Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.IS_PENDING, 0);
                ctx.getContentResolver().update(j.uri, v, null, null);
            }
            return true;
        } catch (Exception e) { return false; }
    }

    private void abort(String id) {
        Job j = jobs.remove(id);
        if (j == null) return;
        try { j.out.close(); } catch (Exception ignored) {}
        if (j.uri != null) try { ctx.getContentResolver().delete(j.uri, null, null); } catch (Exception ignored) {}
    }
}
