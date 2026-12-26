package com.coba.belajarhook;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import de.robv.android.xposed.XC_MethodHook;

public class HookEntry implements IXposedHookLoadPackage {
    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!lpparam.packageName.equals("com.gojek.partner")) return;

        XposedBridge.log("BelajarHook aktif di Gojek Partner!");

        try {
            Class<?> reqBuilder = XposedHelpers.findClass(
                "okhttp3.Request$Builder", lpparam.classLoader);

            XposedHelpers.findAndHookMethod(reqBuilder, "url",
                String.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        XposedBridge.log("URL: " + param.args[0]);
                    }
                });
        } catch (Throwable t) {
            XposedBridge.log("Hook error: " + t);
        }
    }
}
