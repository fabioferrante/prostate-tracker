/* Alternância local de idioma PT-BR / EN — zero rastreadores, zero requisições externas */
(function () {
  var STORAGE_KEY = "pt_site_lang";

  function resolveInitialLang() {
    try {
      var params = new URLSearchParams(window.location.search);
      var queryLang = params.get("lang");
      if (queryLang === "pt" || queryLang === "en") {
        return queryLang;
      }
    } catch (_) {}

    try {
      var saved = window.localStorage.getItem(STORAGE_KEY);
      if (saved === "pt" || saved === "en") {
        return saved;
      }
    } catch (_) {}

    var browserLang = (navigator.language || "pt").toLowerCase();
    return browserLang.indexOf("en") === 0 ? "en" : "pt";
  }

  function applyLang(lang) {
    var safeLang = lang === "en" ? "en" : "pt";
    document.documentElement.setAttribute("data-active-lang", safeLang);
    document.documentElement.setAttribute("lang", safeLang === "en" ? "en" : "pt-BR");

    var buttons = document.querySelectorAll("[data-set-lang]");
    for (var i = 0; i < buttons.length; i++) {
      var btn = buttons[i];
      var isActive = btn.getAttribute("data-set-lang") === safeLang;
      btn.classList.toggle("active", isActive);
      btn.setAttribute("aria-pressed", isActive ? "true" : "false");
    }

    try {
      window.localStorage.setItem(STORAGE_KEY, safeLang);
    } catch (_) {}
  }

  document.addEventListener("DOMContentLoaded", function () {
    applyLang(resolveInitialLang());

    var buttons = document.querySelectorAll("[data-set-lang]");
    for (var i = 0; i < buttons.length; i++) {
      buttons[i].addEventListener("click", function (event) {
        var target = event.currentTarget.getAttribute("data-set-lang");
        applyLang(target);
      });
    }
  });
})();
