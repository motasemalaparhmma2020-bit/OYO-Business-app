if ("serviceWorker" in navigator && window.isSecureContext) {
  window.addEventListener("load", () => {
    navigator.serviceWorker.register("/sw.js", {scope: "/", updateViaCache: "none"})
      .catch(() => { /* First-load network access remains usable if caching fails. */ });
  });
}
