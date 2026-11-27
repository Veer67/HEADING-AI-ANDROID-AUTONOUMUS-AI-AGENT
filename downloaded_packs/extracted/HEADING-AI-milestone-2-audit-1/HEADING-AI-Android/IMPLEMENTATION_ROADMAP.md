# HEADING AI Implementation Roadmap

**Baseline date:** 2026-11-08  
**Current phase:** Source-preserving architecture preparation  
**Original ZIP:** `HEADING-AI-Task-Automation-Memory-V3.zip` (kept untouched outside this working copy)

## Phase 0 — Audit and preserve

- [x] Extract HEADING and AURA source archives into separate audit directories.
- [x] Identify HEADING Android module, manifest, build configuration and major source packages.
- [x] Identify AURA's separate Android app, MCP server, Node MCP connector, website, models and benchmark components.
- [x] Record source provenance and licensing review requirements.
- [ ] Finish file-by-file call-path review of critical automation, screen capture, network and credential paths.
- [ ] Establish baseline Gradle build/test result in a compatible environment.

## Phase 1 — Stabilize HEADING foundations

1. Credential storage: replace plain API-key preference storage with a maintained secure-storage approach; plan migration and never log secrets.
2. Permissions: map every dangerous/special permission to a user-facing feature and runtime consent flow.
3. Automation safety: action allowlist, confirmation policy, cancellation, timeout, and verification result.
4. Screen capture: foreground service lifecycle, explicit start/stop, secure-window handling, and Android 14/15 checks.
5. Tests: parser tests, task state tests, permission policy tests, provider contract tests, and mocked action executor tests.

## Phase 2 — Core architecture

1. Provider-neutral LLM contracts and Gemini adapter migration.
2. Agent task state machine with bounded steps, cancellation and recovery.
3. Unified tool registry with permission metadata and action risk levels.
4. Structured event/action ledger for explainability and debugging.

## Phase 3 — AURA capability parity (independent implementation)

1. MCP client and optional local MCP server.
2. Browser tool primitives with safe navigation and confirmation for submissions.
3. Notifications/media/contact/file tools using Android-supported APIs and scoped permissions.
4. Perception pipeline: screenshot + accessibility tree + optional OCR/model adapter.
5. Memory retrieval and skill/learned-procedure layer with user controls.

## Phase 4 — TouchPad and Cursor

1. Native touchpad surface and pointer state model.
2. Cursor overlay permission flow and clear enable/disable affordance.
3. Movement, tap, long-press, scrolling, sensitivity and pointer size settings.
4. Separate user cursor controls from agent cursor visualization.
5. Validate overlay behaviour, accessibility conflicts, battery use and Android restrictions.

## Phase 5 — Offline and remote components

1. Evaluate local LLM runtime on Galaxy M14 5G (6 GB RAM); do not select by paper specs alone.
2. Evaluate Hindi/Hinglish offline STT/TTS and wake-word models.
3. Download models only from Settings; integrity/hash verification and storage management.
4. Secure LAN pairing for optional Ubuntu/PC bridge; no public listener by default.
5. Keep PC-side bridge and Android app as separate modules/packages where needed.

## Phase 6 — UI and release

- Preserve Home, Chat and Settings information architecture.
- Use Kotlin/Compose or XML; plain HTML/CSS/Vanilla JS only where justified.
- Do not add `.tsx`, `.jsx`, React, Next.js, Vue, Angular or React Native.
- Match the HEADING navy/neon-cyan visual identity and existing reference.
- Run unit tests, lint, Gradle build, install on target phone, permission tests, offline tests and regression tests before calling a feature complete.

## Release gates

A feature is not marked complete until: implementation exists, permissions are documented, failure/cancellation paths exist, tests pass, target-device validation is recorded, and limitations are visible to the user.
