// Anomah Shield WebExtension - Tor SOCKS5 Proxy + Tracker/Telemetry Shield
const BLOCKED_HOSTS = [
  "doubleclick.net",
  "googlesyndication.com",
  "googleadservices.com",
  "google-analytics.com",
  "googletagmanager.com",
  "googletagservices.com",
  "connect.facebook.net",
  "pixel.facebook.com",
  "analytics.twitter.com",
  "ads-twitter.com",
  "adservice.google.com",
  "scorecardresearch.com",
  "quantserve.com",
  "taboola.com",
  "outbrain.com",
  "criteo.com",
  "pubmatic.com",
  "rubiconproject.com",
  "openx.net",
  "adnxs.com",
  "amazon-adsystem.com",
  "hotjar.com",
  "mixpanel.com",
  "segment.io",
  "segment.com",
  "amplitude.com",
  "sentry.io",
  "newrelic.com",
  "nr-data.net",
  "omtrdc.net",
  "demdex.net",
  "moatads.com",
  "coinhive.com",
  "coin-hive.com"
];

let shieldEnabled = true;
let socksHost = "127.0.0.1";
let socksPort = 9050;
let nativePort = null;

try {
  nativePort = browser.runtime.connectNative("anomahShield");
  nativePort.onMessage.addListener((msg) => {
    if (!msg) return;
    if (typeof msg.shieldEnabled === "boolean") {
      shieldEnabled = msg.shieldEnabled;
    }
    if (typeof msg.socksHost === "string" && msg.socksHost.length > 0) {
      socksHost = msg.socksHost;
    }
    if (typeof msg.socksPort === "number" && msg.socksPort > 0) {
      socksPort = msg.socksPort;
    }
  });
} catch (e) {
  // Native bridge optional until attached
}

// Enforce strict SOCKS5 proxy + remote DNS resolution (.onion & clearnet) for all network requests.
// Never falls back to direct connection (fail-closed).
if (browser.proxy && browser.proxy.onRequest) {
  browser.proxy.onRequest.addListener(
    () => {
      return {
        type: "socks",
        host: socksHost,
        port: socksPort,
        proxyDNS: true
      };
    },
    { urls: ["<all_urls>"] }
  );
}

function isBlockedDomain(hostname) {
  const lower = hostname.toLowerCase();
  for (let i = 0; i < BLOCKED_HOSTS.length; i++) {
    const blocked = BLOCKED_HOSTS[i];
    if (lower === blocked || lower.endsWith("." + blocked)) {
      return true;
    }
  }
  return false;
}

browser.webRequest.onBeforeRequest.addListener(
  (details) => {
    if (!shieldEnabled) {
      return {};
    }
    try {
      const url = new URL(details.url);
      if (isBlockedDomain(url.hostname)) {
        if (nativePort) {
          try {
            nativePort.postMessage({
              type: "blocked",
              host: url.hostname,
              tabId: details.tabId
            });
          } catch (_) {}
        }
        return { cancel: true };
      }
    } catch (e) {
      // Ignore malformed URLs
    }
    return {};
  },
  { urls: ["<all_urls>"] },
  ["blocking"]
);
