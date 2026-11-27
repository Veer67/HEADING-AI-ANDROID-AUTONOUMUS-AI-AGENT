# 06 — Screen Observation, Cursor, Mouse/Keyboard and Computer Use

## 1. Terminology

The word “Corsair” does not match a documented Aura component or a standard computer-use API in the sources inspected. The likely intended feature is **cursor / mouse-pointer control**. This report uses `Cursor & Input Control`. If a specific Corsair hardware/software product is intended, that requires separate research.

## 2. Capabilities are separate

| Capability | Meaning | Implies other capabilities? |
|---|---|---|
| Screen capture | Acquire a display/window frame | No; capture does not grant input |
| Screen understanding | Interpret image with vision model | No; controls may still be ambiguous |
| Accessibility inspection | Read UI roles, labels, states | No; apps may expose incomplete tree |
| Pointer movement | Move cursor | No; not keyboard or screen access |
| Mouse click/drag | Send pointer action | Only if OS grants supported mechanism |
| Keyboard input | Type/shortcut | Separate permission and focus concerns |
| Window control | Enumerate/focus/minimize | Does not read app content |
| Browser control | Operate DOM/accessibility | Does not control arbitrary native apps |

## 3. Preferred interaction order

1. Direct app API/integration.
2. OS API (e.g. file API, D-Bus/MPRIS, supported settings API).
3. Accessibility tree and semantic actions: Linux AT-SPI, Windows UI Automation, Android accessibility only where properly disclosed and user-enabled.
4. Browser DOM/accessibility via Playwright.
5. Screenshot/vision and pointer coordinates only when semantic routes cannot do the job.

Report route/confidence. Never fabricate an accessibility element. Do not silently switch to blind clicking when semantic access fails for consequential action.

## 4. Screen-session model

A session records paired desktop, display/window, capture mode/resolution, consent timestamp, start/stop/expiry, frame timestamp and ID, destination model/provider, and audit events. The user sees a persistent capture indicator and Stop. Android MediaProjection requires system consent and foreground-service lifecycle requirements. Linux Wayland uses portal flows. Windows uses documented capture mechanisms and visible notice.

## 5. Pointer coordinate safety

Bind coordinates to frame ID, display, resolution, scale factor and screenshot timestamp. Normalized 0–1000 coordinates are valid only if the mapping survives resize/crop. Any display geometry change invalidates old coordinates.

For every action:
1. Get fresh frame or semantic snapshot.
2. Identify target by role/name and optional bounding box.
3. Check risk and permission.
4. Preview action when risk warrants.
5. Execute one operation.
6. Wait for UI state/event where possible.
7. Capture fresh state.
8. Verify expected effect.
9. Stop/ask if observed state differs.

A coordinate click needs a target description. Delete/send/buy/submit/pay/install/security settings require approval or may be prohibited. Do not accept a vague description to reduce risk.

## 6. Native app control

Use accessibility snapshots with role, accessible name, state, parent/window identity, bounds and safe values. Prefer semantic `Invoke`, `SetValue` and `Select` actions over pointer events. Re-resolve before acting to avoid stale element IDs. Exclude password and secret fields from model context. If an app exposes no accessibility, offer supervised visual fallback and clearly mark reliability limitations.

## 7. Linux X11 and Wayland

X11 has broad global screen/input access, so keep it user-scoped and visible. Wayland intentionally restricts global access; use XDG Desktop Portal RemoteDesktop/ScreenCast to request screen streams and input devices. Do not bypass portal consent. AT-SPI can provide semantics but does not itself grant screen capture or pointer input. A GNOME extension exposing window operations is not full computer control.

## 8. Windows

Use UI Automation for semantic controls and Win32 for window metadata. Respect UAC secure desktop, protected contexts and privilege boundaries. If the target app is elevated and HEADING is not, explain the boundary instead of silently escalating.

## 9. Android screen awareness

MediaProjection provides consent-based capture, not universal input/control. AccessibilityService is a separate sensitive capability with disclosure, explicit activation and current platform policy requirements. Start screen capture only when user selects Start, show persistent indicator and stop on revocation. Never claim screen is visible without an active session.

## 10. Suggested UI

`Screen Awareness`: source device/display, preview with timestamp, Start sharing, model destination (local/cloud), Pause/Stop, retention default off.  
`Cursor & Input Control`: desktop, pointer status, target description, current frame ID, stale-frame warning, keyboard/input permission and emergency Stop.

## 11. “See all apps” reality

No single API reliably reads every program and all content. Show per-app compatibility: semantic controls available, window only, browser automation, screenshot fallback only, or unsupported. App control is not blanket permission to inspect private app data. The user selects scope.
