# HEADING UI Reference Analysis

Two user-library images are included in `08_UI_IMAGES/` and should be attached to Google AI Studio as visual references.

## Shared visual language
- Near-black/dark navy base.
- Electric blue/cyan edge lighting and restrained violet highlights.
- Central energy orb with concentric rings and a bright core.
- HUD-inspired panels, compact status indicators and glowing iconography.
- Clear Home / Chat / Settings navigation.

## Reference 01 — Cyberpunk triptych
Use it for: Home orb scale, Chat composition, Settings cards, Voice/Tools/Tasks shortcuts, and a secondary agent task execution panel. It shows the desired three-screen family. Some tiny generated labels are garbled; do not copy those words or recreate unreadable text.

## Reference 02 — Holographic dashboard
Use it for: central orb as the visual anchor, status card, quick actions, chat preview, AI tools/provider panel, system information and bottom navigation. It also shows the desired neon blue identity. Simplify the dense desktop-like dashboard into a mobile-first layout.

## Required screens
1. Home: greeting, online/offline status, orb, voice state, Chat/Voice/Tools/Tasks shortcuts, compact system status, input and bottom nav.
2. Chat: conversation bubbles, provider/model label, online/offline badge, attachments, voice input, composer and stop-generation control.
3. Settings: providers/models, voice, permissions/privacy, memory, device intelligence, storage, developer/about and help.
4. Agent Tasks: plan, current step, approvals, action history, verification evidence, pause/resume/cancel.
5. Memory Center: search, filters, source/provenance, edit/delete/export, sync state.
6. Device Intelligence: USB, battery/thermal, hardware and network speed test.
7. Model Center: local/cloud model list, capability, download/install state, storage and device suitability.
8. Voice Studio and Vision Center: provider/language/permission and visible active-session controls.

## Interaction and quality rules
- Visual hierarchy before decoration; readable text and 48dp touch targets.
- Responsive to small Android screens and system font scaling.
- Avoid heavy blur, giant gradients, excessive particles and continuous animations when screen is inactive.
- Orb states: idle/listening/thinking/speaking/paused/offline/error. Audio-reactive animation only from real audio-level data.
- Respect reduced-motion, battery saver and lifecycle pause.
- Every button must work or be clearly disabled with a reason. No decorative fake controls.
- Use Kotlin Compose for native app unless audit justifies preserving an existing alternative. HTML/CSS/JS is optional prototype/WebView only; no React/TSX/JSX/Next/Vue/Angular.
- Bundle assets locally; no required CDN/runtime network for core UI.
