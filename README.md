# CodexHook

LSPosed module for the Codex launcher (`com.codex.launcher`).

## Current hook (0.4.13)

- Forces `WebView.setWebContentsDebuggingEnabled(true)` so the launcher WebView can be inspected with `chrome://inspect`.
- Hooks `WebView.loadDataWithBaseURL` to dump the decrypted HTML to the app's private `files/codexhook/last_load.html`.
- Injects `assets/codexhook.js` before the launcher page scripts. The script wraps the native bridge (`window._buq8pz52` and the newer `window._bq3cvug1`) and fakes the token, `/v1/app/me`, `/v1/app/heartbeat`, and WebSocket status path so the launcher treats the device as having an active `PAID` subscription (`CodexHook` / `Active`).
- Hooks `PackageInstaller.Session.openWrite` and `commit`. When the `APK install backend` is set to `InstallerX Revived` and `com.rosan.installer.x.revived` is installed, the finished session APK is copied from `Session.openRead` into `MediaStore` Downloads under `CodexHook/` and the system installer session is abandoned in favor of InstallerX Revived. The session stream itself is left untouched so `Session.fsync` still works.
- Adds `InstallerX Revived` to the Settings > Device > APK install backend cycle when InstallerX Revived is installed. The backend value is encoded as `InstallerX Revived|com.rosan.installer.x.revived` and passed through the existing native bridge calls; `Package Installer` keeps the stock installer flow. A `MutationObserver` keeps the Settings label on `InstallerX Revived` when the launcher re-renders its own state.
- Patches `_moaqr3p` device info so the cert mismatch/stock Roblox flags are false, preventing the launcher's `Uninstall Existing App` keystore-conflict prompt. A DOM guard also strips the modal's `open` class if the launcher opens it from any other code path (e.g. the `_cu5i4i3` local-build callback).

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
