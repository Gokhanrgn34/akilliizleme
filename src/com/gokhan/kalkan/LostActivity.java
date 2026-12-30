package com.gokhan.kalkan;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.*;

/** Kilit ekranının üstünde sahibin mesajı. */
public class LostActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout l = Ui.col(this);
        l.setGravity(Gravity.CENTER);
        l.setBackgroundColor(0xFF7F1D1D);
        int p = Ui.dp(this, 24);
        l.setPadding(p, p, p, p);
        TextView t = Ui.text(this, "📍 KAYIP TELEFON\n\n" + Store.s(this, "lostMsg"), 24, 0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        l.addView(t);
        final String phone = Store.s(this, "lostPhone").trim();
        if (phone.length() > 0) Ui.button(this, l, "📞 " + phone, false, new Runnable() { public void run() {
            try { startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone)))); } catch (Exception ignored) {}
        }});
        final EditText pin = Ui.input(this, "", true);
        pin.setTextColor(0xFFFFFFFF);
        pin.setHint("Sahip PIN'i");
        l.addView(pin);
        Ui.button(this, l, "Kayıp modunu kapat", false, new Runnable() { public void run() {
            String real = Store.secret(LostActivity.this, "pin");
            if (real.length() > 0 && pin.getText().toString().equals(real)) {
                if (GuardService.me != null) GuardService.me.lost(false); else Store.set(LostActivity.this, "lost", false);
                finish();
            } else {
                pin.setText("");
                AdminReceiver.wrong(LostActivity.this, "Kayıp ekranında yanlış PIN");
            }
        }});
        TextView sign = Ui.text(this, Ui.SIGN, 12, 0xCCFFFFFF);
        sign.setGravity(Gravity.CENTER);
        sign.setPadding(0, p, 0, 0);
        l.addView(sign);
        setContentView(l);
    }
    @Override public void onBackPressed() {}
}
