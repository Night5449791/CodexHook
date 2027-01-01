# CodexHook

LSPosed module for the Codex launcher (`com.codex.launcher`).

## Current hook (0.2.0)

- Forces `WebView.setWebContentsDebuggingEnabled(true)` so the launcher WebView can be inspected with `chrome://inspect`.
- Hooks `WebView.loadDataWithBaseURL` to dump the decrypted HTML to the app's private `files/codexhook/last_load.html`.
- Injects `assets/codexhook.js` before the launcher page scripts. The script wraps `window._buq8pz52` and fakes the `/v1/app/me`, `/v1/app/heartbeat`, and WebSocket status path so the launcher treats the device as having an active `PAID` subscription.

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
