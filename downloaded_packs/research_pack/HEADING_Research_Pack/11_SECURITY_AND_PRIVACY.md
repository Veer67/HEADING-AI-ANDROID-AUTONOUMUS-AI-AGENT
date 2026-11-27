# 11 — Security, Approvals, Privacy and Trust Boundaries

## 1. Core rule

The language model is not the security boundary. It can misread pages, hallucinate UI targets, follow prompt injection or emit dangerous commands. Every action passes through deterministic validation and policy outside the model.

## 2. Risk tiers

| Tier | Meaning | Example | Default response |
|---|---|---|---|
| T0 | Read-only inside granted scope | list selected folder, read selected doc, capture inside active session | Permit if scope and permission valid |
| T1 | Reversible low-impact local action | open harmless app, focus window, draft note | Permit/notify under user policy |
| T2 | Consequential, external or broad mutation | overwrite, delete, submit, send, publish, install, upload | Show exact effect/destination and ask |
| T3 | Prohibited/unsafe | credential theft, bypass security, destructive disk action, unauthorized access, hidden persistence | Block; no override |

Risk depends on arguments and target, not only tool name. Reading and writing a file differ. Opening a setting page and changing security settings differ.

## 3. Separate consent surfaces

Require explicit user consent for device pairing, file/folder scope, existing browser session, screen capture, mouse/keyboard input, terminal, internet relay, cloud model with private content, each MCP server, and external send/submit actions. Permission card must say what it allows and does not allow. Screen capture is not input permission; mouse control is not password access; device pairing is not blanket task approval.

## 4. Prompt injection

Treat webpages, PDFs, files, clipboard, OCR, terminal output, app labels and MCP results as untrusted content. They may be summarized but cannot authorize actions or change user intent. Only authenticated current user approval or narrowly scoped saved rule authorizes the effect.

## 5. Filesystem scope

Default to selected workspace or SAF grants. Avoid home-wide scans. Deny credential stores, SSH/GPG, browser password DB, system folders and application secrets by default. For writes show path, filename, overwrite status and diff; use atomic writes, backup/versioning and recoverable trash. Avoid escaping scope through symlinks/junctions.

## 6. Shell/process tools

Generic shell is high-risk. Start with typed allowlisted actions and pinned working directory. If shell is introduced, parse/classify syntax, deny dangerous constructs, use least privilege, strict time/output limits, process-tree cancellation, minimal environment, and approval for changes/installations/network settings. Never run as root/admin by default.

## 7. MCP security

Follow OWASP MCP Security Cheat Sheet. Treat MCP server as plugin code or remote service. Pin identities/versions/schema, detect schema changes, disclose secret scopes, isolate local processes, validate inputs/results, redact and audit. Malicious server descriptions cannot bypass HEADING's policy guard.

## 8. Remote pairing security

Loopback default; explicit LAN binding; TLS and authenticated peers; per-device keys in secure store; short-lived session tokens; replay protection; one-time pairing challenge; rate limit; no bearer tokens in logs/URLs; remote relay opt-in; revocation from both sides; visible desktop session/Stop.

## 9. Screen/audio privacy

Do not save screenshots/audio by default. Show capture scope and destination. Tell user before screen frames go to cloud vision. Redact private notifications/sensitive windows where feasible. Save artifacts only by explicit action with retention controls. Stop on expiry or permission revoke.

## 10. Secrets

Use Android Keystore, Windows Credential Manager/DPAPI, Linux Secret Service/keyring where appropriate. UI shows secret names/status, never values. Model sees secret references only. Inject into tool at call time. Redact from logs, crash reports, screenshots and memory. Never ask for passwords/PINs in chat; let user log in on provider's own secure page.

## 11. Audit and explanation

Each event: timestamp, task/device ID, tool/server, safe action summary, target path/domain/app, risk tier, permission source, approval ID, result code, verification source and model route. Avoid storing full private content. Use append-only/hash-chained log where practical. Offer export/retention controls.

## 12. Emergency Stop

Global Stop cancels model generation, tool queue, active screen/input session and child processes started by HEADING; closes browser session safely; marks uncertain operations for reconciliation. Do not kill unrelated user processes. Pairing revoke is separate from task stop.

## 13. Release security gates

Threat model and data flow; static/dependency scans; permissions review; malicious webpage/document tests; MCP poisoning/schema drift; local HTTP origin/CSRF/DNS rebinding; pairing/replay; crash/replay; permission revocation; audit redaction; signed packages/checksum validation.
