package com.gokhan.kalkan;

import android.content.Context;
import android.graphics.ImageFormat;
import android.hardware.camera2.*;
import android.hardware.display.DisplayManager;
import android.media.*;
import android.os.Handler;
import android.view.Display;
import android.view.Surface;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import org.opencv.core.*;
import org.opencv.imgproc.Imgproc;

/** Camera2 yardımcıları: canlı kare akışı, tek fotoğraf, sesli video. Aynı anda tek oturum. */
public class Cam {
    public interface Frames { void frame(Mat bgr); }
    private final Context ctx; private final Handler h;
    private CameraDevice dev; private CameraCaptureSession ses; private ImageReader reader; private MediaRecorder mr;
    private int gen;

    public Cam(Context c, Handler h) { ctx = c; this.h = h; }
    public boolean isOpen() { return reader != null || mr != null; }

    private String find(int facing) throws CameraAccessException {
        CameraManager m = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
        for (String id : m.getCameraIdList()) {
            Integer f = m.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
            if (f != null && f == facing) return id;
        }
        return null;
    }
    private int rotation(String id) throws CameraAccessException {
        CameraCharacteristics c = ((CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE)).getCameraCharacteristics(id);
        int sensor = c.get(CameraCharacteristics.SENSOR_ORIENTATION);
        Display d = ((DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE)).getDisplay(Display.DEFAULT_DISPLAY);
        int deg = d.getRotation() == Surface.ROTATION_90 ? 90 : d.getRotation() == Surface.ROTATION_180 ? 180 : d.getRotation() == Surface.ROTATION_270 ? 270 : 0;
        boolean front = c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT;
        return front ? (sensor + deg) % 360 : (sensor - deg + 360) % 360;
    }

    public void stream(boolean far, final long interval, final Frames cb) {
        close();
        try {
            final String id = find(CameraCharacteristics.LENS_FACING_FRONT);
            if (id == null) return;
            reader = ImageReader.newInstance(far ? 1280 : 640, far ? 720 : 480, ImageFormat.YUV_420_888, 2);
            final long[] last = {0};
            reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                public void onImageAvailable(ImageReader r) {
                    Image im = null;
                    try {
                        im = r.acquireLatestImage();
                        if (im == null) return;
                        long t = System.currentTimeMillis();
                        if (t - last[0] < interval) return;
                        last[0] = t;
                        Mat m = toBgr(im, rotation(id));
                        cb.frame(m);
                        m.release();
                    } catch (Exception e) { android.util.Log.e("Kalkan", "kare", e); }
                    finally { if (im != null) im.close(); }
                }
            }, h);
            open(id, reader.getSurface(), CameraDevice.TEMPLATE_PREVIEW, null);
        } catch (Exception e) { android.util.Log.e("Kalkan", "akış", e); close(); }
    }

    private void open(String id, final Surface surface, final int template, final Runnable started) throws Exception {
        final int g = ++gen;
        CameraManager m = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
        m.openCamera(id, new CameraDevice.StateCallback() {
            public void onOpened(final CameraDevice d) {
                if (g != gen) { d.close(); return; }
                dev = d;
                try {
                    d.createCaptureSession(Arrays.asList(surface), new CameraCaptureSession.StateCallback() {
                        public void onConfigured(CameraCaptureSession s) {
                            if (g != gen) return;
                            ses = s;
                            try {
                                CaptureRequest.Builder b = d.createCaptureRequest(template);
                                b.addTarget(surface);
                                s.setRepeatingRequest(b.build(), null, h);
                                if (started != null) started.run();
                            } catch (Exception e) { android.util.Log.e("Kalkan", "istek", e); }
                        }
                        public void onConfigureFailed(CameraCaptureSession s) {}
                    }, h);
                } catch (Exception e) { android.util.Log.e("Kalkan", "oturum", e); }
            }
            public void onDisconnected(CameraDevice d) { d.close(); if (g == gen) close(); }
            public void onError(CameraDevice d, int e) { d.close(); if (g == gen) close(); }
        }, h);
    }

    /** Pozlama otursun diye birkaç kare atlayıp bir JPEG kaydeder, sonra done çağrılır. */
    public void photo(boolean front, final File out, final Runnable done) {
        close();
        final boolean[] finished = {false};
        final Runnable end = new Runnable() { public void run() {
            if (finished[0]) return;
            finished[0] = true; close(); done.run();
        }};
        try {
            final String id = find(front ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK);
            if (id == null) { done.run(); return; }
            reader = ImageReader.newInstance(1280, 720, ImageFormat.YUV_420_888, 2);
            final int[] n = {0};
            reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                public void onImageAvailable(ImageReader r) {
                    Image im = r.acquireLatestImage();
                    if (im == null) return;
                    try {
                        if (finished[0] || ++n[0] < 12) return;
                        Mat m = toBgr(im, rotation(id));
                        save(m, out);
                        m.release();
                        h.post(end);
                    } catch (Exception e) { android.util.Log.e("Kalkan", "foto", e); h.post(end); }
                    finally { im.close(); }
                }
            }, h);
            open(id, reader.getSurface(), CameraDevice.TEMPLATE_PREVIEW, null);
            h.postDelayed(end, 6000);
        } catch (Exception e) { android.util.Log.e("Kalkan", "foto", e); end.run(); }
    }

    public void video(final File out, int sec, boolean sound, final Runnable done) {
        close();
        final boolean[] finished = {false};
        final Runnable end = new Runnable() { public void run() {
            if (finished[0]) return;
            finished[0] = true; close(); done.run();
        }};
        try {
            String id = find(CameraCharacteristics.LENS_FACING_FRONT);
            mr = new MediaRecorder();
            if (sound) mr.setAudioSource(MediaRecorder.AudioSource.MIC);
            mr.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            mr.setOutputFile(out.getAbsolutePath());
            mr.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            if (sound) mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            mr.setVideoSize(640, 480);
            mr.setVideoFrameRate(24);
            mr.setVideoEncodingBitRate(1000000);
            mr.setOrientationHint(rotation(id));
            mr.prepare();
            open(id, mr.getSurface(), CameraDevice.TEMPLATE_RECORD, new Runnable() { public void run() {
                try { mr.start(); } catch (Exception e) { android.util.Log.e("Kalkan", "video", e); }
            }});
            h.postDelayed(end, sec * 1000L + 1000);
        } catch (Exception e) { android.util.Log.e("Kalkan", "video", e); end.run(); }
    }

    public void close() {
        gen++;
        try { if (ses != null) ses.close(); } catch (Exception ignored) {}
        try { if (dev != null) dev.close(); } catch (Exception ignored) {}
        if (mr != null) { try { mr.stop(); } catch (Exception ignored) {} mr.release(); mr = null; }
        if (reader != null) { reader.setOnImageAvailableListener(null, null); reader.close(); reader = null; }
        ses = null; dev = null;
    }

    public static void save(Mat bgr, File out) {
        Mat rgba = new Mat();
        Imgproc.cvtColor(bgr, rgba, Imgproc.COLOR_BGR2RGBA);
        android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(rgba.cols(), rgba.rows(), android.graphics.Bitmap.Config.ARGB_8888);
        org.opencv.android.Utils.matToBitmap(rgba, bm);
        try { FileOutputStream o = new FileOutputStream(out); bm.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, o); o.close(); }
        catch (Exception ignored) {}
        rgba.release(); bm.recycle();
    }

    public static Mat toBgr(Image im, int rot) {
        int w = im.getWidth(), h = im.getHeight();
        Image.Plane[] p = im.getPlanes();
        byte[] nv = new byte[w * h * 3 / 2];
        ByteBuffer y = p[0].getBuffer();
        int rs = p[0].getRowStride();
        for (int r = 0; r < h; r++) { y.position(r * rs); y.get(nv, r * w, w); }
        ByteBuffer u = p[1].getBuffer(), v = p[2].getBuffer();
        int urs = p[1].getRowStride(), ups = p[1].getPixelStride(), o = w * h;
        for (int r = 0; r < h / 2; r++)
            for (int c = 0; c < w / 2; c++) {
                int i = r * urs + c * ups;
                nv[o++] = v.get(i); nv[o++] = u.get(i);
            }
        Mat yuv = new Mat(h * 3 / 2, w, CvType.CV_8UC1);
        yuv.put(0, 0, nv);
        Mat bgr = new Mat();
        Imgproc.cvtColor(yuv, bgr, Imgproc.COLOR_YUV2BGR_NV21);
        yuv.release();
        if (rot != 0) Core.rotate(bgr, bgr, rot == 90 ? Core.ROTATE_90_CLOCKWISE : rot == 180 ? Core.ROTATE_180 : Core.ROTATE_90_COUNTERCLOCKWISE);
        return bgr;
    }
}
