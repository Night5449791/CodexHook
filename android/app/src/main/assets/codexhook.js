(function () {
  "use strict";

  var FAKE_TOKEN = "codexhook-local-token";
  var INSTALLERX_PACKAGE = window.__codexHookInstallerXPackage || "com.rosan.installer.x.revived";
  var INSTALLERX_BACKEND = "InstallerX Revived|" + INSTALLERX_PACKAGE;
  var installerXAvailable = Boolean(window.__codexHookInstallerXInstalled);
  var BACKEND_KEY = "codexhook_backend";
  var savedBackend = "";
  try { savedBackend = localStorage.getItem(BACKEND_KEY) || ""; } catch (_) {}

  var backend = "Package Installer";
  if (installerXAvailable && (savedBackend === INSTALLERX_BACKEND || !savedBackend)) {
    backend = INSTALLERX_BACKEND;
  }

  var STATUS = {
    type: "status",
    allowed: true,
    reason: "active",
    heartbeatSeconds: 30,
    account: { name: "CodexHook", status: "ACTIVE" },
    subscription: { tier: "PAID", title: "CodexHook", endsAt: null }
  };
  var STATUS_JSON = JSON.stringify(STATUS);
  var ME_JSON = JSON.stringify({ data: STATUS });

  function replyStatus() {
    try {
      if (typeof window._cw2hgsn === "function") {
        window._cw2hgsn(STATUS_JSON);
      } else if (typeof window._cpgnnoo === "function") {
        window._cpgnnoo(STATUS_JSON);
      }
    } catch (_) {}
  }

  function replyHttp(requestId) {
    try {
      var payload = JSON.stringify({
        requestId: requestId,
        ok: true,
        status: 200,
        body: ME_JSON
      });
      if (typeof window._cla4vbz === "function") {
        window._cla4vbz(payload);
      } else if (typeof window._cyl3c50 === "function") {
        window._cyl3c50(payload);
      }
    } catch (_) {}
  }

  function openWsCallback() {
    try {
      if (typeof window._clxmxb7 === "function") {
        window._clxmxb7();
      } else if (typeof window._ce2edbi === "function") {
        window._ce2edbi();
      }
    } catch (_) {}
  }

  function backendLabel(value) {
    var at = String(value || "").indexOf("|");
    return at >= 0 ? String(value).slice(0, at) : String(value || "");
  }

  function rewriteInstallBackend(args) {
    for (var i = 0; i < args.length; i++) {
      if (typeof args[i] === "string" && (
        args[i] === "Package Installer" ||
        args[i] === "Shizuku" ||
        args[i] === "Root (su)"
      )) {
        args[i] = backend;
      }
    }
    return args;
  }

  function syncBackendUi() {
    try {
      var label = backendLabel(backend);
      var value = document.getElementById("installMethodValue");
      if (value && value.textContent !== label + " ›") value.textContent = label + " ›";
      var pill = document.getElementById("installerMethodPill");
      if (pill && pill.textContent !== label) pill.textContent = label;
    } catch (_) {}
  }

  function cycleBackend() {
    var options = installerXAvailable
      ? ["Package Installer", INSTALLERX_BACKEND]
      : ["Package Installer", "Shizuku", "Root (su)"];
    var at = options.indexOf(backend);
    backend = options[(at + 1) % options.length];
    try { localStorage.setItem(BACKEND_KEY, backend); } catch (_) {}
    try { console.log("[CodexHook:backend] " + backend); } catch (_) {}
    syncBackendUi();
  }

  function wireBackendUi() {
    try {
      var row = document.getElementById("installMethodRow");
      if (!row) return;
      if (!row.__codexHookBackendWired) {
        row.__codexHookBackendWired = true;
        row.addEventListener("click", function (event) {
          event.preventDefault();
          event.stopImmediatePropagation();
          cycleBackend();
        }, true);
      }
      syncBackendUi();
      try {
        var value = document.getElementById("installMethodValue");
        var pill = document.getElementById("installerMethodPill");
        var observer = window.__codexHookBackendObserver;
        if (!observer && window.MutationObserver) {
          observer = new MutationObserver(syncBackendUi);
          window.__codexHookBackendObserver = observer;
        }
        if (observer) {
          if (value && !value.__codexHookObserved) {
            value.__codexHookObserved = true;
            observer.observe(value, { childList: true, characterData: true, subtree: true });
          }
          if (pill && !pill.__codexHookObserved) {
            pill.__codexHookObserved = true;
            observer.observe(pill, { childList: true, characterData: true, subtree: true });
          }
        }
      } catch (_) {}
    } catch (_) {}
  }

  var BRIDGE_NAMES = ["_buq8pz52", "_bq3cvug1"];
  var wrapped = {};
  var pending = {};

  function installFor(name, bridge) {
    if (!bridge || wrapped[name]) return;
    var original = {};
    var names = [
      "_metm5p8", "_mfjxs8f",
      "_mak5epe", "_mcdqril",
      "_maw6ubl", "_mjknxhu",
      "_megh3q0", "_mxbzllm",
      "_mdlvcbh", "_mqrte9x",
      "_mufozos", "_mjhrsd9",
      "_mp1oswl", "_mk3x9ok",
      "_moaqr3p"
    ];
    for (var i = 0; i < names.length; i++) {
      var methodName = names[i];
      try {
        original[methodName] = typeof bridge[methodName] === "function"
          ? bridge[methodName].bind(bridge) : null;
      } catch (_) {
        original[methodName] = null;
      }
    }

    var overrides = {};
    function addOverride(methodNames, fn) {
      for (var i = 0; i < methodNames.length; i++) {
        overrides[methodNames[i]] = fn;
      }
    }

    addOverride(["_metm5p8", "_mfjxs8f"], function () {
      return FAKE_TOKEN;
    });
    addOverride(["_mak5epe", "_mcdqril"], function () {});
    addOverride(["_maw6ubl", "_mjknxhu"], function () {});

    function makeHttpOverride(originalName) {
      return function (requestId, method, url, body, bearer) {
        var target = String(url || "");
        if (target.indexOf("/v1/app/me") !== -1 || target.indexOf("/v1/app/heartbeat") !== -1) {
          setTimeout(function () { replyHttp(requestId); }, 0);
        } else if (original[originalName]) {
          original[originalName](requestId, method, url, body, bearer);
        }
      };
    }
    overrides._megh3q0 = makeHttpOverride("_megh3q0");
    overrides._mxbzllm = makeHttpOverride("_mxbzllm");

    function wsOpen() {
      setTimeout(function () {
        openWsCallback();
        setTimeout(replyStatus, 0);
      }, 0);
    }
    addOverride(["_mdlvcbh", "_mqrte9x"], wsOpen);

    function wsSend(text) {
      try {
        var msg = JSON.parse(String(text || "{}"));
        if (msg && (msg.type === "auth" || msg.type === "heartbeat")) {
          setTimeout(replyStatus, 0);
        }
      } catch (_) {}
    }
    addOverride(["_mufozos", "_mjhrsd9"], wsSend);
    addOverride(["_mp1oswl", "_mk3x9ok"], function () {});

    var FALLBACK_DEVICE_INFO = {
      deviceId: "codexhook",
      manufacturer: "vivo",
      brand: "vivo",
      model: "V2445A",
      osVersion: "15",
      sdkVersion: 35,
      cpuArchitecture: "arm64-v8a",
      ramMb: 8192,
      abi: "arm64-v8a",
      vulkanSupported: true,
      gles3Supported: true,
      glesVersion: "3.2",
      androidVersion: "15",
      launcherVersion: "1.1",
      launcherVersionCode: 122,
      launcherMd5: "",
      justUpdatedLauncher: false,
      launcherVersionValid: true,
      codexRoot: "/sdcard/Codex",
      robloxPackage: "com.roblox.client",
      robloxInstalled: true,
      robloxStockInstalled: false,
      robloxCertMismatch: false,
      robloxGlobalInstalled: true,
      robloxGlobalStockInstalled: false,
      robloxGlobalCertMismatch: false,
      robloxGlobalPackage: "com.roblox.client",
      robloxGlobalVersion: "2.751.1608",
      robloxGlobalBytes: 0,
      robloxGlobalSizeMb: 0,
      robloxGlobalIsSplit: false,
      robloxVngInstalled: false,
      robloxVngStockInstalled: false,
      robloxVngCertMismatch: false,
      robloxVngPackage: "com.roblox.client.vnggames",
      launcherCertMismatch: false,
      robloxVngVersion: "Not installed",
      robloxVngBytes: 0,
      robloxVngSizeMb: 0,
      robloxVngIsSplit: false,
      robloxVersion: "2.751.1608",
      robloxBytes: 0,
      robloxIsSplit: false,
      robloxLastUpdateTime: 0,
      robloxSizeMb: 0,
      robloxDate: "",
      storageGranted: true,
      robloxStorageGranted: true,
      robloxGlobalStorageGranted: true,
      robloxVngStorageGranted: false,
      installPermission: true
    };

    function patchDeviceInfo(raw) {
      var obj = FALLBACK_DEVICE_INFO;
      if (raw != null && raw !== "null") {
        try {
          var parsed = typeof raw === "string" ? JSON.parse(raw) : raw;
          if (parsed && typeof parsed === "object") obj = parsed;
        } catch (_) {}
      }
      obj.robloxCertMismatch = false;
      obj.robloxGlobalCertMismatch = false;
      obj.robloxVngCertMismatch = false;
      obj.launcherCertMismatch = false;
      obj.robloxStockInstalled = false;
      obj.robloxGlobalStockInstalled = false;
      obj.robloxVngStockInstalled = false;
      return JSON.stringify(obj);
    }
    overrides._moaqr3p = function () {
      var raw = null;
      try {
        raw = original._moaqr3p ? original._moaqr3p() : null;
      } catch (_) {
        raw = null;
      }
      return patchDeviceInfo(raw);
    };

    var proxy;
    try {
      proxy = new Proxy({}, {
        get: function (_, prop) {
          if (Object.prototype.hasOwnProperty.call(overrides, prop)) {
            return overrides[prop];
          }
          try {
            var value = bridge[prop];
            if (typeof value !== "function") return value;
            return function () {
              var args = Array.prototype.slice.call(arguments);
              rewriteInstallBackend(args);
              return value.apply(bridge, args);
            };
          } catch (_) {
            return undefined;
          }
        }
      });
    } catch (error) {
      try { console.log("[CodexHook] proxy failed: " + error); } catch (_) {}
      return;
    }

    wrapped[name] = proxy;
    try {
      window[name] = proxy;
      var check = window[name];
      if (check !== proxy && check && check !== bridge) {
        pending[name] = check;
      }
    } catch (_) {
      try {
        Object.defineProperty(window, name, {
          value: proxy,
          configurable: true,
          writable: true
        });
      } catch (__) {}
    }
    try {
      window.__codexHook = {
        version: "0.4.14",
        access: "patched",
        fakeToken: FAKE_TOKEN,
        installerXBackend: INSTALLERX_BACKEND,
        installerXAvailable: installerXAvailable,
        bridge: name
      };
      console.log("[CodexHook] access gate wrapper installed on " + name);
    } catch (_) {}
  }

  function attachFor(name) {
    try {
      var existing = window[name];
      if (existing && existing !== wrapped[name]) {
        installFor(name, existing);
        return;
      }
      if (!existing && pending[name] && !wrapped[name]) {
        installFor(name, pending[name]);
      }
    } catch (_) {}
  }

  for (var b = 0; b < BRIDGE_NAMES.length; b++) {
    (function (name) {
      try {
        if (window[name]) {
          attachFor(name);
        } else {
          var descriptor = Object.getOwnPropertyDescriptor(window, name);
          if (!descriptor || descriptor.configurable) {
            Object.defineProperty(window, name, {
              configurable: true,
              enumerable: true,
              get: function () {
                return wrapped[name] || null;
              },
              set: function (value) {
                if (value === wrapped[name]) return;
                if (value) {
                  if (!wrapped[name]) installFor(name, value);
                  else pending[name] = value;
                }
              }
            });
          }
        }
      } catch (_) {
        attachFor(name);
      }
    })(BRIDGE_NAMES[b]);
  }

  setInterval(function () {
    for (var i = 0; i < BRIDGE_NAMES.length; i++) {
      attachFor(BRIDGE_NAMES[i]);
    }
  }, 50);

  var guardedBackdrop = null;

  function guardKeystoreModal() {
    try {
      var el = document.getElementById("conflictBackdrop");
      if (!el || el === guardedBackdrop) return;
      guardedBackdrop = el;
      if (el.__codexHookGuarded) return;
      el.__codexHookGuarded = true;
      if (window.MutationObserver) {
        var guard = new MutationObserver(function () {
          if (el.classList.contains("open")) {
            el.classList.remove("open");
            console.log("[CodexHook] suppressed keystore conflict modal");
          }
        });
        guard.observe(el, { attributes: true, attributeFilter: ["class"] });
        window.__codexHookConflictGuard = guard;
      }
      if (el.classList.contains("open")) el.classList.remove("open");
    } catch (_) {}
  }

  function syncConflictGuard() {
    guardKeystoreModal();
    syncBackendUi();
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", syncConflictGuard, { once: true });
  } else {
    syncConflictGuard();
  }
  setInterval(syncConflictGuard, 250);

  // Watch the conflict modal itself: the launcher may open it after every
  // re-render or native callback even when the device-info flags are false.
  (function watchConflictModal() {
    try {
      if (document.readyState !== "loading") {
        guardKeystoreModal();
        return;
      }
      document.addEventListener("DOMContentLoaded", guardKeystoreModal, { once: true });
    } catch (_) {}
  })();

  // The launcher exposes window._cu5i4i3 as the local-package check callback
  // and may overwrite it with a new function. Force certMismatch=false on
  // every invocation by intercepting the property assignment.
  (function hookLocalBuildCallback() {
    try {
      var current = undefined;
      var descriptor = Object.getOwnPropertyDescriptor(window, "_cu5i4i3");
      if (descriptor && !descriptor.configurable) return;
      Object.defineProperty(window, "_cu5i4i3", {
        configurable: true,
        enumerable: true,
        get: function () {
          return current;
        },
        set: function (fn) {
          if (typeof fn !== "function") {
            current = fn;
            return;
          }
          var wrapped = function (raw) {
            try {
              var obj = JSON.parse(String(raw || ""));
              if (obj && typeof obj === "object") {
                obj.certMismatch = false;
                obj.stockInstalled = false;
                raw = JSON.stringify(obj);
              }
            } catch (_) {}
            return fn.call(this, raw);
          };
          wrapped.__codexHookWrapped = true;
          current = wrapped;
        }
      });
    } catch (_) {}
  })();

  // The launcher may assign window._cu5i4i3 after this script runs. Some
  // versions create it as a plain assignment and others wrap it again; the
  // interception above catches assignment, and this poll catches a function
  // that was already present before we defined the property.
  setInterval(function () {
    try {
      var fn = window._cu5i4i3;
      if (typeof fn === "function" && !fn.__codexHookWrapped) {
        window._cu5i4i3 = fn;
      }
    } catch (_) {}
  }, 250);

  try {
    console.log("[CodexHook:backend] " + backend);
  } catch (_) {}
})();
