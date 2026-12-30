package com.gokhan.kalkan;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.provider.MediaStore;
import java.io.*;

/** Olaydaki fotoğraf, video ve sesi telefonun galerisine kopyalar. */
public final class Gallery {
    private Gallery() {}
    public static void export(Context c, final File event) {
        if (!Store.b(c, "gallery")) return;
        final Context app = c.getApplicationContext();
        new Thread() { public void run() {
            File[] f = event.listFiles();
            if (f == null) return;
            for (File x : f) {
                String n = x.getName();
                if (x.length() == 0) continue;
                if (n.endsWith(".jpg")) copy(app, x, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "Pictures", "image/jpeg", event);
                else if (n.endsWith(".mp4")) copy(app, x, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "Movies", "video/mp4", event);
                else if (n.endsWith(".m4a")) copy(app, x, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "Music", "audio/mp4", event);
            }
        }}.start();
    }
    private static void copy(Context c, File src, Uri where, String dir, String mime, File event) {
        ContentResolver r = c.getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, "Kalkan_" + event.getName() + "_" + src.getName());
        v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, dir + "/GizlilikKalkani");
        v.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri u = null;
        try {
            u = r.insert(where, v);
            InputStream in = new FileInputStream(src);
            OutputStream out = r.openOutputStream(u);
            byte[] b = new byte[65536]; int k;
            while ((k = in.read(b)) > 0) out.write(b, 0, k);
            out.close(); in.close();
            v.clear();
            v.put(MediaStore.MediaColumns.IS_PENDING, 0);
            r.update(u, v, null, null);
        } catch (Exception e) {
            android.util.Log.e("Kalkan", "galeri", e);
            if (u != null) r.delete(u, null, null);
        }
    }
}
