// Apply an explicit choice before first paint. With no override CSS follows the OS.
(() => {
  const root = document.documentElement;
  const key = "pagewell-theme";
  function apply(value) {
    root.dataset.theme = ["dark", "light"].includes(value) ? value : "system";
    for (const option of document.querySelectorAll("[data-mode]")) {
      option.setAttribute(
        "aria-pressed",
        String(option.dataset.mode === root.dataset.theme),
      );
    }
  }
  let initial;
  try {
    initial = localStorage.getItem(key);
  } catch {}
  apply(initial);
  addEventListener("storage", (event) => {
    if (event.key === key || event.key === null) apply(event.newValue);
  });
  document.addEventListener("DOMContentLoaded", () => {
    const menu = document.querySelector("#menu");
    const nav = document.querySelector("#navigation");
    const toggle = document.querySelector("#appearance");
    const panel = document.querySelector("#themes");
    function close() {
      for (const button of [menu, toggle])
        button.setAttribute("aria-expanded", "false");
      panel.hidden = true;
      nav.classList.remove("open");
    }
    function bind(button, open) {
      button.addEventListener("click", () => {
        const expand = button.getAttribute("aria-expanded") !== "true";
        close();
        if (expand) {
          button.setAttribute("aria-expanded", "true");
          open();
        }
      });
    }
    bind(menu, () => nav.classList.add("open"));
    bind(toggle, () => (panel.hidden = false));
    for (const option of panel.querySelectorAll("button"))
      option.addEventListener("click", () => {
        apply(option.dataset.mode);
        try {
          if (root.dataset.theme === "system") localStorage.removeItem(key);
          else localStorage.setItem(key, root.dataset.theme);
        } catch {}
        close();
        toggle.focus();
      });
    document.addEventListener("keydown", (event) => {
      if (event.key === "Escape") {
        const active = document.querySelector('header [aria-expanded="true"]');
        close();
        active?.focus();
      }
    });
    for (const type of ["click", "focusin"])
      document.addEventListener(type, (event) => {
        if (
          !event.target.closest("header") ||
          (type === "click" && event.target.closest("a"))
        )
          close();
      });
    matchMedia("(max-width: 64rem)").addEventListener("change", close);
    addEventListener("pageshow", close);
    apply(root.dataset.theme);
    close();
    root.classList.add("enhanced");
  });
})();
