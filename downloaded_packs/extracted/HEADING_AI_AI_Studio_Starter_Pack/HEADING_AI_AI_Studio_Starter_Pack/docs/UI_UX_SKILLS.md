# UI/UX Skills & Design System Brief

## Visual direction
Professional futuristic assistant; dark navy base, restrained neon blue/cyan accents, clear typography, low visual noise. Use a small refined animated orb, not a giant distracting centerpiece.

## Design tokens (initial proposals; validate contrast)
- Background: deep navy / near-black.
- Surface: slightly lighter navy.
- Primary: electric blue.
- Accent: cyan.
- Text: high-contrast off-white.
- Muted text: cool grey.
- Status: semantic success/warning/error colors; never rely on color alone.
- Radius: consistent 12–20dp.
- Spacing: 4dp base grid.
- Motion: subtle 150–250ms transitions; respect system reduced-motion preferences.

## Main screen layout
### Home
- Header: app identity, connection status, notifications, settings.
- Compact AI orb and current state: Idle / Listening / Thinking / Speaking.
- Model and network status.
- Command input with mic, attachment and send.
- Quick actions and recent activity.
- Paired device cards with explicit connection state.

### Chat
- Model selector and local/cloud label.
- Streaming response, Markdown/code rendering.
- Voice input/output and attachment status.
- Stop, retry, copy and report controls.
- Tool execution status and approval cards.
- Never imply a tool action succeeded before verification.

### Agent
- Active, waiting approval, completed, failed and cancelled task filters.
- Task plan, current step, tool/device, evidence and timestamp.
- Pause/resume/cancel; approve/reject sensitive steps.

### Devices
- Paired and available devices.
- Pair via QR/code with desktop-side approval.
- Capability list, permissions, session expiry and revoke.
- Do not show a device as connected until handshake succeeds.

### Explore
- Feature tiles for Vision, USB, Models, Memory, Voice, MCP, Monitor, Security, History, Files and Automations.

### Settings
Full-screen scrollable categories. Every permission page explains:
- What the permission enables.
- What it does not enable.
- When it is active.
- What data leaves the device.
- How to pause/revoke it.

## Reusable Compose components
`AIStatusBar`, `ModelBadge`, `AIOrb`, `DeviceCard`, `TaskCard`, `ModelCard`, `PermissionCard`, `ConnectionBadge`, `VoiceVisualizer`, `ApprovalSheet`, `EmptyState`, `ErrorState`, `LoadingSkeleton`.

## Compose engineering skills
- Material 3 with custom theme and design tokens.
- State hoisting and unidirectional data flow.
- ViewModel + StateFlow; lifecycle-aware collection.
- Navigation Compose with typed/centralized routes where supported.
- LazyColumn/LazyVerticalGrid for lists.
- Stable keys and immutable UI models.
- Preview functions for component variants.
- Semantics, touch target sizing, screen-reader labels and scalable typography.
- UI tests for navigation, permission explanations, approvals and stop controls.
- Avoid storing large images/video frames in Compose state.
- Avoid blocking main thread; use coroutines/dispatchers.
- Handle loading, empty, offline, error and permission-denied states.

## HTML/WebView fallback decision gate
Do not switch to HTML merely because a first Compose draft looks weak. First evaluate design tokens, typography, spacing, component consistency and device previews. If a web UI is approved:
- Keep privileged logic in native Kotlin.
- Use a minimal, allowlisted JavaScript bridge.
- Restrict navigation to trusted local/app origins.
- Disable unsafe file/content access where possible.
- Validate every bridge input and never pass secrets to JS.
- Test back navigation, accessibility, keyboard, offline assets and lifecycle.
- Document the performance/security trade-off.

## UI quality checklist
- Consistent spacing, typography, icons and component states.
- Readable at small phone sizes and large font scale.
- No clipped content or horizontal overflow.
- Touch targets are comfortable.
- Loading and failure states are designed.
- Animations do not harm battery or frame rate.
- No fake buttons or placeholder actions presented as working.
