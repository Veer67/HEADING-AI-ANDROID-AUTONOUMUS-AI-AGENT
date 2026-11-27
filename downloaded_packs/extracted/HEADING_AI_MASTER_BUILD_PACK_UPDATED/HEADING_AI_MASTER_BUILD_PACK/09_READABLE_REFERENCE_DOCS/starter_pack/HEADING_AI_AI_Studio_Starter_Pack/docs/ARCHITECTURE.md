# Target Architecture (map onto existing source; do not impose blindly)

```mermaid
flowchart TD
  UI[Compose UI] --> VM[ViewModels / UI State]
  VM --> CORE[Agent Core]
  CORE --> POLICY[Permission & Risk Policy]
  CORE --> ROUTER[Model Router]
  CORE --> TOOLS[Tool Registry]
  CORE --> MEMORY[Shared Memory Service]
  ROUTER --> LOCAL[Local Model Runtime]
  ROUTER --> CLOUD[Cloud Provider Adapters]
  TOOLS --> ANDROID[Android Capability Adapters]
  TOOLS --> DESKTOP[Paired Desktop Companion]
  ANDROID --> VISION[MediaProjection / OCR / Vision]
  DESKTOP --> MCP[Authenticated MCP Tool Server]
  MEMORY --> DB[Room / SQLite]
  MEMORY --> SYNC[Optional Encrypted Sync]
  CORE --> AUDIT[Task & Security Audit Log]
```

## Suggested modules (adapt to current code)
- `app`: application entry point, navigation, dependency injection.
- `core/model`: model request/response and capability contracts.
- `core/agent`: task lifecycle, planner, executor, verifier.
- `core/policy`: permissions, risk classification, approval.
- `core/memory`: Room entities, DAOs, repositories, retrieval.
- `core/network`: connectivity, health, latency and routing signals.
- `data/providers`: cloud and local provider adapters.
- `data/tools`: Android and desktop tools.
- `feature/home`, `chat`, `agent`, `devices`, `vision`, `models`, `memory`, `voice`, `security`, `settings`.
- `desktop-companion`: separate Ubuntu/Windows process/repository where appropriate.

## Data flow
1. UI submits a user request.
2. Agent Core resolves context and memory.
3. Policy engine classifies risk and required permissions.
4. Router selects a capable model according to mode and policy.
5. Planner creates a bounded plan.
6. Each tool call is checked against allowlist and permissions.
7. Sensitive action pauses for approval.
8. Executor runs the approved action.
9. Verifier checks observable outcome.
10. Memory and audit log update with minimal necessary data.

## Shared memory design
- Room/SQLite is the local source of truth.
- DataStore holds preferences, not large conversation records or secrets.
- Memory categories: conversation, task, project, preferences.
- Versioned events and conflict-aware sync if multi-device sync is introduced.
- Offline changes remain local and queue for later sync.
- Cloud providers receive only relevant memory snippets, only when cloud use is allowed.
- API keys, passwords, auth tokens and private keys are never stored in AI-readable memory.
- Provide inspect, edit, export and delete controls.

## Provider contracts
Each adapter reports:
- Provider/model identifier.
- Supported input/output modalities.
- Context limit if known.
- Tool/function calling support.
- Streaming support.
- Languages/voice support where applicable.
- Local/cloud classification.
- Network requirement.
- Pricing/usage metadata where available.
- Known restrictions and errors.

Never assume all providers have the same feature set.
