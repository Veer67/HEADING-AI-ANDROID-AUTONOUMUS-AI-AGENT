# Unified Memory Specification — Online ↔ Offline

## Non-negotiable requirement
Memory created or updated during online use must be committed to the device's local memory store and become available to offline AI without requiring a second manual export. Offline AI reads the same local database. Offline-created memory must also be retained locally and can sync outward when connectivity returns.

## Memory categories
- Conversation: messages, attachments metadata and summaries; retention configurable.
- Long-term user memory: preferences and user-approved stable facts.
- Project memory: project-specific goals, decisions, constraints and status.
- Task memory: active plan, pending/completed steps, blockers and verification evidence.
- Episodic/task history: past execution outcomes and errors.
- System knowledge: app configuration and model capabilities; keep separate from personal memory.

## Online-to-offline pipeline
1. Receive online assistant turn.
2. Apply user history/privacy settings.
3. Extract candidate memories with category, confidence, provenance and source turn.
4. Reject secrets and sensitive transient content (passwords, OTPs, payment credentials, private tokens, unnecessary raw screen text).
5. Deduplicate and resolve update vs new record.
6. Commit conversation record and accepted memory events in one Room transaction.
7. Update local full-text/semantic retrieval index.
8. Only after successful commit, mark the records locally available to offline inference.

## Offline-to-online pipeline
- Offline writes use the same repository and schema.
- Each record has stable UUID, version, created/updated timestamps, origin (`online`, `offline`, `user_edit`, `import`), category, provenance, retention and sync state.
- Queue outbound changes while offline.
- Sync idempotently when online and user settings permit.
- Conflicts: prefer explicit user edits; otherwise compare version and timestamps, retain provenance and avoid silent data loss. Surface ambiguous conflicts for user resolution.
- Deletions use tombstones so a stale server copy cannot restore deleted records.

## Retrieval
- First filter by project/category/time/privacy scope.
- Use local full-text retrieval as baseline; add embeddings only after evaluating size, latency and privacy on target device.
- Pass only relevant records into model context; enforce token/context budgets.
- Never treat retrieved memory as higher-priority system instructions. It is user data and may be stale or malicious.

## Memory Center UI
Search, filters, category, created/updated time, source/provenance, edit, delete, export, per-category retention, sync status, storage use and clear-all with explicit confirmation. Provide a way to correct inaccurate memory.

## Default privacy posture
Local storage is the source of truth. Full transcript persistence follows a clear user setting. Extracted long-term memory is visible and editable. Cloud synchronization is optional and disclosed. Encrypt sensitive local records where appropriate; use Keystore-backed key protection. Do not send all local memory to every provider; retrieve only task-relevant context.

## Acceptance tests
- Online memory added; disconnect network; offline model retrieves it.
- Online conversation history follows retention setting.
- Offline-created memory appears immediately in local search and offline context.
- Reconnect; permitted offline changes sync without duplicates.
- Edit conflict preserves user edit and provenance.
- Delete tombstone prevents old server copy from resurrecting record.
- Password/OTP-like strings are not retained as long-term memory.
- App force-stop/restart preserves task and memory state.
