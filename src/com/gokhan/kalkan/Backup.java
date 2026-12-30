package com.gokhan.kalkan;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.io.*;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONObject;

/** Parolayla şifreli yedek: "GKY1" + tuz(16) + iv(12) + AES-GCM(JSON). */
public final class Backup {
    private Backup() {}
    private static final String[] SECRETS = {"pin", "mailPass", "remoteCode"};
    private static final String STATE = ",enabled,armed,lost,fails,sim,peekDay,peekToday,peekTotal,";

    private static boolean wanted(String k) { return !k.startsWith("sec_") && STATE.indexOf("," + k + ",") < 0; }

    private static Cipher cipher(int mode, String pass, byte[] salt, byte[] iv) throws Exception {
        byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(pass.toCharArray(), salt, 120000, 256)).getEncoded();
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        return c;
    }

    public static void save(Context c, Uri to, String pass) throws Exception {
        JSONObject set = new JSONObject(), sec = new JSONObject();
        for (Map.Entry<String, ?> e : Store.p(c).getAll().entrySet())
            if (wanted(e.getKey())) set.put(e.getKey(), e.getValue());
        for (String k : SECRETS) sec.put(k, Store.secret(c, k));
        byte[] salt = new byte[16], iv = new byte[12];
        SecureRandom r = new SecureRandom();
        r.nextBytes(salt); r.nextBytes(iv);
        byte[] data = cipher(Cipher.ENCRYPT_MODE, pass, salt, iv).doFinal(new JSONObject().put("ayar", set).put("gizli", sec).toString().getBytes("UTF-8"));
        OutputStream o = c.getContentResolver().openOutputStream(to, "wt");
        o.write("GKY1".getBytes("UTF-8")); o.write(salt); o.write(iv); o.write(data);
        o.close();
    }

    public static void load(Context c, Uri from, String pass) throws Exception {
        InputStream in = c.getContentResolver().openInputStream(from);
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        byte[] b = new byte[65536]; int k;
        while ((k = in.read(b)) > 0) { all.write(b, 0, k); if (all.size() > 5000000) throw new IOException("çok büyük"); }
        in.close();
        byte[] a = all.toByteArray();
        if (a.length < 48 || !"GKY1".equals(new String(a, 0, 4, "UTF-8"))) throw new IOException("yedek değil");
        byte[] plain = cipher(Cipher.DECRYPT_MODE, pass, Arrays.copyOfRange(a, 4, 20), Arrays.copyOfRange(a, 20, 32)).doFinal(a, 32, a.length - 32);
        JSONObject j = new JSONObject(new String(plain, "UTF-8"));
        JSONObject set = j.getJSONObject("ayar"), sec = j.getJSONObject("gizli");
        SharedPreferences.Editor ed = Store.p(c).edit();
        for (java.util.Iterator<String> it = set.keys(); it.hasNext(); ) {
            String key = it.next();
            if (!wanted(key)) continue;
            Object v = set.get(key);
            if (v instanceof Boolean) ed.putBoolean(key, (Boolean) v);
            else if (v instanceof Integer) ed.putInt(key, (Integer) v);
            else if (v instanceof String) ed.putString(key, (String) v);
        }
        ed.apply();
        for (String key : SECRETS) Store.setSecret(c, key, sec.optString(key));
    }
}
