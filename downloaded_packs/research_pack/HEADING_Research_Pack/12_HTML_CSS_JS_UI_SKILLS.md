# 12 — HTML/CSS/Vanilla JavaScript UI Skills and Reference Research

## 1. Stack requirement

HEADING visual UI is HTML5 + CSS3 + Vanilla JavaScript. Do not use Jetpack Compose to render screens. Do not add React/Next/Vue unless product owner changes the requirement. Kotlin can host WebView and provide a narrow native API bridge.

## 2. Prioritized skill/repository shortlist

| Priority | Resource | URL | What to learn | Recommendation |
|---|---|---|---|---|
| P0 | MDN HTML | https://developer.mozilla.org/en-US/docs/Web/HTML | Semantic markup, forms, landmarks | Canonical reference |
| P0 | MDN CSS | https://developer.mozilla.org/en-US/docs/Web/CSS | Layout, cascade, media queries, motion | Canonical reference |
| P0 | MDN JavaScript | https://developer.mozilla.org/en-US/docs/Web/JavaScript | Modules, events, async, state | Canonical reference |
| P0 | SvaraNova Skills | https://github.com/SvaraNova/skills | frontend UI, design tokens, a11y, layout, motion | Inspect skill files + license |
| P0 | Vercel frontend-design skill | https://github.com/vercel-labs/open-agents/blob/main/.agents/skills/frontend-design/SKILL.md | Product-quality visual design and implementation checklist | Inspect file and license |
| P1 | DevSnips | https://github.com/sarthakbystander/DevSnips | Snippets including Vanilla JS | Select Vanilla examples; check dependencies/license |
| P1 | Superbyte UI | https://github.com/superbyte23/superbyte-ui | HTML/CSS/Vanilla JS admin patterns | Reference selected components, not whole app |
| P1 | Gentelella | https://github.com/ColorlibHQ/gentelella | Dashboard information architecture | Reference only; check current implementation |
| P1 | AdminLTE | https://github.com/ColorlibHQ/AdminLTE | Admin dashboard patterns | Optional Bootstrap reference |
| P2 | Skill Kit | https://github.com/Youmair/skill-kit | Palette, typography and design patterns | Check per-skill licensing metadata |
| P0 | WCAG 2.2 | https://www.w3.org/TR/WCAG22/ | Accessibility criteria | Acceptance standard |

Before importing any skill/template, inspect the exact file, dependencies and license. A public SKILL.md does not automatically grant redistribution rights.

## 3. What to extract

### HTML
Semantic sections, accessible button names, field labels, landmarks, dialogs/focus management, predictable routes, local assets and safe rendering of untrusted text.

### CSS
CSS custom properties/design tokens, mobile-first breakpoints, grid/flex, contrast, typography, reduced motion, states for loading/disabled/error/permission/queued/running/completed, efficient transform/opacity animation, safe-area and viewport/keyboard handling.

### JavaScript
ES modules, JSDoc or schema validation, state store/event delegation, async task streaming/cancel, WebView bridge wrapper with request IDs/timeouts, offline queue, sanitization of model output, no `eval` or raw untrusted HTML insertion, no secrets in logs.

## 4. HEADING design system

Dark navy foundation; restrained neon-blue accent; professional high-contrast neutral surfaces; smaller professional assistant orb; status conveyed by text + icon, not color alone; generous touch targets and one-handed mobile navigation; cards for tasks/devices/models; consistent approval sheets; no fake graphs/live statuses.

Define tokens for backgrounds, elevated surfaces, borders, text, muted text, accent, danger/warning/success, spacing, typography, radii, elevation and animation durations.

## 5. Shared components

App shell, mobile nav, device status row, assistant composer/transcript, task card/state machine, execution timeline, tool row, exact-effect approval card, pairing card, model selector local/cloud badge, offline readiness, screen preview + Stop, browser session card, MCP server row/schema diff, workspace chooser, and error/unsupported states.

## 6. Avoid

No fake connection status; no fake screen preview without active permission; no offline badge during cloud calls; no blanket “allow all”; no giant glow that replaces status; no hidden important actions; no heavy blur on low-memory phone; no CDN dependency for core offline UI; no raw model-generated HTML without sanitization.

## 7. UI research workflow

Read the skill and references, inspect license/dependencies, extract principles into HEADING's own tokens/components, build one screen at a time, test small viewports/keyboard/landscape/loading/empty/error/no-permission/offline states, audit focus/accessibility/reduced motion, then verify in actual Android WebView.
