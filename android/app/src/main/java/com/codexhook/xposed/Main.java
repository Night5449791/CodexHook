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
import android.webkit.WebView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FilterOutputStream;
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
    private final Map<Object, InstallCapture> installCaptures =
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
        hookHtmlLoad();
        hookPackageInstaller();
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

    private void hookPackageInstaller() {
        try {
            Class<?> sessionClass = PackageInstaller.Session.class;

            Method openWrite = sessionClass.getDeclaredMethod(
                    "openWrite", String.class, long.class, long.class);
            hook(openWrite).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    OutputStream original = (OutputStream) chain.proceed();
                    try {
                        Context ctx = appContext;
                        if (original != null && ctx != null
                                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                                && isInstallerXInstalled(ctx)) {
                            String name = chain.getArg(0) instanceof String
                                    ? (String) chain.getArg(0) : "codex-install.apk";
                            Uri uri = createDownloadUri(ctx, name);
                            if (uri != null) {
                                OutputStream mediaOut = ctx.getContentResolver().openOutputStream(uri);
                                if (mediaOut != null) {
                                    InstallCapture capture = new InstallCapture(uri);
                                    installCaptures.put(chain.getThisObject(), capture);
                                    log(Log.INFO, TAG, "capturing install APK for InstallerX: " + uri);
                                    return new TeeOutputStream(original, mediaOut, capture);
                                }
                                deleteDownload(ctx, uri);
                            }
                        }
                    } catch (Throwable t) {
                        log(Log.WARN, TAG, "openWrite capture failed", t);
                    }
                    return original;
                }
            });

            Method commit = sessionClass.getDeclaredMethod("commit", IntentSender.class);
            hook(commit).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    try {
                        Object session = chain.getThisObject();
                        InstallCapture capture = installCaptures.remove(session);
                        Context ctx = appContext;
                        if (capture != null && ctx != null && !capture.failed
                                && isInstallerXInstalled(ctx)) {
                            finalizeDownload(ctx, capture.uri);
                            if (launchInstallerX(ctx, capture.uri)) {
                                try {
                                    ((PackageInstaller.Session) session).abandon();
                                } catch (Throwable ignored) {
                                }
                                log(Log.INFO, TAG, "redirected install to InstallerX: " + capture.uri);
                                return null;
                            }
                            log(Log.WARN, TAG, "InstallerX launch failed; falling back to system installer");
                        }
                        if (capture != null) {
                            deleteDownload(ctx, capture.uri);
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

    private static final class InstallCapture {
        final Uri uri;
        volatile boolean failed;

        InstallCapture(Uri uri) {
            this.uri = uri;
        }
    }

    private static final class TeeOutputStream extends FilterOutputStream {
        private final OutputStream second;
        private final InstallCapture capture;

        TeeOutputStream(OutputStream first, OutputStream second, InstallCapture capture) {
            super(first);
            this.second = second;
            this.capture = capture;
        }

        @Override
        public void write(int b) throws IOException {
            out.write(b);
            if (!capture.failed) {
                try {
                    second.write(b);
                } catch (IOException e) {
                    capture.failed = true;
                }
            }
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
            if (!capture.failed) {
                try {
                    second.write(b, off, len);
                } catch (IOException e) {
                    capture.failed = true;
                }
            }
        }

        @Override
        public void flush() throws IOException {
            out.flush();
            if (!capture.failed) {
                try {
                    second.flush();
                } catch (IOException e) {
                    capture.failed = true;
                }
            }
        }

        @Override
        public void close() throws IOException {
            IOException firstError = null;
            try {
                out.close();
            } catch (IOException e) {
                firstError = e;
            }
            try {
                second.close();
            } catch (IOException e) {
                capture.failed = true;
                if (firstError == null) firstError = e;
            }
            if (firstError != null) throw firstError;
        }
    }
}
