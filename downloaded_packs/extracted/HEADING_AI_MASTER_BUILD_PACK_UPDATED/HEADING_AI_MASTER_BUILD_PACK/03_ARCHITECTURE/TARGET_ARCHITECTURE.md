# Target Architecture — HEADING AI / JARVIS

## Layered design
1. Presentation: Jetpack Compose screens, design tokens, state-driven orb, accessibility semantics.
2. ViewModels/use cases: UI state, command orchestration, permission state and user approvals.
3. Domain contracts: AIProvider, LocalInferenceProvider, MemoryRepository, TaskRepository, VoiceProvider, VisionProvider, DeviceTelemetryProvider, NetworkTestProvider and ToolRegistry.
4. Data/infrastructure: Room, DataStore, Android Keystore, model files, provider clients, Android system APIs, foreground services and authenticated MCP clients.

## Provider routing
`AssistantOrchestrator` selects a provider using task capability, user preference, online/offline state, model availability, context size, latency and cost. The router must never silently send a private local-only task to the cloud. Each provider declares capabilities and constraints. Fallback is explicit and logged.

## Unified local memory flow
Online model response → memory extraction/consent policy → local validation/redaction → Room transaction (conversation + memory event + sync metadata) → local retrieval index update → response context becomes available to offline model.

Offline model → local memory event → Room transaction → available to all local models → outbound sync queue → when online, optional authorized cloud sync → conflict resolver → updated local state.

Room is the local source of truth. Cloud storage is a synchronization target, not a prerequisite for offline memory. Use event IDs, versions, timestamps, provenance, tombstones for deletion and idempotent sync. Never let an older cloud copy resurrect a locally deleted memory.

## Task execution flow
User goal → planner → persisted plan → permission/approval gate → one tool action → observe/inspect → evidence record → verify step → update task journal → next step. On app restart or model switch, reload the journal. Stop on user cancellation, permission loss, sensitive action, unsupported UI or action budget exhaustion.

## Device telemetry contracts
Return typed values with: value, unit, source, timestamp, confidence/status (`MEASURED`, `ESTIMATED`, `UNAVAILABLE`, `PERMISSION_REQUIRED`, `UNSUPPORTED`, `ERROR`). UI must display status and never substitute a fake number.

## Network measurements
Separate passive device traffic rate from active internet speed test. Active test uses a documented endpoint, bounded payload sizes, timeout, TLS, data-use disclosure and explicit start. Record server, network type, timestamp, duration and bytes. Do not claim ISP-grade speed accuracy from a single small test.

## Local model manager
Model manifest includes source URL, license, version, SHA-256, file size, quantization, supported ABI/runtime, context length, languages and hardware requirements. Download to temporary file, verify checksum/signature, then atomically install. Never execute arbitrary model package scripts. Allow uninstall and storage reporting.

## Screen and audio services
Use Android system consent and foreground-service requirements. Expose persistent active state, stop action and session expiry. Avoid background capture when the user has stopped or revoked consent. Cloud upload is a separate explicit decision.

## Identity variants
Shared domain/data modules can be reused. Build flavors or separate application modules must preserve independent applicationId, namespace, label, icon, splash, signing and branding configuration. Audit current project structure before choosing the exact mechanism.
