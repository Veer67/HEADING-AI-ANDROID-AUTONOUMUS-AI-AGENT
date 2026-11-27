---
name: heading-reference-ui
description: Use when designing, reviewing, or implementing the HEADING AI Android UI against the user's supplied dark navy and neon-cyan multi-screen reference image. Preserve the existing project and its working behavior; prioritise visual fidelity for Home, Chat, Settings, Voice Assistant, Quick Tools, and the glowing orb.
---

# HEADING Reference-First UI Skill

## Source of truth

- Treat the user's supplied HEADING AI six-panel screenshot as the visual source of truth.
- Read `HEADING_UI_TEMPLATE_RESEARCH_PLAN.md` before implementation.
- If the screenshot is not available to the agent, stop and ask for it; do not invent a substitute style.
- Existing HEADING source code and working behavior are authoritative for current functionality.

## Non-negotiable workflow

1. Inspect the existing codebase before editing. Locate navigation, Home, Chat, Settings, theme, orb/voice, ViewModels, and asset files.
2. Report the exact files and behavior that would change. Do not replace the app or rebuild it from scratch.
3. Produce a screen-by-screen mapping against the reference and list visual/functionality gaps.
4. Use the native Jetpack Compose path for the final Android app unless the project owner explicitly approves a different stack.
5. Use third-party templates only as implementation references. Check each license and preserve required notices.
6. Implement only after the owner approves the source-audit and change plan.
7. After edits, report changed files, what is implemented, what remains, and exactly which build/tests were actually run.

## Visual contract

- Dark navy/near-black background, electric blue and cyan glow, cool white text, restrained deep-blue accents.
- Thin glowing borders, rounded HUD panels, technical dividers, concentric orbital rings and restrained particles.
- Preserve the six-panel screenshot's overall composition and page hierarchy; do not replace it with a generic SaaS dashboard, purple gradient landing page, or stock Material screen.
- Home, Chat and Settings are the primary bottom tabs. Do not add a fourth primary tab.
- The Home orb must be the dominant visual anchor.
- Keep text sharp and readable: glow is for edges and ambient light, not paragraph glyphs.

## Required screens and regions

### Home
Header and status indicators → large central orb → greeting card → Chat/Voice/Tools/Tasks shortcuts → voice/text input → Home/Chat/Settings bottom navigation.

### Chat
Brand header → assistant/user conversation bubbles with orb identity → 2-column prompt grid (Code Help, Ideas, Study, Create, Automation, General) → message composer → same bottom navigation.

### Settings
Brand/about card with orb → Owner & Developer → Connect With Developer → Permissions & Privacy → App Information → Help & Support → same bottom navigation.

### Voice Assistant
Large mic/orb centerpiece; Listening, Thinking, Speaking and Stopped states; real audio-level response only when an actual audio signal is exposed.

### Quick Tools
Generate Image, Read PDF, Search Web, Run Code, Control Phone and System Info. Wire only to verified existing handlers; show unavailable state when needed.

## Orb engineering contract

Create a reusable state-driven `HeadingOrb`, not a static image. Suggested states:

- IDLE: slow breathing core and orbital drift.
- LISTENING: microphone pulse and audio-level animation if real data exists.
- THINKING: scan sweep / restrained faster orbit.
- SPEAKING: playback-level waveform/ring response where supported.
- PAUSED or OFFLINE: clearly distinct status while retaining the blue visual identity.

Prefer native Compose Canvas, radial/sweep gradients, vector paths and state-driven animation. Avoid permanently looping full-screen videos. Respect reduced-motion / Android animation scale, app lifecycle and power-save behavior. Benchmark blur, particle count and frame rate on the actual target device before tuning aggressively.

## Template/skill selection

- Use UI UX Pro Max for palette, layout, typography, accessibility and stack-specific guidance.
- Use official Android Skills for Android platform correctness and performance/testing guidance.
- Use official Compose Samples for chat, navigation, architecture, state and animation patterns.
- Use Compose UI Templates only as small starter fragments after file/dependency/license review.
- Use Magic UI components for web prototypes or visual reference; they are React/Tailwind code, not native Compose drop-ins.
- Use React Bits Orb as a visual reference first. Its repository license includes Commons Clause; do not copy source without reviewing the current terms.

## Offline contract

- All UI assets, fonts, textures and animation code required to render must be local.
- Do not introduce remote images, web fonts, CDN scripts, or online-only animation dependencies.
- A model/API being offline is separate from the UI being offline; never imply that a visual orb supplies local AI inference.

## Quality gates

- Side-by-side screenshots for Home, Chat, Settings, Voice and Quick Tools.
- Check the target phone dimensions, insets, text wrapping, touch sizes and scroll behavior.
- Confirm all important actions have real handlers.
- Validate reduced motion, lifecycle pause/resume, CPU/GPU load, memory and battery impact.
- Record third-party attributions and licenses.
- Never claim a build, installation or device test unless it was actually completed.
