# HEADING AI — UI Template Research & Implementation Plan

**Research date:** 8 November 2026  
**Design authority:** the user-supplied six-panel HEADING AI reference image  
**Current implementation target:** existing Android app, native Kotlin + Jetpack Compose first  
**Alternative prototype track:** local HTML/CSS/JS (or React build) only if it helps validate visuals; it is not automatically the final app architecture.

## 1. Product decision

The supplied image is the target—not a loose mood board. Do not redesign HEADING into a generic AI dashboard. Preserve the same recognizable composition and visual hierarchy, and improve only where that produces better fidelity, usability, accessibility, responsiveness, or performance.

No single public Jetpack Compose template found in this research provides the complete six-panel neon HUD / orb interface. The recommended approach is therefore a **reference-led custom UI**, assembled from legitimate starter patterns and implemented natively in the existing project.

## 2. What must be represented from the reference

### Home
- Dark navy / near-black full-screen background with subtle technical texture.
- HEADING AI header, menu/profile action, online/system-ready indicators and voice-active status.
- Large central blue energy orb with several thin orbital/HUD rings and subtle particles.
- Greeting panel immediately under the orb.
- Four primary shortcuts: Chat, Voice, Tools and Tasks.
- Bottom voice/text input bar.
- Three-item bottom navigation: Home, Chat, Settings.

### Chat
- Same brand header and dark HUD visual language.
- Conversation bubbles with a small orb/assistant identity mark.
- Six two-column quick prompts: Code Help, Ideas, Study, Create, Automation and General.
- Message composer with add/attachment affordance and send action.
- Same three-item bottom navigation.

### Settings
- Brand card with orb, app identity and package/version metadata.
- Owner & Developer card.
- Connect With Developer card.
- Permissions & Privacy, App Information, and Help & Support rows.
- Same three-item bottom navigation.

### Voice Assistant mode
- Large circular microphone/orb centerpiece.
- Clearly visible Listening / Thinking / Speaking / Stopped states.
- Waveform or pulse detail that reacts to audio only when audio data is available; never fake an audio-reactive claim.

### Quick Tools
- Six compact tool cards matching the image: Generate Image, Read PDF, Search Web, Run Code, Control Phone and System Info.
- Each card must be connected only to an implemented capability. Disabled or unavailable features must be labelled honestly.

### Brand artwork
- A matching HEADING AI banner / logo treatment may be kept as a separate asset, but the in-app Home, Chat and Settings screens remain the primary deliverable.

## 3. Recommended research stack

### A. Skills to give the coding agent design intelligence

1. **UI UX Pro Max — primary design-system skill**  
   Repository: https://github.com/nextlevelbuilder/ui-ux-pro-max-skill  
   It provides searchable design styles, palettes, font pairings, UX rules and stack-specific guidance, including Jetpack Compose and HTML + Tailwind. It is MIT-licensed. It is a design-intelligence skill, not a ready-made HEADING screen pack.  
   Antigravity install (run from the HEADING project root):
   ```bash
   npm install -g ui-ux-pro-max-cli
   uipro init --ai antigravity
   ```
   Codex CLI alternative:
   ```bash
   npm install -g ui-ux-pro-max-cli
   uipro init --ai codex
   ```

2. **Magic UI skill — web animation/component assistant**  
   Skill install:
   ```bash
   npx skills add magicuidesign/magicui --skill magic-ui
   ```
   Repository: https://github.com/magicuidesign/magicui  
   The repository is MIT-licensed and provides copy-paste animated React components. Relevant components include Orbiting Circles, Neon Gradient Card, Border Beam, Shine Border, Animated Grid Pattern, Particles and Terminal. The library targets React/Next.js with Tailwind/shadcn conventions; it is not a native Compose library and not a plain HTML drop-in. Use it for a web prototype or as a visual/interaction reference, not as a requirement to convert HEADING to React.

3. **Official Android Skills — native Android engineering guardrails**  
   Repository: https://github.com/android/skills  
   Official Android skills cover specialised Android workflows such as adaptive UI, edge-to-edge, Compose performance, testing strategy, on-device LiteRT model integration and other platform tasks. They are technical task instructions, not a neon design template collection. Android documents installation through Android CLI; `android skills add --all` installs all detected skills when Android CLI is available. License: Apache-2.0.

4. **Anthropic Frontend Design skill — optional visual critique**  
   Repository: https://github.com/anthropics/skills/tree/main/skills/frontend-design  
   Useful for building a distinct visual direction and reviewing the brief before code. Its own guidance says an explicit client visual brief wins over generic defaults. Use only when the selected agent supports the Agent Skills format and check the repository's license file before reuse.

### B. Ready-made native Compose code references

1. **Official Android Compose Samples**  
   Repository: https://github.com/android/compose-samples  
   Reuse as learning/reference patterns:
   - Jetchat: message list, input, UI state, back handling and chat animation.
   - Jetsnack: custom design system, custom layouts and motion.
   - Reply: responsive navigation and Material 3 patterns.
   - Jetcaster: Room/local persistence and app architecture examples.
   These are not visually equivalent to the reference image; use their architecture and interaction patterns, then style them to HEADING's visual spec. Apache-2.0.

2. **Compose UI Templates**  
   Repository: https://github.com/Hiten24/Compose-Ui-Templates  
   Includes starter examples for Chat UI, Bottom Navigation, Profile, Login/Signup and other common screens. Apache-2.0. It is a small community repository, so inspect each file and dependency before adopting it; treat it as a secondary code reference rather than a production-ready full app.

3. **Custom orb/HUD in Compose**  
   No complete drop-in native Compose orb matching the reference was verified. Implement a purpose-built `HeadingOrb` with Compose Canvas, radial/sweep gradients, concentric paths, carefully controlled glow and state-driven motion. Keep it as a reusable component rather than embedding a giant animated illustration into every screen.

### C. Web/HTML assets and animation references

1. **React Bits — Orb component**  
   Page: https://reactbits.dev/backgrounds/orb  
   A directly relevant animated orb: swirling luminous ring, breathing glow and trailing light; the page supports JS/TS and CSS/Tailwind component variants. The repository uses an MIT + Commons Clause license, not plain MIT. Therefore use it as a visual reference first; do not copy its source into HEADING until the exact license implications have been reviewed. A custom Compose implementation should be written independently.

2. **Magic UI animated component catalog**  
   Docs: https://magicui.design/docs/components  
   Useful visual building blocks: Orbiting Circles, Border Beam, Shine Border, Neon Gradient Card, Animated Grid Pattern, Particles and Typing Animation. MIT repository license. The component code is React-oriented; translate the design concepts into Compose Canvas/animation APIs for native UI.

3. **daisyUI — CSS component/theme system**  
   Docs: https://daisyui.com/docs/themes/  
   Includes 35 built-in Tailwind themes, including `cyberpunk`, plus custom theme support. Useful for a local HTML/CSS prototype, but recolor it to HEADING's blue/cyan palette. It is a Tailwind build-time dependency; bundle generated CSS locally and do not depend on a CDN at runtime.

4. **Tabler — HTML dashboard starter**  
   Repository: https://github.com/tabler/tabler  
   Bootstrap 5 dashboard with many layouts, demo pages and dark-mode support. Useful as generic layout/form/settings reference only; its visual identity is not the HEADING HUD/orb target.

5. **Aceternity UI — optional animated React components**  
   https://ui.aceternity.com/components  
   Useful effects include glowing borders, beams, aurora and cards. Some blocks/templates are Pro; do not use paid-only components. Review the relevant item license rather than assuming every item has identical terms.

## 4. Best-fit selection

| Need | Selected reference | How it will be used |
|---|---|---|
| Agent's design reasoning | UI UX Pro Max | Generate/check a Compose-first token system and visual rules |
| Agent's Android correctness | Official Android Skills | Platform guidance, adaptive layout, performance and tests |
| Native chat/navigation patterns | Android Compose Samples | Borrow interaction architecture, then restyle |
| Extra native screen starter fragments | Compose UI Templates | Inspect chat, profile and bottom-navigation examples |
| Web effects / component catalog | Magic UI | Visual source for orbital rings, glowing borders and particles |
| Orb motion reference | React Bits Orb | Visual behavior inspiration only; check license before code reuse |
| HTML prototype theme | daisyUI | Local dark/cyberpunk baseline, recolored blue/cyan |

**Final recommendation:** Native Jetpack Compose remains the primary implementation. UI UX Pro Max + official Android Skills guide the agent. Official Compose Samples provide reliable interaction/architecture patterns. A custom `HeadingOrb` supplies the distinctive central visual. Magic UI and React Bits are reference sources for web-style motion concepts, not a reason to switch the Android app to React.

## 5. HEADING visual token draft

These are starting tokens to calibrate against the supplied image and the existing app, not claimed pixel samples:

- Background: near-black navy, slightly blue rather than neutral black.
- Main neon: electric cyan / blue.
- Secondary glow: deeper royal blue; use violet only as a restrained accent where the reference already suggests it.
- Text: cool white for primary, muted blue-gray for secondary.
- Surfaces: translucent/deep navy panels with thin cyan outlines.
- Shape language: rounded rectangular panels, clipped HUD corners only where they reinforce the reference, thin technical dividers and circular orbital geometry.
- Glow: restrained layered bloom around the orb and active controls; do not blur all text, borders or cards.
- Typography: highly legible geometric sans; compact all-caps only for short system labels, not paragraphs.

Do not blindly apply a stock `cyberpunk` theme. The target is a blue/cyan Jarvis-like HUD, not a generic magenta/yellow cyberpunk palette.

## 6. Orb component specification

Create one reusable component, conceptually:

`HeadingOrb(state, audioLevel?, reducedMotion, powerSave)`

States:
- `IDLE`: slow breathing core, slow orbital drift, very subtle particles.
- `LISTENING`: brighter microphone pulse and audio-level response when a real level is available.
- `THINKING`: a moving scan/sweep and slightly faster orbital motion; no aggressive flashing.
- `SPEAKING`: waveform/ring motion driven by playback level where available.
- `PAUSED/OFFLINE`: visibly different but still on-brand state; no network indicator should imply online connectivity.

Implementation rules:
- Use Canvas/vector drawing and small composable layers; avoid a permanently playing full-screen video/GIF.
- Keep all required textures, shaders and fonts in local app assets; no CDN/network fetch for UI rendering.
- Respect Android animation scale / reduced-motion and lifecycle pause/resume.
- Use a low-motion/power-save mode; avoid large particle counts while local inference or screen capture is active.
- Benchmark on the target Samsung Galaxy M14 5G (6 GB RAM) before deciding final blur, particle count and frame rate. No performance test has been run yet.

## 7. Implementation sequence (after source audit and approval)

1. **Source audit:** identify the existing Home, Chat, Settings, theme, navigation, input, voice and orb files. Record the files to change. Do not replace the app or remove working integrations.
2. **Reference mapping:** compare the existing screens to the six-panel reference; create a per-screen gap list and preserve working behavior.
3. **Design system:** add a small centralized token/theme layer (colors, typography, spacing, shapes, borders, elevation/glow). Avoid scattering magic numbers across screens.
4. **Orb prototype:** implement and benchmark `HeadingOrb` independently; verify five visual states.
5. **Screen implementation:** update Home, Chat and Settings in the existing project. Add Voice Assistant and Quick Tools only as reachable screens/sheets consistent with the reference; do not add a new primary navigation tab.
6. **Wiring:** connect chat state, voice state, tool handlers, navigation and settings to existing ViewModels/use cases. Do not fabricate working functionality for unavailable tools.
7. **Offline pass:** ensure the UI, backgrounds, fonts and orb work in airplane mode. Keep any AI model downloads and inference engine separate from the UI bundle.
8. **Visual validation:** capture real-device screenshots of Home, Chat, Settings, Voice and Quick Tools. Compare side-by-side with the reference, check text wrapping and scroll behavior, and correct spacing/scale.
9. **Quality pass:** test touch targets, contrast, dark-mode stability, reduced motion, process/lifecycle behavior, recomposition, memory and battery use.
10. **Provenance:** record copied/adapted third-party assets in `THIRD_PARTY_NOTICES.md`; prefer original Compose implementation for the signature orb and HUD so the result has its own code provenance.

## 8. Acceptance checklist

- [ ] The first impression and page composition visibly match the supplied reference.
- [ ] Home, Chat and Settings remain the three primary bottom tabs.
- [ ] The central Home orb is prominent and recognisably the same design family.
- [ ] Orb states change in response to real listening/thinking/speaking state.
- [ ] Chat suggestions and input bar are present and functional.
- [ ] Settings information cards and privacy/support rows are present and navigable.
- [ ] Voice Assistant and Quick Tools use the same design system.
- [ ] No CDN is required for offline rendering.
- [ ] No fake tool results, fake audio-reactive behavior or misleading online status.
- [ ] No existing feature is removed without an explicit decision.
- [ ] Screens are checked on the target phone; no build/test success is claimed until it is actually run.

## 9. Important limits

- The researched template/skill ecosystem does not offer a ready-made, one-click exact copy of the supplied full six-panel HEADING UI in native Jetpack Compose.
- Design skills can improve the agent's decisions, but do not guarantee fidelity; screenshot comparison and real-device review are still required.
- React components are not drop-in Kotlin Compose components. They must be adapted or independently reimplemented.
- No skill has been installed and no HEADING source files have been changed by preparing this plan.
