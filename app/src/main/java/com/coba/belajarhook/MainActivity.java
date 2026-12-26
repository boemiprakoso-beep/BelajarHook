package com.coba.belajarhook;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

public class MainActivity extends Activity {

    public static final String PREFS_NAME = "belajarhook_prefs";
    public static final String KEY_ENABLED = "mod_enabled";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Tema gelap
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));
        root.setPadding(60, 120, 60, 60);

        // Judul
        TextView title = new TextView(this);
        title.setText("BelajarHook");
        title.setTextColor(Color.WHITE);
        title.setTextSize(28f);
        root.addView(title);

        // Deskripsi
        TextView desc = new TextView(this);
        desc.setText("Modul Gojek Partner\n\nAktifkan atau nonaktifkan fitur modul.");
        desc.setTextColor(Color.parseColor("#AAAAAA"));
        desc.setTextSize(15f);
        desc.setPadding(0, 20, 0, 80);
        root.addView(desc);

        // Label status
        TextView statusLabel = new TextView(this);
        statusLabel.setTextColor(Color.WHITE);
        statusLabel.setTextSize(16f);
        statusLabel.setPadding(0, 0, 0, 16);
        root.addView(statusLabel);

        // Switch ON/OFF
        Switch toggle = new Switch(this);
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        boolean enabled = prefs.getBoolean(KEY_ENABLED, true);
        toggle.setChecked(enabled);
        statusLabel.setText(enabled ? "Status: AKTIF" : "Status: NONAKTIF");

        toggle.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.edit().putBoolean(KEY_ENABLED, isChecked).apply();
                statusLabel.setText(isChecked ? "Status: AKTIF" : "Status: NONAKTIF");
            }
        });

        root.addView(toggle);

        // Catatan
        TextView note = new TextView(this);
        note.setText("\nSetelah mengubah status, tutup paksa aplikasi Gojek Partner agar perubahan berlaku.");
        note.setTextColor(Color.parseColor("#777777"));
        note.setTextSize(13f);
        note.setPadding(0, 60, 0, 0);
        root.addView(note);

        setContentView(root);
    }
}
