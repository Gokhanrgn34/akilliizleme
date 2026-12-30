package com.gokhan.kalkan;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.*;
import java.security.*;
import java.text.SimpleDateFormat;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.*;

/** Ayarlar, şifreli değerler ve olay kayıtları. */
public final class Store {
    private Store() {}

    public static SharedPreferences p(Context c) { return c.getSharedPreferences("kalkan", 0); }

    public static boolean b(Context c, String k) { Object d = Defs.def(k); return p(c).getBoolean(k, d instanceof Boolean && (Boolean) d); }
    public static int i(Context c, String k) { Object d = Defs.def(k); return p(c).getInt(k, d instanceof Integer ? (Integer) d : 0); }
    public static String s(Context c, String k) { Object d = Defs.def(k); return p(c).getString(k, d instanceof String ? (String) d : ""); }
    public static void set(Context c, String k, Object v) {
        SharedPreferences.Editor e = p(c).edit();
        if (v instanceof Boolean) e.putBoolean(k, (Boolean) v);
        else if (v instanceof Integer) e.putInt(k, (Integer) v);
        else if (v instanceof Long) e.putLong(k, (Long) v);
        else e.putString(k, String.valueOf(v));
        e.apply();
    }

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias("kalkan")) {
            KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder("kalkan", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build());
            g.generateKey();
        }
        return (SecretKey) ks.getKey("kalkan", null);
    }
    public static void setSecret(Context c, String k, String v) {
        try {
            if (v == null || v.length() == 0) { p(c).edit().remove("sec_" + k).apply(); return; }
            Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.ENCRYPT_MODE, key());
            byte[] out = ci.doFinal(v.getBytes("UTF-8"));
            p(c).edit().putString("sec_" + k, Base64.encodeToString(ci.getIV(), 2) + ":" + Base64.encodeToString(out, 2)).apply();
        } catch (Exception e) { android.util.Log.e("Kalkan", "secret", e); }
    }
    public static String secret(Context c, String k) {
        try {
            String v = p(c).getString("sec_" + k, null);
            if (v == null) return "";
            String[] a = v.split(":");
            Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(a[0], 2)));
            return new String(ci.doFinal(Base64.decode(a[1], 2)), "UTF-8");
        } catch (Exception e) { return ""; }
    }

    public static String now() { return new SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.US).format(new Date()); }

    public static File eventsDir(Context c) { File f = new File(c.getFilesDir(), "olaylar"); f.mkdirs(); return f; }

    public static File newEvent(Context c, String type, String info) {
        File d = new File(eventsDir(c), String.valueOf(System.currentTimeMillis()));
        d.mkdirs();
        write(new File(d, "bilgi.txt"), type + "\n" + now() + "\n" + info);
        prune(c);
        return d;
    }
    public static File[] events(Context c) {
        File[] f = eventsDir(c).listFiles();
        if (f == null) return new File[0];
        Arrays.sort(f, Collections.reverseOrder());
        return f;
    }
    public static void delete(File f) {
        File[] k = f.listFiles();
        if (k != null) for (File x : k) delete(x);
        f.delete();
    }
    private static void prune(Context c) {
        File[] f = events(c);
        for (int n = i(c, "maxEvents"); n < f.length; n++) delete(f[n]);
    }
    public static void write(File f, String s) {
        try { FileOutputStream o = new FileOutputStream(f); o.write(s.getBytes("UTF-8")); o.close(); } catch (IOException ignored) {}
    }
    public static void append(File f, String s) { write(f, read(f) + s); }
    public static String read(File f) {
        try {
            byte[] b = new byte[(int) f.length()];
            DataInputStream in = new DataInputStream(new FileInputStream(f));
            in.readFully(b); in.close();
            return new String(b, "UTF-8");
        } catch (IOException e) { return ""; }
    }

    // Kayıtlı yüzler: [{ad, v:[[128 sayı]...]}]
    public static JSONArray faces(Context c) {
        try { return new JSONArray(p(c).getString("faces", "[]")); } catch (JSONException e) { return new JSONArray(); }
    }
    public static void saveFaces(Context c, JSONArray a) { p(c).edit().putString("faces", a.toString()).apply(); }

    public static void countPeek(Context c) {
        String day = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        SharedPreferences s = p(c);
        int today = day.equals(s.getString("peekDay", "")) ? s.getInt("peekToday", 0) : 0;
        s.edit().putString("peekDay", day).putInt("peekToday", today + 1).putInt("peekTotal", s.getInt("peekTotal", 0) + 1).apply();
    }
    public static int peekToday(Context c) {
        String day = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        return day.equals(p(c).getString("peekDay", "")) ? p(c).getInt("peekToday", 0) : 0;
    }
}
