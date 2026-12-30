package com.gokhan.kalkan;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.util.Base64;
import java.io.*;
import javax.net.ssl.*;

/** SSL üzerinden küçük SMTP istemcisi. Gönderilemeyen olaylar "bekliyor" dosyasıyla sıraya alınır. */
public final class Mail {
    private Mail() {}
    private static final Object LOCK = new Object();

    public static boolean ready(Context c) {
        return Store.b(c, "mail") && Store.s(c, "mailUser").contains("@") && Store.secret(c, "mailPass").length() > 0;
    }

    /** Olay klasörünü gönderime işaretler ve bekleyenleri arka planda yollar. */
    public static void queue(Context c, File event) {
        if (event != null) Store.write(new File(event, "bekliyor"), "");
        flush(c);
    }
    public static void flush(Context c) {
        final Context app = c.getApplicationContext();
        if (!ready(app)) return;
        new Thread() { public void run() {
            synchronized (LOCK) {
                File[] ev = Store.events(app);
                int sent = 0;
                for (int i = ev.length - 1; i >= 0 && sent < 10; i--) {
                    File mark = new File(ev[i], "bekliyor");
                    if (!mark.exists()) continue;
                    try { sendEvent(app, ev[i]); mark.delete(); sent++; }
                    catch (Exception e) { Store.write(new File(app.getFilesDir(), "mailhata.txt"), Store.now() + " " + e.getMessage()); break; }
                }
            }
        }}.start();
    }

    private static boolean wifi(Context c) {
        ConnectivityManager m = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkCapabilities n = m.getNetworkCapabilities(m.getActiveNetwork());
        return n != null && n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
    }

    private static void sendEvent(Context c, File dir) throws Exception {
        String info = Store.read(new File(dir, "bilgi.txt"));
        String subject = "Gizlilik Kalkanı: " + info.split("\n")[0];
        File[] files = dir.listFiles();
        boolean attach = Store.b(c, "mailAttach") && (!Store.b(c, "mailWifi") || wifi(c));
        send(c, subject, info + "\n\n— " + Ui.SIGN, attach ? files : new File[0]);
    }

    public static void send(Context c, String subject, String body, File[] files) throws Exception {
        String user = Store.s(c, "mailUser").trim(), to = Store.s(c, "mailTo").trim();
        if (to.length() == 0) to = user;
        if (user.matches(".*[\\r\\n<>].*") || to.matches(".*[\\r\\n<>].*")) throw new IOException("Geçersiz adres");
        SSLSocket s = (SSLSocket) SSLSocketFactory.getDefault().createSocket(Store.s(c, "smtpHost").trim(), Integer.parseInt(Store.s(c, "smtpPort").trim()));
        try {
            s.setSoTimeout(30000);
            SSLParameters sp = s.getSSLParameters();
            sp.setEndpointIdentificationAlgorithm("HTTPS"); // sertifika adı doğrulaması
            s.setSSLParameters(sp);
            s.startHandshake();
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
            OutputStream out = new BufferedOutputStream(s.getOutputStream());
            expect(in, '2');
            cmd(out, in, "EHLO kalkan", '2');
            cmd(out, in, "AUTH LOGIN", '3');
            cmd(out, in, b64(user), '3');
            cmd(out, in, b64(Store.secret(c, "mailPass").replace(" ", "")), '2');
            cmd(out, in, "MAIL FROM:<" + user + ">", '2');
            for (String r : to.split(",")) cmd(out, in, "RCPT TO:<" + r.trim() + ">", '2');
            cmd(out, in, "DATA", '3');
            String bd = "kalkan" + System.currentTimeMillis();
            line(out, "From: <" + user + ">");
            line(out, "To: " + to);
            line(out, "Subject: =?UTF-8?B?" + b64(subject) + "?=");
            line(out, "MIME-Version: 1.0");
            line(out, "Content-Type: multipart/mixed; boundary=" + bd);
            line(out, "");
            line(out, "--" + bd);
            line(out, "Content-Type: text/plain; charset=UTF-8");
            line(out, "Content-Transfer-Encoding: base64");
            line(out, "");
            chunked(out, new ByteArrayInputStream(body.getBytes("UTF-8")));
            long total = 0;
            for (File f : files) {
                String n = f.getName();
                if (!(n.endsWith(".jpg") || n.endsWith(".mp4") || n.endsWith(".m4a"))) continue;
                if (total + f.length() > 18000000L) continue;
                total += f.length();
                line(out, "--" + bd);
                line(out, "Content-Type: application/octet-stream; name=" + n);
                line(out, "Content-Disposition: attachment; filename=" + n);
                line(out, "Content-Transfer-Encoding: base64");
                line(out, "");
                InputStream fi = new FileInputStream(f);
                chunked(out, fi);
                fi.close();
            }
            line(out, "--" + bd + "--");
            cmd(out, in, ".", '2');
            line(out, "QUIT");
            out.flush();
        } finally { s.close(); }
    }
    private static void chunked(OutputStream o, InputStream in) throws IOException {
        byte[] b = new byte[57];
        while (true) {
            int n = 0, k;
            while (n < 57 && (k = in.read(b, n, 57 - n)) > 0) n += k;
            if (n == 0) return;
            line(o, Base64.encodeToString(b, 0, n, Base64.NO_WRAP));
        }
    }
    private static String b64(String s) throws IOException { return Base64.encodeToString(s.getBytes("UTF-8"), Base64.NO_WRAP); }
    private static void line(OutputStream o, String s) throws IOException { o.write((s + "\r\n").getBytes("UTF-8")); }
    private static void cmd(OutputStream o, BufferedReader in, String s, char ok) throws IOException { line(o, s); o.flush(); expect(in, ok); }
    private static void expect(BufferedReader in, char ok) throws IOException {
        String l;
        do { l = in.readLine(); if (l == null) throw new IOException("Bağlantı kapandı"); } while (l.length() > 3 && l.charAt(3) == '-');
        if (l.length() == 0 || l.charAt(0) != ok) throw new IOException("Sunucu: " + l);
    }
}
