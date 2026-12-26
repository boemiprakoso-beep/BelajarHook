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
        if (!"com.gojek.partner".equals(lpparam.packageName)) return;

        XposedBridge.log("BelajarHook aktif di: " + lpparam.packageName);

        // 1. Hook OkHttp URL — khusus yang mengandung "cancel"
        try {
            Class<?> reqBuilder = XposedHelpers.findClass("okhttp3.Request$Builder", lpparam.classLoader);
            XposedHelpers.findAndHookMethod(reqBuilder, "url", String.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    String url = (String) param.args[0];
                    if (url != null && url.contains("cancel/reasons")) {
                        XposedBridge.log("BelajarHook TARGET URL: " + url);
                    }
                }
            });

            Class<?> httpUrl = XposedHelpers.findClass("okhttp3.HttpUrl", lpparam.classLoader);
            XposedHelpers.findAndHookMethod(reqBuilder, "url", httpUrl, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    String url = String.valueOf(param.args[0]);
                    if (url.contains("cancel/reasons")) {
                        XposedBridge.log("BelajarHook TARGET URL: " + url);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("BelajarHook: gagal hook URL -> " + t);
        }

        // 2. Hook ResponseBody.string() — log body jika mengandung "reasons"
        try {
            Class<?> responseBody = XposedHelpers.findClass("okhttp3.ResponseBody", lpparam.classLoader);
            XposedHelpers.findAndHookMethod(responseBody, "string", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        String body = (String) param.getResult();
                        if (body != null && body.contains("reasons")) {
                            XposedBridge.log("BelajarHook RESPONSE: " + body);
                        }
                    } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("BelajarHook: gagal hook ResponseBody -> " + t);
        }

        // 3. Hook Gson.fromJson(String, Class) — log JSON untuk kelas CancellationReason*
        try {
            Class<?> gsonClass = XposedHelpers.findClass("com.google.gson.Gson", lpparam.classLoader);
            XposedHelpers.findAndHookMethod(gsonClass, "fromJson", String.class, Class.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Class<?> targetClass = (Class<?>) param.args[1];
                        if (targetClass != null && targetClass.getName().contains("CancellationReason")) {
                            XposedBridge.log("BelajarHook GSON class=" + targetClass.getName());
                            XposedBridge.log("BelajarHook GSON JSON: " + param.args[0]);
                        }
                    } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("BelajarHook: gagal hook Gson -> " + t);
        }

        // 4. Hook getReasonEntities() di model v2 (untuk lihat isi list)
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
                            XposedBridge.log("BelajarHook [" + className + "] ukuran=" + list.size());
                            for (Object item : list) {
                                XposedBridge.log("BelajarHook item: " + item);
                            }
                        }
                    }
                });
            } catch (Throwable ignored) {}
        }
    }
}
