package com.gokhan.kalkan;

import java.util.*;

/** Tüm ayarlar tek listede: arayüz bu listeden üretilir. */
public final class Defs {
    public static final int SWITCH = 0, SLIDER = 1, CHOICE = 2, TEXT = 3, HEADER = 4;
    public static final class D {
        final String page, key, title, desc; final int type; final Object def; int min, max; String[] opts;
        D(String page, int type, String key, String title, String desc, Object def) {
            this.page = page; this.type = type; this.key = key; this.title = title; this.desc = desc; this.def = def;
        }
    }
    public static final List<D> ALL = new ArrayList<D>();
    private static final Map<String, Object> DEF = new HashMap<String, Object>();
    public static Object def(String k) { return DEF.get(k); }

    private static D add(D d) { ALL.add(d); if (d.key != null) DEF.put(d.key, d.def); return d; }
    private static void def0(String k, Object v) { DEF.put(k, v); }
    private static void h(String p, String t) { add(new D(p, HEADER, null, t, null, null)); }
    private static void sw(String p, String k, String t, String d, boolean v) { add(new D(p, SWITCH, k, t, d, v)); }
    private static void sl(String p, String k, String t, String d, int v, int min, int max) { D x = add(new D(p, SLIDER, k, t, d, v)); x.min = min; x.max = max; }
    private static void ch(String p, String k, String t, String d, int v, String... o) { add(new D(p, CHOICE, k, t, d, v)).opts = o; }
    private static void tx(String p, String k, String t, String d, String v) { add(new D(p, TEXT, k, t, d, v)); }

    static {
        def0("shield", true);
        String K = "kalkan";
        h(K, "Algılama");
        ch(K, "sens", "Hassasiyet", "Yüz bulma eşiği", 1, "Düşük (az yanlış alarm)", "Orta", "Yüksek (uzaktakiler)");
        ch(K, "fps", "Tarama hızı", "Hızlı tarama daha çok pil harcar", 1, "Saniyede 1", "Saniyede 3", "Saniyede 6", "Saniyede 10");
        sw(K, "farMode", "Uzak algılama", "Yüksek çözünürlük (1280x720)", false);
        sl(K, "delayMs", "Tetiklenme gecikmesi (x100 ms)", "Bu kadar süre bakarsa uyar", 6, 0, 40);
        sl(K, "clearSec", "Temizlenme süresi (sn)", "Kimse kalmayınca korumayı kaldır", 3, 1, 30);
        sl(K, "minFace", "En küçük yüz (%)", "Daha küçük (uzak) yüzleri yok say", 6, 3, 30);
        ch(K, "trigger", "Ne zaman tetiklensin", null, 0, "Yabancı ekrana bakınca", "Yabancı görünür görünmez", "İkinci bir kişi görününce");
        sw(K, "approach", "Yaklaşma uyarısı", "Arkadaki yüz hızla büyürse haber ver", true);
        sw(K, "ownerAway", "Sahip yokken başkası bakarsa", "Kayıtlı yüz yoksa da yabancıyı uyar", true);
        h(K, "Göz ve bakış takibi");
        sw(K, "gaze", "Bakış yönü kontrolü", "Baş açısından ekrana bakıp bakmadığını tahmin et", true);
        sl(K, "yaw", "Sağ-sol açı toleransı", null, 35, 10, 80);
        sl(K, "pitch", "Yukarı-aşağı toleransı", null, 35, 10, 80);
        sw(K, "eyes", "Göz açıklığı kontrolü", "Gözleri kapalıysa bakmıyor say (yakın yüzlerde)", false);
        h(K, "Uyarılar");
        sw(K, "banner", "Ekran üstü uyarı şeridi", "Kaç kişinin baktığını yazar", true);
        sw(K, "vibrate", "Titreşim", null, true);
        ch(K, "vibType", "Titreşim tipi", null, 1, "Kısa", "Çift", "Uzun", "SOS");
        sw(K, "sound", "Uyarı sesi", null, false);
        ch(K, "soundType", "Ses tipi", null, 0, "Bip", "Çift bip", "Alarm");
        sw(K, "peekPhoto", "Bakanın fotoğrafını kaydet", "Kayıtlar sayfasında görünür", true);
        sw(K, "peekVideo", "Bakanın videosunu kaydet", "Kayıt sürerken tarama kısa süre durur", true);
        sw(K, "peekSound", "Bakan videosunda ses de olsun", "Başkalarının sesini kaydetmek yasal sorun doğurabilir", false);
        sl(K, "peekSec", "Bakan videosu süresi (sn)", null, 6, 3, 30);
        sw(K, "gallery", "Galeriye de kaydet", "Fotoğraf ve videolar GizlilikKalkani albümünde", true);
        sw(K, "peekMail", "Bakanı e-postayla gönder", "Fotoğraf kaydı da açık olmalı", false);
        h(K, "Gizleme eylemleri");
        ch(K, "cover", "Ekran örtüsü", "Tehlikede ekrana ne olsun", 1, "Hiçbiri", "Üst kısmı kapat (bildirim alanı)", "Tüm ekranı kapat", "Karartma filtresi", "Sahte boş ekran (siyah)");
        sl(K, "topPct", "Üst örtü yüksekliği (%)", null, 30, 10, 70);
        sl(K, "dim", "Karartma gücü (%)", null, 75, 30, 80);
        tx(K, "coverText", "Örtü yazısı", null, "🛡️ Gizlilik kalkanı aktif");
        sw(K, "hideNotif", "Özel bildirimleri gizle", "Bildirim erişimi izni gerekir", true);
        ch(K, "notifMode", "Hangi bildirimler", null, 0, "Seçtiğim uygulamalar ve kelimeler", "Tüm bildirimler");
        tx(K, "words", "Özel kelimeler (virgülle)", "Bu kelimeleri içeren bildirim gizlenir", "kod,şifre,onay,doğrulama,banka,OTP,IBAN");
        sl(K, "snoozeSec", "Gizli kalma süresi (sn)", "Süre dolunca bildirim geri gelir", 60, 15, 600);
        sw(K, "dnd", "Açılır bildirimleri sustur", "Rahatsız Etme erişimi gerekir", false);
        sw(K, "goHome", "Ana ekrana dön", "Açık uygulamayı arkaya at", false);
        sw(K, "lock", "Ekranı kilitle", "Cihaz yöneticisi gerekir", false);
        h(K, "Kamera adası");
        sw(K, "island", "Kamera adası göstergesi", "Ön kameranın çevresinde canlı durum", true);
        ch(K, "islandShow", "Ada ne zaman açılsın", null, 0, "Biri ekrana bakınca açılsın", "Sürekli açık kalsın");
        sl(K, "islandY", "Dikey konum", null, 6, 0, 80);
        sl(K, "islandW", "Genişlik", null, 130, 90, 300);
        sl(K, "islandH", "Yükseklik", null, 34, 24, 60);
        sl(K, "islandX", "Yatay kaydırma", null, 0, -150, 150);
        h(K, "Pil ve zamanlama");
        sl(K, "minBattery", "Bu pilin altında duraklat (%)", "0 = hiç duraklatma", 10, 0, 50);
        sw(K, "schedule", "Zaman aralığı kullan", null, false);
        sl(K, "from", "Başlangıç saati", null, 8, 0, 23);
        sl(K, "to", "Bitiş saati", null, 23, 0, 23);
        sw(K, "boot", "Açılışta hatırlat", "Telefon açılınca korumayı başlatma bildirimi", true);

        String Y = "yuzler";
        ch(Y, "match", "Tanıma sıkılığı", "Sıkı: yabancıyı sahip sanma ihtimali azalır", 1, "Rahat", "Dengeli", "Sıkı");
        sw(Y, "showOwner", "Tanınan kişinin adını göster", "Kamera adasında \"✓ Ben\" gibi yazar", false);

        String T = "gorunum";
        h(T, "Koyu tema");
        sw(T, "autoDark", "Telefon koyu moddaysa koyu tema", "Açıkken aşağıdaki seçim yerine Koyu tema kullanılır", false);
        h(T, "Yazı ve kartlar");
        sl(T, "fontPct", "Yazı boyutu (%)", null, 100, 80, 140);
        sl(T, "corner", "Köşe yuvarlaklığı", null, 18, 0, 32);
        def0("theme", 0);

        String G = "guvenlik";
        h(G, "Yanlış şifre tuzağı");
        sw(G, "intruder", "Yanlış şifrede kayıt al", "Cihaz yöneticisi ve korumanın açık olması gerekir", true);
        sl(G, "tries", "Kaç yanlış denemede", null, 2, 1, 10);
        sw(G, "capFront", "Ön kamera fotoğrafı", null, true);
        sw(G, "capBack", "Arka kamera fotoğrafı", null, true);
        sw(G, "capVideo", "Sesli video", "Ön kameradan", true);
        sw(G, "capAudio", "Ses kaydı", "Video kapalıysa ayrı kaydedilir", true);
        sl(G, "recSec", "Kayıt süresi (sn)", null, 10, 5, 60);
        sw(G, "capLoc", "Anlık konum", null, true);
        h(G, "Alarmlar (kurulu modda)");
        sw(G, "alarmMotion", "Hareket alarmı", "Telefon yerinden kaldırılırsa", false);
        sl(G, "motionSens", "Hareket hassasiyeti", null, 5, 1, 10);
        sw(G, "alarmCharger", "Şarjdan çıkarma alarmı", null, false);
        sw(G, "alarmPocket", "Cepten çekme alarmı", "Yakınlık sensörü", false);
        sl(G, "armDelay", "Kurulma gecikmesi (sn)", null, 5, 0, 30);
        h(G, "Kayıp modu");
        tx(G, "lostMsg", "Kilit ekranı mesajı", null, "Bu telefon kayıp. Lütfen sahibine ulaşın.");
        tx(G, "lostPhone", "Ulaşılacak numara", null, "");
        sl(G, "lostEvery", "Konum gönderme aralığı (dk)", null, 10, 2, 120);
        sw(G, "lostSiren", "Siren çal", null, false);
        sw(G, "lostPhoto", "Her raporda fotoğraf", null, true);
        sw(G, "lostAuto", "5 yanlış denemede otomatik kayıp modu", null, false);
        sw(G, "simWatch", "SIM değişirse uyar", "Operatör değişirse kayıt ve e-posta", true);
        sw(G, "lowBatt", "Pil biterken son konumu gönder", "%10 altında (kayıp modunda veya kuruluyken)", true);
        sw(G, "remote", "Mesajla uzaktan komut", "Gelen bildirimde KALKAN <kod> KAYIP / ALARM / KONUM / DUR", false);
        sl(G, "maxEvents", "Saklanacak en çok olay", null, 50, 10, 200);

        String E = "eposta";
        h(E, "Gönderim (Gmail için uygulama şifresi)");
        sw(E, "mail", "E-posta gönderimi", null, false);
        tx(E, "smtpHost", "SMTP sunucusu", null, "smtp.gmail.com");
        tx(E, "smtpPort", "Port (SSL)", null, "465");
        tx(E, "mailUser", "Gönderen adres", null, "");
        tx(E, "mailTo", "Alıcı adres", "Boşsa gönderene gider", "");
        sw(E, "mailAttach", "Fotoğraf, ses ve videoyu ekle", null, true);
        sw(E, "mailWifi", "Büyük ekleri yalnızca Wi-Fi'de gönder", null, false);
    }
}
