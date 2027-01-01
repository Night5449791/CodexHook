(function () {
  "use strict";

  var FAKE_TOKEN = "codexhook-local-token";
  var INSTALLERX_PACKAGE = window.__codexHookInstallerXPackage || "com.rosan.installer.x.revived";
  var INSTALLERX_BACKEND = "InstallerX Revived|" + INSTALLERX_PACKAGE;
  var installerXAvailable = Boolean(window.__codexHookInstallerXInstalled);
  var BACKEND_KEY = "codexhook_backend";
  var savedBackend = "";
  try { savedBackend = localStorage.getItem(BACKEND_KEY) || ""; } catch (_) {}
  var backend = (savedBackend === INSTALLERX_BACKEND && installerXAvailable)
    ? INSTALLERX_BACKEND
    : "Package Installer";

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
      if (typeof window._cw2hgsn === "function") window._cw2hgsn(STATUS_JSON);
    } catch (_) {}
  }

  function replyHttp(requestId) {
    try {
      if (typeof window._cla4vbz === "function") {
        window._cla4vbz(JSON.stringify({
          requestId: requestId,
          ok: true,
          status: 200,
          body: ME_JSON
        }));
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
    if (!wrappedBridge) return;
    try {
      var label = backendLabel(backend);
      var value = document.getElementById("installMethodValue");
      if (value) value.textContent = label + " ›";
      var pill = document.getElementById("installerMethodPill");
      if (pill) pill.textContent = label;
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
    } catch (_) {}
  }

  var wrappedBridge = null;
  var bridgeDescriptor = null;
  var pendingBridge = null;

  function activateBridge() {
    if (wrappedBridge) return;
    var value = null;
    try {
      var raw = window._buq8pz52;
      if (raw && raw !== wrappedBridge) value = raw;
    } catch (_) {}
    if (!value) value = pendingBridge;
    if (value && value !== wrappedBridge) {
      install(value);
    }
  }

  function install(bridge) {
    if (!bridge || wrappedBridge) return;
    var original = {};
    var names = [
      "_metm5p8",
      "_mak5epe",
      "_maw6ubl",
      "_megh3q0",
      "_mdlvcbh",
      "_mufozos",
      "_mp1oswl"
    ];
    for (var i = 0; i < names.length; i++) {
      var name = names[i];
      try {
        original[name] = typeof bridge[name] === "function" ? bridge[name].bind(bridge) : null;
      } catch (_) {
        original[name] = null;
      }
    }

    var overrides = {
      _metm5p8: function () {
        return FAKE_TOKEN;
      },
      _mak5epe: function () {},
      _maw6ubl: function () {},
      _megh3q0: function (requestId, method, url, body, bearer) {
        var target = String(url || "");
        if (target.indexOf("/v1/app/me") !== -1 || target.indexOf("/v1/app/heartbeat") !== -1) {
          setTimeout(function () { replyHttp(requestId); }, 0);
        } else if (original._megh3q0) {
          original._megh3q0(requestId, method, url, body, bearer);
        }
      },
      _mdlvcbh: function () {
        setTimeout(function () {
          try {
            if (typeof window._clxmxb7 === "function") window._clxmxb7();
          } catch (_) {}
          setTimeout(replyStatus, 0);
        }, 0);
      },
      _mufozos: function (text) {
        try {
          var msg = JSON.parse(String(text || "{}"));
          if (msg && (msg.type === "auth" || msg.type === "heartbeat")) {
            setTimeout(replyStatus, 0);
          }
        } catch (_) {}
      },
      _mp1oswl: function () {}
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

    wrappedBridge = proxy;
    try {
      window._buq8pz52 = proxy;
      wrappedBridge = proxy;
      var check = window._buq8pz52;
      if (check !== proxy && check && check !== bridge) {
        pendingBridge = check;
      }
    } catch (_) {
      try {
        Object.defineProperty(window, "_buq8pz52", {
          value: proxy,
          configurable: true,
          writable: true
        });
      } catch (__) {}
    }
    try {
      window.__codexHook = {
        version: "0.4.8",
        access: "patched",
        fakeToken: FAKE_TOKEN,
        installerXBackend: INSTALLERX_BACKEND,
        installerXAvailable: installerXAvailable
      };
      console.log("[CodexHook] access gate wrapper installed");
      console.log("[CodexHook:backend] " + backend);
    } catch (_) {}
  }

  var installed = false;
  function attach() {
    try {
      var existing = window._buq8pz52;
      if (existing && existing !== wrappedBridge) {
        install(existing);
      }
    } catch (_) {}
  }
  try {
    bridgeDescriptor = Object.getOwnPropertyDescriptor(window, "_buq8pz52");
    if (window._buq8pz52) {
      attach();
    } else if (!bridgeDescriptor || bridgeDescriptor.configurable) {
      Object.defineProperty(window, "_buq8pz52", {
        configurable: true,
        enumerable: true,
        get: function () {
          return wrappedBridge;
        },
        set: function (value) {
          if (value === wrappedBridge) return;
          if (value) {
            if (!wrappedBridge) install(value);
            else pendingBridge = value;
          }
        }
      });
    }
  } catch (_) {
    attach();
  }
  setInterval(function () {
    try {
      var existing = window._buq8pz52;
      if (existing && existing !== wrappedBridge) {
        install(existing);
        return;
      }
      activateBridge();
    } catch (_) {}
  }, 50);

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", wireBackendUi, { once: true });
  } else {
    wireBackendUi();
  }
  setInterval(wireBackendUi, 500);
})();
