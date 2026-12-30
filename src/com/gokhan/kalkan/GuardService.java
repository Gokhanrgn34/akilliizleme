package com.gokhan.kalkan;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.hardware.*;
import android.location.*;
import android.media.*;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.*;
import android.telephony.TelephonyManager;
import java.io.File;
import java.util.*;
import org.opencv.core.*;
import org.opencv.imgproc.Imgproc;

/** Sürekli çalışan koruma: yüz tarama, gizleme, hırsız kaydı, alarm ve kayıp modu. */
public class GuardService extends Service implements SensorEventListener {
    public static volatile GuardService me;
    public static volatile String status = "Kapalı";

    private final Handler main = new Handler(Looper.getMainLooper());
    private Handler bg;
    private HandlerThread thread;
    private Cam cam;
    private FaceEngine engine;
    private Overlays overlays;
    private boolean screenOn = true, busy, scanning, threat, ownerUnlocked;
    private long threatSince, lastThreat, pausedUntil, approachAt, lastPeekShot, lastApproachWarn;
    private float approachW;
    private int oldFilter = -1;
    private MediaPlayer siren;
    private PowerManager.WakeLock wake;
    private boolean sensorsOn, lowSent;
    private float[] baseAcc;
    private Boolean wasNear;
    private long armedAt, knownAt;
    private boolean waiting;
    private long lookedAt;
    private Rect knownBox;
    private String knownName;
    private ConnectivityManager.NetworkCallback net;

    public static void start(Context c) {
        Store.set(c, "enabled", true);
        c.startForegroundService(new Intent(c, GuardService.class));
    }
    public static void stop(Context c) {
        Store.set(c, "enabled", false);
        Store.set(c, "armed", false);
        c.stopService(new Intent(c, GuardService.class));
    }

    private final BroadcastReceiver rx = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (Intent.ACTION_SCREEN_ON.equals(a)) { screenOn = true; refresh(); if (Store.b(c, "lost")) showLost(); }
            else if (Intent.ACTION_SCREEN_OFF.equals(a)) { screenOn = false; refresh(); }
            else if (Intent.ACTION_POWER_DISCONNECTED.equals(a)) {
                if (armed() && Store.b(c, "alarmCharger")) alarm("Şarjdan çıkarıldı");
            } else if (Intent.ACTION_BATTERY_CHANGED.equals(a)) {
                int pct = i.getIntExtra("level", 100) * 100 / Math.max(1, i.getIntExtra("scale", 100));
                if (pct <= 10 && !lowSent && Store.b(c, "lowBatt") && (Store.b(c, "lost") || armed())) { lowSent = true; capture("Pil bitiyor (%" + pct + ")", false); }
                if (pct > 20) lowSent = false;
            }
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("guard", "Koruma durumu", NotificationManager.IMPORTANCE_LOW));
        int type = Build.VERSION.SDK_INT >= 34 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE : 0;
        if (Build.VERSION.SDK_INT >= 30) {
            if (granted(android.Manifest.permission.CAMERA)) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
            if (granted(android.Manifest.permission.RECORD_AUDIO)) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        }
        if (granted(android.Manifest.permission.ACCESS_FINE_LOCATION) || granted(android.Manifest.permission.ACCESS_COARSE_LOCATION))
            type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, note("Koruma başlatılıyor"), type);
            else startForeground(1, note("Koruma başlatılıyor"));
        } catch (Exception e) {
            android.util.Log.e("Kalkan", "fgs", e);
            status = "Başlatılamadı: uygulamayı açıp yeniden başlatın";
            stopSelf();
            return;
        }
        me = this;
        overlays = new Overlays(this);
        thread = new HandlerThread("kalkan");
        thread.start();
        bg = new Handler(thread.getLooper());
        cam = new Cam(this, bg);
        wake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kalkan:guard");
        wake.setReferenceCounted(false);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_POWER_DISCONNECTED);
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        registerReceiver(rx, f);
        screenOn = getSystemService(PowerManager.class).isInteractive();
        net = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) { Mail.flush(GuardService.this); }
        };
        getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(net);
        bg.post(new Runnable() { public void run() {
            try { engine = new FaceEngine(GuardService.this); }
            catch (Throwable e) { android.util.Log.e("Kalkan", "motor", e); status = "Yüz motoru yüklenemedi: " + e.getMessage(); }
            refresh();
            checkSim();
        }});
        tick.run();
        if (Store.b(this, "lost")) main.postDelayed(lostReport, 3000);
    }

    private final Runnable tick = new Runnable() { public void run() {
        refresh();
        main.postDelayed(this, 30000);
    }};

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (me != null) refresh();
        return START_STICKY;
    }
    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onDestroy() {
        if (me == this) {
            me = null;
            status = "Kapalı";
            main.removeCallbacksAndMessages(null);
            try { unregisterReceiver(rx); } catch (Exception ignored) {}
            getSystemService(ConnectivityManager.class).unregisterNetworkCallback(net);
            stopSensors();
            sirenOff();
            deactivate();
            overlays.hideAll();
            bg.post(new Runnable() { public void run() { cam.close(); } });
            thread.quitSafely();
            if (wake.isHeld()) wake.release();
        }
        super.onDestroy();
    }

    private boolean granted(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }
    private boolean armed() { return Store.b(this, "armed") && System.currentTimeMillis() >= armedAt; }

    private Notification note(String text) {
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "guard").setSmallIcon(R.drawable.ic_stat).setContentTitle("Gizlilik Kalkanı")
                .setContentText(text).setContentIntent(pi).setOngoing(true).setOnlyAlertOnce(true).build();
    }
    private String lastNote = "";
    private void setStatus(String s) {
        status = s;
        if (!s.equals(lastNote) && me == this) { lastNote = s; getSystemService(NotificationManager.class).notify(1, note(s)); }
    }

    private boolean inSchedule() {
        if (!Store.b(this, "schedule")) return true;
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY), a = Store.i(this, "from"), b = Store.i(this, "to");
        return a <= b ? h >= a && h <= b : h >= a || h <= b;
    }
    private boolean batteryOk() {
        BatteryManager b = getSystemService(BatteryManager.class);
        return b.isCharging() || b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) >= Store.i(this, "minBattery");
    }

    /** Duruma göre taramayı aç/kapat. */
    public void refresh() {
        if (me != this) return;
        bg.post(new Runnable() { public void run() {
            if (busy) return;
            boolean want = Store.b(GuardService.this, "shield") && screenOn && engine != null && inSchedule() && batteryOk()
                    && granted(android.Manifest.permission.CAMERA) && System.currentTimeMillis() >= pausedUntil && !Store.b(GuardService.this, "lost")
                    && !enrolling;
            if (want && (!scanning || !cam.isOpen())) {
                scanning = true;
                long[] iv = {1000, 333, 166, 100};
                cam.stream(Store.b(GuardService.this, "farMode"), iv[Store.i(GuardService.this, "fps")], new Cam.Frames() {
                    public void frame(Mat m) { onFrame(m); }
                });
            } else if (!want && scanning) {
                scanning = false;
                cam.close();
                main.post(new Runnable() { public void run() { deactivate(); overlays.hideIsland(); } });
            }
        }});
        final boolean needSensors = Store.b(this, "armed") && (Store.b(this, "alarmMotion") || Store.b(this, "alarmPocket"));
        main.post(new Runnable() { public void run() {
            if (me != GuardService.this) return;
            if (needSensors) startSensors(); else stopSensors();
            if (Store.b(GuardService.this, "armed") || Store.b(GuardService.this, "lost")) wake.acquire(); else if (wake.isHeld()) wake.release();
            setStatus(Store.b(GuardService.this, "lost") ? "KAYIP MODU açık" : Store.b(GuardService.this, "armed") ? "Alarm kurulu" : "Koruma açık");
        }});
    }

    /** Ayar veya kayıtlı yüz değişince. */
    public void reload() {
        if (me != this) return;
        bg.post(new Runnable() { public void run() { if (engine != null) engine.reload(); if (!busy && scanning) { scanning = false; cam.close(); } refresh(); } });
    }
    private volatile boolean enrolling;
    public void setEnrolling(boolean b, Runnable ready) {
        enrolling = b;
        refresh();
        if (ready != null) bg.post(ready);
    }
    public void pause(int sec) {
        pausedUntil = System.currentTimeMillis() + sec * 1000L;
        deactivate();
        refresh();
        main.postDelayed(new Runnable() { public void run() { refresh(); } }, sec * 1000L + 200);
    }

    private void onFrame(Mat m) {
        if (!scanning) return;
        List<FaceEngine.Face> faces = engine.detect(m);
        boolean enrolled = engine.hasFaces(), ownerHere = false;
        FaceEngine.Face biggest = null;
        for (FaceEngine.Face f : faces) {
            if (enrolled) engine.identify(m, f);
            if (f.name != null) { knownBox = f.box; knownName = f.name; knownAt = System.currentTimeMillis(); }
            else if (knownBox != null && System.currentTimeMillis() - knownAt < 2000 && overlap(knownBox, f.box) > 0.6
                    && (f.vec == null || f.score > 0.2)) { f.name = knownName; knownBox = f.box; }
            if (f.name != null) ownerHere = true;
            if (biggest == null || f.box.area() > biggest.box.area()) biggest = f;
        }
        int strangers = 0, looking = 0;
        float strangerW = 0;
        String names = "";
        for (FaceEngine.Face f : faces) {
            if (f.name != null) { if (names.indexOf(f.name) < 0) names += f.name + " "; continue; }
            if (!enrolled && f == biggest) continue;
            strangers++;
            if (f.looking) looking++;
            strangerW = Math.max(strangerW, f.box.width);
        }
        if (enrolled && !ownerHere && !Store.b(this, "ownerAway")) { strangers = 0; looking = 0; }
        int trig = Store.i(this, "trigger");
        int n = trig == 0 ? looking : trig == 1 ? strangers : (faces.size() >= 2 ? faces.size() - 1 : 0);
        long now = System.currentTimeMillis();

        boolean approaching = false;
        if (Store.b(this, "approach") && strangerW > 0) {
            if (now - approachAt > 3000) { approachAt = now; approachW = strangerW; }
            else if (approachW > 0 && strangerW > approachW * 1.35f && now - lastApproachWarn > 8000) { approaching = true; lastApproachWarn = now; }
        }
        if (n > 0) {
            if (threatSince == 0) threatSince = now;
            lastThreat = now;
        } else if (now - lastThreat > 1500) threatSince = 0;
        final boolean activate = !threat && n > 0 && threatSince > 0 && now - threatSince >= Store.i(this, "delayMs") * 100L;
        final boolean clear = threat && n == 0 && now - lastThreat >= Store.i(this, "clearSec") * 1000L;

        boolean wantVideo = Store.b(this, "peekVideo") && granted(android.Manifest.permission.CAMERA);
        if ((activate || (threat && n > 0)) && (Store.b(this, "peekPhoto") || wantVideo) && now - lastPeekShot > 60000) {
            lastPeekShot = now;
            Mat c = m.clone();
            for (FaceEngine.Face f : faces) Imgproc.rectangle(c, f.box.tl(), f.box.br(), f.name != null ? new Scalar(0, 200, 0) : new Scalar(0, 0, 255), 3);
            File d = Store.newEvent(this, "Ekrana bakıldı", faces.size() + " yüz, " + looking + " yabancı bakıyor");
            if (Store.b(this, "peekPhoto")) Cam.save(c, new File(d, "bakan.jpg"));
            c.release();
            if (wantVideo) recordPeek(d); else finishPeek(d);
        }
        final int total = faces.size(), look = looking, cnt = n;
        final boolean appr = approaching;
        final String who = Store.b(this, "showOwner") ? names.trim() : "";
        main.post(new Runnable() { public void run() {
            if (me != GuardService.this || !scanning) return;
            if (look > 0) lookedAt = System.currentTimeMillis();
            // son bakıştan sonra 2 sn açık kalır, yanıp sönmesin
            if (Store.b(GuardService.this, "island") && (Store.i(GuardService.this, "islandShow") == 1 || threat || System.currentTimeMillis() - lookedAt < 2000))
                overlays.island(total, look, threat || cnt > 0, who);
            else overlays.hideIsland();
            if (appr) { overlays.toastBanner("⚠️ Biri yaklaşıyor", 2500); buzz(); }
            if (activate) activate(cnt, look);
            else if (threat && cnt > 0 && Store.b(GuardService.this, "banner")) overlays.banner(bannerText(cnt, look));
            if (clear) deactivate();
            setStatus(threat ? "Yabancı algılandı" : "Koruma açık");
        }});
    }

    private static double overlap(Rect a, Rect b) {
        double w = Math.min(a.x + a.width, b.x + b.width) - Math.max(a.x, b.x), h = Math.min(a.y + a.height, b.y + b.height) - Math.max(a.y, b.y);
        if (w <= 0 || h <= 0) return 0;
        return w * h / (a.area() + b.area() - w * h);
    }

    private void finishPeek(File d) {
        Gallery.export(this, d);
        if (Store.b(this, "peekMail")) Mail.queue(this, d);
    }
    /** Uyarı ekranda kalırken kamera kare akışından video kaydına geçer. */
    private void recordPeek(final File d) {
        busy = true;
        bg.postDelayed(new Runnable() { public void run() {
            scanning = false;
            boolean sound = Store.b(GuardService.this, "peekSound") && granted(android.Manifest.permission.RECORD_AUDIO);
            cam.video(new File(d, "video.mp4"), Store.i(GuardService.this, "peekSec"), sound, new Runnable() { public void run() {
                busy = false;
                finishPeek(d);
                refresh();
            }});
        }}, 400);
    }

    private String bannerText(int n, int looking) {
        return looking > 0 ? "👀 " + looking + " kişi ekranınıza bakıyor" : "👤 " + n + " yabancı görünüyor";
    }

    private void activate(int n, int looking) {
        threat = true;
        Store.countPeek(this);
        if (Store.b(this, "banner")) overlays.banner(bannerText(n, looking));
        overlays.cover(Store.i(this, "cover"));
        if (Store.b(this, "vibrate")) buzz();
        if (Store.b(this, "sound")) beep();
        if (Store.b(this, "hideNotif") && NotifService.me != null) NotifService.me.hideNow();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Store.b(this, "dnd") && nm.isNotificationPolicyAccessGranted()) {
            oldFilter = nm.getCurrentInterruptionFilter();
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
        }
        if (Store.b(this, "goHome")) {
            try { startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (Exception ignored) {}
        }
        if (Store.b(this, "lock")) AdminReceiver.lock(this);
    }
    private void deactivate() {
        if (oldFilter >= 0) {
            getSystemService(NotificationManager.class).setInterruptionFilter(oldFilter);
            oldFilter = -1;
        }
        if (!threat) return;
        threat = false;
        overlays.hideCover();
        overlays.hideBanner();
    }
    public boolean isThreat() { return threat; }

    public void buzz() {
        long[][] pat = {{0, 80}, {0, 120, 100, 120}, {0, 600}, {0, 100, 80, 100, 80, 100, 150, 300, 80, 300, 80, 300}};
        getSystemService(Vibrator.class).vibrate(VibrationEffect.createWaveform(pat[Store.i(this, "vibType")], -1));
    }
    private void beep() {
        final ToneGenerator t = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90);
        int[] tone = {ToneGenerator.TONE_PROP_BEEP, ToneGenerator.TONE_PROP_BEEP2, ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD};
        t.startTone(tone[Store.i(this, "soundType")], 800);
        main.postDelayed(new Runnable() { public void run() { t.release(); } }, 1200);
    }

    // ---------------- Hırsız kaydı ----------------
    public void capture(final String reason, final boolean media) {
        if (me != this) return;
        bg.post(new Runnable() {
            private boolean queued;
            public void run() {
            if (me != GuardService.this) return;
            if (busy) {
                if (!queued) { if (waiting) return; queued = waiting = true; }
                bg.postDelayed(this, 2000);
                return;
            }
            if (queued) waiting = false;
            busy = true;
            scanning = false;
            cam.close();
            main.post(new Runnable() { public void run() { deactivate(); overlays.hideIsland(); overlays.hideBanner(); } });
            final PowerManager.WakeLock w = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kalkan:kayit");
            w.acquire(180000);
            final File dir = Store.newEvent(GuardService.this, reason, Info.device(GuardService.this));
            final Location[] loc = {null};
            final LocationListener ll = Store.b(GuardService.this, "capLoc") ? locate(loc) : null;
            final List<Runnable> steps = new ArrayList<Runnable>();
            final Runnable next = new Runnable() { public void run() {
                if (!steps.isEmpty()) { steps.remove(0).run(); return; }
                if (ll != null) getSystemService(LocationManager.class).removeUpdates(ll);
                Store.append(new File(dir, "bilgi.txt"), "\n" + Info.location(GuardService.this, loc[0]));
                busy = false;
                Gallery.export(GuardService.this, dir);
                Mail.queue(GuardService.this, dir);
                w.release();
                refresh();
            }};
            boolean camOk = granted(android.Manifest.permission.CAMERA), micOk = granted(android.Manifest.permission.RECORD_AUDIO);
            final int sec = Store.i(GuardService.this, "recSec");
            boolean video = media && camOk && micOk && Store.b(GuardService.this, "capVideo");
            if (camOk && Store.b(GuardService.this, "capFront"))
                steps.add(new Runnable() { public void run() { cam.photo(true, new File(dir, "on.jpg"), next); } });
            if (camOk && Store.b(GuardService.this, "capBack"))
                steps.add(new Runnable() { public void run() { cam.photo(false, new File(dir, "arka.jpg"), next); } });
            if (video) steps.add(new Runnable() { public void run() { cam.video(new File(dir, "video.mp4"), sec, true, next); } });
            else if (media && micOk && Store.b(GuardService.this, "capAudio"))
                steps.add(new Runnable() { public void run() { audio(new File(dir, "ses.m4a"), sec, next); } });
            if (ll != null) steps.add(new Runnable() { public void run() { bg.postDelayed(next, loc[0] == null ? 12000 : 10); } });
            next.run();
        }});
    }

    private LocationListener locate(final Location[] out) {
        LocationManager lm = getSystemService(LocationManager.class);
        LocationListener l = new LocationListener() {
            public void onLocationChanged(Location x) { if (out[0] == null || x.getAccuracy() <= out[0].getAccuracy()) out[0] = x; }
            public void onStatusChanged(String p, int s, Bundle b) {}
            public void onProviderEnabled(String p) {}
            public void onProviderDisabled(String p) {}
        };
        try {
            for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER})
                if (lm.getAllProviders().contains(p)) lm.requestLocationUpdates(p, 1000, 0, l, thread.getLooper());
        } catch (SecurityException e) { return null; }
        return l;
    }

    private void audio(File out, int sec, final Runnable done) {
        final MediaRecorder r = new MediaRecorder();
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC);
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            r.setOutputFile(out.getAbsolutePath());
            r.prepare();
            r.start();
        } catch (Exception e) { r.release(); done.run(); return; }
        bg.postDelayed(new Runnable() { public void run() {
            try { r.stop(); } catch (Exception ignored) {}
            r.release();
            done.run();
        }}, sec * 1000L);
    }

    // ---------------- Alarm ----------------
    public void arm(boolean on) {
        Store.set(this, "armed", on);
        armedAt = System.currentTimeMillis() + (on ? Store.i(this, "armDelay") * 1000L : 0);
        baseAcc = null;
        wasNear = null;
        if (!on) sirenOff();
        stopSensors();
        refresh();
    }
    private void startSensors() {
        if (sensorsOn) return;
        sensorsOn = true;
        SensorManager s = getSystemService(SensorManager.class);
        Sensor a = s.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), p = s.getDefaultSensor(Sensor.TYPE_PROXIMITY);
        if (a != null && Store.b(this, "alarmMotion")) s.registerListener(this, a, SensorManager.SENSOR_DELAY_NORMAL);
        if (p != null && Store.b(this, "alarmPocket")) s.registerListener(this, p, SensorManager.SENSOR_DELAY_NORMAL);
    }
    private void stopSensors() {
        if (!sensorsOn) return;
        sensorsOn = false;
        getSystemService(SensorManager.class).unregisterListener(this);
    }
    @Override public void onAccuracyChanged(Sensor s, int a) {}
    @Override public void onSensorChanged(SensorEvent e) {
        if (!armed() || siren != null) return;
        if (e.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            if (baseAcc == null) { baseAcc = e.values.clone(); return; }
            double d = 0;
            for (int i = 0; i < 3; i++) d += (e.values[i] - baseAcc[i]) * (e.values[i] - baseAcc[i]);
            if (Math.sqrt(d) > 11 - Store.i(this, "motionSens")) alarm("Telefon hareket ettirildi");
        } else {
            boolean near = e.values[0] < Math.min(e.sensor.getMaximumRange(), 5);
            if (wasNear != null && wasNear && !near) alarm("Cepten çıkarıldı");
            wasNear = near;
        }
    }
    public void alarm(String why) {
        if (siren != null) return;
        sirenOn();
        capture(why, true);
    }
    public void sirenOn() {
        main.post(new Runnable() { public void run() {
            if (siren != null) return;
            try {
                AudioManager am = getSystemService(AudioManager.class);
                am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0);
                MediaPlayer p = new MediaPlayer();
                p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
                p.setDataSource(GuardService.this, android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI);
                p.setLooping(true);
                p.prepare();
                p.start();
                siren = p;
            } catch (Exception e) { android.util.Log.e("Kalkan", "siren", e); }
        }});
    }
    public void sirenOff() {
        if (siren != null) { siren.release(); siren = null; }
    }

    // ---------------- Kayıp modu ----------------
    private final Runnable lostReport = new Runnable() { public void run() {
        if (!Store.b(GuardService.this, "lost")) return;
        if (Store.b(GuardService.this, "lostPhoto")) capture("Kayıp modu raporu", false); else report("Kayıp modu konumu");
        main.postDelayed(this, Store.i(GuardService.this, "lostEvery") * 60000L);
    }};
    public void report(final String title) {
        if (me != this) return;
        final Location[] loc = {null};
        final LocationListener l = locate(loc);
        bg.postDelayed(new Runnable() { public void run() {
            if (l != null) getSystemService(LocationManager.class).removeUpdates(l);
            File d = Store.newEvent(GuardService.this, title, Info.device(GuardService.this) + "\n" + Info.location(GuardService.this, loc[0]));
            Mail.queue(GuardService.this, d);
        }}, 15000);
    }
    public void lost(boolean on) {
        Store.set(this, "lost", on);
        main.removeCallbacks(lostReport);
        if (on) {
            if (Store.b(this, "lostSiren")) sirenOn();
            showLost();
            AdminReceiver.lock(this);
            main.post(lostReport);
        } else sirenOff();
        refresh();
    }
    public void showLost() {
        try { startActivity(new Intent(this, LostActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception e) { android.util.Log.e("Kalkan", "kayip", e); }
    }

    private void checkSim() {
        if (!Store.b(this, "simWatch")) return;
        String now = getSystemService(TelephonyManager.class).getSimOperator();
        String old = Store.s(this, "sim");
        if (now == null || now.length() == 0) return;
        if (old.length() > 0 && !old.equals(now)) capture("SIM kart/operatör değişti", false);
        Store.set(this, "sim", now);
    }
}
