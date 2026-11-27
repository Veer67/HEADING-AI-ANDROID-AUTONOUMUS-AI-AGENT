# 13 — HEADING UI Page Map and Interaction States

## Main navigation
Home • Chat • Tasks • Devices • Settings

## Feature pages
Offline Assistant; Local Models; Task Queue/History; Desktop Agents; Desktop Pairing; Computer Use/Screen Awareness; Cursor & Input Control; Website Automation; MCP Manager; Files/Workspace; Knowledge Base/RAG; Memory; Voice/Speech; Providers/Model Router; Permissions/Security; Audit Log; Diagnostics.

## Home
Show active model and route (phone-local, paired desktop, cloud), network state, desktop connection, active task count, last verified result, one primary Ask HEADING composer and offline task shortcut. Never imply screen capture is active unless it is.

## Chat
Differentiate assistant text from tool events; show target device; allow tool detail expansion; cite research sources; distinguish verified result from claim; attach files through explicit scope; show Stop during execution; retain tasks safely if chat view closes.

## Tasks
Tabs: Active, Queued, Needs approval, Completed, Failed. Cards show intent, target, model route, network mode, progress, current tool, verification and time. Details show plan, action log, approvals, outputs, errors, retry and cancel.

## Offline
Local model availability, offline self-test, local tools, memory/storage estimate, RAG index, pending queue, network mode, “never fallback to cloud” control and last WAN-disabled verification.

## Devices
Paired device name/OS, online/offline/LAN/relay status, agent version, capabilities, granted scopes, active session, rename/disconnect/revoke and Add Desktop wizard.

## Computer Use
Device selector, session status/consent source, frame timestamp, screenshot destination (local or cloud model), semantic UI snapshot, cursor position/target, input scope, Pause/Stop/Disconnect.

## Website Automation
Browser engine/profile, tabs/domains, action timeline, extracted information/URL, form approvals, downloads/destination and prompt-injection warning.

## MCP
Installed server registry, health, transport, source/version, tool list/risk, secret references (names only), schema-diff alert and disable/revoke.

## Settings groups
Appearance; models; offline/local downloads; devices/relay; screen/privacy/retention; app/files/browser/terminal permissions; MCP scopes; memory; voice; privacy/data transfer; security/approvals; diagnostics.

## Required states on every page
Loading, empty, offline, no permission, unsupported OS/device, disconnected agent, stale frame/expired session, waiting approval, cancelled, partial completion, failure, completed-but-unverified, verified completion. Design the negative/exception paths, not only the happy path.
