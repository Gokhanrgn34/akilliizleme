package com.gokhan.kalkan;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.UserHandle;

public class AdminReceiver extends DeviceAdminReceiver {
    public static ComponentName name(Context c) { return new ComponentName(c, AdminReceiver.class); }
    public static boolean active(Context c) { return c.getSystemService(DevicePolicyManager.class).isAdminActive(name(c)); }
    public static void lock(Context c) { if (active(c)) c.getSystemService(DevicePolicyManager.class).lockNow(); }

    @Override public void onPasswordFailed(Context c, Intent i, UserHandle u) { wrong(c, "Yanlış ekran kilidi denemesi"); }
    @Override public void onPasswordSucceeded(Context c, Intent i, UserHandle u) { Store.set(c, "fails", 0); }

    /** Ekran kilidi ve uygulama PIN'i için ortak sayaç. */
    public static void wrong(Context c, String what) {
        int n = Store.i(c, "fails") + 1;
        Store.set(c, "fails", n);
        if (!Store.b(c, "intruder") || n < Store.i(c, "tries")) return;
        GuardService g = GuardService.me;
        if (g == null) {
            Store.newEvent(c, what + " (" + n + ")", "Koruma kapalı olduğu için fotoğraf alınamadı.\n" + Info.device(c) + "\n" + Info.location(c, null));
            return;
        }
        g.capture(what + " (" + n + ")", true);
        if (n >= 5 && Store.b(c, "lostAuto") && !Store.b(c, "lost")) g.lost(true);
    }
    @Override public CharSequence onDisableRequested(Context c, Intent i) {
        return "Gizlilik Kalkanı'nın yanlış şifre kaydı ve uzaktan kilidi devre dışı kalacak.";
    }
}
