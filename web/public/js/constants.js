(function () {
  "use strict";

  window.OSMA = window.OSMA || {};

  // Constantes centralizadas para evitar valores repetidos en vistas y scripts
  window.OSMA.CONSTANTS = Object.freeze({
    REPO_URL: "https://github.com/Angel-Gil/OSMA",
    RELEASES_URL: "https://github.com/Angel-Gil/OSMA/releases",
    LATEST_RELEASE_PAGE: "https://github.com/Angel-Gil/OSMA/releases/latest",
    LATEST_RELEASE_API: "https://api.github.com/repos/Angel-Gil/OSMA/releases/latest",
    GITHUB_PAGES_SHARE_BASE: "https://angel-gil.github.io/OSMA/?v=",
    FALLBACK_VERSION: "0.3.0",
    AMOLED_STORAGE_KEY: "osma_amoled_theme",
    REQUEST_TIMEOUT_MS: 5000,
    PREVIEW_LYRICS: Object.freeze([
      "Siente el bajo en tiempo real sin microfono",
      "Crossfade sin cortes mientras cae la noche",
      "Letras a 120 Hz sincronizadas contigo",
      "Tu musica offline lista antes de perder red"
    ]),
    PREVIEW_DURATION_SECONDS: 214
  });
})();
