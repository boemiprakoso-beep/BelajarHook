package com.coba.belajarhook;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.nio.charset.Charset;
import java.util.List;

public class HookEntry implements IXposedHookLoadPackage {

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.gojek.partner".equals(lpparam.packageName)) return;

        XposedBridge.log("BelajarHook aktif di: " + lpparam.packageName);

        // 1. Hook URL OkHttp — hanya catat yang mengandung "cancel/reasons"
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

        // 2. Hook ResponseBody.string()
        try {
            Class<?> responseBody = XposedHelpers.findClass("okhttp3.ResponseBody", lpparam.classLoader);
            XposedHelpers.findAndHookMethod(responseBody, "string", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        String body = (String) param.getResult();
                        if (body != null && body.contains("reasons")) {
                            XposedBridge.log("BelajarHook RESPONSE(String): " + body);
                        }
                    } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("BelajarHook: gagal hook ResponseBody -> " + t);
        }

        // 3. Hook Okio Buffer.readString(Charset) — menangkap body yang dibaca lewat Okio
        try {
            Class<?> bufferClass = XposedHelpers.findClass("okio.Buffer", lpparam.classLoader);
            XposedHelpers.findAndHookMethod(bufferClass, "readString", Charset.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        String s = (String) param.getResult();
                        if (s != null && s.contains("reasons") && s.length() < 50000) {
                            XposedBridge.log("BelajarHook OKIO: " + s);
                        }
                    } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("BelajarHook: gagal hook Okio -> " + t);
        }

        // 4. Hook Gson.fromJson(String, Class)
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

        // 5. Hook getReasonEntities() di model v2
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

        // 6. Hook Gson TypeAdapter.read(JsonReader) — untuk memastikan kalau Gson pakai TypeAdapter
        try {
            Class<?> typeAdapter = XposedHelpers.findClass("com.google.gson.TypeAdapter", lpparam.classLoader);
            Class<?> jsonReader = XposedHelpers.findClass("com.google.gson.stream.JsonReader", lpparam.classLoader);
            XposedHelpers.findAndHookMethod(typeAdapter, "read", jsonReader, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object result = param.getResult();
                        if (result != null && result.getClass().getName().contains("CancellationReason")) {
                            XposedBridge.log("BelajarHook TypeAdapter result: " + result);
                        }
                    } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable ignored) {}
    }
}
