// Anomah Shield Content Hardening
(function () {
  "use strict";
  try {
    // Strip common tracking query params cleanly from location history without reload
    const TRACKING_PARAMS = [
      "utm_source",
      "utm_medium",
      "utm_campaign",
      "utm_term",
      "utm_content",
      "fbclid",
      "gclid",
      "mc_cid",
      "mc_eid",
      "igshid"
    ];
    const url = new URL(window.location.href);
    let modified = false;
    TRACKING_PARAMS.forEach((p) => {
      if (url.searchParams.has(p)) {
        url.searchParams.delete(p);
        modified = true;
      }
    });
    if (modified && window.history && window.history.replaceState) {
      window.history.replaceState(null, "", url.toString());
    }
  } catch (_) {}
})();
