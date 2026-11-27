# HEADING AI — Master Design System

## Product and visual direction
- Product: voice-first Android AI assistant rendered through Android WebView assets.
- Style: reference-matched sci-fi HUD / restrained neon glass, dark navy foundations, cyan focus, small gold time/status accent.
- Preserve the existing HEADING visual identity and screen hierarchy; do not replace it with generic SaaS cards or an unrelated component kit.
- Design principles were informed by the open-source UI UX Pro Max design-system workflow and 21st.dev's component-first, state-aware design approach. Their React/Tailwind/shadcn components are not dropped into this vanilla HTML/CSS/JS WebView because that would add an incompatible stack and unnecessary dependencies.

## Tokens
- Background: `#02060C` to `#031522` deep navy gradient.
- Surface: `#041A2B` / `#071421`.
- Primary: `#00B8FF` cyan.
- Primary bright: `#33CFFF`.
- Focus: `#7CEAFF`.
- Status success: green only when the bridge reports a real connected/online state.
- Time accent: warm gold, used sparingly.
- Primary text: near-white; secondary text: pale blue; muted text: desaturated blue.
- Radius: 10–22px for controls/cards; pill radius for status chips.
- Typography: Montserrat for UI; Roboto Mono for telemetry, clock, and compact HUD labels.

## Component rules
- Maintain one consistent orb, border glow, button height, status pill, and bottom navigation language across Home, Chat, Settings, and Remote Desktop.
- All buttons and links need visible focus states and touch-friendly hit areas.
- Disabled/unavailable actions must look unavailable and must not imply success.
- Chat must remain empty until real conversation messages arrive; never seed fake Gemini answers or substitute Android TTS for the selected Gemini voice.
- Remote desktop must not display a sample desktop as a live connection. Show actual bridge state only.
- Settings remains vertically scrollable on phone, with the reference order: Gemini Live Connection → Voice & Personality → Memory Core → System Permissions → Owner & Developer → Connect With The Developer. Advanced options must not displace the owner/developer area.
- Use safe-area insets, responsive wrapping, reduced-motion support, and visible keyboard focus.

## Validation checklist
- [ ] Test at 360×800, 384×854, 412×915 and landscape short-height viewports.
- [ ] Confirm no clipped badges, chips, usernames, long API/model names or settings labels.
- [ ] Verify focus-visible states and reduced-motion behavior.
- [ ] Confirm no fabricated online/connected state, sample transcript or fake voice response.
- [ ] Confirm settings save/load and selected Gemini voice remain connected to the existing Android bridge.
- [ ] Build APK and test on a real Android device before claiming pixel-perfect parity.
