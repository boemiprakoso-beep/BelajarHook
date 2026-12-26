package com.coba.belajarhook;

import android.app.Activity;
import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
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

    private static final String INJECT_ITEM =
        "{\"id\":52,\"code\":\"CUSTOMER_TOO_FAR_AWAY\",\"text\":\"Lokasi penjemputan terlalu jauh\",\"is_disabled\":false}";

    private boolean isModEnabled() {
        try {
            XSharedPreferences prefs = new XSharedPreferences(MODULE_PACKAGE, MainActivity.PREFS_NAME);
            prefs.makeWorldReadable();
            prefs.reload();

            boolean enabled = prefs.getBoolean(MainActivity.KEY_ENABLED, true);
            long expiredAt = prefs.getLong(MainActivity.KEY_EXPIRED_AT, 0);

            if (expiredAt > 0 && System.currentTimeMillis() > expiredAt) {
                XposedBridge.log("BelajarHook: EXPIRED (tanggal habis)");
                return false;
            }
            if (!enabled) {
                XposedBridge.log("BelajarHook: NONAKTIF (dimatikan lewat UI)");
                return false;
            }
            return true;
        } catch (Throwable t) {
            try {
                File f = new File("/data/data/" + MODULE_PACKAGE
                        + "/shared_prefs/" + MainActivity.PREFS_NAME + ".xml");
                if (!f.exists()) return true;

                java.io.FileInputStream fis = new java.io.FileInputStream(f);
                byte[] buf = new byte[(int) f.length()];
                fis.read(buf);
                fis.close();
                String xml = new String(buf, "UTF-8");

                int idx = xml.indexOf("name=\"" + MainActivity.KEY_ENABLED + "\"");
                if (idx >= 0) {
                    int v = xml.indexOf("value=\"", idx);
                    if (v >= 0 && xml.substring(v + 7, v + 12).startsWith("false")) {
                        return false;
                    }
                }
                int eidx = xml.indexOf("name=\"" + MainActivity.KEY_EXPIRED_AT + "\"");
                if (eidx >= 0) {
                    int v = xml.indexOf("value=\"", eidx);
                    if (v >= 0) {
                        int end = xml.indexOf("\"", v + 7);
                        if (end > v + 7) {
                            long expiredAt = Long.parseLong(xml.substring(v + 7, end));
                            if (expiredAt > 0 && System.currentTimeMillis() > expiredAt) {
                                return false;
                            }
                        }
                    }
                }
                return true;
            } catch (Throwable ignored) {
                return true;
            }
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!TARGET_PACKAGE.equals(lpparam.packageName)) return;

        if (!isModEnabled()) {
            XposedBridge.log("BelajarHook: tidak aktif, skip hook.");
            return;
        }

        XposedBridge.log("BelajarHook aktif di: " + lpparam.packageName);

        // 1. Hook OkHttp response /v1/cancel/reasons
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
                                            if ("onResponse".equals(method.getName())
                                                    && args != null && args.length >= 2) {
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

        // 2. Hook Application.onCreate untuk auto-accept
        try {
            XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Application app = (Application) param.thisObject;
                    if (app != null && TARGET_PACKAGE.equals(app.getPackageName())) {
                        XposedBridge.log("BelajarHook: Application.onCreate -> mulai auto-accept monitor");
                        startAutoAcceptMonitor();
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("BelajarHook: gagal hook Application -> " + t);
        }
    }

    private void startAutoAcceptMonitor() {
        final Handler handler = new Handler(Looper.getMainLooper());
        final long[] lastLogTime = {0};

        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    Activity current = getCurrentActivity();

                    if (current == null) {
                        // log hanya tiap 5 detik agar tidak banjir
                        long now = System.currentTimeMillis();
                        if (now - lastLogTime[0] > 5000) {
                            XposedBridge.log("BelajarHook: currentActivity = null");
                            lastLogTime[0] = now;
                        }
                    } else {
                        String pkg = current.getPackageName();
                        String actName = current.getClass().getName();

                        if (TARGET_PACKAGE.equals(pkg)) {
                            View root = current.getWindow().getDecorView();
                            View acceptBtn = findViewByText(root, "Terima");

                            if (acceptBtn == null) {
                                long now = System.currentTimeMillis();
                                if (now - lastLogTime[0] > 3000) {
                                    XposedBridge.log("BelajarHook: tombol 'Terima' TIDAK ditemukan di " + actName);
                                    dumpTextViews(root);
                                    lastLogTime[0] = now;
                                }
                            } else {
                                boolean enabled = acceptBtn.isEnabled();
                                boolean shown = acceptBtn.isShown();
                                XposedBridge.log("BelajarHook: tombol Terima ditemukan! enabled=" + enabled + " shown=" + shown);
                                if (enabled && shown) {
                                    XposedBridge.log("BelajarHook: >>> AUTO-KLIK TERIMA <<<");
                                    acceptBtn.performClick();
                                } else {
                                    XposedBridge.log("BelajarHook: tombol belum bisa diklik (enabled=" + enabled + ", shown=" + shown + ")");
                                }
                            }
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
            if (txt != null && txt.length() > 0 && txt.length() < 60) {
                XposedBridge.log("BelajarHook TV: [" + txt + "] class=" + root.getClass().getSimpleName());
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                dumpTextViews(g.getChildAt(i));
            }
        }
    }

    private Activity getCurrentActivity() {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Object currentActivityThread = XposedHelpers.callStaticMethod(activityThread, "currentActivityThread");
            if (currentActivityThread == null) return null;

            Object activitiesObj = XposedHelpers.getObjectField(currentActivityThread, "mActivities");
            if (activitiesObj instanceof Map) {
                Map<?, ?> activities = (Map<?, ?>) activitiesObj;
                for (Object value : activities.values()) {
                    if (value != null) {
                        Object activity = XposedHelpers.getObjectField(value, "activity");
                        if (activity instanceof Activity) {
                            Activity act = (Activity) activity;
                            if (TARGET_PACKAGE.equals(act.getPackageName())) {
                                return act;
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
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
                View child = group.getChildAt(i);
                View found = findViewByText(child, prefix);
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
                } else {
                    return null;
                }
            } else {
                return null;
            }

            Class<?> mediaTypeClass = XposedHelpers.findClass("okhttp3.MediaType", cl);
            Object mediaType = XposedHelpers.callStaticMethod(
                mediaTypeClass, "parse", "application/json; charset=utf-8"
            );

            Class<?> responseBodyClass = XposedHelpers.findClass("okhttp3.ResponseBody", cl);
            Object newBody = XposedHelpers.callStaticMethod(
                responseBodyClass, "create", mediaType, modified
            );

            Object builder = XposedHelpers.callMethod(response, "newBuilder");
            builder = XposedHelpers.callMethod(builder, "body", newBody);
            Object newResponse = XposedHelpers.callMethod(builder, "build");

            XposedBridge.log("BelajarHook: injeksi CUSTOMER_TOO_FAR_AWAY sukses");
            return newResponse;
        } catch (Throwable t) {
            XposedBridge.log("BelajarHook modifyResponse err: " + t);
            return null;
        }
    }
}
