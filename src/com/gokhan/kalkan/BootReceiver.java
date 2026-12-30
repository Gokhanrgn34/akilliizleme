package com.gokhan.kalkan;

import android.app.*;
import android.content.*;

/** Android 14+ açılışta kamerayı kendiliğinden başlatmaya izin vermez; dokunulacak bir bildirim gösterilir. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) return;
        if (!Store.b(c, "enabled") || !Store.b(c, "boot")) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("boot", "Açılış hatırlatması", NotificationManager.IMPORTANCE_HIGH));
        PendingIntent pi = PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class).putExtra("start", true), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        nm.notify(2, new Notification.Builder(c, "boot").setSmallIcon(R.drawable.ic_stat).setContentTitle("Koruma kapalı")
                .setContentText("Gizlilik Kalkanı'nı yeniden başlatmak için dokunun").setContentIntent(pi).setAutoCancel(true).build());
    }
}
