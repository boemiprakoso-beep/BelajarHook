package com.coba.belajarhook;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.TextView;

import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class HookEntry implements IXposedHookLoadPackage {

    private static final String TARGET_PACKAGE = "com.gojek.partner";
    private static final String MODULE_PACKAGE = "com.coba.belajarhook";
    private static final Set<String> hookedClasses = new HashSet<>();
    private static final Set<View> allRootViews = new HashSet<>();
    private static final long LOG_INTERVAL = 3000; // 3 detik
    private static long lastLogTime = 0;

    private static final String INJECT_ITEM =
        "{\"id\":52,\"code\":\"CUSTOMER_TOO_FAR_AWAY\",\"text\":\"Lokasi penjemputan terlalu jauh\",\"is_disabled\":false}";

    private boolean isModEnabled() {
        try {
            XSharedPreferences prefs = new XSharedPreferences(MODULE_PACKAGE, MainActivity.PREFS_NAME);
            prefs.makeWorldReadable();
            prefs.reload();
            boolean enabled = prefs.getBoolean(MainActivity.KEY_ENABLED, true);
            long expiredAt = prefs.getLong(MainActivity.KEY_EXPIRED_AT, 0);
            if (expiredAt > 0 && System.currentTimeMillis() > expiredAt) return false;
            return enabled;
        } catch (Throwable t) {
            try {
                File f = new File("/data/data/" + MODULE_PACKAGE + "/shared_prefs/" + MainActivity.PREFS_NAME + ".xml");
                if (!f.exists()) return true;
                java.io.FileInputStream fis = new java.io.FileInputStream(f);
                byte[] buf = new byte[(int) f.length()];
                fis.read(buf);
                fis.close();
                String xml = new String(buf, "UTF-8");
                int idx = xml.indexOf("name=\"" + MainActivity.KEY_ENABLED + "\"");
                if (idx >= 0) {
                    int v = xml.indexOf("value=\"", idx);
                    if (v >= 0 && xml.substring(v + 7, v + 12).startsWith("false")) return false;
                }
                return true;
            } catch (Throwable ignored) {
                return true;
            }
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        // Terima semua proses turunan com.gojek.partner
        if (!lpparam.packageName.startsWith(TARGET_PACKAGE)) return;

        if (!isModEnabled()) return;
        XposedBridge.log("BelajarHook aktif di proses: " + lpparam.packageName + " (" + lpparam.processName + ")");

        // 1. Hook OkHttp cancel reasons (sama seperti sebelumnya)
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
                    try {
                        XposedHelpers.findAndHookMethod(callClass, "execute", new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam p) {
                                Object response = p.getResult();
                                if (response != null) {
                                    Object modified = modifyResponse(response, lpparam.classLoader);
                                    if (modified != null) p.setResult(modified);
                                }
                            }
                        });
                    } catch (Throwable ignored) {}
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
                                                    if (modified != null) args[1] = modified;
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
                                } catch (Throwable ignored) {}
                            }
                        });
                    } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable ignored) {}

        // 2. Hook WindowManagerGlobal untuk semua root view
        try {
            Class<?> wmGlobal = XposedHelpers.findClass("android.view.WindowManagerGlobal", lpparam.classLoader);
            XposedHelpers.findAndHookMethod(wmGlobal, "addView", View.class,
                    ViewGroup.LayoutParams.class,
                    android.view.Display.class,
                    WindowManager.LayoutParams.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                View view = (View) param.args[0];
                                if (view != null) {
                                    synchronized (allRootViews) {
                                        allRootViews.add(view);
                                    }
                                }
                            } catch (Throwable ignored) {}
                        }
                    });
            XposedBridge.log("BelajarHook: hook WindowManagerGlobal sukses");
        } catch (Throwable t) {
            XposedBridge.log("BelajarHook: gagal hook WindowManager -> " + t);
        }

        // 3. Hook Application.onCreate untuk mulai monitor
        try {
            XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Application app = (Application) param.thisObject;
                    if (app != null && app.getPackageName().startsWith(TARGET_PACKAGE)) {
                        startAutoAcceptMonitor();
                    }
                }
            });
        } catch (Throwable ignored) {}
    }

    private void startAutoAcceptMonitor() {
        final Handler handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    View found = null;
                    synchronized (allRootViews) {
                        for (View root : allRootViews) {
                            if (root == null) continue;
                            try {
                                if (!root.isShown()) continue;
                                View btn = findViewByText(root, "Terima");
                                if (btn != null && btn.isEnabled() && btn.isShown()) {
                                    found = btn;
                                    break;
                                }
                            } catch (Throwable ignored) {}
                        }
                    }

                    if (found != null) {
                        XposedBridge.log("BelajarHook: >>> AUTO-KLIK TERIMA <<<");
                        found.performClick();
                    } else {
                        long now = System.currentTimeMillis();
                        if (now - lastLogTime > LOG_INTERVAL) {
                            XposedBridge.log("BelajarHook: belum ada tombol Terima (root count=" + allRootViews.size() + ")");
                            // dump ringkas semua TextView di root yang terlihat
                            synchronized (allRootViews) {
                                for (View root : allRootViews) {
                                    if (root != null && root.isShown()) {
                                        dumpTextViews(root);
                                        break; // hanya dump root pertama yang terlihat
                                    }
                                }
                            }
                            lastLogTime = now;
                        }
                    }
                } catch (Throwable t) {
                    XposedBridge.log("BelajarHook monitor err: " + t);
                }
                handler.postDelayed(this, 500);
            }
        }, 2000);
    }

    private void dumpTextViews(View root) {
        if (root == null) return;
        if (root instanceof TextView) {
            CharSequence txt = ((TextView) root).getText();
            if (txt != null && txt.length() > 0 && txt.length() < 80) {
                XposedBridge.log("BelajarHook TV: [" + txt + "]");
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                dumpTextViews(g.getChildAt(i));
            }
        }
    }

    private View findViewByText(View root, String prefix) {
        if (root == null) return null;
        if (root instanceof TextView) {
            CharSequence text = ((TextView) root).getText();
            if (text != null && text.toString().startsWith(prefix)) {
                return root;
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findViewByText(group.getChildAt(i), prefix);
                if (found != null) return found;
            }
        }
        return null;
    }

    private Object modifyResponse(Object response, ClassLoader cl) {
        try {
            Object request = XposedHelpers.callMethod(response, "request");
            String url = String.valueOf(request);
            if (!url.contains("cancel/reasons")) return null;

            Object peek = XposedHelpers.callMethod(response, "peekBody", 1024L * 1024L);
            String body = (String) XposedHelpers.callMethod(peek, "string");
            if (body == null) return null;
            if (body.contains("CUSTOMER_TOO_FAR_AWAY")) return null;

            String modified;
            if (body.contains("]}}")) {
                int idx = body.lastIndexOf("]}}");
                if (idx > 0) {
                    modified = body.substring(0, idx) + "," + INJECT_ITEM + body.substring(idx);
                } else return null;
            } else return null;

            Class<?> mediaTypeClass = XposedHelpers.findClass("okhttp3.MediaType", cl);
            Object mediaType = XposedHelpers.callStaticMethod(mediaTypeClass, "parse", "application/json; charset=utf-8");
            Class<?> responseBodyClass = XposedHelpers.findClass("okhttp3.ResponseBody", cl);
            Object newBody = XposedHelpers.callStaticMethod(responseBodyClass, "create", mediaType, modified);

            Object builder = XposedHelpers.callMethod(response, "newBuilder");
            builder = XposedHelpers.callMethod(builder, "body", newBody);
            Object newResponse = XposedHelpers.callMethod(builder, "build");

            XposedBridge.log("BelajarHook: injeksi CUSTOMER_TOO_FAR_AWAY sukses");
            return newResponse;
        } catch (Throwable t) {
            return null;
        }
    }
}
