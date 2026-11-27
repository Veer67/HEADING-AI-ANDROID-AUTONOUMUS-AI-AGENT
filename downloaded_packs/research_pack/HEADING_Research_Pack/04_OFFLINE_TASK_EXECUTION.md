# 04 — Offline Conversation and Task Execution: Deep Architecture

## 1. Definition and honest boundaries

Offline means the needed model, planner, tool runtime, task state and data are local, and the task does not require a public network service. It does not mean every task works without internet. Today's news, live websites, cloud APIs, hosted MCP, remote relays and cloud accounts require connectivity. A local site or cached document may remain available.

HEADING should expose multiple offline capabilities instead of one vague “Offline AI” switch.

## 2. Five offline levels

| Level | Description | Internet needed? | Example |
|---|---|---:|---|
| L0 | Local chat | No | Explain supplied text |
| L1 | Local knowledge/RAG | No after indexing | Search selected PDFs |
| L2 | Local task execution | No for local resources | Create note in allowed folder |
| L3 | LAN cross-device | No public internet; local network needed | Android asks paired Ubuntu agent to run local task |
| L4 | Fully remote/cloud | Yes | Live search or PC control over relay |

Show which level a task needs and whether the current environment supports it.

## 3. Offline conversation runtime

Components: local model runner, tokenizer/model files, prompt/context builder, streaming handler, conversation DB, local memory, tool-call parser, capability router, cancellation and resource monitor. Do not bundle several large models in APK. Offer a model manager showing download/storage size, checksum, compatibility, context budget, performance tier and removal. Pin versions and evaluate tool calling after updates.

## 4. Offline task runtime

```text
Local request → local model/planner → structured tool proposal
→ JSON schema validation + capability lookup
→ local policy + risk check → approval if required
→ Android adapter / Desktop Agent / local MCP
→ independent postcondition check
→ SQLite checkpoint + audit + artifact
→ evidence-grounded reply
```

Bundle core tool schemas so the registry works without internet. Enable optional local MCP servers only after review and explicit opt-in. Do not treat arbitrary cached server metadata as trustworthy executable code.

## 5. Realistic local capabilities

### Android-local, with appropriate permissions
- HEADING-owned notes and user-selected documents through Storage Access Framework.
- Read imported text/PDF and search local SQLite FTS or vector index.
- Chat history and user-approved non-sensitive memory.
- Local reminders through OS scheduler within Android limits.
- Launch apps through supported intents where available.
- On-device speech only when model/engine is installed.
- Screen capture via active MediaProjection consent session, not hidden capture.
- Limited app interaction only through public APIs or properly disclosed/activated accessibility service.

### Desktop-local, with paired installed agent
- App/window discovery.
- Read/write within granted workspace.
- Native app accessibility snapshots/actions.
- Local browser automation using installed browser binaries.
- Constrained shell operations in approved working directory.
- Screen and input when OS/session permission is granted.
- Local MCP over stdio.
- Local RAG/indexing.
- Local schedules while agent/OS session is available.

## 6. Tool-call reliability

Test separately: JSON schema validity, correct tool selection, parameter accuracy, step order, dependency handling, error recovery, unsupported capability response, state grounding, prompt-injection resistance and bounded loops. Run tests on actual devices and models. Text quality alone does not establish tool reliability.

For a 6 GB Android phone, start with a small quantized model, short context and a narrow toolset. Use a paired desktop for demanding multi-step automation and large models. Do not expect the phone to run a desktop-sized agent model.

## 7. Model adapter

Common interface: `get_capabilities`, `generate_stream`, `generate_tool_calls`, `cancel`, `health_check`, `estimate_memory`, `get_model_identity`. Android adapter can evaluate LiteRT-LM; desktop adapter can use Ollama or llama.cpp. The UI receives common health/capability state and does not assume a particular runtime.

## 8. Local knowledge/RAG

1. User chooses documents/folders.
2. Parse text and metadata locally.
3. Chunk while preserving source, page/section and offsets.
4. Embed locally if supported; otherwise use full-text search.
5. Store vectors/metadata locally.
6. Query retrieval returns source-linked passages.
7. Answer with local citations and state when evidence is missing.
8. Permit user to remove a document and derived index records.

Do not index the entire filesystem by default. Exclude browser password databases, SSH/GPG keys, app secrets, credential stores and system folders. Selected workspaces are safer and easier to debug.

## 9. Keep three stores separate

- Conversation history: messages and attachments.
- User memory: concise, user-approved, editable facts/preferences.
- Task state: goal, plan, step checkpoints, approvals, artifacts and outcomes.

Memory must never bypass a fresh task's permission requirements. “Open my browser” is not approval to submit payment or export private data.

## 10. Queue, background execution and restart recovery

Persist tasks and step states (`planned`, `started`, `succeeded`, `failed`, `cancelled`, `unknown_after_crash`). Repeating a read is usually safe. Idempotent writes use operation IDs and content checks. Non-idempotent operations require reconciliation before retry. External send/submit must not be blindly replayed after timeout.

Android background execution is constrained by the OS. Use WorkManager for deferrable persistent work and a foreground service only for eligible, visible ongoing work. Never promise hidden unlimited background tasks. Desktop tasks can run only while OS, power policy and permissions permit.

## 11. Offline MCP

Local MCP over stdio can work offline if executable, dependencies and data are installed. Streamable HTTP on localhost/LAN can work without public internet. Hosted MCP requires internet. Revalidate server version/schema when connecting. Treat all servers as separate trust boundaries.

## 12. Failure modes

- Model missing: show install/download path; no silent cloud fallback.
- Model too large: explain memory limit and suggest smaller option.
- Tool missing: return exact dependency or permission issue.
- Desktop not paired: don't imply remote action happened.
- Device asleep: retain task only if queue policy explicitly allows.
- Disk full: stop safely and preserve recoverable task state.
- Tool hang: timeout and clean up owned child process; verify before retry.
- Offline task needs live web data: explain why internet is required.

## 13. Offline readiness checklist

A feature is offline-supported only when model, tool implementation, schemas, data, OS permission, required binaries and task state are all local. Disable WAN while retaining LAN to test offline and LAN modes separately. Inspect network logs to prove no unintended requests.

## 14. Rollout

1. Offline chat and local history.
2. Read-only local document search.
3. Safe workspace note creation.
4. Local planner + one/two reversible tools.
5. LAN-paired desktop status and read-only discovery.
6. Consent-based screen observation.
7. Semantic app controls.
8. Isolated Playwright browser.
9. Approved write/move/submit actions.
10. Durable multi-step task queue and MCP after security gates.
