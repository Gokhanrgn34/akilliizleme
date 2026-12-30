package com.gokhan.kalkan;

import android.app.Notification;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.*;

/** Tehlike anında özel bildirimleri erteler; istenirse gizli kodlu uzaktan komutları dinler. */
public class NotifService extends NotificationListenerService {
    public static volatile NotifService me;
    private long lastCmd;

    @Override public void onListenerConnected() { me = this; }
    @Override public void onListenerDisconnected() { me = null; }

    @Override public void onNotificationPosted(StatusBarNotification n) {
        if (n.getPackageName().equals(getPackageName())) return;
        remote(n);
        GuardService g = GuardService.me;
        if (g != null && g.isThreat() && Store.b(this, "hideNotif")) hide(n);
    }

    public void hideNow() {
        try {
            StatusBarNotification[] a = getActiveNotifications();
            if (a != null) for (StatusBarNotification n : a) hide(n);
        } catch (Exception e) { android.util.Log.e("Kalkan", "bildirim", e); }
    }

    private String text(StatusBarNotification n) {
        android.os.Bundle e = n.getNotification().extras;
        return e.getCharSequence(Notification.EXTRA_TITLE) + " " + e.getCharSequence(Notification.EXTRA_TEXT) + " " + e.getCharSequence(Notification.EXTRA_BIG_TEXT);
    }

    private void hide(StatusBarNotification n) {
        if (n.getPackageName().equals(getPackageName()) || !n.isClearable()) return;
        boolean yes = Store.i(this, "notifMode") == 1 || Arrays.asList(Store.s(this, "privateApps").split(",")).contains(n.getPackageName());
        if (!yes) {
            Locale tr = new Locale("tr");
            String t = text(n).toLowerCase(tr);
            for (String w : Store.s(this, "words").split(",")) {
                w = w.trim().toLowerCase(tr);
                if (w.length() > 1 && t.contains(w)) { yes = true; break; }
            }
        }
        if (yes) snoozeNotification(n.getKey(), Store.i(this, "snoozeSec") * 1000L);
    }

    private void remote(StatusBarNotification n) {
        GuardService g = GuardService.me;
        String code = Store.secret(this, "remoteCode").trim();
        if (g == null || !Store.b(this, "remote") || code.length() < 6) return;
        String t = text(n).toUpperCase(Locale.US).replace('İ', 'I').replace('ı', 'I');
        String key = "KALKAN " + code.toUpperCase(Locale.US).replace('İ', 'I') + " ";
        int i = t.indexOf(key);
        if (i < 0 || System.currentTimeMillis() - lastCmd < 30000) return;
        lastCmd = System.currentTimeMillis();
        String cmd = t.substring(i + key.length());
        cancelNotification(n.getKey());
        if (cmd.startsWith("KAYIP")) g.lost(true);
        else if (cmd.startsWith("ALARM")) g.alarm("Uzaktan alarm");
        else if (cmd.startsWith("KONUM")) g.report("Uzaktan konum isteği");
        else if (cmd.startsWith("DUR")) { g.lost(false); g.arm(false); }
    }
}
