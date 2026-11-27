# DESIGN_RULES.md — HEADING AI / JARVIS Design System

- **Selected Anchor (`ui-android` compatible):** Material You Dark Theme anchored on Cybernetic Cyan Seed (`#00B8FF`) + Deep Navy Surface Stack (`#02060C`, `#040B1A`, `#061320`).
- **Companion HTML Architecture (`ui-ux-pro-max-skill`):** Three-layer token hierarchy (`primitive` -> `semantic` -> `component`) expressed as CSS custom properties with zero external CDN font/CSS dependencies so WebView screens work cleanly offline.
- **Cognitive Orb Standard (`Thinking Orbs`):** Supports `IDLE`, `CONNECTING`, `LISTENING`, `THINKING`, `SEARCHING`, `SOLVING`, `COMPOSING`, `RESPONDING`, and `SHAPING` states with reduced-motion freeze, compact radius, and pointer feedback.
- **Theme Token Sources:**
  - Native Compose: `app/src/main/java/heading/ai/ztra/ui/theme/HeadingTheme.kt` (`HeadingColors`, `HeadingTypography`, `HeadingShapes`, `HeadingSpacing`)
  - HTML/CSS Primary UI: `app/src/main/assets/{hud/index.html, chat/chat.html, settings/settings.html, hub/hub.html}`
- **Active Ban Patterns Enforced:**
  1. No generic purple-to-pink or magenta slop gradients; only cyan/navy brand tokens (`#00B8FF`, `#00E5FF`, `#061320`, `#02060C`).
  2. No lorem ipsum, fake counts, or filler copy (`Tool count` must always derive dynamically from `HeadingToolRegistry`).
  3. Touch targets `>= 48.dp` (`minimumInteractiveComponentSize()`) / `>= 44px` in WebView; every interactive element has accessible contrast and screen-reader labels.
  4. Edge-to-edge enabled everywhere (`enableEdgeToEdge()`, `adjustResize`, `WindowInsets` / `imePadding()`).
  5. Reduced-motion toggle & OS `prefers-reduced-motion` respected on every animation loop.
