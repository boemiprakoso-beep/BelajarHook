package com.coba.belajarhook;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    public static final String PREFS_NAME = "belajarhook_prefs";
    public static final String KEY_ENABLED = "mod_enabled";
    public static final String KEY_EXPIRED_AT = "expired_at";
    public static final String SECRET = "GANTI_DENGAN_SECRET_ANDA_SENDIRI";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));
        root.setPadding(60, 120, 60, 60);

        TextView title = new TextView(this);
        title.setText("BelajarHook");
        title.setTextColor(Color.WHITE);
        title.setTextSize(28f);
        root.addView(title);

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        // Set tanggal kedaluwarsa awal: 30 hari dari sekarang
        long expiredAt = prefs.getLong(KEY_EXPIRED_AT, 0);
        if (expiredAt == 0) {
            expiredAt = System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000;
            prefs.edit().putLong(KEY_EXPIRED_AT, expiredAt).apply();
        }

        boolean isExpired = System.currentTimeMillis() > expiredAt;

        TextView expiredLabel = new TextView(this);
        expiredLabel.setTextColor(isExpired ? Color.RED : Color.GREEN);
        expiredLabel.setTextSize(15f);
        expiredLabel.setPadding(0, 20, 0, 40);
        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault());
        expiredLabel.setText(isExpired
                ? "EXPIRED sejak " + sdf.format(new Date(expiredAt))
                : "Aktif sampai " + sdf.format(new Date(expiredAt)));
        root.addView(expiredLabel);

        TextView statusLabel = new TextView(this);
        statusLabel.setTextColor(Color.WHITE);
        statusLabel.setTextSize(16f);
        statusLabel.setPadding(0, 0, 0, 16);
        root.addView(statusLabel);

        Switch toggle = new Switch(this);
        boolean enabled = prefs.getBoolean(KEY_ENABLED, true) && !isExpired;
        toggle.setChecked(enabled);
        toggle.setEnabled(!isExpired);
        statusLabel.setText(enabled ? "Status: AKTIF"
                : (isExpired ? "Status: EXPIRED" : "Status: NONAKTIF"));

        toggle.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.edit().putBoolean(KEY_ENABLED, isChecked).apply();
                statusLabel.setText(isChecked ? "Status: AKTIF" : "Status: NONAKTIF");
            }
        });
        root.addView(toggle);

        // Bagian aktivasi hanya muncul kalau sudah expired
        if (isExpired) {
            TextView codeLabel = new TextView(this);
            codeLabel.setText("\nMasukkan kode aktivasi:");
            codeLabel.setTextColor(Color.WHITE);
            codeLabel.setTextSize(15f);
            codeLabel.setPadding(0, 40, 0, 10);
            root.addView(codeLabel);

            EditText codeInput = new EditText(this);
            codeInput.setHint("Kode aktivasi");
            codeInput.setTextColor(Color.WHITE);
            codeInput.setHintTextColor(Color.parseColor("#666666"));
            codeInput.setInputType(InputType.TYPE_CLASS_TEXT);
            root.addView(codeInput);

            Button activateBtn = new Button(this);
            activateBtn.setText("Aktifkan");
            activateBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    String code = codeInput.getText().toString().trim();
                    if (verifyActivationCode(code)) {
                        long newExpiry = System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000;
                        prefs.edit().putLong(KEY_EXPIRED_AT, newExpiry)
                                .putBoolean(KEY_ENABLED, true).apply();
                        Toast.makeText(MainActivity.this,
                                "Aktivasi berhasil! Aktif 30 hari.", Toast.LENGTH_LONG).show();
                        recreate();
                    } else {
                        Toast.makeText(MainActivity.this,
                                "Kode salah!", Toast.LENGTH_SHORT).show();
                    }
                }
            });
            root.addView(activateBtn);
        }

        setContentView(root);
    }

    /**
     * Verifikasi kode aktivasi: EXP-<yyyyMMdd>-<8hex>
     */
    public static boolean verifyActivationCode(String code) {
        try {
            if (code == null || !code.startsWith("EXP-")) return false;
            String[] parts = code.split("-");
            if (parts.length != 3) return false;
            String datePart = parts[1];
            String sig = parts[2];

            String expected = sign(datePart + SECRET);
            return sig.equalsIgnoreCase(expected);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Hash sederhana: SHA-256, ambil 4 byte pertama jadi 8 karakter hex.
     */
    public static String sign(String input) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 4; i++) {
                sb.append(String.format("%02X", hash[i]));
            }
            return sb.toString();
        } catch (Throwable t) {
            return "00000000";
        }
    }
}
