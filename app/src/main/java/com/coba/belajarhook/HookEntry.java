package com.coba.belajarhook;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.util.HashSet;
import java.util.Set;

public class HookEntry implements IXposedHookLoadPackage {

    private static final Set<String> hookedCallClasses = new HashSet<>();

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.gojek.partner".equals(lpparam.packageName)) return;

        XposedBridge.log("BelajarHook aktif di: " + lpparam.packageName);

        // 1. Hook URL OkHttp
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

        // 2. Hook OkHttpClient.newCall -> Call (execute & enqueue)
        try {
            Class<?> okHttpClient = XposedHelpers.findClass("okhttp3.OkHttpClient", lpparam.classLoader);
            Class<?> requestClass = XposedHelpers.findClass("okhttp3.Request", lpparam.classLoader);

            XposedHelpers.findAndHookMethod(okHttpClient, "newCall", requestClass, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object call = param.getResult();
                        if (call == null) return;

                        Class<?> callClass = call.getClass();
                        String callClassName = callClass.getName();

                        synchronized (hookedCallClasses) {
                            if (hookedCallClasses.contains(callClassName)) return;
                            hookedCallClasses.add(callClassName);
                        }

                        // Hook execute() -> sinkron
                        try {
                            XposedHelpers.findAndHookMethod(callClass, "execute", new XC_MethodHook() {
                                @Override
                                protected void afterHookedMethod(MethodHookParam p) {
                                    handleResponse(p.getResult());
                                }
                            });
                        } catch (Throwable ignored) {}

                        // Hook enqueue(Callback) -> asinkron
                        try {
                            Class<?> callbackClass = XposedHelpers.findClass("okhttp3.Callback", lpparam.classLoader);
                            XposedHelpers.findAndHookMethod(callClass, "enqueue", callbackClass, new XC_MethodHook() {
                                @Override
                                protected void beforeHookedMethod(MethodHookParam p) {
                                    try {
                                        Object originalCallback = p.args[0];
                                        if (originalCallback == null) return;

                                        // Bungkus callback asli agar kita bisa intip response saat onResponse
                                        Class<?> cbClass = originalCallback.getClass();
                                        Object wrapped = java.lang.reflect.Proxy.newProxyInstance(
                                                cbClass.getClassLoader(),
                                                new Class<?>[]{callbackClass},
                                                (proxy, method, args) -> {
                                                    if ("onResponse".equals(method.getName()) && args != null && args.length >= 2) {
                                                        handleResponse(args[1]);
                                                    }
                                                    try {
                                                        return method.invoke(originalCallback, args);
                                                    } catch (java.lang.reflect.InvocationTargetException e) {
                                                        throw e.getCause();
                                                    }
                                                }
                                        );
                                        p.args[0] = wrapped;
                                    } catch (Throwable e) {
                                        XposedBridge.log("BelajarHook wrap callback err: " + e);
                                    }
                                }
                            });
                        } catch (Throwable ignored) {}

                    } catch (Throwable t) {
                        XposedBridge.log("BelajarHook newCall hook err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("BelajarHook: gagal hook OkHttpClient -> " + t);
        }
    }

    private void handleResponse(Object response) {
        if (response == null) return;
        try {
            Object request = XposedHelpers.callMethod(response, "request");
            String url = String.valueOf(request);
            if (url.contains("cancel/reasons")) {
                Object peek = XposedHelpers.callMethod(response, "peekBody", 1024L * 1024L);
                String body = (String) XposedHelpers.callMethod(peek, "string");
                XposedBridge.log("BelajarHook BODY: " + body);
            }
        } catch (Throwable e) {
            XposedBridge.log("BelajarHook peek error: " + e);
        }
    }
}
