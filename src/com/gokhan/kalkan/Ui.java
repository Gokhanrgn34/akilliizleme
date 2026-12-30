package com.gokhan.kalkan;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.*;
import android.widget.*;

/** Temalar ve ortak arayüz parçaları. */
public final class Ui {
    private Ui() {}
    public static final String[] THEMES = {"Gece Mavisi", "AMOLED Siyah", "Açık", "Zümrüt", "Mor Neon", "Kızıl Alarm", "Altın", "Okyanus", "Gül", "Matrix", "Gri Titanyum", "Gün Batımı", "Koyu"};
    public static final String SIGN = "Bu uygulama Gökhan Ergün tarafından yapılmıştır";
    // arka plan, kart, yazı, soluk yazı, vurgu
    private static final int[][] C = {
            {0xFF0B1020, 0xFF17203A, 0xFFF1F5F9, 0xFF94A3B8, 0xFF38BDF8},
            {0xFF000000, 0xFF111111, 0xFFFFFFFF, 0xFF9CA3AF, 0xFF22C55E},
            {0xFFF1F5F9, 0xFFFFFFFF, 0xFF0F172A, 0xFF64748B, 0xFF2563EB},
            {0xFF04140F, 0xFF0C2A20, 0xFFECFDF5, 0xFF86C7AC, 0xFF10B981},
            {0xFF120A24, 0xFF22143F, 0xFFF5F3FF, 0xFFB4A5D8, 0xFFC084FC},
            {0xFF1A0608, 0xFF2E0E12, 0xFFFEF2F2, 0xFFD6A1A6, 0xFFF43F5E},
            {0xFF15110A, 0xFF262014, 0xFFFEF9E7, 0xFFC8B98E, 0xFFEAB308},
            {0xFF031B26, 0xFF0A3143, 0xFFECFEFF, 0xFF8FC3D3, 0xFF06B6D4},
            {0xFFFFF1F5, 0xFFFFFFFF, 0xFF4A0E22, 0xFF9D6072, 0xFFE11D72},
            {0xFF000800, 0xFF031603, 0xFFCCFFCC, 0xFF5FAF5F, 0xFF00E640},
            {0xFF1C1E22, 0xFF2A2D33, 0xFFF3F4F6, 0xFFA8ADB7, 0xFFCBD5E1},
            {0xFF1F0F1A, 0xFF35182A, 0xFFFFF7ED, 0xFFD9A8A0, 0xFFFB923C},
            {0xFF121212, 0xFF1E1E1E, 0xFFE6E6E6, 0xFF9A9A9A, 0xFF8AB4F8}};

    private static int index(Context c) {
        boolean night = (c.getResources().getConfiguration().uiMode & 0x30) == 0x20;
        if (Store.b(c, "autoDark") && night) return C.length - 1;
        return Math.max(0, Math.min(C.length - 1, Store.i(c, "theme")));
    }
    private static int[] t(Context c) { return C[index(c)]; }
    public static int bg(Context c) { return t(c)[0]; }
    public static int card(Context c) { return t(c)[1]; }
    public static int fg(Context c) { return t(c)[2]; }
    public static int dim(Context c) { return t(c)[3]; }
    public static int accent(Context c) { return t(c)[4]; }
    public static boolean light(Context c) { return index(c) == 2 || index(c) == 8; }
    public static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    public static GradientDrawable round(Context c, int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, Store.i(c, "corner")));
        return g;
    }
    public static TextView text(Context c, String s, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp * (Store.i(c, "fontPct") / 100f));
        t.setTextColor(color);
        return t;
    }
    public static TextView title(Context c, String s) {
        TextView t = text(c, s, 14, accent(c));
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(c, 6), dp(c, 16), 0, dp(c, 4));
        return t;
    }
    public static LinearLayout col(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    public static LinearLayout cardBox(Context c, LinearLayout parent) {
        LinearLayout l = col(c);
        l.setBackground(round(c, card(c)));
        int p = dp(c, 14);
        l.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(c, 8);
        parent.addView(l, lp);
        return l;
    }
    public static Button button(Context c, LinearLayout parent, String s, boolean primary, final Runnable r) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(primary ? bg(c) : fg(c));
        GradientDrawable g = round(c, primary ? accent(c) : card(c));
        if (!primary) g.setStroke(dp(c, 1), accent(c));
        b.setBackground(g);
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(c, 8);
        parent.addView(b, lp);
        return b;
    }
    public static EditText input(Context c, String value, boolean password) {
        EditText e = new EditText(c);
        e.setText(value);
        e.setTextColor(fg(c));
        e.setHintTextColor(dim(c));
        e.setSingleLine();
        e.setBackgroundTintList(ColorStateList.valueOf(accent(c)));
        if (password) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }
    public static void toast(Context c, String s) { Toast.makeText(c, s, Toast.LENGTH_LONG).show(); }

    public static void bars(Activity a) {
        Window w = a.getWindow();
        w.setStatusBarColor(bg(a));
        w.setNavigationBarColor(bg(a));
        w.getDecorView().setSystemUiVisibility(light(a) ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
    }
}
