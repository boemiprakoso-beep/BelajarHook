package com.coba.belajarhook;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class HookEntry implements IXposedHookLoadPackage {

    private static final String TARGET_PACKAGE = "com.gojek.partner";
    private static final Set<String> hookedClasses = new HashSet<>();

    private static final String INJECT_ITEM =
        "{\"id\":52,\"code\":\"CUSTOMER_TOO_FAR_AWAY\",\"text\":\"Lokasi penjemputan terlalu jauh\",\"is_disabled\":false}";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!TARGET_PACKAGE.equals(lpparam.packageName)) return;

        // Cek apakah modul aktif (dari SharedPreferences aplikasi BelajarHook)
        // SharedPreferences Gojek Partner tidak bisa dibaca langsung karena beda proses.
        // Solusi: baca lewat file /data/data/com.coba.belajarhook/shared_prefs/...
        if (!isModEnabled()) {
            XposedBridge.log("BelajarHook: NONAKTIF (dinonaktifkan lewat UI)");
            return;
        }

        XposedBridge.log("BelajarHook aktif di: " + lpparam.packageName);

        // ... (semua hook seperti sebelumnya, tidak berubah)
        // [kode hook OkHttp dan Application.onCreate di sini]
    }

    /**
     * Baca status ON/OFF dari SharedPreferences aplikasi BelajarHook
     * (lintas proses — pakai file langsung).
     */
    private boolean isModEnabled() {
        try {
            java.io.File f = new java.io.File("/data/data/com.coba.belajarhook/shared_prefs/belajarhook_prefs.xml");
            if (!f.exists()) return true; // default aktif kalau belum pernah diset

            // Baca file XML sederhana
            java.io.FileInputStream fis = new java.io.FileInputStream(f);
            byte[] buf = new byte[(int) f.length()];
            fis.read(buf);
            fis.close();
            String xml = new String(buf, "UTF-8");

            // Cari <boolean name="mod_enabled" value="true" />
            int idx = xml.indexOf("name=\"" + MainActivity.KEY_ENABLED + "\"");
            if (idx < 0) return true;
            int valIdx = xml.indexOf("value=\"", idx);
            if (valIdx < 0) return true;
            String val = xml.substring(valIdx + 7, valIdx + 12);
            return val.startsWith("true");
        } catch (Throwable t) {
            return true; // default aktif
        }
    }

    // ... lanjutkan hook OkHttp & Application.onCreate seperti sebelumnya ...
}
