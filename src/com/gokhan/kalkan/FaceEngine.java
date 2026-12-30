package com.gokhan.kalkan;

import android.content.Context;
import java.io.*;
import java.util.*;
import org.json.*;
import org.opencv.core.*;
import org.opencv.imgproc.Imgproc;
import org.opencv.objdetect.CascadeClassifier;
import org.opencv.objdetect.FaceDetectorYN;
import org.opencv.objdetect.FaceRecognizerSF;

/** YuNet ile yüz bulma, SFace ile tanıma, noktalardan bakış tahmini. Tek iş parçacığından kullanılır. */
public class FaceEngine {
    public static class Face {
        public Rect box; public float yaw, pitch; public boolean looking, eyesOpen = true;
        public String name; public double score; public float[] vec; Mat row;
    }
    private final Context ctx;
    private final FaceDetectorYN det;
    private final FaceRecognizerSF rec;
    private CascadeClassifier eyeCascade;
    private final List<String> names = new ArrayList<String>();
    private final List<float[]> vecs = new ArrayList<float[]>();

    public FaceEngine(Context c) throws Exception {
        System.loadLibrary("c++_shared");
        System.loadLibrary("opencv_java4");
        ctx = c;
        det = FaceDetectorYN.create(asset("yunet.onnx"), "", new Size(320, 320), 0.75f, 0.3f, 50);
        rec = FaceRecognizerSF.create(asset("sface.onnx"), "");
        eyeCascade = new CascadeClassifier(asset("eye.xml"));
        reload();
    }

    private String asset(String n) throws IOException {
        File f = new File(ctx.getFilesDir(), n);
        if (!f.exists() || f.length() == 0) {
            InputStream in = ctx.getAssets().open(n);
            File tmp = new File(ctx.getFilesDir(), n + ".tmp");
            OutputStream o = new FileOutputStream(tmp);
            byte[] b = new byte[65536]; int k;
            while ((k = in.read(b)) > 0) o.write(b, 0, k);
            o.close(); in.close();
            tmp.renameTo(f);
        }
        return f.getAbsolutePath();
    }

    public void reload() {
        names.clear(); vecs.clear();
        JSONArray a = Store.faces(ctx);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            JSONArray v = o.optJSONArray("v");
            for (int j = 0; v != null && j < v.length(); j++) {
                JSONArray e = v.optJSONArray(j);
                float[] f = new float[e.length()];
                for (int k = 0; k < f.length; k++) f[k] = (float) e.optDouble(k);
                names.add(o.optString("ad")); vecs.add(f);
            }
        }
    }
    public boolean hasFaces() { return !vecs.isEmpty(); }

    public List<Face> detect(Mat bgr) {
        float[] th = {0.85f, 0.72f, 0.6f};
        det.setScoreThreshold(th[Store.i(ctx, "sens")]);
        det.setInputSize(bgr.size());
        Mat out = new Mat();
        det.detect(bgr, out);
        List<Face> r = new ArrayList<Face>();
        int minW = bgr.cols() * Store.i(ctx, "minFace") / 100;
        float[] d = new float[15];
        for (int i = 0; i < out.rows(); i++) {
            out.get(i, 0, d);
            if (d[2] < minW) continue;
            Face f = new Face();
            f.box = new Rect((int) d[0], (int) d[1], (int) d[2], (int) d[3]);
            f.row = out.row(i);
            // noktalar: sağ göz, sol göz, burun, ağız sağ, ağız sol
            float ex = (d[4] + d[6]) / 2, ey = (d[5] + d[7]) / 2;
            float mx = (d[10] + d[12]) / 2, my = (d[11] + d[13]) / 2;
            float ed = (float) Math.hypot(d[6] - d[4], d[7] - d[5]);
            float ux = (d[6] - d[4]) / Math.max(ed, 1), uy = (d[7] - d[5]) / Math.max(ed, 1);
            float lateral = ((d[8] - (ex + mx) / 2) * ux + (d[9] - (ey + my) / 2) * uy) / Math.max(ed, 1);
            f.yaw = lateral * 110f;
            float em = (float) Math.hypot(mx - ex, my - ey);
            float down = (-(d[8] - ex) * uy + (d[9] - ey) * ux) / Math.max(em, 1);
            f.pitch = (Math.abs(down) - 0.55f) * 130f;
            f.looking = !Store.b(ctx, "gaze") || (Math.abs(f.yaw) <= Store.i(ctx, "yaw") && Math.abs(f.pitch) <= Store.i(ctx, "pitch"));
            if (f.looking && Store.b(ctx, "eyes") && f.box.width > 110) {
                f.eyesOpen = eyesOpen(bgr, f.box);
                f.looking = f.eyesOpen;
            }
            r.add(f);
        }
        return r;
    }

    private boolean eyesOpen(Mat bgr, Rect b) {
        Rect up = clip(new Rect(b.x, b.y + b.height / 6, b.width, b.height * 2 / 5), bgr);
        if (up.width < 20 || up.height < 10) return true;
        Mat g = new Mat();
        Imgproc.cvtColor(bgr.submat(up), g, Imgproc.COLOR_BGR2GRAY);
        Imgproc.equalizeHist(g, g);
        MatOfRect eyes = new MatOfRect();
        eyeCascade.detectMultiScale(g, eyes, 1.1, 2, 0, new Size(b.width / 8.0, b.width / 8.0), new Size());
        return !eyes.empty();
    }
    private static Rect clip(Rect r, Mat m) {
        int x = Math.max(0, r.x), y = Math.max(0, r.y);
        return new Rect(x, y, Math.max(0, Math.min(r.width, m.cols() - x)), Math.max(0, Math.min(r.height, m.rows() - y)));
    }

    public float[] embed(Mat bgr, Face f) {
        Mat aligned = new Mat(), feat = new Mat();
        rec.alignCrop(bgr, f.row, aligned);
        rec.feature(aligned, feat);
        float[] v = new float[(int) feat.total()];
        feat.get(0, 0, v);
        double n = 0;
        for (float x : v) n += x * x;
        n = Math.sqrt(n);
        for (int i = 0; i < v.length; i++) v[i] /= n;
        return v;
    }

    /** Kosinüs benzerliği; eşiği geçen en iyi kayıtlı kişiyi yazar. */
    public void identify(Mat bgr, Face f) {
        if (vecs.isEmpty()) return;
        f.vec = embed(bgr, f);
        double best = -1; String who = null;
        for (int i = 0; i < vecs.size(); i++) {
            double s = 0; float[] a = vecs.get(i);
            for (int k = 0; k < a.length; k++) s += a[k] * f.vec[k];
            if (s > best) { best = s; who = names.get(i); }
        }
        double[] th = {0.30, 0.38, 0.48};
        f.score = best;
        f.name = best >= th[Store.i(ctx, "match")] ? who : null;
    }
}
