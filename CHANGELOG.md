# CHANGELOG — HEADING AI

All major implementation phases, architectural decisions, security fixes, and verification runs are recorded chronologically here.

---

## [Phase 1] Existing Codebase Audit & Option 2 Alignment (2026-11-13)
### Audited & Recorded
- Confirmed primary UI migration plan (**Option 2**: HTML5 + CSS3 + Vanilla JavaScript via `androidx.webkit.WebViewAssetLoader` replacing Jetpack Compose for primary UI).
- Audited `MainActivity`, `OrbHelper`, `ChatActivity`, `SettingsActivity`, `RemoteDesktopActivity`, `AppPreferences`, `ProviderRouter`, `GeminiProvider`, `GeminiLiveModels`, `OfflineAiManager`, `TaskExecutionStore`, `SafetyPolicyEngine`, `McpHubManager`, `heading_agent.py`, and existing HTML assets (`hud/index.html`, `chat/chat.html`, `settings/settings.html`).
- Identified key issues to fix in Phases 2–8:
  1. `AppPreferences.useComposeUi` defaulted to `true` — switching default to `false` so HTML/CSS/JS is primary UI.
  2. Legacy `file:///android_asset/` loading with `allowFileAccessFromFileURLs = true` & `allowUniversalAccessFromFileURLs = true` across `OrbHelper`, `ChatActivity`, `SettingsActivity`, `RemoteDesktopActivity`.
  3. Silent fallback to `gemini-2.0-flash-exp` inside `ProviderRouter.sendMessage()` / `streamMessage()` without user consent.
  4. Missing 4-state `NetworkMode` (`OFFLINE_ONLY`, `LAN_ONLY`, `ONLINE_ALLOWED`, `ASK_BEFORE_CLOUD`).
  5. Model naming/capability split between `GeminiLiveModels` (`gemini-3.1-flash-live-preview`, `gemini-3.8-live`) and `GeminiProvider` (`gemini-2.0-flash-exp`, `gemini-2.5-flash`).
  6. Missing unified HTML Hub screens for Offline AI, Tasks & Verification, Device Intelligence, MCP/Paired Desktops, and Diagnostics, plus inline chat mic/attachment integration.
  7. Legacy `assets/heading_agent.py` bound `0.0.0.0` with a hardcoded static token and returned a synthetic SVG VNC frame; requires independent cross-platform Ubuntu + Windows agent architecture with PIN pairing, loopback default, AT-SPI/UIA, and Playwright approval gates.

## [Phase 2] HTML5 / CSS3 / Vanilla JS Primary UI Migration (2026-11-13)
### Changed & Added
- Switched `AppPreferences.useComposeUi` default to `false` so HEADING launches directly into the HTML5 + CSS3 + Vanilla JS interface (`MainActivity`, `OrbHelper`, `ChatActivity`, `SettingsActivity`, `HeadingHubActivity`) while preserving the dark-navy `#040B1A` + neon-cyan `#00E5FF` HUD identity and 3-tab bottom dock.
- Removed external Google Fonts CDN stylesheet links from HTML screens so the UI renders reliably offline with zero unrequested external network calls.
- **`app/src/main/assets/settings/settings.html`**:
  - Added 4-state `NetworkMode` selector (`OFFLINE_ONLY`, `LAN_ONLY`, `ONLINE_ALLOWED`, `ASK_BEFORE_CLOUD`), Explicit Cloud Fallback Consent toggle, 7-provider switcher pill bar (`gemini`, `openai`, `claude`, `deepseek`, `qwen`, `mistral`, `openrouter`), model capability badges, API key visibility eye toggle, clipboard paste button, and live `TEST CONNECTION` workflow (`testProviderConnection` / `onProviderTested`).
  - Unified Gemini Live model picker around supported Live API models (`models/gemini-3.1-flash-live-preview`, `models/gemini-2.5-flash-native-audio-preview-12-2025`, `models/gemini-2.0-flash-live-001`), removing non-existent `gemini-3.8-live`.
  - Added Control Hub shortcut tiles (`openHub`), `EXPORT JSON` redacted memory export, honest "Enables / Does NOT enable" permission disclosures, Owner card (`Veer Prajapati`), and separate clickable developer Instagram links (`@gojo_satoru_18__`, `@build.with.veer`).
- **`app/src/main/assets/hub/hub.html`** & **`HeadingHubActivity.kt`**:
  - Built 6-tab HTML5 Control Hub (`Offline & Files`, `Tasks`, `Memory`, `Device Intel`, `MCP & Desktops`, `Diagnostics`) + live 4-way Network Mode strip bridged via `HeadingHubBridge`.
- **`app/src/main/assets/chat/chat.html`** & **`ChatActivity.kt`**:
  - Wired inline microphone trigger and attachment/provider controls cleanly through `HeadingChatBridge`.

## [Phase 3] WebViewAssetLoader & Bridge Hardening (2026-11-13)
### Security & Navigation Fixes
- Created **`app/src/main/java/heading/ai/ztra/ui/webview/HeadingWebViewHelper.kt`**:
  - Configured `androidx.webkit.WebViewAssetLoader` serving local assets exclusively over `https://appassets.androidplatform.net/assets/...`.
  - Disabled `allowFileAccess`, `allowContentAccess`, `allowFileAccessFromFileURLs`, and `allowUniversalAccessFromFileURLs` across `OrbHelper`, `ChatActivity`, `SettingsActivity`, `HeadingHubActivity`, and `RemoteDesktopActivity`.
  - Enforced trusted-origin navigation (`isTrustedAssetUri`) and safe external HTTPS browser dispatch (`isAllowedExternalUri` via `openExternalUrl`).
  - Preserved Android `OnBackPressedCallback` WebView history/exit handling, `enableEdgeToEdge()`, and IME/system bar `WindowInsets`.

## [Phase 4] 4-State Network Modes & Non-Silent Provider Routing (2026-11-13)
### Changed & Added
- Created **`app/src/main/java/heading/ai/ztra/data/preferences/NetworkMode.kt`** (`OFFLINE_ONLY`, `LAN_ONLY`, `ONLINE_ALLOWED`, `ASK_BEFORE_CLOUD`).
- Updated **`ProviderRouter.kt`**, **`GeminiProvider.kt`**, **`GeminiLiveModels.kt`**, **`AiProvider.kt`**, and **`ChatActivity.kt`**:
  - Eliminated silent fallback to Gemini in `ProviderRouter.sendMessage()` / `streamMessage()` when another provider fails.
  - Added typed `CloudBlockedByNetworkModeException` and `CloudConsentRequiredException`, plus opt-in `allowExplicitFallback` and `testConnection()` health reporting.

## [Phase 5] Genuine Offline Conversation & Task Execution (2026-11-13)
### Changed & Added
- Created **`app/src/main/java/heading/ai/ztra/offline/OfflineConversationEngine.kt`** and **`SafWorkspaceManager.kt`**; updated **`MemoryManager.kt`**, **`OfflineAiManager.kt`**, and **`TaskExecutionStore.kt`**:
  - Implemented offline deterministic conversation routing with command-prefix precedence (`remember `, `plan task:`, `create task:`, `note to file:`), Room memory search (`MemoryManager.searchMemories()`), measured battery/RAM/storage telemetry, local arithmetic, and honest LiteRT-LM status reporting (zero fake LLM output, zero cloud leak).
  - Implemented zero-storage-permission SAF `OpenDocumentTree` folder workspaces with read-back SHA-256 verification for writes.
  - Added `TaskExecutionStore.reconcileInterruptedTask()` crash/disconnect reconciliation and durable task execution history.

## [Phase 6] MCP & Safety Policy Hardening (2026-11-13)
### Changed & Added
- Updated **`SafetyPolicyEngine.kt`** & **`McpHubManager.kt`**:
  - Added `T0–T3` risk tiers, schema pinning hash verification (`verifySchemaPin`), required tool argument validation (`validateToolArguments`), and `<untrusted_tool_output trust="data_only">` prompt-injection boundary wrapping (`wrapUntrustedToolOutput`).

## [Phases 7–8] Independent Ubuntu & Windows Desktop Agent (2026-11-13)
### Changed & Added
- Created standalone Python 3 desktop package under **`/desktop_agent/`** (`heading_desktop_agent.py` v2.5.0, `README.md`, `__init__.py`, `tests/test_desktop_agent.py`), superseding legacy `app/src/main/assets/heading_agent.py`:
  - Loopback `127.0.0.1` default bind (explicit `--lan` required for LAN exposure).
  - Single-use 6-digit PIN pairing -> SHA-256 hashed Bearer tokens & immediate client revocation.
  - `os.path.realpath` workspace jail + SHA-256 read-back write verification.
  - Cross-platform capability probe & app discovery (Ubuntu `.desktop` + Windows Start Menu `.lnk`/`.url`), fail-closed headless `/api/screen/observe` (HTTP 503 instead of fake SVG), T2 confirmation gates on UI input (`/api/ui/input`) & Playwright browser form submission (`/api/browser/submit`), authenticated `/api/mcp` JSON-RPC 2.0, and loopback `/api/ollama/chat` proxy.
- Created **`app/src/main/java/heading/ai/ztra/mcp/DesktopCompanionClient.kt`** and wired pairing, capability, app discovery, and revocation flows into **`HeadingHubActivity.kt`** (`HeadingHubBridge`).

## [Phase 9] Full Verification & Regression Gate (2026-11-13)
### Verified Outcomes
- **`python3 -m unittest discover -s desktop_agent/tests -v`**: **4 / 4 PASSED** (`2.050s`).
- **`gradle :app:testDebugUnitTest :app:assembleDebug --console=plain`**: **BUILD SUCCESSFUL (`22s`) — 15 / 15 Android unit & Robolectric tests PASSED** (0 skipped, 0 failures, 0 errors across `HeadingComposeUiTest`, `MemoryAndOfflineTest`, `SafetyAndMcpTest`, `SecurityAndProvidersTest`, `WebViewSecurityAndBridgeTest`); debug APK built at `app/build/outputs/apk/debug/app-debug.apk` (`119M`).
- **`compile_applet`**: **PASSED** (`Build succeeded - the applet is compiled`).

## [Phase 10] Expanded Agent Tools, Skills Engine, Voice Library, LiteRT-LM Runtime, Standalone Desktop MCP & Compose Parity (2026-11-14)
### Backup Checkpoint
- Created compressed baseline backup archive at `.heading_backups/heading_pre_expansion_baseline.tar.gz`.

### Added & Upgraded
- **Dynamic Tool Registry & Controlled Automation (`HeadingToolRegistry`, `ControlledAutoClicker`, `PointerOverlayController`, `HeadingBrowserController`, `HeadingAccessibilityService`):**
  - Unified `40` agent tools (`13` `READ`, `27` `WRITE`/`AGENT`) with per-tool availability checks, parameter inspection, execution logging (`tool_execution_logs`), bounded rapid-clicker (`>=100ms`, `<=100` repeats, `<=60s`, immediate emergency stop & live badge), visual pointer & hardware mouse tracking, and 12 DOM-first HTTP(S)-only browser automation tools with automatic user handoff on password/OTP/captcha fields.
- **Markdown Skills Engine (`SkillModels`, `SkillParser`, `SkillManager`, `SkillEntity`, `SkillVersionEntity`):**
  - Implemented `SKILL.md` parser, sandbox validator (rejecting undeclared tools or shell escapes), built-in & custom skill CRUD, duplicate, toggle, natural-language preview-first draft builder, version history + restore, and sandboxed verified step execution.
- **Unified Voice Library & BYOK ElevenLabs Cloning (`VoiceLibraryManager`, `ElevenLabsVoiceClient`, `VoiceProfileEntity`):**
  - Unified `GEMINI_LIVE`, `ANDROID_OFFLINE`, and consented BYOK `ELEVENLABS` profiles with `>= 10s` sample & explicit consent validation, Starter+ plan disclosure, and transparent `OFFLINE_ONLY` fallback to Android Offline TTS.
- **LiteRT-LM On-Device Runtime & Scoped SAF (`LiteRtLmRuntimeController`, `OfflineAiManager`, `SafWorkspaceManager`):**
  - Integrated Google AI Edge `litertlm-android:0.18.0`, HTTP Range downloads + SHA-256 verification, and full scoped SAF document operations (list, search, read, create/edit with overwrite confirmation, rename, delete).
- **Room v2 & Memory Sync Queue (`MemoryDatabase`, `MemoryRepository`, `ExpandedEntities`):**
  - Added non-destructive `MIGRATION_1_2`, conflict-preserving remote merge (`conflictKeptLocalCount`), version bumps, batch delete, and sync queue flushing.
- **HTML5/CSS3/JS Control Hub & HUD + Adaptive Jetpack Compose Parity:**
  - Upgraded `hud/index.html`, `chat/chat.html`, `settings/settings.html`, `hub/hub.html`, and removed leftover external Google Fonts `<link>` tags from `remote/remote.html` (`ZERO_CDNS_VERIFIED`).
  - Added `ToolsSkillsScreens.kt` (`ToolsScreen`), `SkillsManagerComposeScreen.kt` (`SkillsManagerScreen`), `VoiceLibraryComposeScreen.kt`, and `HeadingNavigationRail` (`BoxWithConstraints` wide-screen `>=840.dp` switch) in `HeadingAiApp.kt`.
- **Standalone Node.js/TypeScript MCP Companion (`@heading-ai/desktop-mcp` under `desktop-mcp/`):**
  - Implemented `stdio` and PIN-authenticated HTTP transports alongside `desktop_agent/`.

### Verified Outcomes
- **`gradle :app:testDebugUnitTest :app:assembleDebug --console=plain`**: **BUILD SUCCESSFUL (`24s`) — 23 / 23 Android unit & Robolectric tests PASSED** (7 suites, 0 failed, 0 skipped); APK built at `app/build/outputs/apk/debug/app-debug.apk` (`167M`).
- **`npm --prefix desktop-mcp run typecheck && npm --prefix desktop-mcp test`**: **4 / 4 PASSED**.
- **`python3 -m unittest discover -s desktop_agent/tests -v`**: **4 / 4 PASSED** (`2.074s`).
- **`compile_applet`**: **PASSED**.

