package com.codexhook.xposed;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.util.Log;
import android.webkit.WebView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * CodexHook entry point. Runs in com.codex.launcher, forces WebView debugging,
 * captures the decrypted HTML, and injects the CodexHook bridge wrapper before
 * the launcher page scripts run.
 */
public final class Main extends XposedModule {

    private static final String TAG = "CodexHook";
    private static final String TARGET_PACKAGE = "com.codex.launcher";
    private static final String SCRIPT_ASSET = "assets/codexhook.js";

    private volatile String hookScript;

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
        loadHookScript();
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
                    Object[] args = chain.getArgs().toArray();
                    if (args.length > 0) args[0] = Boolean.TRUE;
                    return chain.proceed(args);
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
                            String script = hookScript;
                            if (script != null && !script.isEmpty() && !html.contains("__codexHook")) {
                                args[1] = inject(html, script);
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

    private String loadHookScript() {
        String cached = hookScript;
        if (cached != null) return cached;
        try {
            ApplicationInfo info = getModuleApplicationInfo();
            if (info == null || info.sourceDir == null) {
                log(Log.WARN, TAG, "module sourceDir unavailable");
                return "";
            }
            try (ZipFile zip = new ZipFile(info.sourceDir)) {
                ZipEntry entry = zip.getEntry(SCRIPT_ASSET);
                if (entry == null) {
                    log(Log.WARN, TAG, "missing " + SCRIPT_ASSET);
                    return "";
                }
                try (InputStream in = zip.getInputStream(entry)) {
                    hookScript = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                    log(Log.INFO, TAG, "loaded " + SCRIPT_ASSET + " (" + hookScript.length() + " chars)");
                    return hookScript;
                }
            }
        } catch (Throwable t) {
            log(Log.WARN, TAG, "failed to load " + SCRIPT_ASSET, t);
            return "";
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

    private static String inject(String html, String script) {
        String tag = "<script>\n" + script + "\n</script>";
        int head = html.toLowerCase(Locale.ROOT).indexOf("<head>");
        if (head >= 0) {
            int at = head + "<head>".length();
            return html.substring(0, at) + tag + html.substring(at);
        }
        return tag + html;
    }
}
