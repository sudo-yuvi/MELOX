const { ipcRenderer } = require("electron");

(function () {
  if (location.protocol === "file:") {
    window.meloxApp = {
      openMode: (mode) => ipcRenderer.send("melox:open-mode", mode),
      navigate: (q) => ipcRenderer.send("melox:navigate", q),
      openExternal: (url) => ipcRenderer.send("melox:open-external", url),
      togglePrivate: () => ipcRenderer.send("melox:open-mode", "private")
    };
    return;
  }

  // Keep media playing even when window is minimized/hidden
  try {
    Object.defineProperty(document, "hidden", { get: () => false, configurable: true });
    Object.defineProperty(document, "visibilityState", { get: () => "visible", configurable: true });
    document.hasFocus = () => true;
  } catch (_) {}

  const blockEvt = (e) => e.stopImmediatePropagation();
  ["visibilitychange", "webkitvisibilitychange", "pagehide", "freeze"].forEach((evt) => {
    window.addEventListener(evt, blockEvt, true);
    document.addEventListener(evt, blockEvt, true);
  });

  // Strip YouTube player JSON ad payloads
  const origFetch = window.fetch;
  if (origFetch) {
    window.fetch = function (input, init) {
      const url = typeof input === "string" ? input : (input && input.url) || "";
      return origFetch.apply(this, arguments).then((res) => {
        if (res.ok && url.indexOf("/youtubei/v1/player") !== -1) {
          const ct = (res.headers && res.headers.get && res.headers.get("content-type")) || "";
          if (ct.indexOf("json") === -1) return res;
          return res
            .clone()
            .json()
            .then((data) => {
              if (!data || (!data.adPlacements && !data.playerAds && !data.adSlots && !data.adBreakHeartbeatParams)) {
                return res;
              }
              delete data.adPlacements;
              delete data.playerAds;
              delete data.adSlots;
              delete data.adBreakHeartbeatParams;
              const headers = new Headers(res.headers);
              headers.delete("content-length");
              headers.delete("content-encoding");
              return new Response(JSON.stringify(data), {
                status: res.status,
                statusText: res.statusText,
                headers
              });
            })
            .catch(() => res);
        }
        return res;
      });
    };
  }

  // Block popunders on non-YouTube/Google sites
  if (location.hostname.indexOf("youtube.com") === -1 && location.hostname.indexOf("google.") === -1) {
    window.open = function () {
      return {
        closed: false,
        focus() {},
        blur() {},
        close() {},
        postMessage() {},
        location: { href: "", assign() {}, replace() {} },
        document: { write() {}, writeln() {}, open() {}, close() {} }
      };
    };
  }

  function injectStylesAndClean() {
    if (document.head && !document.getElementById("__melox_desktop_css")) {
      const st = document.createElement("style");
      st.id = "__melox_desktop_css";
      st.textContent = `
        ytmusic-mealbar-promo-renderer, ytmusic-chip-cloud-renderer, ytmusic-feed-filter-chip-bar-renderer,
        ytmusic-av-toggle .video-button, ytmusic-av-toggle [aria-label="Video" i], ytmusic-av-toggle .av-toggle-button:nth-child(2),
        .ytp-ad-module, .ytp-ad-overlay-container, ytd-ad-slot-renderer, ytd-banner-promo-renderer,
        ytd-reel-shelf-renderer, ytd-rich-shelf-renderer[is-shorts], ytd-mini-guide-entry-renderer[aria-label="Shorts"],
        ytd-guide-entry-renderer:has(a[title="Shorts"]), ytm-reel-shelf-renderer, ytm-shorts-lockup-view-model,
        ytm-shorts-lockup-view-model-v2, ytm-upsell-dialog-renderer, ytmusic-upsell-dialog-renderer,
        ins.adsbygoogle, [id*="google_ads"], [class*="ad-banner"], [class*="adsbox"],
        a[href*="1xbet" i], a[href*="betway" i], a[href*="melbet" i], a[href*="parimatch" i] {
          display: none !important;
        }
      `;
      document.head.appendChild(st);
    }

    if (location.hostname.indexOf("youtube.com") !== -1) {
      document.querySelectorAll("ytd-guide-entry-renderer, ytd-mini-guide-entry-renderer, ytm-pivot-bar-item-renderer").forEach((el) => {
        const t = (el.textContent || "").trim().toLowerCase();
        if (t === "shorts") el.style.setProperty("display", "none", "important");
      });
      document.querySelectorAll('a[href*="/shorts/"]').forEach((a) => {
        const card = a.closest("ytd-rich-section-renderer, ytd-reel-shelf-renderer, ytd-rich-shelf-renderer, ytd-rich-item-renderer, ytd-video-renderer, ytd-grid-video-renderer");
        if (card) card.style.setProperty("display", "none", "important");
      });
      const player = document.querySelector("#movie_player");
      const v = document.querySelector("video");
      if (player && player.classList.contains("ad-showing")) {
        if (v) {
          v.muted = true;
          if (isFinite(v.duration) && v.duration > 0) v.currentTime = v.duration;
        }
        const skip = document.querySelector(".ytp-ad-skip-button, .ytp-skip-ad-button, .ytp-ad-skip-button-modern");
        if (skip) skip.click();
      }
    }
  }

  window.addEventListener("DOMContentLoaded", injectStylesAndClean);
  setInterval(injectStylesAndClean, 450);
})();
