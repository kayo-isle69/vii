(() => {
  const CONSENT_KEY = "vii_cookie_consent_v1";

  // 1. Mobile navigation drawer
  const menuBtn = document.getElementById("menu-toggle");
  const mobileDrawer = document.getElementById("mobile-drawer");
  if (menuBtn && mobileDrawer) {
    const closeDrawer = () => {
      mobileDrawer.hidden = true;
      menuBtn.setAttribute("aria-expanded", "false");
    };
    menuBtn.addEventListener("click", () => {
      const opening = mobileDrawer.hidden;
      mobileDrawer.hidden = !opening;
      menuBtn.setAttribute("aria-expanded", String(opening));
    });
    mobileDrawer.querySelectorAll("a").forEach((link) => {
      link.addEventListener("click", closeDrawer);
    });
    document.addEventListener("keydown", (event) => {
      if (event.key === "Escape" && !mobileDrawer.hidden) closeDrawer();
    });
  }

  // 2. Interactive product showcase tabs (Android TV / Android Phone / Real Empty State)
  const tabs = Array.from(document.querySelectorAll("[data-showcase-tab]"));
  const panels = Array.from(document.querySelectorAll("[data-showcase-panel]"));
  tabs.forEach((tab) => {
    tab.addEventListener("click", () => {
      const target = tab.getAttribute("data-showcase-tab");
      tabs.forEach((t) => t.setAttribute("aria-selected", String(t === tab)));
      panels.forEach((p) => {
        p.hidden = p.getAttribute("data-showcase-panel") !== target;
      });
    });
  });

  // 3. Privacy-respecting, consent-gated analytics
  function sendAnalyticsEvent(eventName) {
    if (localStorage.getItem(CONSENT_KEY) !== "accepted") return;
    fetch("/api/analytics", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ event: eventName, path: window.location.pathname }),
      keepalive: true,
    }).catch(() => {});
  }

  const cookieBanner = document.getElementById("cookie-banner");
  const acceptBtn = document.getElementById("cookie-accept");
  const essentialBtn = document.getElementById("cookie-essential");
  if (cookieBanner && !localStorage.getItem(CONSENT_KEY)) {
    cookieBanner.hidden = false;
  } else if (localStorage.getItem(CONSENT_KEY) === "accepted") {
    sendAnalyticsEvent("pageview");
  }

  acceptBtn?.addEventListener("click", () => {
    localStorage.setItem(CONSENT_KEY, "accepted");
    if (cookieBanner) cookieBanner.hidden = true;
    sendAnalyticsEvent("pageview");
  });

  essentialBtn?.addEventListener("click", () => {
    localStorage.setItem(CONSENT_KEY, "essential");
    if (cookieBanner) cookieBanner.hidden = true;
  });

  document.querySelectorAll("[data-track-event]").forEach((el) => {
    el.addEventListener("click", () => {
      const name = el.getAttribute("data-track-event");
      if (name) sendAnalyticsEvent(name);
    });
  });

  // 4. Validated, spam-protected contact & provider feedback form
  const form = document.getElementById("contact-form");
  const statusEl = document.getElementById("form-status");
  if (form && statusEl) {
    const startedAt = Date.now();
    const showStatus = (message) => {
      statusEl.textContent = message;
      statusEl.hidden = false;
    };

    form.addEventListener("submit", async (event) => {
      event.preventDefault();
      const fd = new FormData(form);
      const name = String(fd.get("name") || "").trim();
      const email = String(fd.get("email") || "").trim();
      const topic = String(fd.get("topic") || "General").trim();
      const message = String(fd.get("message") || "").trim();
      const website = String(fd.get("website") || "").trim();

      if (name.length < 2) {
        showStatus("Enter your name (at least 2 characters) before sending.");
        return;
      }
      if (!/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(email)) {
        showStatus("Enter a valid email address so we can reply.");
        return;
      }
      if (message.length < 10) {
        showStatus("Write at least 10 characters describing your feedback or provider link.");
        return;
      }

      const submitBtn = form.querySelector('button[type="submit"]');
      if (submitBtn) submitBtn.disabled = true;
      showStatus("Sending your message...");

      try {
        const res = await fetch("/api/contact", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ name, email, topic, message, website, startedAt }),
        });
        const data = await res.json();
        if (!res.ok || !data.ok) {
          showStatus(data.error || "Could not send message. Try again or email dev@vii.app directly.");
        } else {
          showStatus(data.message || "Message received. Thank you for writing to vii.");
          form.reset();
        }
      } catch {
        showStatus("Network error while sending. You can email dev@vii.app directly.");
      } finally {
        if (submitBtn) submitBtn.disabled = false;
      }
    });
  }
})();
