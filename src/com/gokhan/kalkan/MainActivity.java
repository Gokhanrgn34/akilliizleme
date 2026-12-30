package com.gokhan.kalkan;

import android.app.*;
import android.app.admin.DevicePolicyManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.*;
import org.json.JSONArray;

public class MainActivity extends Activity {
    private static final String[][] TABS = {{"panel", "Panel"}, {"kalkan", "Kalkan"}, {"yuzler", "Yüzler"}, {"guvenlik", "Güvenlik"},
            {"eposta", "E-posta"}, {"kayit", "Kayıtlar"}, {"izin", "İzinler"}, {"gorunum", "Görünüm"}, {"yedek", "Yedek"}};
    private String page = "panel";
    private LinearLayout body;
    private ScrollView scroll;
    private boolean unlocked, asking;
    private long leftAt;
    private final Handler h = new Handler();
    private TextView statusView;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) page = b.getString("page", "panel");
        build();
        if (b == null) splash();
    }
    private void splash() {
        final LinearLayout s = Ui.col(this);
        s.setGravity(Gravity.CENTER);
        s.setBackgroundColor(Ui.bg(this));
        s.setClickable(true);
        String[] lines = {"🛡️", "Akıllı Gizlilik Kalkanı", Ui.SIGN};
        int[] size = {64, 22, 15};
        for (int i = 0; i < 3; i++) {
            TextView t = Ui.text(this, lines[i], size[i], i == 2 ? Ui.accent(this) : Ui.fg(this));
            t.setGravity(Gravity.CENTER);
            t.setPadding(40, 16, 40, 16);
            s.addView(t);
        }
        addContentView(s, new ViewGroup.LayoutParams(-1, -1));
        h.postDelayed(new Runnable() { public void run() { ((ViewGroup) s.getParent()).removeView(s); } }, 1800);
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putString("page", page); }
    @Override protected void onStop() { super.onStop(); leftAt = SystemClock.elapsedRealtime(); }

    @Override protected void onResume() {
        super.onResume();
        if (picking) { picking = false; leftAt = 0; }
        if (leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > 30000) unlocked = false;
        if (!unlocked && Store.secret(this, "pin").length() > 0) askPin(); else unlocked = true;
        if (unlocked) afterUnlock();
        render();
        h.post(poll);
    }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(poll); }
    private final Runnable poll = new Runnable() { public void run() {
        if (statusView != null) statusView.setText(GuardService.status);
        h.postDelayed(this, 1000);
    }};

    private void afterUnlock() {
        if (GuardService.me == null && Store.b(this, "enabled") && has(android.Manifest.permission.CAMERA)) GuardService.start(this);
    }

    private void askPin() {
        if (asking) return;
        asking = true;
        body.setVisibility(View.INVISIBLE);
        final EditText e = Ui.input(this, "", true);
        e.setTextColor(0xFF888888);
        final AlertDialog d = new AlertDialog.Builder(this).setTitle("Uygulama PIN'i").setMessage(Ui.SIGN).setView(e).setCancelable(false)
                .setPositiveButton("Aç", null).setNegativeButton("Çık", null).create();
        d.setOnShowListener(new DialogInterface.OnShowListener() { public void onShow(DialogInterface x) {
            d.getButton(-1).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (e.getText().toString().equals(Store.secret(MainActivity.this, "pin"))) {
                    unlocked = true; asking = false; Store.set(MainActivity.this, "fails", 0);
                    d.dismiss(); body.setVisibility(View.VISIBLE); afterUnlock(); render();
                } else {
                    e.setText("");
                    Ui.toast(MainActivity.this, "Yanlış PIN");
                    AdminReceiver.wrong(MainActivity.this, "Uygulama PIN'i yanlış girildi");
                }
            }});
            d.getButton(-2).setOnClickListener(new View.OnClickListener() { public void onClick(View v) { asking = false; d.dismiss(); finish(); } });
        }});
        d.show();
    }

    private void build() {
        Ui.bars(this);
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.bg(this));
        root.setFitsSystemWindows(true);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout bar = new LinearLayout(this);
        for (final String[] t : TABS) {
            TextView v = Ui.text(this, t[1], 14, t[0].equals(page) ? Ui.bg(this) : Ui.fg(this));
            v.setBackground(Ui.round(this, t[0].equals(page) ? Ui.accent(this) : Ui.card(this)));
            v.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
            v.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { page = t[0]; build(); render(); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMargins(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 4));
            bar.addView(v, lp);
        }
        hs.addView(bar);
        root.addView(hs);
        scroll = new ScrollView(this);
        body = Ui.col(this);
        body.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), Ui.dp(this, 40));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    private void render() {
        body.removeAllViews();
        statusView = null;
        if (!unlocked) return;
        if (page.equals("panel")) panel();
        else if (page.equals("yuzler")) faces();
        else if (page.equals("guvenlik")) security();
        else if (page.equals("eposta")) mail();
        else if (page.equals("kayit")) events();
        else if (page.equals("izin")) perms();
        else if (page.equals("gorunum")) themes();
        else if (page.equals("yedek")) backup();
        settings(page);
        TextView sign = Ui.text(this, "✍️ " + Ui.SIGN, 12, Ui.dim(this));
        sign.setGravity(Gravity.CENTER);
        sign.setPadding(0, Ui.dp(this, 24), 0, 0);
        body.addView(sign);
    }

    // ---------------- Panel ----------------
    private void panel() {
        boolean on = GuardService.me != null;
        LinearLayout c = Ui.cardBox(this, body);
        TextView big = Ui.text(this, on ? "🛡️" : "💤", 56, Ui.fg(this));
        big.setGravity(Gravity.CENTER);
        c.addView(big);
        statusView = Ui.text(this, GuardService.status, 20, Ui.fg(this));
        statusView.setGravity(Gravity.CENTER);
        c.addView(statusView);
        TextView st = Ui.text(this, "Bugün " + Store.peekToday(this) + " kez, toplam " + Store.p(this).getInt("peekTotal", 0) + " kez gizlilik uyarısı", 13, Ui.dim(this));
        st.setGravity(Gravity.CENTER);
        c.addView(st);
        Ui.button(this, c, on ? "Korumayı durdur" : "Korumayı başlat", true, new Runnable() { public void run() {
            if (GuardService.me != null) GuardService.stop(MainActivity.this);
            else if (!has(android.Manifest.permission.CAMERA)) { page = "izin"; build(); Ui.toast(MainActivity.this, "Önce izinleri verin"); }
            else GuardService.start(MainActivity.this);
            later();
        }});
        toggle(body, "shield", "Yüz algılama kalkanı", "Arkadan bakanları tara", true);
        final boolean armed = Store.b(this, "armed"), lost = Store.b(this, "lost");
        Ui.button(this, body, armed ? "🔕 Alarmı kapat" : "🚨 Alarmı kur", false, new Runnable() { public void run() {
            if (need()) return;
            GuardService.me.arm(!armed);
            Ui.toast(MainActivity.this, armed ? "Alarm kapatıldı" : Store.i(MainActivity.this, "armDelay") + " sn sonra kurulacak. Alarm türlerini Güvenlik sekmesinden seçin.");
            later();
        }});
        Ui.button(this, body, lost ? "✅ Kayıp modunu kapat" : "📍 Kayıp modunu aç", false, new Runnable() { public void run() {
            if (need()) return;
            if (!lost && Store.secret(MainActivity.this, "pin").length() == 0) { Ui.toast(MainActivity.this, "Önce Güvenlik sekmesinden PIN belirleyin"); return; }
            GuardService.me.lost(!lost);
            later();
        }});
        Ui.button(this, body, "Uyarıyı dene (3 sn)", false, new Runnable() { public void run() {
            if (!Settings.canDrawOverlays(MainActivity.this)) { Ui.toast(MainActivity.this, "Üstte gösterme izni gerekli"); return; }
            final Overlays o = new Overlays(MainActivity.this);
            o.banner("👀 2 kişi ekranınıza bakıyor");
            o.island(3, 2, true, "");
            o.cover(Store.i(MainActivity.this, "cover"));
            h.postDelayed(new Runnable() { public void run() { o.hideAll(); } }, 3000);
        }});
    }
    private boolean need() {
        if (GuardService.me != null) return false;
        Ui.toast(this, "Önce korumayı başlatın");
        return true;
    }
    private void later() { h.postDelayed(new Runnable() { public void run() { render(); } }, 700); }

    // ---------------- Ayar listesi ----------------
    private void settings(String p) {
        LinearLayout box = null;
        for (final Defs.D d : Defs.ALL) {
            if (!d.page.equals(p)) continue;
            if (d.type == Defs.HEADER) { body.addView(Ui.title(this, d.title)); box = null; continue; }
            if (box == null) box = Ui.cardBox(this, body);
            if (d.type == Defs.SWITCH) toggle(box, d.key, d.title, d.desc, false);
            else if (d.type == Defs.SLIDER) slider(box, d);
            else if (d.type == Defs.CHOICE) choice(box, d);
            else text(box, d);
        }
        if (p.equals("kalkan")) Ui.button(this, body, "Gizlenecek uygulamaları seç", false, new Runnable() { public void run() { pickApps(); } });
    }
    private void changed(String key) {
        GuardService g = GuardService.me;
        if (g != null) g.reload();
    }
    private void toggle(LinearLayout parent, final String key, String title, String desc, boolean card) {
        LinearLayout box = card ? Ui.cardBox(this, parent) : parent;
        Switch s = new Switch(this);
        s.setText(title);
        s.setTextColor(Ui.fg(this));
        s.setTextSize(15 * Store.i(this, "fontPct") / 100f);
        s.setChecked(Store.b(this, key));
        ColorStateList on = new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{Ui.accent(this), Ui.dim(this)});
        s.setThumbTintList(on);
        s.setTrackTintList(on);
        s.setPadding(0, Ui.dp(this, 8), 0, 0);
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean v) {
            Store.set(MainActivity.this, key, v); changed(key);
        }});
        box.addView(s);
        if (desc != null) box.addView(Ui.text(this, desc, 12, Ui.dim(this)));
    }
    private void slider(LinearLayout box, final Defs.D d) {
        final TextView t = Ui.text(this, d.title + ": " + Store.i(this, d.key), 15, Ui.fg(this));
        t.setPadding(0, Ui.dp(this, 10), 0, 0);
        box.addView(t);
        if (d.desc != null) box.addView(Ui.text(this, d.desc, 12, Ui.dim(this)));
        SeekBar s = new SeekBar(this);
        s.setMax(d.max - d.min);
        s.setProgress(Store.i(this, d.key) - d.min);
        s.setThumbTintList(ColorStateList.valueOf(Ui.accent(this)));
        s.setProgressTintList(ColorStateList.valueOf(Ui.accent(this)));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar x, int v, boolean user) { if (user) { Store.set(MainActivity.this, d.key, v + d.min); t.setText(d.title + ": " + (v + d.min)); } }
            public void onStartTrackingTouch(SeekBar x) {}
            public void onStopTrackingTouch(SeekBar x) { changed(d.key); if (d.page.equals("gorunum")) { build(); render(); } }
        });
        box.addView(s);
    }
    private void choice(final LinearLayout box, final Defs.D d) {
        final TextView t = Ui.text(this, d.title + "\n▸ " + d.opts[Store.i(this, d.key)], 15, Ui.fg(this));
        t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
        t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            new AlertDialog.Builder(MainActivity.this).setTitle(d.title).setSingleChoiceItems(d.opts, Store.i(MainActivity.this, d.key), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface x, int w) {
                    Store.set(MainActivity.this, d.key, w); t.setText(d.title + "\n▸ " + d.opts[w]); changed(d.key); x.dismiss();
                }
            }).show();
        }});
        box.addView(t);
        if (d.desc != null) box.addView(Ui.text(this, d.desc, 12, Ui.dim(this)));
    }
    private void text(LinearLayout box, final Defs.D d) {
        TextView t = Ui.text(this, d.title, 13, Ui.dim(this));
        t.setPadding(0, Ui.dp(this, 10), 0, 0);
        box.addView(t);
        EditText e = Ui.input(this, Store.s(this, d.key), false);
        if (d.desc != null) e.setHint(d.desc);
        e.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) { Store.set(MainActivity.this, d.key, s.toString()); }
        });
        box.addView(e);
    }
    private void secret(final String key, final String title, final String hint, final int min) {
        LinearLayout c = Ui.cardBox(this, body);
        c.addView(Ui.text(this, title + (Store.secret(this, key).length() > 0 ? "  ✓ kayıtlı" : ""), 15, Ui.fg(this)));
        final EditText e = Ui.input(this, "", true);
        e.setHint(hint);
        c.addView(e);
        Ui.button(this, c, "Kaydet (boş kaydederseniz silinir)", false, new Runnable() { public void run() {
            String v = e.getText().toString().trim();
            if (v.length() > 0 && v.length() < min) { Ui.toast(MainActivity.this, "En az " + min + " karakter"); return; }
            Store.setSecret(MainActivity.this, key, v);
            render();
        }});
    }

    private void pickApps() {
        List<ResolveInfo> l = getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        final TreeMap<String, String> m = new TreeMap<String, String>();
        for (ResolveInfo r : l) m.put(r.loadLabel(getPackageManager()) + "\u0000" + r.activityInfo.packageName, r.activityInfo.packageName);
        final CharSequence[] names = new CharSequence[m.size()];
        final String[] pkgs = new String[m.size()];
        final boolean[] sel = new boolean[m.size()];
        final Set<String> cur = new HashSet<String>(Arrays.asList(Store.s(this, "privateApps").split(",")));
        int i = 0;
        for (Map.Entry<String, String> e : m.entrySet()) {
            names[i] = e.getKey().substring(0, e.getKey().indexOf('\u0000'));
            pkgs[i] = e.getValue();
            sel[i] = cur.contains(pkgs[i]);
            i++;
        }
        new AlertDialog.Builder(this).setTitle("Bildirimleri gizlenecek uygulamalar").setMultiChoiceItems(names, sel, new DialogInterface.OnMultiChoiceClickListener() {
            public void onClick(DialogInterface d, int w, boolean c) { sel[w] = c; }
        }).setPositiveButton("Kaydet", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
            StringBuilder b = new StringBuilder();
            for (int k = 0; k < pkgs.length; k++) if (sel[k]) b.append(pkgs[k]).append(',');
            Store.set(MainActivity.this, "privateApps", b.toString());
        }}).show();
    }

    // ---------------- Yüzler ----------------
    private void faces() {
        LinearLayout c = Ui.cardBox(this, body);
        c.addView(Ui.text(this, "Kendi yüzünüzü kaydedin; kayıtlı olmayan herkes yabancı sayılır. Güvendiğiniz kişileri de ekleyebilirsiniz. Gözlüklü ve gözlüksüz ayrı ayrı kaydetmek tanımayı güçlendirir.", 13, Ui.dim(this)));
        Ui.button(this, c, "➕ Yüz kaydet", true, new Runnable() { public void run() {
            if (!has(android.Manifest.permission.CAMERA)) { Ui.toast(MainActivity.this, "Kamera izni gerekli"); return; }
            final EditText e = Ui.input(MainActivity.this, Store.faces(MainActivity.this).length() == 0 ? "Ben" : "", false);
            e.setTextColor(0xFF888888);
            new AlertDialog.Builder(MainActivity.this).setTitle("Kişinin adı").setView(e).setPositiveButton("Devam", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    String n = e.getText().toString().trim();
                    if (n.length() > 0) startActivity(new Intent(MainActivity.this, EnrollActivity.class).putExtra("ad", n));
                }
            }).setNegativeButton("Vazgeç", null).show();
        }});
        final JSONArray a = Store.faces(this);
        for (int i = 0; i < a.length(); i++) {
            final int idx = i;
            LinearLayout r = Ui.cardBox(this, body);
            r.addView(Ui.text(this, "🙂 " + a.optJSONObject(i).optString("ad") + "  (" + a.optJSONObject(i).optJSONArray("v").length() + " örnek)", 16, Ui.fg(this)));
            Ui.button(this, r, "Sil", false, new Runnable() { public void run() {
                a.remove(idx); Store.saveFaces(MainActivity.this, a); changed("faces"); render();
            }});
        }
    }

    // ---------------- Güvenlik ----------------
    private void security() {
        secret("pin", "Uygulama PIN'i", "En az 4 karakter", 4);
        secret("remoteCode", "Uzaktan komut kodu", "En az 6 karakter, kimseye söylemeyin", 6);
        Ui.button(this, body, "Hırsız kaydını şimdi dene", false, new Runnable() { public void run() {
            if (need()) return;
            GuardService.me.capture("Deneme kaydı", true);
            Ui.toast(MainActivity.this, "Kayıt alınıyor; bitince Kayıtlar sekmesinde görünür");
        }});
    }

    private void mail() {
        LinearLayout c = Ui.cardBox(this, body);
        c.addView(Ui.text(this, "Gmail için: Google Hesabı → Güvenlik → 2 Adımlı Doğrulama → Uygulama şifreleri. Oradaki 16 haneli şifreyi aşağıya yazın; normal şifreniz çalışmaz.", 13, Ui.dim(this)));
        String err = Store.read(new File(getFilesDir(), "mailhata.txt"));
        if (err.length() > 0) c.addView(Ui.text(this, "Son hata: " + err, 12, 0xFFF87171));
        secret("mailPass", "Uygulama şifresi", "16 haneli şifre", 8);
        Ui.button(this, body, "Deneme e-postası gönder", true, new Runnable() { public void run() {
            if (!Mail.ready(MainActivity.this)) { Ui.toast(MainActivity.this, "Gönderimi açın, adresi ve şifreyi kaydedin"); return; }
            new Thread() { public void run() {
                String m;
                try { Mail.send(MainActivity.this, "Gizlilik Kalkanı deneme", "E-posta ayarlarınız çalışıyor.\n" + Info.device(MainActivity.this), new File[0]); m = "Gönderildi ✓"; new File(getFilesDir(), "mailhata.txt").delete(); }
                catch (Exception e) { m = "Gönderilemedi: " + e.getMessage(); }
                final String msg = m;
                h.post(new Runnable() { public void run() { Ui.toast(MainActivity.this, msg); } });
            }}.start();
        }});
    }

    // ---------------- Kayıtlar ----------------
    private void events() {
        final File[] ev = Store.events(this);
        if (ev.length == 0) { Ui.cardBox(this, body).addView(Ui.text(this, "Henüz kayıt yok.", 15, Ui.dim(this))); return; }
        for (final File d : ev) {
            String[] l = Store.read(new File(d, "bilgi.txt")).split("\n");
            LinearLayout r = Ui.cardBox(this, body);
            r.addView(Ui.text(this, l[0], 15, Ui.fg(this)));
            String extra = "";
            if (new File(d, "on.jpg").exists() || new File(d, "bakan.jpg").exists() || new File(d, "arka.jpg").exists()) extra += " 📷";
            if (new File(d, "video.mp4").exists()) extra += " 🎬";
            if (new File(d, "ses.m4a").exists()) extra += " 🎙";
            r.addView(Ui.text(this, (l.length > 1 ? l[1] : "") + extra, 12, Ui.dim(this)));
            r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, EventActivity.class).putExtra("id", d.getName()));
            }});
        }
        Ui.button(this, body, "Tüm kayıtları sil", false, new Runnable() { public void run() {
            new AlertDialog.Builder(MainActivity.this).setMessage("Tüm kayıtlar silinsin mi?").setPositiveButton("Sil", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface x, int w) { for (File d : ev) Store.delete(d); render(); }
            }).setNegativeButton("Vazgeç", null).show();
        }});
    }

    // ---------------- İzinler ----------------
    private boolean has(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }
    private void perm(String title, String why, boolean ok, final Runnable ask) {
        LinearLayout c = Ui.cardBox(this, body);
        c.addView(Ui.text(this, (ok ? "✅ " : "⬜ ") + title, 16, Ui.fg(this)));
        c.addView(Ui.text(this, why, 12, Ui.dim(this)));
        if (!ok) Ui.button(this, c, "İzin ver", true, ask);
    }
    private void open(Intent i) {
        try { startActivity(i); } catch (Exception e) { startActivity(appInfo()); }
    }
    private Intent appInfo() { return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())); }
    private void perms() {
        LinearLayout c = Ui.cardBox(this, body);
        c.addView(Ui.text(this, "APK dışarıdan kurulduğu için bazı izinler gri görünebilir: Uygulama bilgisi → sağ üstteki ⋮ → \"Kısıtlanmış ayarlara izin ver\". Xiaomi'de ayrıca Otomatik başlatma açık, pil tasarrufu \"Kısıtlama yok\" olmalı ve Diğer izinler içinden \"Arka planda açılır pencere\" ile \"Kilit ekranında göster\" açılmalı.", 13, Ui.fg(this)));
        Ui.button(this, c, "Uygulama bilgisini aç", false, new Runnable() { public void run() { startActivity(appInfo()); } });
        final List<String> basic = new ArrayList<String>(Arrays.asList(android.Manifest.permission.CAMERA, android.Manifest.permission.RECORD_AUDIO,
                android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION));
        if (Build.VERSION.SDK_INT >= 33) basic.add("android.permission.POST_NOTIFICATIONS");
        boolean ok = true;
        for (String p : basic) if (!p.endsWith("COARSE_LOCATION")) ok &= has(p);
        perm("Kamera, mikrofon, konum, bildirim", "Yüz algılama ve hırsız kaydı", ok, new Runnable() { public void run() {
            requestPermissions(basic.toArray(new String[0]), 1);
        }});
        perm("Diğer uygulamaların üstünde göster", "Uyarı, örtü, kamera adası", Settings.canDrawOverlays(this), new Runnable() { public void run() {
            open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        }});
        String nl = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        perm("Bildirim erişimi", "Özel bildirimleri gizlemek için", nl != null && nl.contains(getPackageName() + "/"), new Runnable() { public void run() {
            open(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        }});
        perm("Cihaz yöneticisi", "Yanlış şifreyi fark etmek ve ekranı kilitlemek (kaldırmadan önce buradan kapatın)", AdminReceiver.active(this), new Runnable() { public void run() {
            open(new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AdminReceiver.name(MainActivity.this)));
        }});
        perm("Rahatsız Etme erişimi", "İsteğe bağlı: açılır bildirimleri susturmak", getSystemService(NotificationManager.class).isNotificationPolicyAccessGranted(), new Runnable() { public void run() {
            open(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
        }});
        perm("Pil kısıtlamasını kaldır", "Koruma arka planda kapanmasın", getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()), new Runnable() { public void run() {
            open(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
        }});
        if (AdminReceiver.active(this)) Ui.button(this, body, "Cihaz yöneticiliğini kapat", false, new Runnable() { public void run() {
            getSystemService(DevicePolicyManager.class).removeActiveAdmin(AdminReceiver.name(MainActivity.this)); later();
        }});
    }
    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        // Servis, yeni izinlerin türleriyle yeniden başlasın
        if (GuardService.me != null) {
            stopService(new Intent(this, GuardService.class));
            h.postDelayed(new Runnable() { public void run() { GuardService.start(MainActivity.this); } }, 500);
        }
        render();
    }

    // ---------------- Yedek ----------------
    private static final int SAVE = 10, LOAD = 11;
    private boolean picking;
    private void backup() {
        LinearLayout c = Ui.cardBox(this, body);
        c.addView(Ui.text(this, "Güncellemede ayarlarınız kendiliğinden kalır. Yedek; uygulamayı silerseniz veya telefon değiştirirseniz gerekir. Ayarlar, kayıtlı yüzler, PIN ve e-posta şifresi, belirlediğiniz parolayla şifrelenir. Olay kayıtları yedeğe girmez.", 13, Ui.dim(this)));
        Ui.button(this, c, "💾 Yedekle", true, new Runnable() { public void run() {
            picking = true;
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, "GizlilikKalkani.yedek"), SAVE);
        }});
        Ui.button(this, c, "📂 Yedekten geri yükle", false, new Runnable() { public void run() {
            picking = true;
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), LOAD);
        }});
    }
    @Override protected void onActivityResult(final int req, int res, Intent data) {
        if (res != RESULT_OK || data == null || (req != SAVE && req != LOAD)) return;
        final Uri uri = data.getData();
        final EditText e = Ui.input(this, "", true);
        e.setTextColor(0xFF888888);
        e.setHint("En az 6 karakter");
        new AlertDialog.Builder(this).setTitle(req == SAVE ? "Yedek parolası belirleyin" : "Yedek parolası").setView(e)
                .setPositiveButton("Tamam", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                    String pass = e.getText().toString();
                    try {
                        if (req == SAVE) {
                            if (pass.length() < 6) { Ui.toast(MainActivity.this, "Parola kısa, yedek alınmadı. Tekrar deneyin."); return; }
                            Backup.save(MainActivity.this, uri, pass);
                            Ui.toast(MainActivity.this, "Yedek alındı ✓");
                        } else {
                            Backup.load(MainActivity.this, uri, pass);
                            GuardService g = GuardService.me;
                            if (g != null) g.reload();
                            build(); render();
                            Ui.toast(MainActivity.this, "Geri yüklendi ✓");
                        }
                    } catch (Exception x) {
                        Ui.toast(MainActivity.this, req == SAVE ? "Yedek alınamadı" : "Geri yüklenemedi: parola yanlış veya dosya bozuk");
                    }
                }}).setNegativeButton("Vazgeç", null).show();
    }

    // ---------------- Görünüm ----------------
    private void themes() {
        body.addView(Ui.title(this, "Temalar"));
        for (int i = 0; i < Ui.THEMES.length; i++) {
            final int k = i;
            Ui.button(this, body, (Store.i(this, "theme") == i ? "● " : "○ ") + Ui.THEMES[i], Store.i(this, "theme") == i, new Runnable() { public void run() {
                Store.set(MainActivity.this, "theme", k); build(); render();
            }});
        }
    }
}
