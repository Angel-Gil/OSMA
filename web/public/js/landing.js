(function () {
  "use strict";

  var C = window.YTMA.CONSTANTS;

  function formatTime(totalSeconds) {
    var safe = Math.max(0, Math.floor(totalSeconds));
    var mins = Math.floor(safe / 60);
    var secs = safe % 60;
    return mins + ":" + (secs < 10 ? "0" : "") + secs;
  }

  function initPlayerPreview() {
    var playBtn = document.getElementById("preview-play-btn");
    var pulseBtn = document.getElementById("preview-pulse-btn");
    var cover = document.getElementById("preview-cover");
    var eqBars = document.getElementById("preview-eq-bars");
    var progressFill = document.getElementById("preview-progress-fill");
    var currentTimeEl = document.getElementById("preview-current-time");
    var lyricNodes = document.querySelectorAll("[data-preview-lyric]");

    if (!playBtn || !cover || !eqBars) return;

    var isPlaying = true;
    var isPulsing = true;
    var elapsed = 88;
    var lyricIndex = 0;

    function syncVisuals() {
      cover.classList.toggle("is-paused", !isPlaying);
      cover.classList.toggle("is-pulsing", isPulsing);
      eqBars.classList.toggle("is-paused", !isPlaying);
      playBtn.textContent = isPlaying ? "❚❚" : "▶";
      playBtn.setAttribute("aria-label", isPlaying ? "Pausar vista previa" : "Reproducir vista previa");
      if (pulseBtn) {
        pulseBtn.setAttribute("aria-pressed", isPulsing ? "true" : "false");
        pulseBtn.textContent = isPulsing ? "◉ Beat Pulse: ON" : "○ Beat Pulse: OFF";
      }
    }

    playBtn.addEventListener("click", function () {
      isPlaying = !isPlaying;
      syncVisuals();
    });

    if (pulseBtn) {
      pulseBtn.addEventListener("click", function () {
        isPulsing = !isPulsing;
        syncVisuals();
      });
    }

    window.setInterval(function () {
      if (!isPlaying) return;
      elapsed = (elapsed + 1) % C.PREVIEW_DURATION_SECONDS;
      var pct = Math.min(100, (elapsed / C.PREVIEW_DURATION_SECONDS) * 100);
      if (progressFill) progressFill.style.width = pct.toFixed(1) + "%";
      if (currentTimeEl) currentTimeEl.textContent = formatTime(elapsed);

      if (elapsed % 4 === 0 && lyricNodes.length) {
        lyricIndex = (lyricIndex + 1) % lyricNodes.length;
        lyricNodes.forEach(function (node, idx) {
          node.classList.toggle("is-active", idx === lyricIndex);
        });
      }
    }, 1000);

    syncVisuals();
  }

  function initFeatureFilters() {
    var tabs = document.querySelectorAll("[data-feature-filter]");
    var cards = document.querySelectorAll("[data-feature-category]");
    if (!tabs.length || !cards.length) return;

    tabs.forEach(function (tab) {
      tab.addEventListener("click", function () {
        var selected = tab.getAttribute("data-feature-filter");
        tabs.forEach(function (other) {
          var active = other === tab;
          other.classList.toggle("is-active", active);
          other.setAttribute("aria-selected", active ? "true" : "false");
        });

        cards.forEach(function (card) {
          var category = card.getAttribute("data-feature-category") || "";
          var match = selected === "all" || category.split(" ").indexOf(selected) !== -1;
          card.classList.toggle("is-hidden", !match);
        });
      });
    });
  }

  function initScrollReveal() {
    var elements = document.querySelectorAll(".reveal");
    if (!elements.length) return;
    if (typeof window.IntersectionObserver !== "function") {
      elements.forEach(function (node) {
        node.classList.add("is-visible");
      });
      return;
    }

    var observer = new IntersectionObserver(
      function (entries) {
        entries.forEach(function (entry) {
          if (entry.isIntersecting) {
            entry.target.classList.add("is-visible");
            observer.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.12 }
    );

    elements.forEach(function (node) {
      observer.observe(node);
    });
  }

  function initLanding() {
    initPlayerPreview();
    initFeatureFilters();
    initScrollReveal();
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", initLanding);
  } else {
    initLanding();
  }
})();
