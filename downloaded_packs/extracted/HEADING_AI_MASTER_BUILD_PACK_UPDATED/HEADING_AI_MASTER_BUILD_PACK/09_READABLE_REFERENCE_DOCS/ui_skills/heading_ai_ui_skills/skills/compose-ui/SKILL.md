---
name: heading-compose-ui
description: Build polished, maintainable Kotlin and Jetpack Compose UI for HEADING AI.
---

# HEADING Compose UI Skill

## Mission
Create a premium, readable, responsive Android interface using Kotlin and Jetpack Compose. Preserve the existing HEADING screens and behavior unless the task explicitly requests a change.

## Before editing
- Inspect the current package structure, theme, navigation, reusable components, Gradle versions and existing screen implementations.
- Identify the exact screen and files in scope. Do not regenerate the whole app for a small UI change.
- Reuse compatible dependencies already present. Do not blindly upgrade Kotlin, AGP, Compose BOM or libraries.
- State assumptions and flag version/API uncertainty before changing build configuration.

## Design system
- Create or reuse centralized design tokens for colors, typography, spacing, corner radii, borders and elevations.
- HEADING visual direction: deep navy surfaces, restrained neon-cyan accents, clear hierarchy, high-contrast text and subtle glow only for selected interactive/status elements.
- Use Material 3 components where they fit; create custom components only when the product design needs them.
- Prefer consistent spacing scales (for example 4/8/12/16/24/32 dp) rather than arbitrary values.
- Keep touch targets comfortable and labels readable. Support system font scaling.
- Respect system bars, display cutouts, edge-to-edge and IME/window insets.

## Compose architecture
- Keep screen composables focused on rendering state and emitting user events.
- Put business logic, repositories, permissions, model inference and task execution outside composables.
- Use ViewModel for screen/business state where appropriate; expose immutable UI state and event methods.
- Use `collectAsStateWithLifecycle` for lifecycle-aware Flow collection when available in the project.
- Keep state close to where it is consumed; hoist only when multiple components need shared ownership.
- Prefer small reusable components with explicit parameters over giant composables.
- Use stable keys and content types in lazy lists. Do not render a long chat history in a plain `Column`.

## Motion and graphics
- Use `AnimatedVisibility`, `AnimatedContent`, `animate*AsState`, `Animatable` or `updateTransition` appropriately.
- Animate only meaningful state changes: idle/listening/thinking/speaking/error.
- Keep animations interruptible and lightweight. Avoid continuously recomposing the entire screen for an orb animation.
- Prefer draw/graphics-layer or lambda-based modifiers for high-frequency animated values where appropriate.
- Respect reduced-motion preferences where feasible; provide a static fallback.

## Accessibility and usability
- Add meaningful semantics and content descriptions to icon-only actions.
- Ensure keyboard/focus behavior, screen reader labels, adequate contrast and clear error/loading/empty states.
- Never communicate a state with color alone.
- Avoid tiny text, clipped controls, inaccessible gestures and unlabeled icons.

## Preview and test
- Add Compose previews for key components and screen states (loading, empty, error, populated, long text, large font).
- Add UI tests for core interactions when the project setup supports them.
- Check small phone widths, keyboard-open state, dark theme and font scaling.
- Do not claim a preview, test or build passed unless it actually ran.

## Completion report
List exact files inspected, added and modified; summarize visual changes; state tests/builds actually run and any remaining limitations.
