(function () {
  "use strict";

  window.OSMA = window.OSMA || {};
  var C = window.OSMA.CONSTANTS;

  /**
   * Crea un nodo DOM de forma segura usando textContent para evitar inyección HTML.
   */
  function el(tag, attrs, children) {
    var node = document.createElement(tag);
    if (attrs) {
      Object.keys(attrs).forEach(function (key) {
        var value = attrs[key];
        if (value === null || value === undefined || value === false) return;
        if (key === "className") {
          node.className = value;
        } else if (key === "text") {
          node.textContent = value;
        } else if (key.indexOf("on") === 0 && typeof value === "function") {
          node.addEventListener(key.slice(2).toLowerCase(), value);
        } else if (value === true) {
          node.setAttribute(key, "");
        } else {
          node.setAttribute(key, String(value));
        }
      });
    }
    if (Array.isArray(children)) {
      children.forEach(function (child) {
        if (child === null || child === undefined || child === false) return;
        if (typeof child === "string" || typeof child === "number") {
          node.appendChild(document.createTextNode(String(child)));
        } else {
          node.appendChild(child);
        }
      });
    } else if (typeof children === "string" || typeof children === "number") {
      node.appendChild(document.createTextNode(String(children)));
    } else if (children) {
      node.appendChild(children);
    }
    return node;
  }

  function applyTheme(isAmoled) {
    if (isAmoled) {
      document.documentElement.setAttribute("data-theme", "amoled");
    } else {
      document.documentElement.removeAttribute("data-theme");
    }
    var buttons = document.querySelectorAll("[data-amoled-toggle]");
    buttons.forEach(function (btn) {
      btn.setAttribute("aria-pressed", isAmoled ? "true" : "false");
      var label = btn.querySelector(".amoled-label");
      if (label) {
        label.textContent = isAmoled ? "AMOLED" : "Oscuro";
      }
    });
  }

  function initThemeToggle() {
    var saved = false;
    try {
      saved = window.localStorage.getItem(C.AMOLED_STORAGE_KEY) === "1";
    } catch (_err) {
      saved = false;
    }
    applyTheme(saved);

    var buttons = document.querySelectorAll("[data-amoled-toggle]");
    buttons.forEach(function (btn) {
      btn.addEventListener("click", function () {
        var next = document.documentElement.getAttribute("data-theme") !== "amoled";
        applyTheme(next);
        try {
          window.localStorage.setItem(C.AMOLED_STORAGE_KEY, next ? "1" : "0");
        } catch (_err) {
          // Navegación privada sin localStorage disponible
        }
      });
    });
  }

  function initMobileMenu() {
    var trigger = document.querySelector("[data-mobile-menu-btn]");
    var drawer = document.querySelector("[data-mobile-drawer]");
    if (!trigger || !drawer) return;

    function closeDrawer() {
      drawer.classList.remove("is-open");
      trigger.setAttribute("aria-expanded", "false");
    }

    trigger.addEventListener("click", function () {
      var isOpen = drawer.classList.toggle("is-open");
      trigger.setAttribute("aria-expanded", isOpen ? "true" : "false");
    });

    drawer.querySelectorAll("a").forEach(function (link) {
      link.addEventListener("click", closeDrawer);
    });

    document.addEventListener("keydown", function (event) {
      if (event.key === "Escape") closeDrawer();
    });
  }

  function isSafeGitHubUrl(rawUrl) {
    if (typeof rawUrl !== "string") return false;
    return (
      rawUrl.indexOf("https://github.com/Angel-Gil/OSMA/") === 0 ||
      rawUrl.indexOf("https://objects.githubusercontent.com/") === 0
    );
  }

  function normalizeTagLabel(rawTag) {
    if (typeof rawTag !== "string" || !rawTag.trim()) return "v" + C.FALLBACK_VERSION;
    var trimmed = rawTag.trim();
    return trimmed.charAt(0).toLowerCase() === "v" ? trimmed : "v" + trimmed;
  }

  function loadLatestRelease() {
    var versionNodes = document.querySelectorAll("[data-release-version]");
    var apkLinks = document.querySelectorAll("[data-release-apk]");
    if (!versionNodes.length && !apkLinks.length) return;
    if (typeof window.fetch !== "function" || window.location.protocol === "file:") return;

    var controller = typeof AbortController === "function" ? new AbortController() : null;
    var timerId = controller
      ? window.setTimeout(function () {
          controller.abort();
        }, C.REQUEST_TIMEOUT_MS)
      : null;

    window
      .fetch(C.LATEST_RELEASE_API, {
        headers: { Accept: "application/vnd.github+json" },
        signal: controller ? controller.signal : undefined
      })
      .then(function (response) {
        if (!response.ok) return null;
        return response.json();
      })
      .then(function (release) {
        if (!release || typeof release !== "object") return;
        var label = normalizeTagLabel(release.tag_name);
        versionNodes.forEach(function (node) {
          node.textContent = label;
        });

        var downloadUrl = C.LATEST_RELEASE_PAGE;
        if (Array.isArray(release.assets)) {
          var apkAsset = release.assets.find(function (asset) {
            return (
              asset &&
              typeof asset.name === "string" &&
              asset.name.toLowerCase().endsWith(".apk") &&
              isSafeGitHubUrl(asset.browser_download_url)
            );
          });
          if (apkAsset) {
            downloadUrl = apkAsset.browser_download_url;
          }
        } else if (isSafeGitHubUrl(release.html_url)) {
          downloadUrl = release.html_url;
        }

        apkLinks.forEach(function (link) {
          if (isSafeGitHubUrl(downloadUrl)) {
            link.setAttribute("href", downloadUrl);
          }
        });
      })
      .catch(function () {
        // Mantiene el fallback estático a v0.2.0 y la página de Releases
      })
      .finally(function () {
        if (timerId !== null) window.clearTimeout(timerId);
      });
  }

  function initCommon() {
    initThemeToggle();
    initMobileMenu();
    loadLatestRelease();
  }

  window.OSMA.ui = {
    el: el
  };

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", initCommon);
  } else {
    initCommon();
  }
})();
