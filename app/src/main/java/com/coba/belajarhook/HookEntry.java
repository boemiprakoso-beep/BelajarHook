package com.coba.belajarhook;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.util.List;

public class HookEntry implements IXposedHookLoadPackage {

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        // 1. Saring hanya untuk aplikasi Gojek Partner
        if (!"com.gojek.partner".equals(lpparam.packageName)) return;

        XposedBridge.log("BelajarHook aktif di: " + lpparam.packageName);

        // 2. Hook getReasonEntities() pada kedua package model
        String[] targetClasses = {
            "com.gojek.driver.ulysses.cancellation.reasons.v2.entity.CancellationReasonData",
            "features.booking.unified.cancelbooking.data.CancellationReasonData"
        };

        for (String className : targetClasses) {
            try {
                Class<?> clazz = XposedHelpers.findClass(className, lpparam.classLoader);
                XposedHelpers.findAndHookMethod(clazz, "getReasonEntities", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        Object result = param.getResult();
                        if (result instanceof List) {
                            List<?> list = (List<?>) result;
                            XposedBridge.log("BelajarHook [" + className + "] ukuran list: " + list.size());
                            for (Object item : list) {
                                XposedBridge.log("BelajarHook item: " + item);
                            }
                        } else {
                            XposedBridge.log("BelajarHook [" + className + "] hasil bukan List: " + result);
                        }
                    }
                });
                XposedBridge.log("BelajarHook: berhasil hook " + className);
            } catch (Throwable t) {
                XposedBridge.log("BelajarHook: gagal hook " + className + " -> " + t);
            }
        }

        // 3. Hook OkHttp Request$Builder.url(String) dan url(HttpUrl)
        try {
            Class<?> reqBuilder = XposedHelpers.findClass("okhttp3.Request$Builder", lpparam.classLoader);
            
            XposedHelpers.findAndHookMethod(reqBuilder, "url", String.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    XposedBridge.log("BelajarHook URL(String): " + param.args[0]);
                }
            });

            // Coba juga overload url(HttpUrl) jika ada
            try {
                Class<?> httpUrl = XposedHelpers.findClass("okhttp3.HttpUrl", lpparam.classLoader);
                XposedHelpers.findAndHookMethod(reqBuilder, "url", httpUrl, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        XposedBridge.log("BelajarHook URL(HttpUrl): " + param.args[0]);
                    }
                });
            } catch (Throwable ignored) {}

        } catch (Throwable t) {
            XposedBridge.log("BelajarHook: gagal hook OkHttp -> " + t);
        }
    }
}
