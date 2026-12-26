package com.coba.belajarhook;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;

public class HookEntry implements IXposedHookLoadPackage {

    private static final Set<String> hookedClasses = new HashSet<>();

    // Item yang akan disuntikkan
    private static final String INJECT_ITEM =
        "{\"id\":52,\"code\":\"CUSTOMER_TOO_FAR_AWAY\",\"text\":\"Lokasi penjemputan terlalu jauh\",\"is_disabled\":false}";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.gojek.partner".equals(lpparam.packageName)) return;

        XposedBridge.log("BelajarHook aktif di: " + lpparam.packageName);

        try {
            Class<?> okHttpClient = XposedHelpers.findClass("okhttp3.OkHttpClient", lpparam.classLoader);
            Class<?> requestClass = XposedHelpers.findClass("okhttp3.Request", lpparam.classLoader);

            XposedHelpers.findAndHookMethod(okHttpClient, "newCall", requestClass, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object call = param.getResult();
                    if (call == null) return;

                    Class<?> callClass = call.getClass();
                    String key = callClass.getName();
                    synchronized (hookedClasses) {
                        if (hookedClasses.contains(key)) return;
                        hookedClasses.add(key);
                    }

                    // Hook execute() - untuk request sinkron
                    try {
                        XposedHelpers.findAndHookMethod(callClass, "execute", new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam p) {
                                Object response = p.getResult();
                                if (response != null) {
                                    Object modified = modifyResponse(response, lpparam.classLoader);
                                    if (modified != null) {
                                        p.setResult(modified);
                                    }
                                }
                            }
                        });
                    } catch (Throwable ignored) {}

                    // Hook enqueue(Callback) - untuk request async
                    try {
                        Class<?> callbackClass = XposedHelpers.findClass("okhttp3.Callback", lpparam.classLoader);
                        XposedHelpers.findAndHookMethod(callClass, "enqueue", callbackClass, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam p) {
                                try {
                                    Object original = p.args[0];
                                    if (original == null) return;

                                    Object wrapped = Proxy.newProxyInstance(
                                        callbackClass.getClassLoader(),
                                        new Class<?>[]{callbackClass},
                                        (proxy, method, args) -> {
                                            if ("onResponse".equals(method.getName()) && args != null && args.length >= 2) {
                                                Object response = args[1];
                                                if (response != null) {
                                                    Object modified = modifyResponse(response, lpparam.classLoader);
                                                    if (modified != null) {
                                                        args[1] = modified;
                                                    }
                                                }
                                            }
                                            try {
                                                return method.invoke(original, args);
                                            } catch (InvocationTargetException e) {
                                                throw e.getCause();
                                            }
                                        }
                                    );
                                    p.args[0] = wrapped;
                                } catch (Throwable t) {
                                    XposedBridge.log("BelajarHook wrap err: " + t);
                                }
                            }
                        });
                    } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("BelajarHook: gagal hook OkHttp -> " + t);
        }
    }

    /**
     * Jika response URL-nya /v1/cancel/reasons, modifikasi JSON-nya dengan menambahkan
     * item CUSTOMER_TOO_FAR_AWAY. Kembalikan Response baru, atau null jika tidak dimodifikasi.
     */
    private Object modifyResponse(Object response, ClassLoader cl) {
        try {
            Object request = XposedHelpers.callMethod(response, "request");
            String url = String.valueOf(request);
            if (!url.contains("cancel/reasons")) return null;

            // Baca body tanpa mengonsumsi
            Object peek = XposedHelpers.callMethod(response, "peekBody", 1024L * 1024L);
            String body = (String) XposedHelpers.callMethod(peek, "string");
            if (body == null) return null;

            // Modifikasi JSON: sisipkan item sebelum penutup array "reasons"
            // Cari pola:  ]}}  atau  ]}  (akhir JSON)
            String modified;
            if (body.contains("]}}")) {
                // struktur: {"success":true,"data":{"reasons":[...]}}
                int idx = body.lastIndexOf("]}}");
                if (idx > 0) {
                    modified = body.substring(0, idx) + "," + INJECT_ITEM + body.substring(idx);
                } else {
                    return null;
                }
            } else {
                // struktur lain (jarang)
                return null;
            }

            // Hindari duplikasi kalau item sudah ada
            if (body.contains("CUSTOMER_TOO_FAR_AWAY")) return null;

            // Buat MediaType baru (application/json)
            Class<?> mediaTypeClass = XposedHelpers.findClass("okhttp3.MediaType", cl);
            Object mediaType = XposedHelpers.callStaticMethod(
                mediaTypeClass, "parse", "application/json; charset=utf-8"
            );

            // Buat ResponseBody baru
            Class<?> responseBodyClass = XposedHelpers.findClass("okhttp3.ResponseBody", cl);
            Object newBody = XposedHelpers.callStaticMethod(
                responseBodyClass, "create", mediaType, modified
            );

            // Buat Response baru dari response lama, ganti body-nya
            Object builder = XposedHelpers.callMethod(response, "newBuilder");
            builder = XposedHelpers.callMethod(builder, "body", newBody);
            Object newResponse = XposedHelpers.callMethod(builder, "build");

            XposedBridge.log("BelajarHook: berhasil menyuntikkan CUSTOMER_TOO_FAR_AWAY");
            return newResponse;
        } catch (Throwable t) {
            XposedBridge.log("BelajarHook modifyResponse err: " + t);
            return null;
        }
    }
}
