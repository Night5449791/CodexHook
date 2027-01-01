package com.codexhook.xposed;

import android.content.Context;
import android.util.Log;
import android.webkit.WebView;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * CodexHook entry point. Runs in com.codex.launcher and installs the first
 * instrumentation hooks: WebView remote debugging and the decrypted HTML load.
 */
public final class Main extends XposedModule {

    private static final String TAG = "CodexHook";
    private static final String TARGET_PACKAGE = "com.codex.launcher";
    private static final String VERSION = "0.1.0";
    private static final String BOOT_SCRIPT =
            "<script>(function(){try{window.__codexHook={version:'" + VERSION
                    + "',native:'libxposed'};console.log('[CodexHook] injected');}"
                    + "catch(e){}})();</script>";

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        if (!TARGET_PACKAGE.equals(param.getProcessName())) {
            detach();
        }
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (!TARGET_PACKAGE.equals(param.getPackageName())) return;

        log(Log.INFO, TAG, "loaded in " + param.getPackageName() + " (libxposed " + getApiVersion() + ")");
        hookWebViewDebugging();
        hookHtmlLoad();
    }

    private void hookWebViewDebugging() {
        try {
            Method method = WebView.class.getDeclaredMethod(
                    "setWebContentsDebuggingEnabled", boolean.class);
            hook(method).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    return chain.proceedWith(Boolean.TRUE);
                }
            });
            log(Log.INFO, TAG, "hooked WebView.setWebContentsDebuggingEnabled -> true");
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "failed to hook WebView debugging", t);
        }
    }

    private void hookHtmlLoad() {
        try {
            Method method = WebView.class.getDeclaredMethod(
                    "loadDataWithBaseURL",
                    String.class, String.class, String.class, String.class, String.class);
            hook(method).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object[] args = chain.getArgs().toArray();
                    try {
                        if (args.length >= 2 && args[1] instanceof String) {
                            String html = (String) args[1];
                            dumpHtml(chain.getThisObject(), html);
                            if (!html.contains("__codexHook")) {
                                args[1] = inject(html);
                            }
                        }
                    } catch (Throwable t) {
                        log(Log.WARN, TAG, "loadDataWithBaseURL hook failed", t);
                    }
                    return chain.proceed(args);
                }
            });
            log(Log.INFO, TAG, "hooked WebView.loadDataWithBaseURL");
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "failed to hook WebView.loadDataWithBaseURL", t);
        }
    }

    private void dumpHtml(Object webViewObject, String html) {
        if (!(webViewObject instanceof WebView)) return;
        Context context = ((WebView) webViewObject).getContext();
        File dir = new File(context.getFilesDir(), "codexhook");
        if (!dir.exists() && !dir.mkdirs()) return;
        File out = new File(dir, "last_load.html");
        try (FileOutputStream stream = new FileOutputStream(out)) {
            stream.write(html.getBytes(StandardCharsets.UTF_8));
            log(Log.INFO, TAG, "dumped HTML (" + html.length() + " chars) to " + out);
        } catch (Throwable t) {
            log(Log.WARN, TAG, "failed to dump HTML", t);
        }
    }

    private static String inject(String html) {
        int index = html.toLowerCase(Locale.ROOT).lastIndexOf("</body>");
        if (index >= 0) {
            return html.substring(0, index) + BOOT_SCRIPT + html.substring(index);
        }
        return html + BOOT_SCRIPT;
    }
}
