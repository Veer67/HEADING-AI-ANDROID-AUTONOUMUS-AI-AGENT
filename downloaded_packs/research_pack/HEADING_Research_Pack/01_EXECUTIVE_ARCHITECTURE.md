# 01 — Recommended HEADING Architecture

## 1. Product target

HEADING should be a multi-surface assistant, not a single Android chatbot. The Android app is the command centre and mobile UI. A separate Desktop Agent runs on each computer the user explicitly pairs. A local execution runtime owns tool calls, policy, durable task state and verification. Cloud models and cloud tools are optional providers, not foundational dependencies.

| Surface | Responsibility | Offline availability |
|---|---|---|
| Android app | Chat, task inbox, settings, device pairing, permissions, session status | Yes for local tasks and LAN-connected desktop tasks |
| Android native bridge | WebView host, platform permissions, local inference, secure key access, screen-session controls | Yes where OS APIs and local models exist |
| Linux Desktop Agent | App/window control, filesystem, browser, MCP, screen/input, local model | Yes when local model and dependencies are installed |
| Windows Desktop Agent | Same semantic tool contract using UI Automation, Win32 and PowerShell adapters | Yes when configured |
| Cloud router | Optional remote inference, multimodal or large-context work | No |
| Remote relay | Optional connection when devices are not on same LAN | No; opt-in only |

## 2. Logical architecture

```text
                HEADING ANDROID APP
      HTML / CSS / Vanilla JS (WebView frontend)
       Chat | Tasks | Models | Devices | Settings
                         │
             narrow typed Native Bridge (Kotlin)
   WebViewAssetLoader | permission broker | secure store
     MediaProjection | local model adapter | WorkManager
                         │
                HEADING ORCHESTRATOR
 planner | capability router | policy | memory | task queue
        cancellation | artifacts | audit | verifier
          ┌──────────────┼────────────────┐
          │              │                │
    Android-local   Paired Desktop    Cloud providers
    tools/runtime   Agent(s)          optional
          │              │                │
   app/OS APIs,     Ubuntu/Linux     Gemini/other APIs
   files, model,    Windows          cloud search/services
   local RAG         OS adapters
                    browser worker
                    MCP manager
                    file/process tools
                    screen/input broker
                    local model endpoint
```

Android and Desktop Agent should share tool contracts and policy semantics, not pretend they share OS implementations. Interface can be common; backend adapters must be platform-specific.

## 3. Desktop agent process model

Use a separately installable user-session agent, not a hidden WebView script. A viable first implementation is a packaged Python runtime because Aura's published architecture demonstrates a Python sidecar with OS-specific adapters. A Node/Electron shell is optional; it is not required for a lightweight background agent. Make the agent observable, versioned, start/stop controllable, user-scoped and signed where practical. For Linux, ship `.deb` first and AppImage later; support user-session service/autostart with explicit consent. For Windows, evaluate a per-user installer without requiring admin rights for ordinary functions.

Do not make VNC or Termux mandatory for inference or local execution. VNC/RustDesk/noVNC can be optional remote-display transports. HEADING's agent must still discover applications, read accessibility trees, operate pages and verify state.

## 4. Tool contract

Every tool should have a versioned JSON Schema and metadata: `name`, descriptions, input/output schemas, supported platforms, execution target, risk tier, required permissions, confirmation requirement, reversibility, timeout, idempotency, cancellation support, sensitivity class, network requirement, offline support, preconditions, postconditions, verification strategy, audit fields, failure codes and rate limits.

Do not let the model invoke arbitrary native methods or an unrestricted shell as a generic super-tool. A deterministic policy engine validates schema, target, scope, permission, effect, approval and postcondition.

## 5. Task lifecycle

```text
REQUESTED → UNDERSTANDING → PLANNED → WAITING_FOR_APPROVAL
    → QUEUED → RUNNING → VERIFYING → COMPLETED
                              ├→ NEEDS_INPUT
                              ├→ PAUSED
                              ├→ FAILED
                              └→ CANCELLED
```

Persist task ID, conversation ID, target device, request, plan, tool calls, approvals, checkpoints, artifacts, network mode, model/provider, timestamps, verification and errors. On restart, mark interrupted mutating actions `unknown` until a state check proves the outcome. Never blindly replay a non-idempotent action.

## 6. Orchestrator loop

1. Parse intent, target device/app/data scope and success criteria.
2. Discover current capabilities; do not guess that a tool exists.
3. Select Android-local, paired desktop or explicitly enabled cloud route.
4. Build a concise plan with checkpoints and expected final state.
5. Classify the actual effect, not just tool name.
6. Check permissions, paths, domains, device, network mode and grants.
7. Request approval for consequential work.
8. Execute one action at a time or a bounded DAG with dependencies.
9. Independently read resulting state.
10. Save artifacts, redacted audit records and checkpoints.
11. Recover only with bounded, explainable alternatives.
12. Answer with evidence and partial-failure detail.

## 7. Network modes

- `OFFLINE_ONLY`: no cloud provider, public web, hosted MCP or internet relay.
- `LAN_ONLY`: same-LAN paired agents and local services allowed; internet hosts blocked.
- `ONLINE_ALLOWED`: remote services allowed under per-tool permissions.
- `ASK_BEFORE_CLOUD`: try local first; ask before sending content to remote model or connector.

A local model and local tools can work without internet. A paired desktop on the same Wi-Fi can still be reached over LAN during a public internet outage; this is LAN operation, not standalone single-device operation. Live websites, cloud inference, hosted MCP, remote relays and online search need connectivity.

## 8. Recommended stack

| Layer | First choice | Notes |
|---|---|---|
| Android visual UI | HTML5/CSS3/Vanilla JS | Local assets in WebView; no Compose UI |
| WebView origin | AndroidX WebViewAssetLoader | Avoid permissive `file://` access |
| Android bridge | Narrow typed Kotlin facade | No generic `exec(command)` method |
| Android local LLM | Evaluate LiteRT-LM Android | Verify model/device support |
| Desktop agent | Packaged Python runtime + shared JSON tool contracts | Rust low-level agent can be considered later |
| Browser | Playwright with isolated profile | Browser Use optional after security/default review |
| Linux apps | AT-SPI, D-Bus/MPRIS, X11/Wayland adapters | Wayland screen/input through portal consent |
| Windows apps | Microsoft UI Automation + Win32 | Restrictive PowerShell adapter |
| MCP | Current official spec/SDK | stdio local, Streamable HTTP local/remote |
| Desktop local model | Ollama or llama.cpp | Test tool calling on actual hardware |
| Durable state | SQLite + protected secrets | User-selected workspaces |

## 9. Do not conflate

- Screen sharing is not semantic app understanding.
- Browser automation is not full desktop control.
- Offline model is not proof that tools, speech or MCP are offline.
- WebView frontend is not an OS-control engine.
- MCP is interoperability, not authorization.
- Installed Desktop Agent does not imply remote access until paired and authorized.

## 10. First proof of concept

Build one Ubuntu Desktop Agent and connect it to Android over LAN. Demonstrate agent status, app discovery, read-only selected-folder access, harmless app launch, accessibility snapshot, consented screenshot, and a reversible pointer action in a test application. Use a local desktop model. Add approval card, emergency Stop and independent verification. Do not start with unrestricted shell or whole-filesystem access.
