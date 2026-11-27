---
name: heading-ui-quality
description: Validate HEADING's Android and HTML UI before declaring a milestone complete.
---

# HEADING UI Quality Skill

## Visual quality
- Maintain consistent spacing, type scale, contrast, icon style, corner radii and alignment.
- No overlapping content, clipped text, hidden actions or accidental horizontal scrolling.
- Buttons have adequate touch area and meaningful labels.
- Include loading, empty, offline, permission-denied, error and success states.
- Keep Home, Chat and Settings navigation coherent; do not add extra pages without approval.

## Functional quality
- Every apparent control has a functioning action.
- Chat send, stop, retry, scroll, history restore and model selection behave consistently with the app state.
- Online/offline indicators reflect the actual provider/runtime status.
- Permission denial and revocation are handled gracefully.
- Long messages, rapid taps, orientation changes and process recreation do not corrupt UI state.

## Performance quality
- Avoid heavy work on the main thread.
- Avoid repeated full-screen recomposition or DOM re-rendering for small state changes.
- Use lazy lists for long histories.
- Keep orb/ambient animations low-cost and suspend them when not visible where appropriate.
- Measure before claiming smoothness or battery efficiency.

## Accessibility quality
- Content descriptions for icon-only buttons.
- Screen reader semantics and logical focus order.
- Text scaling and high-contrast readability.
- Reduced motion support.

## Regression matrix
- Small phone viewport and typical phone viewport.
- Keyboard open and closed.
- Light/dark or chosen dark-only theme.
- Airplane mode / no network.
- First launch with no model downloaded.
- Local model downloaded but unavailable/corrupt.
- Permission granted, denied and revoked.
- Empty conversation, long conversation and long user input.
- Screen capture start/stop lifecycle if implemented.

## Evidence
For every milestone, separate: source inspection, successful compile, automated test, emulator test and physical-device test. They are not interchangeable. Report each one honestly.
