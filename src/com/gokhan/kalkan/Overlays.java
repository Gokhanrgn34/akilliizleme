package com.gokhan.kalkan;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

/** Diğer uygulamaların üstüne çizilenler: uyarı şeridi, örtü, kamera adası. Ana iş parçacığında çağrılır. */
public class Overlays {
    private final Context c; private final WindowManager wm; private final Handler h = new Handler(Looper.getMainLooper());
    private TextView banner; private View cover; private LinearLayout isle; private TextView left, right;
    public Overlays(Context c) { this.c = c; wm = c.getSystemService(WindowManager.class); }

    private int dp(int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    private WindowManager.LayoutParams lp(int w, int h, int gravity, boolean touchable) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | (touchable ? 0 : WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
                PixelFormat.TRANSLUCENT);
        p.gravity = gravity;
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        return p;
    }
    private GradientDrawable round(int color, int r) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(r)); return g; }
    private boolean allowed() { return Settings.canDrawOverlays(c); }
    private void remove(View v) { if (v != null) try { wm.removeView(v); } catch (Exception ignored) {} }

    public void banner(String text) {
        if (!allowed()) return;
        if (banner == null) {
            banner = new TextView(c);
            banner.setTextColor(Color.WHITE);
            banner.setTextSize(15);
            banner.setGravity(Gravity.CENTER);
            banner.setPadding(dp(18), dp(10), dp(18), dp(10));
            banner.setBackground(round(0xEEDC2626, 22));
            WindowManager.LayoutParams p = lp(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, false);
            p.alpha = 0.8f;
            p.y = dp(Store.i(c, "islandY") + Store.i(c, "islandH") + 14);
            wm.addView(banner, p);
        }
        banner.setText(text);
    }
    public void toastBanner(String text, int ms) {
        final boolean was = banner != null;
        banner(text);
        h.postDelayed(new Runnable() { public void run() { GuardService g = GuardService.me; if (!was && (g == null || !g.isThreat())) hideBanner(); } }, ms);
    }
    public void hideBanner() { remove(banner); banner = null; }

    public void cover(int mode) {
        hideCover();
        if (mode == 0 || !allowed()) return;
        int screen = c.getResources().getDisplayMetrics().heightPixels;
        if (mode == 3) {
            cover = new View(c);
            cover.setBackgroundColor(Color.BLACK);
            WindowManager.LayoutParams p = lp(-1, screen + dp(200), Gravity.TOP, false);
            p.alpha = Math.min(80, Store.i(c, "dim")) / 100f;
            wm.addView(cover, p);
        } else {
            TextView t = new TextView(c);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(18);
            t.setTextColor(Color.WHITE);
            t.setBackgroundColor(mode == 4 ? Color.BLACK : 0xFF0B1020);
            if (mode != 4) t.setText(Store.s(c, "coverText") + "\n\n(kapatmak için basılı tutun)\n\n" + Ui.SIGN);
            t.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) {
                if (GuardService.me != null) GuardService.me.pause(30);
                return true;
            }});
            cover = t;
            wm.addView(t, lp(-1, mode == 1 ? screen * Store.i(c, "topPct") / 100 : screen + dp(200), Gravity.TOP, true));
        }
        if (banner != null) { String s = banner.getText().toString(); hideBanner(); banner(s); }
    }
    public void hideCover() { remove(cover); cover = null; }

    public void island(int total, int looking, boolean danger, String who) {
        if (!allowed()) return;
        if (isle == null) {
            isle = new LinearLayout(c);
            isle.setGravity(Gravity.CENTER_VERTICAL);
            left = small(); right = small();
            isle.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
            isle.addView(new View(c), new LinearLayout.LayoutParams(dp(34), 1));
            isle.addView(right, new LinearLayout.LayoutParams(0, -2, 1));
            isle.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }});
            wm.addView(isle, islandParams());
        } else wm.updateViewLayout(isle, islandParams());
        GradientDrawable g = round(danger ? 0xFFB91C1C : 0xFF000000, 30);
        g.setStroke(dp(1), danger ? 0xFFFCA5A5 : 0xFF22C55E);
        isle.setBackground(g);
        left.setText(who.length() > 0 && !danger ? "✓ " + who : "👤 " + total);
        right.setText("👁 " + looking);
    }
    private WindowManager.LayoutParams islandParams() {
        WindowManager.LayoutParams p = lp(dp(Store.i(c, "islandW")), dp(Store.i(c, "islandH")), Gravity.TOP | Gravity.CENTER_HORIZONTAL, true);
        p.y = dp(Store.i(c, "islandY"));
        p.x = dp(Store.i(c, "islandX"));
        return p;
    }
    private TextView small() {
        TextView t = new TextView(c);
        t.setTextColor(Color.WHITE);
        t.setTextSize(12);
        t.setSingleLine();
        t.setGravity(Gravity.CENTER);
        return t;
    }
    public void hideIsland() { remove(isle); isle = null; }
    public void hideAll() { hideBanner(); hideCover(); hideIsland(); }
}
