(function () {
  "use strict";

  window.YTMA = window.YTMA || {};

  // Constantes centralizadas para evitar valores repetidos en vistas y scripts
  window.YTMA.CONSTANTS = Object.freeze({
    REPO_URL: "https://github.com/Angel-Gil/YTMA",
    RELEASES_URL: "https://github.com/Angel-Gil/YTMA/releases",
    LATEST_RELEASE_PAGE: "https://github.com/Angel-Gil/YTMA/releases/latest",
    LATEST_RELEASE_API: "https://api.github.com/repos/Angel-Gil/YTMA/releases/latest",
    GITHUB_PAGES_SHARE_BASE: "https://angel-gil.github.io/YTMA/?v=",
    FALLBACK_VERSION: "0.2.0",
    AMOLED_STORAGE_KEY: "ytma_amoled_theme",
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
