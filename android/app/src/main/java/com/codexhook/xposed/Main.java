package com.codexhook.xposed;

import android.content.ContentValues;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * CodexHook entry point. Runs in com.codex.launcher, forces WebView debugging,
 * captures the decrypted HTML, injects the CodexHook bridge wrapper, and
 * redirects PackageInstaller sessions to InstallerX Revived when available.
 */
public final class Main extends XposedModule {

    private static final String TAG = "CodexHook";
    private static final String TARGET_PACKAGE = "com.codex.launcher";
    private static final String SCRIPT_ASSET = "assets/codexhook.js";
    private static final String INSTALLER_X_PACKAGE = "com.rosan.installer.x.revived";
    private static final String APK_MIME = "application/vnd.android.package-archive";

    private volatile String hookScript;
    private volatile Context appContext;
    private volatile boolean installerXBackend = false;
    private final Map<Object, String> installNames =
            Collections.synchronizedMap(new IdentityHashMap<>());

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
        hookContext();
        hookWebViewDebugging();
        hookConsole();
        hookHtmlLoad();
        hookPackageInstaller();
    }

    private void hookConsole() {
        try {
            Method method = WebChromeClient.class.getDeclaredMethod(
                    "onConsoleMessage", ConsoleMessage.class);
            hook(method).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    try {
                        Object arg = chain.getArg(0);
                        if (arg instanceof ConsoleMessage) {
                            String text = ((ConsoleMessage) arg).message();
                            String prefix = "[CodexHook:backend] ";
                            if (text != null && text.startsWith(prefix)) {
                                String value = text.substring(prefix.length()).trim();
                                installerXBackend = value.startsWith("InstallerX Revived|")
                                        || value.equals("InstallerX Revived");
                                log(Log.INFO, TAG, "APK install backend: " + value
                                        + " -> installerX=" + installerXBackend);
                            }
                        }
                    } catch (Throwable t) {
                        log(Log.WARN, TAG, "console backend parse failed", t);
                    }
                    return chain.proceed();
                }
            });
            log(Log.INFO, TAG, "hooked WebChromeClient.onConsoleMessage");
        } catch (Throwable t) {
            log(Log.WARN, TAG, "console hook unavailable", t);
        }
    }

    private void hookContext() {
        try {
            Method method = ContextWrapper.class.getDeclaredMethod("attachBaseContext", Context.class);
            hook(method).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Context base = chain.getArg(0) instanceof Context ? (Context) chain.getArg(0) : null;
                    Object result = chain.proceed();
                    if (base != null && appContext == null) {
                        Context app = base.getApplicationContext();
                        appContext = app != null ? app : base;
                    }
                    return result;
                }
            });
        } catch (Throwable t) {
            log(Log.WARN, TAG, "context hook unavailable", t);
        }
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
                            captureContext(chain.getThisObject());
                            String script = hookScript;
                            if (script != null && !script.isEmpty() && !html.contains("__codexHook")) {
                                boolean installerXInstalled = appContext != null
                                        && isInstallerXInstalled(appContext);
                                String config = "window.__codexHookInstallerXInstalled="
                                        + (installerXInstalled ? "true" : "false") + ";"
                                        + "window.__codexHookInstallerXPackage=\""
                                        + INSTALLER_X_PACKAGE + "\";\n";
                                html = inject(html, config + script);
                                args[1] = html;
                            }
                            dumpHtml(chain.getThisObject(), html);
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

    private void hookPackageInstaller() {
        try {
            Class<?> sessionClass = PackageInstaller.Session.class;

            Method openWrite = sessionClass.getDeclaredMethod(
                    "openWrite", String.class, long.class, long.class);
            hook(openWrite).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object result = chain.proceed();
                    try {
                        Context ctx = appContext;
                        if (result instanceof OutputStream && ctx != null
                                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                                && installerXBackend && isInstallerXInstalled(ctx)) {
                            String name = chain.getArg(0) instanceof String
                                    ? (String) chain.getArg(0) : "codex-install.apk";
                            installNames.put(chain.getThisObject(), name);
                            log(Log.INFO, TAG, "tracking install session for InstallerX: " + name);
                        }
                    } catch (Throwable t) {
                        log(Log.WARN, TAG, "openWrite tracking failed", t);
                    }
                    return result;
                }
            });

            Method commit = sessionClass.getDeclaredMethod("commit", IntentSender.class);
            hook(commit).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    try {
                        Object session = chain.getThisObject();
                        String name = installNames.remove(session);
                        Context ctx = appContext;
                        if (name != null && ctx != null && installerXBackend && isInstallerXInstalled(ctx)) {
                            Uri uri = mirrorSessionToDownloads(ctx, (PackageInstaller.Session) session, name);
                            if (uri != null && launchInstallerX(ctx, uri)) {
                                try {
                                    ((PackageInstaller.Session) session).abandon();
                                } catch (Throwable ignored) {
                                }
                                log(Log.INFO, TAG, "redirected install to InstallerX: " + uri);
                                return null;
                            }
                            if (uri != null) deleteDownload(ctx, uri);
                            log(Log.WARN, TAG, "InstallerX redirect failed; falling back to system installer");
                        }
                    } catch (Throwable t) {
                        log(Log.WARN, TAG, "commit redirect failed", t);
                    }
                    return chain.proceed();
                }
            });
            log(Log.INFO, TAG, "hooked PackageInstaller.Session openWrite/commit");
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "failed to hook PackageInstaller", t);
        }
    }

    private void captureContext(Object webViewObject) {
        if (!(webViewObject instanceof WebView) || appContext != null) return;
        Context context = ((WebView) webViewObject).getContext();
        if (context == null) return;
        Context app = context.getApplicationContext();
        appContext = app != null ? app : context;
    }

    private boolean isInstallerXInstalled(Context ctx) {
        try {
            ctx.getPackageManager().getPackageInfo(INSTALLER_X_PACKAGE, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private Uri mirrorSessionToDownloads(Context ctx, PackageInstaller.Session session, String name) {
        Uri uri = null;
        try {
            uri = createDownloadUri(ctx, name);
            if (uri == null) return null;
            try (InputStream in = session.openRead(name);
                 OutputStream out = ctx.getContentResolver().openOutputStream(uri)) {
                if (in == null || out == null) {
                    deleteDownload(ctx, uri);
                    return null;
                }
                byte[] buffer = new byte[65536];
                int read;
                long total = 0;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    total += read;
                }
                out.flush();
                log(Log.INFO, TAG, "mirrored " + total + " bytes to " + uri);
            }
            finalizeDownload(ctx, uri);
            return uri;
        } catch (Throwable t) {
            log(Log.WARN, TAG, "session mirror failed", t);
            if (uri != null) deleteDownload(ctx, uri);
            return null;
        }
    }

    private Uri createDownloadUri(Context ctx, String name) {
        try {
            String safeName = name == null ? "" : name.trim();
            if (safeName.isEmpty()) safeName = "codex-install.apk";
            if (!safeName.toLowerCase(Locale.ROOT).endsWith(".apk")) safeName += ".apk";

            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, safeName);
            values.put(MediaStore.MediaColumns.MIME_TYPE, APK_MIME);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/CodexHook");
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            return ctx.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        } catch (Throwable t) {
            log(Log.WARN, TAG, "MediaStore insert failed", t);
            return null;
        }
    }

    private void finalizeDownload(Context ctx, Uri uri) {
        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.IS_PENDING, 0);
            ctx.getContentResolver().update(uri, values, null, null);
        } catch (Throwable t) {
            log(Log.WARN, TAG, "MediaStore finalize failed", t);
        }
    }

    private void deleteDownload(Context ctx, Uri uri) {
        if (ctx == null || uri == null) return;
        try {
            ctx.getContentResolver().delete(uri, null, null);
        } catch (Throwable ignored) {
        }
    }

    private boolean launchInstallerX(Context ctx, Uri uri) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, APK_MIME);
            intent.setPackage(INSTALLER_X_PACKAGE);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.grantUriPermission(INSTALLER_X_PACKAGE, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            ctx.startActivity(intent);
            return true;
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "failed to launch InstallerX", t);
            return false;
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
