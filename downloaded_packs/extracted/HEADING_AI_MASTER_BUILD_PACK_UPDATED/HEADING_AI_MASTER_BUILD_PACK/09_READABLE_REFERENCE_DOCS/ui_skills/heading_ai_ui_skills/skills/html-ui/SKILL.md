---
name: heading-html-ui
description: Build a polished, accessible, mobile-first HTML/CSS/JavaScript interface for HEADING AI.
---

# HEADING HTML UI Skill

## Mission
Build a fast, responsive, touch-friendly interface that can run as bundled local assets inside Android WebView without relying on a network connection.

## Structure
- Use semantic HTML (`header`, `main`, `nav`, `section`, `button`, `form`, `label`).
- Split code into understandable files: `index.html`, `css/tokens.css`, `css/layout.css`, `css/components.css`, `js/app.js`, and feature modules as needed.
- Keep UI state and DOM updates explicit. Avoid one giant script or inline event handlers.
- Use event listeners and small functions with clear responsibilities.

## Visual design
- Use a single CSS custom-property design system for colors, typography, spacing, radius, shadows and motion.
- HEADING direction: dark navy background, cool blue/cyan accent, restrained glow, strong readability and clean visual hierarchy.
- Mobile-first layout. Design for narrow Android screens first; use flexible widths, `min()`, `max()`, `clamp()`, Flexbox and CSS Grid.
- Use `100dvh` with a safe fallback where appropriate; account for keyboard resizing and safe-area insets.
- Avoid fixed pixel widths, accidental horizontal scrolling and text clipping.
- Use SVG for crisp icons and orb graphics where suitable. Do not use emoji as a replacement for core interface icons.

## Interaction
- Every visible button must have a real action and visible feedback.
- Provide pressed, focused, disabled, loading, success and error states.
- Chat should support multiline input, send/stop generation, streaming text, copy, retry and scroll-to-latest behavior as scoped by the feature.
- Use accessible labels and visible focus indicators. Make controls keyboard and screen-reader friendly.

## Animation
- Prefer CSS transforms and opacity for smooth motion.
- Animate the orb according to explicit states (idle, listening, thinking, speaking, error), not as an endless high-cost full-screen effect.
- Use `prefers-reduced-motion: reduce` to reduce or disable nonessential motion.
- Avoid excessive blur, huge shadows, large canvas redraws and layout-triggering animations.

## Offline and WebView requirements
- Bundle every required CSS, JS, icon, font and image locally. No CDN, remote font, remote image or mandatory external script.
- Never make an online API request for basic UI rendering.
- Show a clear offline/online state based on native state supplied by Kotlin, not on a guessed UI flag.
- Do not put API secrets or privileged Android operations in JavaScript.
- Treat text from users, web pages and model output as untrusted; escape/render safely and avoid unsafe `innerHTML`.
- Do not access arbitrary local files or expose unrestricted bridge methods.

## Validation
- Check narrow viewport, large font, keyboard open, long messages, empty/error/loading states and offline first launch.
- Check for horizontal overflow and console errors.
- Do not claim browser/device validation unless it was actually performed.
