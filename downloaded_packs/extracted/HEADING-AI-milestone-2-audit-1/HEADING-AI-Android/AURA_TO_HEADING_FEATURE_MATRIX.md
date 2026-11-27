# AURA → HEADING Feature Matrix

**Status:** Planning baseline, 2026-11-08  
**Source policy:** Feature/behaviour analysis only. No AURA source files are copied into HEADING.  
**Implementation UI restriction:** Kotlin/Jetpack Compose or XML; optional plain HTML/CSS/Vanilla JS. No `.tsx`, `.jsx`, React, Next.js, Vue, Angular, or React Native.

## Existing HEADING baseline

| Capability | HEADING evidence | Current assessment | Planned action |
|---|---|---|---|
| Gemini Live conversation | `network/GeminiLiveWebSocket.kt`, `background/HeadingConversationService.kt` | Existing provider-specific pipeline | Keep; introduce provider-neutral interface |
| Voice capture/playback | `audio/AudioRecorder.kt`, `AudioPlayer.kt`, `HeadsetAudioRouter.kt` | Existing pipeline | Keep; audit lifecycle and device routing |
| Offline speech | `audio/VoskModelManager.kt` | Vosk integration exists; model/language coverage needs validation | Keep behind speech provider interface; evaluate sherpa-onnx separately |
| Chat history | `data/repository/ChatRepository.kt` | Existing | Keep; audit retention and migrations |
| Long-term memory | `data/memory/*` | Room-backed memory exists | Refactor behind repository/interface; add retrieval evaluation |
| Android automation | `automation/accessibility/HeadingAccessibilityService.kt`, `automation/command/*`, `automation/phone/PhoneControlManager.kt` | Existing but scope/verification need tests | Keep; add allowlist, confirmation policy, result verification |
| Screen capture | `vision/ScreenCaptureManager.kt` | MediaProjection implementation exists | Keep; lifecycle/consent/stop audit |
| UI grounding | `vision/UiGroundingEngine.kt`, `VisualTaskOrchestrator.kt` | Basic grounding/orchestration exists | Improve confidence scoring and stale-node handling |
| Browser | `util/BuiltInChromeEngine.kt` | Existing basic browser engine | Audit WebView bridge and add constrained browser tools if approved |
| Termux bridge | `automation/termux/*` | Existing optional integration | Keep optional; strict command allowlist and user approval |
| Multi-provider LLM | No provider-neutral router found | Missing | New `providers/` module |
| Agent planning/state machine | Existing command/task pipeline only | Partial | New bounded `agent/` orchestration layer |
| MCP client/server | No MCP implementation found | Missing | New `mcp/` module; separate server process only if justified |
| Pairing/remote bridge | No complete secure pairing transport found | Missing | New `connectivity/` module; LAN-first and authenticated |
| Cursor overlay | No equivalent dedicated user cursor controller found | Missing | New `cursor/` module |
| TouchPad | No dedicated virtual touchpad found | Missing | New `cursor/TouchPadView` or equivalent native view |
| Notifications/media tools | No complete AURA-equivalent tool surface verified | Partial/unknown | Audit exact existing APIs; implement only with permissions and user-visible controls |
| Contacts/files tools | Contact resolver exists; file tool surface not confirmed | Partial | Extend through explicit Android intents/SAF; avoid broad file access |
| Browser task tools | Built-in browser exists; agent tool coverage partial | Partial | Add safe open/read/find/wait/action primitives with confirmation for submissions |
| Action proof/ledger | TaskExecutionStore exists; proof ledger not equivalent | Partial | Add structured action journal and verification records |
| Wake word | No robust wake-word engine verified | Missing/unknown | Evaluate on-device wake-word model, battery and false-trigger tests |
| Offline LLM | No local LLM runtime found | Missing | Separate optional model runtime; benchmark before selecting engine |
| Evaluation/tests | No Kotlin test suite found in HEADING archive | Missing | Add unit tests and deterministic mocked integration tests |

## AURA feature groups to assess

AURA's Android source includes agent planning/strategy, LLM adapters, MCP bridge/client, memory, human-in-the-loop approvals, proof/ledger, browser automation, accessibility gestures, overlays, notifications, media, contacts/files, deep links, wake-word/VAD, remote connectivity, and evaluation assets. The repo also contains separate `mcp-server`, `aura-mcp-connect`, website, scripts, models and benchmark directories. These are separate deployable components; they must not all be assumed to belong inside the Android APK.

## HEADING target architecture (proposed)

- `agent/`: bounded planner, task state machine, cancellation and recovery.
- `providers/`: provider-neutral request/response/capability contracts and adapters.
- `mcp/`: MCP client, tool registry, permission scopes and audit log.
- `automation/`: allowlisted Android actions, explicit confirmation, verification.
- `perception/`: screen capture session, accessibility snapshot, OCR/model adapters.
- `memory/`: Room-backed history, memory policies, retrieval and deletion controls.
- `voice/`: speech provider abstraction, wake-word/VAD and audio session lifecycle.
- `cursor/`: user-controlled touchpad, cursor overlay, click/scroll and speed settings.
- `connectivity/`: secure LAN pairing, session keys, device identity and disconnect.
- `security/`: credential vault, action policy, permission state and security event log.

These are proposed package boundaries, not files already created.

## Non-negotiable safety and UX requirements

1. No hidden control or stealth capture. Screen capture must use Android's consent flow and a visible foreground-service notification/Stop control.
2. No arbitrary shell execution. Termux/MCP tools must be allowlisted, scoped and confirmed for sensitive actions.
3. Destructive or externally visible actions require a confirmation step and post-action verification.
4. Remote connectivity must be opt-in, authenticated, encrypted and easy to disconnect.
5. Offline models must be optional downloads from Settings, not bundled into the base APK.
6. No unsupported claim that a capability works until device/runtime tests demonstrate it.
