(function () {
  "use strict";

  var bridge = window._buq8pz52;
  if (!bridge) return;

  var FAKE_TOKEN = "codexhook-local-token";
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

  var proxy = new Proxy(bridge, {
    get: function (target, prop) {
      if (Object.prototype.hasOwnProperty.call(overrides, prop)) {
        return overrides[prop];
      }
      try {
        var value = target[prop];
        return typeof value === "function" ? value.bind(target) : value;
      } catch (_) {
        return undefined;
      }
    }
  });

  var wrapped = false;
  try {
    window._buq8pz52 = proxy;
    wrapped = window._buq8pz52 === proxy;
  } catch (_) {}
  if (!wrapped) {
    try {
      Object.defineProperty(window, "_buq8pz52", {
        value: proxy,
        configurable: true,
        writable: true
      });
      wrapped = window._buq8pz52 === proxy;
    } catch (_) {}
  }
  if (!wrapped) {
    for (var key in overrides) {
      if (Object.prototype.hasOwnProperty.call(overrides, key)) {
        try { bridge[key] = overrides[key]; } catch (_) {}
      }
    }
  }

  try {
    window.__codexHook = {
      version: "0.3.0",
      access: "patched",
      fakeToken: FAKE_TOKEN
    };
    console.log("[CodexHook] access gate wrapper installed");
  } catch (_) {}
})();
