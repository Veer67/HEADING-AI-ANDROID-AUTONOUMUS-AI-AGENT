# HEADING AI / JARVIS — Master Product Specification

## 1. Product vision
An original hybrid AI assistant for Android with optional paired desktop companions. It combines local and cloud model providers, shared memory, user-approved tools, voice, screen understanding, device awareness, and verifiable task execution.

## 2. Product identity
HEADING AI and JARVIS use the same core engine, architecture, and feature capabilities. Keep separate:
- Display name and branding.
- Android application ID and package namespace.
- App icon, splash assets, colors where identity-specific.
- Signing/build configuration where required.
Never copy one variant's application ID or branding over the other.

## 3. Main navigation
Five primary destinations:
1. Home — command center and system status.
2. Chat — conversations, model selection, attachments, voice.
3. Agent — tasks, plans, approvals, logs, verification.
4. Devices — paired Android/Ubuntu/Windows devices and sessions.
5. Explore — feature directory and secondary modules.

## 4. Secondary modules
- Vision Center: user-authorized screen capture, selected-frame analysis, OCR and compatible vision models.
- USB Center: USB Host/OTG detection and metadata; detection is not a promise of device functionality.
- Model Center: cloud/local providers, model capabilities, download status, hardware suitability.
- Memory Center: inspect/search/edit/export/delete user memory.
- Voice Studio: STT/TTS provider selection, voice/language, consent, fallback and usage.
- MCP Hub: paired tool servers, tool allowlists, health, logs, revoke.
- System Monitor: supported device metrics, battery, memory, CPU, network, temperature if genuinely exposed.
- Security Center: permissions, sessions, approvals, credential management and audit events.
- Activity History: commands, actions, errors and verification evidence.
- File Center: user-authorized file browsing and transfers.
- Automation Library: saved workflows with explicit permissions and approvals.
- Settings: privacy, model, voice, network, appearance, storage, notifications and accessibility.

## 5. Shared AI architecture
- One Agent Core and task state machine.
- One logical memory system shared by local and cloud models.
- Provider adapters with capability metadata.
- Tool registry and permission policy engine.
- Online/offline router.
- Task execution with observe → plan → permission check → execute → verify → report.
- Local-first data handling and explicit cloud disclosure.

## 6. Modes
- Auto: choose local/cloud based on user settings, connectivity, capability, privacy, latency and cost.
- Offline Only: never send content to cloud.
- Online Only: use configured cloud providers.
- User must be able to see and override routing where practical.

## 7. Agent task lifecycle
`CREATED → PLANNING → WAITING_FOR_APPROVAL → RUNNING → VERIFYING → COMPLETED / FAILED / CANCELLED`
- Not every task needs approval; risk policy decides.
- Sensitive operations require explicit approval immediately before action.
- Cancellation must stop future steps and best-effort cancel active operations.
- A task is complete only when its success condition is verified.

## 8. Desktop support
Start with a paired companion on Ubuntu; add Windows after the protocol and security model are tested. Pairing requires a user-approved code/QR, mutual identity validation, authenticated encrypted transport, narrow tool capabilities, session expiry and revocation.
Do not expose an unauthenticated VNC/RFB server to LAN or internet. Prefer a narrowly scoped companion agent and secure transport. If VNC is later evaluated for interactive desktop viewing, it must be disabled by default, bound to a safe interface, protected by strong authentication and encryption/tunnel, and independently threat-modelled. Never provide unrestricted desktop access to arbitrary hosts.

## 9. Screen understanding
Android: MediaProjection with Android system consent, foreground service and visible ongoing indicator/notification; stop/revoke must work immediately. Frames should be processed locally by default. Cloud upload requires a separate clear user action/consent.
Desktop: explicit companion permission and visible capture state.
The app can show active app/window metadata only through supported, permitted APIs. Do not promise unrestricted inspection of every app's private internal content.

## 10. Out of scope for MVP
- Covert surveillance or hidden monitoring.
- Universal control of every app/device.
- Unrestricted shell execution.
- Automatic voice cloning of arbitrary people.
- Background screen capture without visible controls.
- Public plugin marketplace.
- Guaranteed legal immunity or zero fines.
- Unsupported hardware sensor readings.
