# CodexHook

LSPosed module for the Codex launcher (`com.codex.launcher`).

## Current hook (0.1.0)

- Forces `WebView.setWebContentsDebuggingEnabled(true)` so the launcher WebView can be inspected with `chrome://inspect`.
- Hooks `WebView.loadDataWithBaseURL` to dump the decrypted HTML to the app's private `files/codexhook/last_load.html` and inject a small `window.__codexHook` marker script.

## Build

GitHub Actions builds the debug APK on push and exposes it as the `CodexHook-debug` artifact.

Local build:

```bash
gradle -p android assembleDebug
```

## Target

- Package: `com.codex.launcher`
- Reference APK: `workspace/codex-android-launcher-1.1.7.apk`
- LSPosed API: 102 (`io.github.libxposed:api:102.0.0`)
