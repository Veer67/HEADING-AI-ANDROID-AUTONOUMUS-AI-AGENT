# UI Skills Installation & Usage Verification Report

- **Timestamp:** 2026-11-13T20:21Z
- **Container Environment:** Node.js `v22.23.4`, npm `10.9.9`, `android` docs CLI present, `git` CLI present (non-git workspace).
- **Verification Policy:** No CLI install or download is claimed unless actually executed and verified on disk. Unreachable/missing resources are reported honestly.

---

## 1. Resource Verification Table

| Resource Name | Exact URL | Resource Type | Acquisition Method & Status | Local Imported / Cached Paths | `SKILL.md` Exists & Read? | License & Attribution | Limitations / Notes |
|---|---|---|---|---|---|---|---|
| **UI/UX Pro Max** | `https://github.com/nextlevelbuilder/ui-ux-pro-max-skill` | Agent Skill + Design Token Toolkit | **DOWNLOADED** (`git clone --depth 1`); `uipro` global CLI skipped in favor of direct repo inspection | `.research_cache/skills/ui-ux-pro-max-skill/` (`.claude/skills/design-system/SKILL.md`, `banner-design/SKILL.md`, `brand/SKILL.md`, `scripts/`, `templates/`) | **Yes** — `design-system/SKILL.md` inspected completely | **MIT License** (`LICENSE` verified) | Framework-agnostic CSS/token scripts adapted to Vanilla CSS + M3 |
| **Official Android Skills (`adaptive`)** | `https://github.com/android/skills/blob/main/jetpack-compose/adaptive/SKILL.md` | Agent Skill (Google) | **FETCHED** via `android docs fetch "kb://android/agents/skills/jetpack-compose/adaptive/skill"` | `.research_cache/android_kb/adaptive-SKILL.md` (470 lines) | **Yes** — inspected completely | **Apache-2.0** (Android Knowledge Base) | Requires Compose screens; applied to `HeadingAiApp` tablet/foldable breakpoints |
| **Official Android Skills (`jetpack-compose-performance`)** | `https://github.com/android/skills/blob/main/jetpack-compose/jetpack-compose-performance/SKILL.md` | Agent Skill (Google) | **FETCHED** via `android docs fetch "kb://android/agents/skills/jetpack-compose/jetpack-compose-performance/skill"` | `.research_cache/android_kb/compose-perf-SKILL.md` (165 lines) | **Yes** — inspected completely | **Apache-2.0** | Applied Strong Skipping stability & lambda offset deferral rules |
| **Official Android Skills (`edge-to-edge`)** | `https://github.com/android/skills/blob/main/system/edge-to-edge/SKILL.md` | Agent Skill (Google) | **FETCHED** via `android docs fetch "kb://android/agents/skills/system/edge-to-edge/skill"` | `.research_cache/android_kb/edge-to-edge-SKILL.md` (412 lines) | **Yes** — inspected completely | **Apache-2.0** | Enforced `enableEdgeToEdge()`, `adjustResize`, `WindowInsets` & `imePadding` |
| **Official Android Skills (`testing-setup`)** | `https://github.com/android/skills/blob/main/testing/testing-setup/SKILL.md` | Agent Skill (Google) | **FETCHED** via `android docs fetch "kb://android/agents/skills/testing/testing-setup/skill"` | `.research_cache/android_kb/testing-setup-SKILL.md` (197 lines) | **Yes** — inspected completely | **Apache-2.0** | Applied Robolectric + Compose UI test structure |
| **Official Android Skills (`litert-lm`)** | `https://github.com/android/skills/blob/main/device-ai/litert/litert-lm/SKILL.md` | Agent Skill (Google) | **FETCHED** via `android docs fetch "kb://android/agents/skills/device-ai/litert/litert-lm/skill"` | `.research_cache/android_kb/litert-lm-SKILL.md` (353 lines) | **Yes** — inspected completely | **Apache-2.0** | Reveals Kotlin `2.4` metadata constraint & single-thread engine lifecycle rules |
| **ui-design-skills (`ui-android`)** | `https://github.com/rshzrh/ui-design-skills` (`skills/ui-android/SKILL.md`) | Agent Skill (M3 Expressive) | **DOWNLOADED** (`git clone --depth 1`) | `.research_cache/skills/ui-design-skills/skills/ui-android/` (`SKILL.md`, `anchors.md`, `ban-patterns.md`, `component-anatomy.md`, `motion.md`, `copy-voice.md`, `verification.md`) | **Yes** — `SKILL.md`, `anchors.md`, `ban-patterns.md` inspected completely | **MIT License** (`LICENSE` verified) | Skill specifies API 34+ targets; applied M3 token discipline while keeping project `minSdk = 26` |
| **Thinking Orbs** | `https://github.com/Schoolees/thinking-orbs` | Source-Code Library / Canvas 2D Reference | **DOWNLOADED** (`git clone --depth 1`) | `.research_cache/skills/thinking-orbs/` (`README.md`, `src/engine/profiles.ts`, `morph.ts`, `core.ts`, `responding.ts`) | N/A (Code Library, `README.md` read) | **MIT License** (adapted from Jakub Antalik's `thinking-orbs`) | Inspired 9-state Canvas 2D & native Compose orb state transitions with original HEADING geometry |
| **Background Lab** | `https://github.com/LalithK90/background-lab` | HTML Visual Reference | **UNAVAILABLE / NOT FOUND** (`404` / not indexed via search) | None | N/A | Unknown | Honest limitation: repo not publicly accessible; native radial CSS/Canvas ambient layers authored independently |
| **Built-in AI Studio Skills** | Local system skills (`/skills/system_skills/`) | Platform System Skills | **PRESENT & READ** | `design-guidelines`, `android-cli`, `play-policy`, `room-database-integration`, `robolectric-testing`, `planning-mode` | **Yes** | Platform internal | Enforced Play policy, Room migration safety, and Robolectric test standards |
| **Compose Samples & Docs** | `https://github.com/android/compose-samples`, `developer.android.com/develop/ui/compose/...` | Official Examples & Documentation | **CONSULTED VIA WEB/KB** | Referenced in architecture (no full sample repo cloned to save disk) | N/A (Docs & Examples) | **Apache-2.0** | `Jetchat` / `Reply` / `Now in Android` list-detail & composer spacing adapted |
| **MCP TypeScript SDK & ElevenLabs Docs** | `github.com/modelcontextprotocol/typescript-sdk`, `elevenlabs.io/docs/eleven-api/concepts/voice-cloning` | Official SDK & Provider Docs | **VERIFIED VIA WEB SEARCH** | API signatures verified (`McpServer`, `StdioServerTransport`, `StreamableHTTPServerTransport`, `POST /v1/voices/add`) | N/A (Docs) | SDK: **MIT**; ElevenLabs: Commercial API | Confirmed ElevenLabs IVC requires paid Starter+ plan (not free tier) |

---

## 2. Design System & Concrete Rules Applied

1. **Three-Layer Token Discipline (`UI/UX Pro Max`):** Standardized `--bg-void` -> `--surface-card` -> `--border-subtle` / `--primary-cyan` CSS custom properties in HTML5/CSS3 assets (`hud/index.html`, `chat/chat.html`, `settings/settings.html`, `hub/hub.html`) paired with Material 3 `HeadingColors`, `HeadingTypography`, and `HeadingShapes` in `ui/theme/`.
2. **Ban Pattern & Token Enforcement (`ui-android` Anchor: Material You Dark + Cyan Seed `#00B8FF`):**
   - Zero purple/pink AI-slop gradients or lorem ipsum placeholder copy.
   - Touch targets `>= 48.dp` (Compose) and `>= 44px` / `48px` (WebView), sentence-case button labels, empty + loading + error states on every asynchronous surface, and `reducedMotion` / `prefers-reduced-motion` support.
3. **Adaptive & Edge-to-Edge Rules (`adaptive`, `edge-to-edge`, `compose-performance`):**
   - `enableEdgeToEdge()`, `adjustResize`, and `WindowInsets` / `imePadding()` enforced.
   - `HeadingAiApp` and HTML Hub panels adapt between handheld single-column (`3-tab dock`) and wide/tablet two-pane `NavigationRail` layouts.
4. **9-State Cognitive Orb (`Thinking Orbs` architecture):**
   - Expanded orb telemetry states across HTML Canvas 2D and native Compose `Canvas`: `IDLE`, `CONNECTING`, `LISTENING`, `SEARCHING`, `SOLVING`, `THINKING`, `COMPOSING`, `RESPONDING`, `SHAPING` with smooth spring-back & reduced-motion freeze.

## 3. Source Files Influenced
- **HTML5/CSS3/JS Primary UI:** `app/src/main/assets/hud/index.html`, `chat/chat.html`, `settings/settings.html`, `hub/hub.html`
- **Kotlin Compose Parity & Theme:** `app/src/main/java/heading/ai/ztra/ui/theme/HeadingTheme.kt`, `ui/compose/HeadingOrb.kt`, `ui/compose/HeadingAiApp.kt`, `ui/compose/ToolsAndSkillsScreens.kt`, `ui/compose/VoiceLibraryScreen.kt`
- **Notice Attribution:** MIT attribution notices recorded in `THIRD_PARTY_NOTICES.md`.
