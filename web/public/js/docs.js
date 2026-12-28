(function () {
  "use strict";

  var docsData = window.YTMA.DOCS_DATA || [];
  var el = window.YTMA.ui.el;

  var sidebarNav = document.getElementById("docs-nav");
  var sidebarDrawer = document.getElementById("docs-sidebar");
  var sidebarBackdrop = document.getElementById("docs-sidebar-backdrop");
  var mobileToggle = document.getElementById("docs-mobile-toggle");
  var mobileCurrentLabel = document.getElementById("docs-mobile-current");
  var articleEl = document.getElementById("docs-article");
  var tocListEl = document.getElementById("docs-toc-list");
  var searchInput = document.getElementById("docs-search-input");
  var searchResultsEl = document.getElementById("docs-search-results");

  if (!sidebarNav || !articleEl || !docsData.length) return;

  var activeId = docsData[0].id;

  function findSection(id) {
    for (var i = 0; i < docsData.length; i++) {
      if (docsData[i].id === id) return docsData[i];
    }
    return docsData[0];
  }

  function findSectionIndex(id) {
    for (var i = 0; i < docsData.length; i++) {
      if (docsData[i].id === id) return i;
    }
    return 0;
  }

  function closeMobileSidebar() {
    if (sidebarDrawer) sidebarDrawer.classList.remove("is-open");
    if (sidebarBackdrop) sidebarBackdrop.classList.remove("is-open");
    if (mobileToggle) mobileToggle.setAttribute("aria-expanded", "false");
  }

  function openMobileSidebar() {
    if (sidebarDrawer) sidebarDrawer.classList.add("is-open");
    if (sidebarBackdrop) sidebarBackdrop.classList.add("is-open");
    if (mobileToggle) mobileToggle.setAttribute("aria-expanded", "true");
  }

  function renderSidebar() {
    sidebarNav.textContent = "";
    var grouped = [];
    var groupMap = {};

    docsData.forEach(function (section) {
      if (!groupMap[section.group]) {
        groupMap[section.group] = [];
        grouped.push({ name: section.group, items: groupMap[section.group] });
      }
      groupMap[section.group].push(section);
    });

    grouped.forEach(function (group) {
      var list = el("ul", { className: "sidebar-list" });
      group.items.forEach(function (item) {
        var btn = el(
          "button",
          {
            type: "button",
            className: "sidebar-link" + (item.id === activeId ? " is-active" : ""),
            "data-section-id": item.id,
            onClick: function () {
              selectSection(item.id, true);
              closeMobileSidebar();
            }
          },
          [el("span", { "aria-hidden": "true", text: item.icon }), el("span", { text: item.title })]
        );
        list.appendChild(el("li", null, btn));
      });

      sidebarNav.appendChild(
        el("div", { className: "sidebar-group" }, [
          el("p", { className: "sidebar-group-title", text: group.name }),
          list
        ])
      );
    });
  }

  function buildTable(headers, rows, filterable) {
    var tbody = el("tbody");
    rows.forEach(function (cells) {
      var tr = el("tr");
      cells.forEach(function (cell, colIdx) {
        tr.appendChild(
          el("td", null, colIdx === 0 ? el("code", { className: "inline-code", text: cell }) : cell)
        );
      });
      tbody.appendChild(tr);
    });

    var theadRow = el("tr");
    headers.forEach(function (header) {
      theadRow.appendChild(el("th", { text: header }));
    });

    var table = el("table", { className: "docs-table" }, [el("thead", null, theadRow), tbody]);
    var wrap = el("div", { className: "table-wrap" }, table);

    if (!filterable) return wrap;

    var filterInput = el("input", {
      type: "search",
      className: "table-filter-input",
      placeholder: "Filtrar por ViewModel, servicio o vista...",
      "aria-label": "Filtrar mapa de estado",
      onInput: function () {
        var query = filterInput.value.trim().toLowerCase();
        var tableRows = tbody.querySelectorAll("tr");
        tableRows.forEach(function (row) {
          var matches = !query || row.textContent.toLowerCase().indexOf(query) !== -1;
          row.style.display = matches ? "" : "none";
        });
      }
    });

    return el("div", null, [el("div", { className: "table-filter-wrap" }, filterInput), wrap]);
  }

  function buildCodeBlock(block) {
    var copyBtn = el("button", {
      type: "button",
      className: "copy-btn",
      text: "Copiar",
      onClick: function () {
        if (navigator.clipboard && typeof navigator.clipboard.writeText === "function") {
          navigator.clipboard
            .writeText(block.code)
            .then(function () {
              copyBtn.textContent = "Copiado";
              copyBtn.classList.add("is-copied");
              window.setTimeout(function () {
                copyBtn.textContent = "Copiar";
                copyBtn.classList.remove("is-copied");
              }, 1600);
            })
            .catch(function () {
              copyBtn.textContent = "Error";
            });
        }
      }
    });

    return el("div", { className: "code-block" }, [
      el("div", { className: "code-header" }, [
        el("span", { text: block.label || block.lang || "Código" }),
        copyBtn
      ]),
      el("pre", null, el("code", { text: block.code }))
    ]);
  }

  function renderBlock(block, tocItems) {
    switch (block.type) {
      case "heading":
        if (block.id) {
          tocItems.push({ id: block.id, text: block.text });
        }
        return el("h2", { id: block.id || null, text: block.text });

      case "paragraph":
        return el("p", { text: block.text });

      case "list": {
        var ul = el("ul");
        block.items.forEach(function (item) {
          ul.appendChild(el("li", { text: item }));
        });
        return ul;
      }

      case "steps": {
        var ol = el("ol");
        block.items.forEach(function (item) {
          ol.appendChild(el("li", { text: item }));
        });
        return ol;
      }

      case "callout":
        return el("div", { className: "callout is-" + (block.variant || "info") }, [
          el("span", { className: "callout-title", text: block.title }),
          el("p", { text: block.text })
        ]);

      case "grid": {
        var grid = el("div", { className: "docs-mini-grid" });
        block.items.forEach(function (card) {
          grid.appendChild(
            el("div", { className: "docs-mini-card" }, [
              el("strong", { text: card.title }),
              el("p", { text: card.text })
            ])
          );
        });
        return grid;
      }

      case "table":
        return buildTable(block.headers, block.rows, false);

      case "state-table":
        return buildTable(block.headers, block.rows, true);

      case "code":
        return buildCodeBlock(block);

      case "timeline": {
        var timeline = el("div", { className: "timeline" });
        block.items.forEach(function (entry) {
          timeline.appendChild(
            el("article", { className: "timeline-item" }, [
              el("div", { className: "timeline-meta" }, [
                el("span", { className: "version-pill", text: entry.version }),
                el("span", { className: "date-pill", text: entry.date })
              ]),
              el("h3", { text: entry.title }),
              el("p", { text: entry.text })
            ])
          );
        });
        return timeline;
      }

      default:
        return null;
    }
  }

  function renderArticle(section) {
    articleEl.textContent = "";
    var tocItems = [];

    articleEl.appendChild(
      el("div", { className: "docs-breadcrumb" }, [
        el("span", { className: "crumb-group", text: section.group }),
        el("span", { "aria-hidden": "true", text: "/" }),
        el("span", { text: section.title })
      ])
    );

    articleEl.appendChild(el("h1", { text: section.title }));
    articleEl.appendChild(el("p", { className: "docs-lead", text: section.lead }));

    section.blocks.forEach(function (block) {
      var node = renderBlock(block, tocItems);
      if (node) articleEl.appendChild(node);
    });

    // Paginación anterior / siguiente
    var idx = findSectionIndex(section.id);
    var prev = idx > 0 ? docsData[idx - 1] : null;
    var next = idx < docsData.length - 1 ? docsData[idx + 1] : null;
    var pagination = el("div", { className: "docs-pagination" });

    if (prev) {
      pagination.appendChild(
        el(
          "button",
          {
            type: "button",
            className: "page-nav-btn",
            onClick: function () {
              selectSection(prev.id, true);
            }
          },
          [
            el("span", { className: "page-nav-label", text: "← Anterior" }),
            el("span", { className: "page-nav-title", text: prev.title })
          ]
        )
      );
    } else {
      pagination.appendChild(el("span"));
    }

    if (next) {
      pagination.appendChild(
        el(
          "button",
          {
            type: "button",
            className: "page-nav-btn is-next",
            onClick: function () {
              selectSection(next.id, true);
            }
          },
          [
            el("span", { className: "page-nav-label", text: "Siguiente →" }),
            el("span", { className: "page-nav-title", text: next.title })
          ]
        )
      );
    }

    articleEl.appendChild(pagination);

    if (tocListEl) {
      tocListEl.textContent = "";
      if (!tocItems.length) {
        tocListEl.appendChild(el("li", null, el("span", { text: "Vista general" })));
      } else {
        tocItems.forEach(function (item) {
          tocListEl.appendChild(
            el("li", null, el("a", { href: "#" + section.id, text: item.text, onClick: function (event) {
              event.preventDefault();
              var target = document.getElementById(item.id);
              if (target) target.scrollIntoView({ behavior: "smooth" });
            } }))
          );
        });
      }
    }

    if (mobileCurrentLabel) {
      mobileCurrentLabel.textContent = section.title;
    }
  }

  function selectSection(id, updateHash) {
    var section = findSection(id);
    activeId = section.id;

    if (updateHash && window.history && typeof window.history.replaceState === "function") {
      window.history.replaceState(null, "", "#" + section.id);
    } else if (updateHash) {
      window.location.hash = section.id;
    }

    renderSidebar();
    renderArticle(section);
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  function extractSearchText(section) {
    var parts = [section.title, section.group, section.lead];
    section.blocks.forEach(function (block) {
      if (block.text) parts.push(block.text);
      if (block.title) parts.push(block.title);
      if (block.code) parts.push(block.code);
      if (Array.isArray(block.items)) {
        block.items.forEach(function (item) {
          if (typeof item === "string") {
            parts.push(item);
          } else if (item && typeof item === "object") {
            if (item.title) parts.push(item.title);
            if (item.text) parts.push(item.text);
            if (item.version) parts.push(item.version);
          }
        });
      }
      if (Array.isArray(block.rows)) {
        block.rows.forEach(function (row) {
          parts.push(row.join(" "));
        });
      }
    });
    return parts.join(" ");
  }

  var searchIndex = docsData.map(function (section) {
    return {
      section: section,
      fullText: extractSearchText(section).toLowerCase()
    };
  });

  function initSearch() {
    if (!searchInput || !searchResultsEl) return;

    function runSearch() {
      var query = searchInput.value.trim().toLowerCase();
      searchResultsEl.textContent = "";

      if (query.length < 2) {
        searchResultsEl.classList.remove("is-open");
        return;
      }

      var matches = searchIndex
        .filter(function (entry) {
          return entry.fullText.indexOf(query) !== -1;
        })
        .slice(0, 6);

      if (!matches.length) {
        searchResultsEl.appendChild(
          el("div", { className: "search-result-item" }, [
            el("span", { className: "search-result-title", text: "Sin resultados" }),
            el("span", { className: "search-result-snippet", text: "Prueba con otro término (ej. Crossfade, MP3, Firebase)." })
          ])
        );
        searchResultsEl.classList.add("is-open");
        return;
      }

      matches.forEach(function (entry) {
        var snippet = entry.section.lead.slice(0, 88) + (entry.section.lead.length > 88 ? "…" : "");
        var btn = el(
          "button",
          {
            type: "button",
            className: "search-result-item",
            onClick: function () {
              selectSection(entry.section.id, true);
              searchResultsEl.classList.remove("is-open");
              searchInput.value = "";
              closeMobileSidebar();
            }
          },
          [
            el("span", { className: "search-result-group", text: entry.section.group }),
            el("span", { className: "search-result-title", text: entry.section.title }),
            el("span", { className: "search-result-snippet", text: snippet })
          ]
        );
        searchResultsEl.appendChild(btn);
      });

      searchResultsEl.classList.add("is-open");
    }

    searchInput.addEventListener("input", runSearch);

    document.addEventListener("keydown", function (event) {
      if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === "k") {
        event.preventDefault();
        openMobileSidebar();
        searchInput.focus();
      } else if (event.key === "Escape") {
        searchResultsEl.classList.remove("is-open");
        closeMobileSidebar();
      }
    });
  }

  function initDocs() {
    if (mobileToggle) {
      mobileToggle.addEventListener("click", function () {
        if (sidebarDrawer && sidebarDrawer.classList.contains("is-open")) {
          closeMobileSidebar();
        } else {
          openMobileSidebar();
        }
      });
    }
    if (sidebarBackdrop) {
      sidebarBackdrop.addEventListener("click", closeMobileSidebar);
    }

    window.addEventListener("hashchange", function () {
      var hashId = window.location.hash.replace(/^#/, "");
      if (hashId && hashId !== activeId) {
        selectSection(hashId, false);
      }
    });

    initSearch();

    var initialHash = window.location.hash.replace(/^#/, "");
    selectSection(initialHash || docsData[0].id, false);
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", initDocs);
  } else {
    initDocs();
  }
})();
