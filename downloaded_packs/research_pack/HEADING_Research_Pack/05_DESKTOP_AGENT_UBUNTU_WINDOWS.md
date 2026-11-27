# 05 — HEADING Desktop Agent: Ubuntu/Linux and Windows

## 1. Why it is necessary

An Android WebView cannot directly control arbitrary Ubuntu or Windows apps. A program must run on each target computer to access its OS APIs, app metadata, filesystem and screen/input capabilities. Android is the command centre; Desktop Agent is the execution endpoint.

## 2. Agent components

- Lifecycle manager: start/stop, upgrade, health, logs.
- Local RPC server: authenticated Android requests.
- Task controller: queue, checkpoints, cancellation, child process cleanup.
- Capability registry: reports tools actually available in this OS/session.
- Policy guard: scopes and risk tiers every operation.
- Model adapter: Ollama, llama.cpp, optional cloud route.
- Browser worker: Playwright; optional Browser Use after review.
- MCP manager: approved local/remote servers.
- Audit store: append-only events with redaction.
- OS adapter: platform-specific implementation.

## 3. Common contract, separate adapters

| Capability | Ubuntu/Linux | Windows |
|---|---|---|
| Windows list | X11/EWMH or supported Wayland/portal | Win32 APIs |
| Launch app | `.desktop` entries/approved mapping | Start menu/AppUserModelID/approved mapping |
| Accessible controls | AT-SPI | Microsoft UI Automation |
| Keyboard/pointer | X11 or XDG portal/EIS path | Windows input APIs; UIA patterns preferred |
| Screen | XDG ScreenCast/PipeWire or app API | Supported Windows capture path |
| Media | MPRIS/D-Bus | System Media Transport Controls |
| Shell | constrained bash adapter | constrained PowerShell adapter |
| Settings | supported desktop API/gsettings | narrow documented APIs/registry |
| Process control | process group/psutil | process tree/Job Object where suitable |

Use shared tool names and JSON schemas but separate platform implementation. Return actual availability and reasons when unsupported.

## 4. Ubuntu install design

Start with `.deb` for Ubuntu/Debian; AppImage can follow. Use a user-scoped service/autostart with a visible status indicator. Development install script should not be the only distribution path.

First-run checks:
1. OS, release, architecture, dependencies.
2. X11 or Wayland and desktop environment.
3. Browser/Playwright availability.
4. Local model service availability.
5. List tools available and unavailable.
6. Ask for selected folder, browser, screen, input and terminal scopes.
7. Create pairing challenge only when user selects Pair.
8. Start in logged-in user session with tray/status indicator.

Installing agent must not automatically enable screen capture or unrestricted shell.

## 5. Windows install design

Use a per-user signed installer after evaluating packaging. Ordinary user-session features should not require administrator privileges. UI Automation handles semantic controls; Win32 handles window metadata. A constrained PowerShell adapter must classify syntax and effects. Store keys in Windows Credential Manager/DPAPI or a vetted secure store. Sign updater/packages and validate checksums. Respect elevated app and secure desktop boundaries; never bypass them.

## 6. Linux display realities

**X11:** broader global input/screen access is possible, which increases exposure. Scope access to logged-in user session and show indicator.

**Wayland:** blocks arbitrary cross-app inspection/input by design. Use AT-SPI for accessible app semantics where supported. Use XDG Desktop Portal RemoteDesktop and ScreenCast for consented screen/input. A GNOME extension exposing window focus/list operations is not a grant to read everything or inject input.

**AT-SPI:** returns roles, names, states, text and actions for supported apps. Custom-rendered or inaccessible widgets may not appear. Return `unsupported`/`incomplete`, not guessed coordinates.

## 7. Secure Android-to-desktop pairing

1. Both devices show Pair screen.
2. Desktop creates random one-time challenge, short expiry and device fingerprint.
3. Android scans QR/enters code.
4. Both display matching authentication phrase/fingerprint for confirmation.
5. Exchange public keys; private keys remain in OS-protected storage.
6. Establish TLS peer-authenticated connection; use short-lived session tokens.
7. Select scopes: status only, chosen files, browser, app UI, screen/input, etc.
8. Screen/input sessions show visible consent, status, expiry and Stop.
9. Either side can revoke pairing.

A QR code alone is not enough. Bind challenge to device identity and expiry. Never place long-lived secrets in QR payload.

## 8. LAN and remote connection

LAN first: bind loopback by default; expose LAN only after user enables pairing. Use explicit interfaces, firewall explanation, origin/host checks, nonces/sequence numbers, per-device scopes and rate limits. Use structured RPC, not generic remote shell.

Remote relay can be added later and must be optional. Prefer end-to-end encryption so relay cannot inspect screen frames or commands. Keys, policy and revocation remain owned by paired endpoints. Do not publish an unauthenticated desktop-control port.

## 9. Safe desktop operations

- Read file: selected folder only, report path and excerpt.
- Create file: selected workspace, atomic write, verify hash.
- Open app: resolve known app entry, launch and confirm process/window.
- Native UI: snapshot, locate by role/name, act, inspect post-state.
- Browser: isolated profile, accessible page, exact locator, verify result.
- Screenshot: consented session, frame timestamp/display identity, stop/expiry.
- Pointer: fresh frame only; no stale coordinates; verify new capture.
- Terminal: read-only allowlist first; pinned working directory; output/time limits; ask before mutation/install.

## 10. Health reporting

Report version/signature, OS/architecture/session, browser versions, AT-SPI/UIA status, screen/input permission status, model identity/load state/memory estimate, MCP server names/versions, storage available, task count, last self-test, network and pairing state. Do not show secrets or private paths in public device cards.

## 11. Cross-device task ownership

A task has one execution target at a time. Store task and device ID. If desktop disconnects, cancel input stream, mark in-flight mutation `unknown` until reconciled, preserve checkpoints, show disconnection and do not hand over to another machine without consent.

## 12. Desktop Agent MVP

1. Install/run/status/version/logs.
2. Secure pairing/revocation.
3. App/window discovery.
4. Read user-selected test folder.
5. Launch harmless app and verify.
6. Local model read-only task.
7. Consent-based screenshot with Stop.
8. AT-SPI/UIA snapshot and reversible test action.
9. Isolated Playwright browser.
10. Safe writes with workspace/diff approval.
