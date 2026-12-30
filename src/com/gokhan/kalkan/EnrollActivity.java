package com.gokhan.kalkan;

import android.app.Activity;
import android.graphics.Bitmap;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.List;
import org.json.*;
import org.opencv.core.*;
import org.opencv.imgproc.Imgproc;

/** 10 örnek alarak bir yüzü kaydeder. */
public class EnrollActivity extends Activity {
    private static final int NEED = 10;
    private static final String[] TIPS = {"Düz bakın", "Düz bakın", "Hafif sağa", "Hafif sağa", "Hafif sola", "Hafif sola", "Hafif yukarı", "Hafif aşağı", "Gülümseyin", "Biraz uzaklaşın"};
    private ImageView preview; private TextView info; private HandlerThread thread; private Handler bg; private Cam cam;
    private FaceEngine engine; private final JSONArray samples = new JSONArray(); private long last; private boolean done;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.bars(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.bg(this));
        root.setFitsSystemWindows(true);
        info = Ui.text(this, "Hazırlanıyor…", 20, Ui.fg(this));
        info.setGravity(Gravity.CENTER);
        info.setPadding(20, 40, 20, 40);
        root.addView(info);
        preview = new ImageView(this);
        preview.setScaleX(-1);
        root.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView sign = Ui.text(this, Ui.SIGN, 12, Ui.dim(this));
        sign.setGravity(Gravity.CENTER);
        root.addView(sign);
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        thread = new HandlerThread("kayit");
        thread.start();
        bg = new Handler(thread.getLooper());
        cam = new Cam(this, bg);
        final Runnable begin = new Runnable() { public void run() {
            bg.postDelayed(new Runnable() { public void run() {
                try {
                    engine = new FaceEngine(EnrollActivity.this);
                    cam.stream(false, 120, new Cam.Frames() { public void frame(Mat m) { onFrame(m); } });
                } catch (Throwable e) { show("Yüz motoru açılamadı: " + e.getMessage()); }
            }}, 700);
        }};
        if (GuardService.me != null) GuardService.me.setEnrolling(true, null);
        main.post(begin);
    }
    @Override protected void onPause() {
        super.onPause();
        final Cam c = cam;
        bg.post(new Runnable() { public void run() { c.close(); } });
        thread.quitSafely();
        if (GuardService.me != null) GuardService.me.setEnrolling(false, null);
    }
    private void show(final String s) { main.post(new Runnable() { public void run() { info.setText(s); } }); }

    private void onFrame(Mat m) {
        if (done) return;
        List<FaceEngine.Face> f = engine.detect(m);
        String msg;
        if (f.isEmpty()) msg = "Yüzünüzü kameraya gösterin";
        else if (f.size() > 1) msg = "Karede yalnızca bir kişi olsun";
        else {
            FaceEngine.Face x = f.get(0);
            if (x.box.width < m.cols() / 5) msg = "Biraz yaklaşın";
            else {
                long t = System.currentTimeMillis();
                if (t - last > 700) {
                    last = t;
                    JSONArray v = new JSONArray();
                    try { for (float q : engine.embed(m, x)) v.put((double) q); } catch (JSONException ignored) {}
                    samples.put(v);
                }
                msg = TIPS[Math.min(samples.length(), NEED - 1)] + "\n" + samples.length() + " / " + NEED;
            }
        }
        for (FaceEngine.Face x : f) Imgproc.rectangle(m, x.box.tl(), x.box.br(), new Scalar(80, 220, 80), 3);
        Mat rgba = new Mat();
        Imgproc.cvtColor(m, rgba, Imgproc.COLOR_BGR2RGBA);
        final Bitmap bm = Bitmap.createBitmap(rgba.cols(), rgba.rows(), Bitmap.Config.ARGB_8888);
        org.opencv.android.Utils.matToBitmap(rgba, bm);
        rgba.release();
        final String s = msg;
        main.post(new Runnable() { public void run() { preview.setImageBitmap(bm); info.setText(s); } });
        if (samples.length() >= NEED) {
            done = true;
            try {
                JSONArray a = Store.faces(this);
                a.put(new JSONObject().put("ad", getIntent().getStringExtra("ad")).put("v", samples));
                Store.saveFaces(this, a);
            } catch (JSONException ignored) {}
            main.post(new Runnable() { public void run() {
                Ui.toast(EnrollActivity.this, "Yüz kaydedildi ✓");
                if (GuardService.me != null) GuardService.me.reload();
                finish();
            }});
        }
    }
}
