package com.coba.belajarhook;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class HookEntry implements IXposedHookLoadPackage {

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        // Log tanpa syarat: dicatat ke SEMUA aplikasi yang dibuka
        XposedBridge.log("BelajarHook aktif di: " + lpparam.packageName);
    }
}
