package com.gokhan.kalkan;

import android.app.Activity;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import java.io.File;

public class EventActivity extends Activity {
    private MediaPlayer player;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.bars(this);
        final File d = new File(Store.eventsDir(this), new File(String.valueOf(getIntent().getStringExtra("id"))).getName());
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.bg(this));
        sv.setFitsSystemWindows(true);
        final LinearLayout l = Ui.col(this);
        int p = Ui.dp(this, 14);
        l.setPadding(p, p, p, p * 3);
        sv.addView(l);
        setContentView(sv);
        String info = Store.read(new File(d, "bilgi.txt"));
        TextView t = Ui.text(this, info, 14, Ui.fg(this));
        t.setTextIsSelectable(true);
        Ui.cardBox(this, l).addView(t);
        int at = info.indexOf("https://maps.google.com/?q=");
        if (at >= 0) {
            final String url = info.substring(at).split("\\s")[0];
            Ui.button(this, l, "🗺️ Haritada aç", true, new Runnable() { public void run() {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) {}
            }});
        }
        for (String n : new String[]{"on.jpg", "arka.jpg", "bakan.jpg"}) {
            File f = new File(d, n);
            if (!f.exists()) continue;
            ImageView v = new ImageView(this);
            v.setAdjustViewBounds(true);
            v.setImageBitmap(BitmapFactory.decodeFile(f.getAbsolutePath()));
            v.setPadding(0, p, 0, 0);
            l.addView(v);
        }
        final File vid = new File(d, "video.mp4");
        if (vid.exists()) {
            final VideoView v = new VideoView(this);
            v.setVideoPath(vid.getAbsolutePath());
            l.addView(v, new LinearLayout.LayoutParams(-1, Ui.dp(this, 360)));
            Ui.button(this, l, "▶ Videoyu oynat", false, new Runnable() { public void run() { v.seekTo(0); v.start(); } });
        }
        final File au = new File(d, "ses.m4a");
        if (au.exists()) Ui.button(this, l, "▶ Sesi dinle", false, new Runnable() { public void run() {
            try {
                if (player != null) player.release();
                player = new MediaPlayer();
                player.setDataSource(au.getAbsolutePath());
                player.prepare();
                player.start();
            } catch (Exception e) { Ui.toast(EventActivity.this, "Oynatılamadı"); }
        }});
        Ui.button(this, l, "📧 E-postayla gönder", false, new Runnable() { public void run() {
            if (!Mail.ready(EventActivity.this)) { Ui.toast(EventActivity.this, "Önce E-posta sekmesini ayarlayın"); return; }
            Mail.queue(EventActivity.this, d);
            Ui.toast(EventActivity.this, "Gönderime alındı");
        }});
        Ui.button(this, l, "Sil", false, new Runnable() { public void run() { Store.delete(d); finish(); } });
        l.addView(Ui.text(this, Ui.SIGN, 12, Ui.dim(this)));
    }
    @Override protected void onDestroy() { super.onDestroy(); if (player != null) player.release(); }
}
