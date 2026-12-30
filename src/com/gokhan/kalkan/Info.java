package com.gokhan.kalkan;

import android.content.Context;
import android.location.Location;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Build;
import android.telephony.TelephonyManager;
import java.util.Locale;

public final class Info {
    private Info() {}
    public static String device(Context c) {
        BatteryManager b = c.getSystemService(BatteryManager.class);
        ConnectivityManager m = c.getSystemService(ConnectivityManager.class);
        NetworkCapabilities n = m.getNetworkCapabilities(m.getActiveNetwork());
        String net = n == null ? "yok" : n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi" : n.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "Mobil veri" : "var";
        TelephonyManager t = c.getSystemService(TelephonyManager.class);
        return "Cihaz: " + Build.MANUFACTURER + " " + Build.MODEL + " (Android " + Build.VERSION.RELEASE + ")"
                + "\nŞarj: %" + b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) + (b.isCharging() ? " (şarj oluyor)" : "")
                + "\nİnternet: " + net
                + "\nOperatör: " + t.getNetworkOperatorName() + " / SIM: " + t.getSimOperatorName();
    }
    public static String location(Context c, Location l) {
        String note = "";
        if (l == null) {
            try {
                LocationManager m = c.getSystemService(LocationManager.class);
                for (String p : m.getAllProviders()) {
                    Location x = m.getLastKnownLocation(p);
                    if (x != null && (l == null || x.getTime() > l.getTime())) l = x;
                }
            } catch (SecurityException e) { return "Konum: izin yok"; }
            if (l == null) return "Konum: alınamadı";
            note = " (son bilinen, " + ((System.currentTimeMillis() - l.getTime()) / 60000) + " dk önce)";
        }
        String xy = String.format(Locale.US, "%.6f,%.6f", l.getLatitude(), l.getLongitude());
        return "Konum" + note + ": " + xy + " (±" + (int) l.getAccuracy() + " m)\nHarita: https://maps.google.com/?q=" + xy;
    }
}
