# 03 — Online Task Execution: Deep Architecture

## 1. Definition

Online execution means the task is allowed to use network-dependent services: remote model inference, web search, hosted APIs, cloud MCP servers, a remote relay to a desktop agent, or online websites. It does not mean every tool executes in the cloud. A cloud model can reason while the actual file or desktop action runs locally on the user's computer.

Show the user which components are remote and which remain local. Example: `Model: cloud • Executor: Ubuntu desktop (local) • Browser: Playwright (local) • Network: online`.

## 2. Online execution types

| Type | Model | Tools/data | Example | Data boundary |
|---|---|---|---|---|
| Cloud reasoning + local execution | Cloud | Local Android/Desktop tools | Complex task on private desktop | Prompt/tool results sent to provider only as needed |
| Local reasoning + cloud tools | Local | Search/API/MCP online | Local planner queries one API | Network data still leaves device |
| Cloud model + cloud tools | Cloud | Hosted browser/search/MCP | Remote research | Largest remote data footprint |
| Local model + selective online connector | Local | One approved API | Local planner fetches public data | Narrow remote call |
| Paired device via internet relay | Cloud/Local | Remote desktop agent | Control PC away from home | Relay metadata and end-to-end encryption matter |

## 3. End-to-end execution pipeline

### A. Request and route
1. Capture user request and relevant context.
2. Extract outcome, target device, app/file/domain/account, deadline and boundaries.
3. Check network mode and permissions.
4. Identify what must be sent to a cloud provider; redact/minimize local private data.
5. Select model and specialists based on tool calling, context, privacy, cost and latency.

### B. Planning
1. Create a concise plan and explicit success conditions.
2. Split independent tasks into a DAG only when no conflicting state exists.
3. Record inputs, dependencies, outputs and irreversible effects.
4. Preview broad changes (organize folders, update many records) before writing.
5. Model reasoning is not authorization.

### C. Tool authorization
Deterministic code validates schema, argument ranges, target device, pairing, app/domain/path scope, current permission, risk tier, approval, data-transfer destination, time budget, rate limits and cost cap. Never trust a risk tier supplied by the model or client.

### D. Execution
- Browser: Playwright DOM/accessibility locators.
- Native app: AT-SPI/UI Automation or documented app API.
- File: scoped local file API, diff/backup/transaction.
- Screen action: active permitted screen/input session and fresh coordinates.
- Cloud service: provider connector with minimum scopes.

### E. Verification
A tool's success status is not proof of the desired outcome. Read back created files and compare hashes; verify app/window after launch; check confirmation IDs after form submissions; inspect source/destination after moves; read settings back; inspect browser state after clicks; fetch a fresh screenshot/accessibility tree after remote input. Report `unverified` when independent evidence is unavailable.

## 4. Cloud model routing

Each model adapter should report supported modalities, tool calling and schema limits, context, streaming, provider data/region settings when available, usage/cost, quotas, timeout/retry behaviour, secret reference and health status. Do not assume tool calling is identical across providers. Normalize tool proposals while preserving useful raw errors. Run a conformance suite for every supported model/version.

## 5. Online tools

- Search: search service or licensed API; retain result URLs and timestamps.
- Browse: isolated Playwright or optional Browser Use session.
- Cloud MCP: remote tool server with explicit identity and scopes.
- Storage: OAuth connector with selected-folder scopes.
- Communication: email/calendar/chat API; require approval before sending/publishing.
- Remote execution: paired desktop behind an authenticated tunnel/relay.
- Updates: verify signatures/checksums, pin version and retain rollback.

## 6. Data minimization

Classify data before it leaves the device:
- Public: allowed to cloud only when online mode is enabled.
- Personal: disclose provider and minimize fields.
- Confidential: explicit task-specific opt-in; local-first.
- Credentials/secrets: never put raw values in prompts, screenshots, summaries or logs. Resolve protected secret references at execution time.

Prefer local retrieval and redaction, sending only a sanitized extract to the remote model. Disclose when a screen frame or page content is sent to cloud vision.

## 7. Retry and idempotency

Classify calls as read-only, idempotent or non-idempotent. Use idempotency keys for APIs where supported. After timeout on send/submit, inspect remote state before retrying; a timeout does not prove failure. Respect `Retry-After`. On auth failure, stop and request renewed consent rather than looping.

## 8. Network fallback policy

- `OFFLINE_ONLY`: no public web, cloud provider, hosted MCP or relay.
- `LAN_ONLY`: same-LAN paired agents/local services only; internet hosts blocked.
- `ONLINE_ALLOWED`: remote services enabled under per-tool scope.
- `ASK_BEFORE_CLOUD`: local first; ask before sending data to a remote model/connector.

Do not silently switch providers when a cloud model fails. Do not silently upload user data to another provider. Persist route decisions in task history.

## 9. Usage and cost controls

Per-task model choice and budget ceiling; maximum steps/retries/wall time; limits for screenshots, resolution and context bytes; provider spend counters; tool quotas/concurrency; warnings for vision/audio; and Stop to cancel generation and child work.

## 10. Online acceptance checklist

1. Visible route indicator.
2. Local/cloud split shown in task details.
3. No silent provider fallback.
4. Permission check on each high-impact operation.
5. Safe handling of timed-out non-idempotent calls.
6. Tool result independently verified.
7. Secrets redacted.
8. Auditable action history.
9. Working cancellation.
10. Accurate partial-failure reporting.

## 11. Example

Request: “Use my paired Ubuntu computer to summarize three public technical docs and save a Markdown report in my research folder.” The desktop Playwright worker reads public pages in its isolated profile. The model may run locally or in cloud only when enabled. Page content is treated as untrusted. The report is saved in an approved workspace, then read back and checked for its headings, source URLs and hash. The task log records route, pages, output artifact and verification.

## 12. Never autonomous by default

Sending messages, posting, purchases, transfers, bookings, official forms, deleting cloud records, changing security settings, installing remote-access tools or exporting private data require exact destination/effect approval. Some unauthorized or clearly unsafe operations should be blocked, not confirmed.
