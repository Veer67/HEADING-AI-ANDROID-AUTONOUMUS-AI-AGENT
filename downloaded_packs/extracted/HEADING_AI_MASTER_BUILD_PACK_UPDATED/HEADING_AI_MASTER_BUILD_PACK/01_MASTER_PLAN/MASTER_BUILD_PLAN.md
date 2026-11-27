# HEADING AI / JARVIS — Master Build Plan

Version: 1.0 | Date: 11 November 2026

## 1. Product vision
Build an original Android personal AI assistant that works online and offline, understands context across sessions, can use approved tools, can inspect user-authorized screen content, supports voice and multimodal inputs, monitors supported device/network signals, and executes multi-step tasks with verifiable evidence.

This is not merely a Gemini chat wrapper. It is a local-first, model-agnostic assistant with clear capability boundaries.

## 2. Core principles
- Local-first memory: online and offline models read/write one shared local memory system.
- Cloud optionality: Gemini and other providers are interchangeable behind provider interfaces.
- Honest capability reporting: distinguish supported, unsupported, unavailable, estimated and measured.
- Consent-first automation: user controls permissions, sessions, capture and consequential actions.
- Incremental engineering: audit, approve, implement, build, test, report.
- Performance-aware: target mid-range ARM64 phones; model selection and sensor capability must be runtime-tested.
- Separate identities: HEADING AI and JARVIS share engine but keep separate app identity assets/IDs.

## 3. Primary UI structure
Primary bottom navigation: Home, Chat, Settings.

Home is the command center and links to secondary modules: Agent Tasks, Device Intelligence, Memory Center, Model Center, Voice Studio, Vision Center, MCP Hub, Security Center, Activity History and File Center. Do not add Remote Desktop. Agent/Device/Memory can be dedicated pages, but are not required to become primary bottom-nav destinations.

## 4. Full feature scope
### AI brain and providers
- Gemini online integration (preserve existing working integration after audit).
- Pluggable provider interfaces for OpenAI, Claude, DeepSeek, Qwen, Mistral and OpenRouter where APIs, terms and user credentials permit.
- Provider/model selection, capability metadata, health state, fallback policy, latency/error reporting and usage visibility.
- Capability-aware routing: a model must not be selected for a feature it does not support.
- Secure credential storage; no keys in source, logs or exported memory.

### Offline intelligence
- Local model catalogue with model name, source, license, quantization, file size, context length, supported languages, runtime compatibility, memory estimate and verified checksum.
- User-controlled download, pause/resume, verify, install, update, delete and storage management.
- Local inference provider abstraction; evaluate current Android-compatible runtimes (for example LiteRT-LM, MediaPipe LLM Inference or llama.cpp) against official current documentation before choosing. Do not assume all are compatible or optimal.
- Runtime model suitability checks using RAM, storage, ABI, Android version and thermal/power constraints.
- Offline text chat, local conversation retrieval, local memory search, supported file/image processing only where model/runtime supports it, offline task planning and local tools.
- Offline fallback for STT/TTS only where an installed on-device engine/model and language are available.
- Offline status must be explicit; no fake cloud connectivity or remote web search while offline.
- Do not bundle huge models in the APK by default; downloadable models are managed separately.

### Unified memory
- Online responses and extracted memory events are committed to local Room storage before being considered available to offline AI.
- Offline AI reads the same local records and retrieval index.
- Offline-created memory events are queued locally and synced to cloud services only when online and permitted.
- Store conversation turns, summaries, user preferences, project context, task state, task history and explicit user-approved facts with provenance and timestamps.
- Full transcript retention is configurable. Default cloud-to-local behavior should persist the conversation locally subject to the user's history/privacy setting; memory extraction must not silently retain secrets.
- Memory Center supports search, inspect, edit, export and delete, plus per-category retention controls.

### Autonomous agent and automation
- Plan → observe → act → inspect → verify loop.
- Durable task journal independent of chat turn lifecycle.
- Save plan before action; one action at a time; inspect after each action; mark complete only after visible or API-backed verification.
- Pause/resume/cancel/retry, task budgets, action logs, blockers and user approvals.
- Android accessibility automation only when explicitly enabled and only for exposed/accessible UI controls. No guarantee for every app.
- Browser interaction through supported, consented surfaces. MCP tools are allowlisted and revocable.
- Never run arbitrary shell commands. Termux is not needed for offline inference and is out of the required architecture.
- No Remote Desktop/VNC/RFB feature.

### Voice and audio
- Provider interfaces for STT, TTS and speech-to-speech where available.
- Online streaming where supported; on-device Android APIs or downloaded offline engines as fallback.
- Language/voice/capability metadata, provider choice, latency/error handling, usage visibility and graceful fallback.
- Listening/thinking/speaking/paused/stopped states. Orb reacts to actual audio level only when measured.
- Microphone permission and recording status visible; stop control always available.

### Vision and screen understanding
- Image and supported document understanding.
- User-selected image/file input.
- Screen awareness only via Android-supported MediaProjection consent and visible foreground notification/state.
- Local processing preferred. Separate explicit consent before uploading screen frames to cloud models.
- OCR/frame sampling only as needed; avoid continuous high-frequency capture by default.

### Device Intelligence
USB:
- Detect USB attach/detach using supported Android USB Host APIs and system broadcasts.
- Show device class/vendor/product metadata when exposed; request permission before accessing a device.
- Distinguish detection from actual functional support. USB storage, keyboard, mouse, audio or serial access depends on device class, hardware, Android support and permission.

Thermal/hardware:
- Battery temperature from supported battery status data where available.
- Battery level, charging state and health/status where exposed.
- Android thermal status via supported PowerManager APIs.
- CPU/GPU temperature only if a supported, accessible public API or vendor interface genuinely exposes it. Otherwise display “Unavailable on this device”; never fabricate.
- RAM/storage, ABI, Android version, core count and other public system information with clear measurement source.

Network:
- Live traffic rate from supported TrafficStats/network counters (clearly label as device traffic, not a speed test).
- On-demand active speed test measuring download, upload, latency and optionally jitter/packet loss against a documented test endpoint/service.
- Show test server, timestamp, network type and data consumed. Require user action before large tests; no silent background speed tests.
- Ping/jitter/packet loss only when the selected endpoint and protocol actually support reliable measurement.
- Distinguish link signal/connection state from real throughput.

### Other modules
- Memory Center, Model Center, Voice Studio, Vision Center, MCP Hub, Security Center, Activity History, File Center, Automation Library and Settings.
- Battery/storage/network usage and optional diagnostics.
- Notifications and permission education cards explaining what a permission does and does not allow.

## 5. UI direction from supplied images
- Dark navy/near-black base, electric blue and cyan accents, restrained violet highlights.
- Central glowing orb with concentric HUD rings; orb is a reusable state-driven Compose component, not a static background image.
- Thin luminous outlines, subtle glass panels, clear typography and generous spacing.
- Home: brand/status, orb, greeting, Chat/Voice/Tools/Tasks shortcuts, input, bottom nav.
- Chat: readable bubbles, model/online status, attachments, voice and composer.
- Settings: model/provider, voice, permissions/privacy, memory, devices, about/developer sections.
- Device Intelligence: USB, thermal, battery, network speed and hardware cards.
- Memory Center: search, category filters, record provenance, edit/delete/export.
- Avoid tiny unreadable text, excessive glow/blur, dense panels and decorative-only controls. Reference images contain AI-generated garbled microtext; use visual layout/style only, never copy unreadable text.

## 6. M0–M13 staged roadmap
M0 — Intake and source inventory: validate archive, tree, source origin, licenses, secrets and build baseline.
M1 — Existing feature audit: map Gemini Live, audio, orb, navigation, task memory, permissions, persistence and tests.
M2 — Gap/risk report: mark implemented/partial/placeholder/broken/unverified/proposed; no code edits.
M3 — Target architecture: map each module to current files and propose minimal migrations.
M4 — Security foundation: permission UX, credential storage, redaction, audit logs, safe tool policy.
M5 — Unified memory: Room schema, repositories, local retrieval, memory center, online-to-local commit and offline-to-online sync.
M6 — Provider and model router: preserve Gemini, add interfaces and capability metadata; do not add all providers in one risky change.
M7 — Offline model proof-of-concept: benchmark one small quantized model on target device; verify install/download, inference, memory and thermal behavior.
M8 — Voice and vision: provider abstraction, offline fallback, MediaProjection consent and visible controls.
M9 — Device Intelligence: USB, battery/thermal, hardware and network measurement with sensor availability checks.
M10 — Agent/task engine: durable task journal, approvals, action budgets, inspect/verify loop and safe tool integration.
M11 — UI integration: Compose Home/Chat/Settings plus secondary modules, image comparison and accessibility.
M12 — Reliability/performance: offline tests, low-memory behavior, battery/thermal tests, migration tests, privacy and security tests.
M13 — Release readiness: signed build process controlled by owner, release notes, notices, privacy documentation and verified APK/device checklist.

## 7. Definition of done
A feature is complete only when its implementation exists, compiles, passes relevant tests, behaves on a real supported device or a clearly defined test environment, reports limitations, and has no unresolved critical security issue. A visual mockup or placeholder is not a completed feature.
