# 15 — Implementation Roadmap and Release Gates

## Phase 0 — Audit current project
Inventory source/modules/APIs/providers/build; inspect ZIP and UI references; identify WebView/native boundary; run existing tests/build; label features working/partial/broken/planned/unverified; create backup/branch. **Gate:** evidence-based current-state report; no code/UI changes before audit.

## Phase 1 — HTML UI foundation
Trusted WebView origin via WebViewAssetLoader; HTML/CSS/Vanilla JS shell/router; design tokens/components; typed bridge wrapper with request IDs/timeouts; actual capability data, not fake production mocks; test keyboard, safe areas, back button, scroll and offline assets. **Gate:** no arbitrary command bridge; UI distinguishes mock vs real.

## Phase 2 — Offline conversation and tools
Local model adapter proof-of-concept; history; model health/storage; user-selected workspace; read-only files/RAG; tool schemas/policy/task controller; cancellation, logs and verification. **Gate:** WAN disabled; local test succeeds with no network calls.

## Phase 3 — Online provider/hybrid routing
Provider adapters, network modes, explicit cloud fallback approval, usage/cost, error normalization and per-model tool-call evaluation. **Gate:** no silent fallback; credentials protected; route visible.

## Phase 4 — Ubuntu Desktop Agent MVP
Installable `.deb` prototype; health/self-test/model endpoint; secure LAN pairing; read-only app/window discovery; selected-folder read; safe app launch; queue/logs. **Gate:** pairing/revocation pass; unknown peer rejected; no public listener by default.

## Phase 5 — Screen and semantic desktop controls
X11/Wayland screen flow; AT-SPI; visible input control and Stop; frame IDs/stale-coordinate prevention; postcondition verification. **Gate:** consent/revocation works, test actions verified, no hidden capture.

## Phase 6 — Browser automation
Isolated Playwright profile; read-only first; draft forms; approval for submit/send/delete/purchase; prompt injection tests; download policy. **Gate:** rejected approval causes zero server-side mutation.

## Phase 7 — Windows Desktop Agent
Per-user installer; UIA/Win32 adapter; PowerShell classification; local model connector; shared contracts/policy. **Gate:** UIA/process cancellation/install/uninstall/security tests pass.

## Phase 8 — MCP, specialists and schedule
Approved local MCP registry; remote Streamable HTTP after consent; schema pinning; bounded specialists; local scheduling; checkpoints/context compaction. **Gate:** MCP/prompt injection tests pass; restart recovery safe.

## Phase 9 — Production hardening
SBOM/license inventory, signed installers/checksums, log redaction, retention, M14 performance/thermal tests, desktop OS matrix, WebView accessibility/responsiveness, rollback/migration tests.

## Non-negotiable release gates
1. No capability shown working until tested on target device/OS.
2. No destructive/external side effect without approval.
3. Offline mode tested with WAN disabled and network inspected.
4. Cloud calls visibly disclosed.
5. Screen share has consent, indicator and Stop.
6. Desktop pairing revocable on either endpoint.
7. Completion verified independently or labeled unverified.
8. Secrets never appear in logs/model context/artifacts.
9. Privileged WebView bridge never exposed to arbitrary remote content.
10. Preserve existing working features unless owner approves removal.
