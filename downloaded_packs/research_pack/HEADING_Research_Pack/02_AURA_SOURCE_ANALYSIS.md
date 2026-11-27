# 02 — Aura Desktop Agent: Source-Informed Architecture Analysis

## Sources and scope

Primary repo: https://github.com/fischersase/aura  
README: https://raw.githubusercontent.com/fischersase/aura/main/README.md  
Architecture: https://github.com/fischersase/aura/blob/main/docs/architecture/overview.md  
Threat model: https://github.com/fischersase/aura/blob/main/docs/security/threat-model.md  
Source tree: https://github.com/fischersase/aura/tree/main

The repo, README, package manifest, Python agent manifest, architecture overview, security threat model, selected ADRs and selected tool/harness files were inspected during this research. The repo describes a Windows/Linux desktop assistant with chat, voice, screen help, dictation and a PC agent. These are project claims; this is not an independent security audit or reproduction of its benchmark. GitHub metadata at research time showed recent activity through 9 November 2026. Pin a commit before implementation because `main` changes.

## 1. Packaging model

Aura documents Windows per-user installation, Ubuntu/Debian `.deb`, and Linux AppImage. Its package bundles runtime dependencies and an agent process. It supports local models through Ollama or remote Gemini. The desktop application manages tray/windows, hotkeys, voice, screenshots and task routing, while agent code lives in a separate Python package.

Useful files:
- https://github.com/fischersase/aura/blob/main/package.json
- https://github.com/fischersase/aura/blob/main/agent/pyproject.toml
- https://github.com/fischersase/aura/blob/main/README.md

The manifest shows Electron renderer assets (HTML/CSS/JS) and a bundled Python agent. This is an architectural precedent for separating the UI from the agent runtime; it is not a reason to copy its design or require Electron for HEADING.

## 2. Process and message architecture

The architecture overview describes Electron main, renderer windows, a bundled Python agent sidecar, bidirectional JSON-RPC 2.0 over newline-delimited JSON on stdio, OS-specific AT-SPI and UI Automation helpers, Playwright MCP, user MCP servers, and a GNOME Shell extension for a limited set of Wayland window operations.

For HEADING, use the separation principle: UI process, orchestrator, platform adapter and external tool server should not be one all-powerful component. JSON-RPC can be a useful local protocol, but local stdio is not equivalent to secure remote Android-to-desktop pairing. Over a network use peer authentication, encryption, scoped sessions and anti-replay controls.

## 3. Specialist agents

Aura's source tree contains root and specialist agents. Its README describes specialists for browser operations, desktop applications and integrations. Specialists can keep DOM snapshots, long UI outputs and tool-specific context separate from the main assistant.

HEADING candidates:
- `BrowserSpecialist`: page inspection, navigation, forms, tabs and downloads.
- `DesktopAppsSpecialist`: app discovery, accessibility tree, windows and UI actions.
- `FilesSpecialist`: scoped read/write/search and diffs.
- `CodeSpecialist`: project workspace, controlled execution and test output.
- `McpSpecialist`: approved MCP calls and concise structured results.
- `KnowledgeSpecialist`: retrieval over selected documents with source provenance.

Specialists must all pass through the same policy guard. They must not create independent permission systems.

## 4. Perception hierarchy (key architectural lesson)

Aura ADR 0005 states an interaction preference:
1. Direct programmatic APIs, e.g. app API, D-Bus, MPRIS, filesystem.
2. Accessibility interfaces such as Linux AT-SPI.
3. Browser DevTools/accessibility tree with Playwright.
4. Screenshot interpretation and coordinate input only as last resort.

Pixels are ambiguous; coordinates become stale when layout, scaling or display geometry changes. Accessible elements and DOM locators provide labels, roles and state that can be verified. HEADING should use the most reliable semantic mechanism available before using image-based input.

ADR URL: https://github.com/fischersase/aura/blob/main/docs/adr/0005-perception-api-before-pixels.md

## 5. Linux-specific implementation lessons

Aura's documented Linux layer includes AT-SPI for accessible desktop applications, D-Bus/MPRIS for media, X11/EWMH for windows in X11, a GNOME Shell extension for limited Wayland window operations, and screenshot/input fallback paths. Its Wayland ADR explicitly describes limitations: the extension exposes window operations but not screen content or input. AT-SPI semantics may still work when a program exposes accessibility. For screen/input access on Wayland, use supported XDG Desktop Portal RemoteDesktop/ScreenCast flows and explicit consent. Do not assume X11 tools work under Wayland.

Relevant ADRs:
- https://github.com/fischersase/aura/blob/main/docs/adr/0010-desktop-apps-via-at-spi.md
- https://github.com/fischersase/aura/blob/main/docs/adr/0011-wayland-gnome-extension.md

## 6. Windows-specific implementation lessons

Aura ADR 0012 describes keeping common tool names and policy tiers while swapping the platform adapter. Its Windows backend uses Win32 for windows, Start menu discovery for applications, UI Automation for semantic controls, Windows media controls, PowerShell and registry APIs. UI Automation runs in a helper process so a hung app does not block the main task runtime.

HEADING should use common contracts with OS-specific implementations:
```text
list_applications()        → Linux desktop entries / Windows Start apps
list_windows()             → X11/Wayland adapter / Win32
ui_snapshot(app_or_window) → AT-SPI / UI Automation
ui_action(element, action) → AT-SPI action / UIA Invoke or Value pattern
screen_capture()           → consented portal / supported Windows capture API
pointer_input(action)      → portal EIS or supported Linux backend / Windows input API
```

Result payload must include availability, unsupported feature reason, permission state and verification evidence.

ADR URL: https://github.com/fischersase/aura/blob/main/docs/adr/0012-windows-backend.md

## 7. Risk tiers and deterministic tool guard

Aura's ADR 0003 and tier source describe a tool-boundary wrapper. The flow validates tool arguments, determines effect/risk, applies deny/ask/allow rules, requests UI approval when required, executes, checks postcondition, marks untrusted tool content and writes audit events. This applies to MCP tools too. Unknown tools default to a conservative decision.

For HEADING:
- T0: read-only observation in a granted scope.
- T1: reversible low-impact local action.
- T2: consequential changes, external communication, installation, submission, deletion, upload or broad batch operation; approval required.
- T3: prohibited actions, e.g. credential theft, bypassing security, destructive disk actions, unauthorized access or hidden persistence.

T3 must not be overridable by an “Always allow” rule. Risk must use actual target and arguments; don't let a dangerous element be described vaguely to lower its risk.

ADR: https://github.com/fischersase/aura/blob/main/docs/adr/0003-approvals-in-the-harness.md
Source tier model: https://github.com/fischersase/aura/blob/main/agent/src/aura_agent/harness/tiers.py

## 8. Verification and context management

Aura's README says it checks outcomes; source includes a TaskController, cancellation, process cleanup and post-task verification. ADR 0004 discusses context management: retain task intent and essential instructions, summarize older steps, and limit retained screenshots/large outputs.

HEADING should use durable task checklists, screenshot caps, artifacts instead of embedding entire files in chat context, checkpoints after meaningful state changes, independent postcondition checks, bounded retries and process cancellation.

## 9. Screen and pointer notes

Aura's `screen.py` obtains a screenshot through the host. `pointer.py` exposes normalized-coordinate movement, clicks, drag, typing and key presses. It requests a fresh screenshot after inputs to help verify effects. It also raises risk when the target seems consequential or web app contents are inaccessible.

Relevant source:
- https://github.com/fischersase/aura/blob/main/agent/src/aura_agent/tools/screen.py
- https://github.com/fischersase/aura/blob/main/agent/src/aura_agent/tools/pointer.py

HEADING Cursor Control UI should bind every action to a frame ID, display, resolution, scale factor and timestamp, show target description/confidence, and verify after action. A stale frame must invalidate coordinates. Blind clicks should be exceptional, not default.

## 10. Browser specialist

Aura ADR 0009 documents a Playwright MCP server, a separate Chrome profile and a restricted browser action set. It disables arbitrary JavaScript and upload in that configuration. Read-only page access is lower risk; submission, purchase, deletion or sending requires approval. Use a dedicated HEADING browser profile unless the user explicitly opts into an existing authenticated session. Never silently import browser cookies or passwords.

ADR URL: https://github.com/fischersase/aura/blob/main/docs/adr/0009-browser-specialist.md

## 11. Threat-model lessons

Aura's threat model considers malicious webpages, files, UI contents, command output, MCP servers, compromised renderers, local processes, cloud providers and supply-chain packages. The essential principle: the model is not a security boundary. HEADING should threat-model indirect prompt injection, malicious tool definitions, credential leakage, localhost request forgery, relay compromise, browser profile exposure and confused-deputy actions.

Threat model URL: https://github.com/fischersase/aura/blob/main/docs/security/threat-model.md

## 12. What to learn without cloning

Adopt architectural principles, not source code or branding: installable cross-platform desktop agent; separate UI and runtime; local model option; specialist domains; OS-specific adapter; API/accessibility/DOM/pixel hierarchy; approvals in deterministic wrapper; postcondition verification; audit, cancellation and context management. Recheck current sources before implementation.
