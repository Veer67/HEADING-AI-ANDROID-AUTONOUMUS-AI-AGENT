# HEADING AI — Existing Build Audit & Restore Procedure (Phase 0)

- **Project:** HEADING AI (`namespace = heading.ai.ztra`, `applicationId = ai.heading.assistant`)
- **Gradle Version:** `1.9.2` (`versionCode = 192`) • **Settings Identity Card:** `1.9.15` (Owner & Developer: Veer Prajapati)
- **SDK Targets:** `compileSdk = 35`, `targetSdk = 34`, `minSdk = 26`
- **Primary UI Runtime:** HTML5 + CSS3 + Vanilla JavaScript served over `androidx.webkit.WebViewAssetLoader` (`AppPreferences.useComposeUi = false`), with full opt-in Jetpack Compose parity under `ui/compose/`.

---

## 1. Existing Architecture
- **Android Entry & UI:** `MainActivity`, `ChatActivity`, `SettingsActivity`, `HeadingHubActivity` render local WebView assets (`assets/hud/index.html`, `chat/chat.html`, `settings/settings.html`, `hub/hub.html`) via `HeadingWebViewHelper` (`https://appassets.androidplatform.net/assets/...`), disabling legacy `file://` URL access. Opt-in Compose UI (`HeadingAiApp` and 12 modular files under `ui/compose/`) preserves parallel views.
- **Voice & Background Service:** `HeadingConversationService` orchestrates foreground microphone (`AudioRecord`), `AudioTrack`, `GeminiLiveWebSocket`, `HeadsetAudioRouter`, and **Vosk** (`vosk-android:0.3.75`) offline wake-word & X-Vector speaker verification (`OwnerVoiceManager`).
- **AI & Offline Core:** `ProviderRouter` exposes 7 modular providers (`gemini`, `openai`, `claude`, `deepseek`, `qwen`, `mistral`, `openrouter`) gated by 4-state `NetworkMode`. `OfflineAiManager` & `OfflineConversationEngine` handle bundled Vosk verification, deterministic offline tools, and `SafWorkspaceManager` (`OpenDocumentTree` + SHA-256 verification).
- **Persistence & Safety:** Room SQLite (`MemoryDatabase` v1 `memories`), `SecretStorage` (`EncryptedSharedPreferences` MasterKey AES-256 GCM), `TaskExecutionStore` (crash reconciliation + history), `SafetyPolicyEngine` (`T0–T3` risk tiers, UPI/banking/OTP hard blocks, schema pinning), and `McpHubManager` (disabled by default, 6-digit PIN pairing).
- **Desktop Companion:** Standalone Python 3 package `desktop_agent/heading_desktop_agent.py` v2.5.0 with `DesktopCompanionClient` LAN pairing.

## 2. Working Features (Verified)
- `WebViewAssetLoader` asset routing & file-access lockdown across all WebView activities (`WebViewSecurityAndBridgeTest`: 4/4 passed).
- `SecretStorage` AES-256 key masking & migration, `DiagnosticRedactor` PII/token stripping, `NetworkMode` enforcement, zero silent Gemini fallback, and `DesktopCompanionClient` URL policy (`SecurityAndProvidersTest`: 4/4 passed).
- Room SQLite memory persistence & sensitive credential blocking, redacted JSON export, `OfflineAiManager` suitability checks, `OfflineConversationEngine` prefix routing, and `TaskExecutionStore` crash reconciliation (`MemoryAndOfflineTest`: 3/3 passed).
- `SafetyPolicyEngine` hard blocks, schema pin checks, `<untrusted_tool_output>` boundaries, and `McpHubManager` PIN pairing & revocation (`SafetyAndMcpTest`: 3/3 passed).
- Python Desktop Agent loopback/PIN pairing, workspace traversal blocking, SHA-256 verified writes, browser T2 consent (`desktop_agent/tests`: 4/4 passed).
- Real-time `GeminiLiveWebSocket` audio, `ScreenCaptureManager` (`MediaProjection`), `HeadingAccessibilityService`, `PhoneControlManager`, `YouTubeController`, and `WhatsAppAssistant` compile cleanly (hardware execution requires physical device).

## 3. Partially Implemented Features
- **Local Neural LLM (`LiteRT-LM`):** `OfflineAiManager` handles catalog/RAM/ABI suitability & SHA-256 verification, but `com.google.ai.edge.litertlm:litertlm-android` runtime inference + resumable pause/resume/cancel download manager are not yet wired.
- **Browser Automation:** `BuiltInChromeEngine` & `HeadingAccessibilityService` handle basic intents; lacks the full 12-tool `browser_*` DOM/WebView controller family (`browser_open` through `browser_close`, stale-element checks, CAPTCHA/login handoff).
- **Orb Animation:** `hud/index.html` and `HeadingOrb.kt` provide basic 4-state rings; do not yet support the full 9 Thinking-Orb cognitive states (`idle`, `working`, `connecting`, `searching`, `solving`, `listening`, `composing`, `responding`, `shaping`).
- **Offline STT/TTS:** Vosk offline STT is bundled; Android `SpeechRecognizer.isOnDeviceRecognitionAvailable` and Android `TextToSpeech` `Voice` inspection + offline voice library selection are not yet unified.

## 4. Broken Features
- None in the currently compiled 15-test Android suite or 4-test Python Desktop Agent suite. However, several newly requested subsystems from the Master Specification do not exist yet (Section 5).

## 5. Missing Features (Against Master Specification)
1. Downloaded UI Skills verification & formal `DESIGN_RULES.md` + `UI_SKILLS_INSTALLATION_AND_USAGE_REPORT.md`.
2. Dynamic **Tools** screen (`All` / `Read` / `Write` tabs, live count, right-aligned type badges, non-executing schema/history detail view) backed by a unified central `HeadingToolRegistry`.
3. Controlled **Auto-Clicker** (target, interval, max count/duration, pause/resume/emergency stop) & **Pointer Overlay** (explicit in-app simulated cursor vs. real Bluetooth/USB mouse state).
4. Complete 12-tool **Browser Automation** controller (`browser_open` .. `browser_close`).
5. Markdown **`SKILL.md` Manager & Skills UI** (read/write/create/edit/duplicate/delete/import/export/version restore, AI natural-language drafting with approval preview, sandboxed approved-tool execution, offline-first DB + sync state).
6. **Voice Library & Consent-Gated Voice Cloning** (BYOK ElevenLabs modular adapter with consent + paid quota UI vs. honest offline TTS gating & fallback notice).
7. **Device-Adaptive Hardware Capability Profiler** (`Low-Resource`, `Entry-Level`, `Mid-Range`, `High-Performance`), resumable download state machine, and `.litertlm` runtime integration where compatible.
8. **Versioned Room Memory Sync Queue** (`version`, `syncStatus`, `contentHash`, conflict resolution preserving newer local edits).
9. **Node.js + TypeScript `@heading-ai/desktop-mcp`** npm-ready package (`stdio` + `StreamableHTTPServerTransport`) alongside Python `desktop_agent/`.
10. Expanded **Android MCP** (`resources/list`, `resources/read`, `prompts/list`, `prompts/get` unified with `SafetyPolicyEngine`).

## 6. Reusable Code
- `SafetyPolicyEngine`, `TaskExecutionStore`, `SecretStorage`, `DiagnosticRedactor`, `DeviceTelemetryManager`, `OfflineAiManager`, `SafWorkspaceManager`, `ProviderRouter`, `MemoryManager` + Room DAO/Repository, `HeadingWebViewHelper`, `HeadingConversationService`, `VoskModelManager`, `OwnerVoiceManager`, and `desktop_agent/heading_desktop_agent.py`.

## 7. Dependencies & Licenses
- AndroidX Core/Material3/Compose/Room/WebKit/SecurityCrypto, OkHttp `4.12.0`, Gson `2.10.1`, Coroutines `1.8.1` (**Apache-2.0**); Vosk `0.3.75` (**Apache-2.0**); JNA `5.13.0` (**LGPL-2.1 or Apache-2.0**); Robolectric `4.14.1` (**MIT**); JUnit `4.13.2` (**EPL-1.0**).
- Upstream origin notices (`TAMCL v1.0`) and clean-room `AURA` (`AGPL-3.0`) boundary preserved in `THIRD_PARTY_NOTICES.md`. Added MIT attributions for inspected UI skills (`ui-ux-pro-max-skill`, `ui-design-skills`, `thinking-orbs`).

## 8. Security Gaps & Remediation Targets
- Ensure ElevenLabs or additional provider keys are never placed in HTML/JS DOM unless explicitly toggled by user action; keep tokens solely in `SecretStorage` (`EncryptedSharedPreferences`).
- Enforce sandboxed tool-only execution in Markdown `SKILL.md` runner (strip/refuse arbitrary shell directives inside imported Skills).
- Enforce `browser_*` URL scheme validation (HTTP/HTTPS only for WebView session; zero cookie/profile extraction).
- Enforce rate limits & bearer auth across `@heading-ai/desktop-mcp` Streamable HTTP endpoints.

## 9. Performance Bottlenecks & Constraints
- Room DB currently on `version = 1` with `fallbackToDestructiveMigration()` — **must** replace with explicit additive `Migration(1, 2)` so user memories are never wiped during upgrade.
- `AndroidManifest.xml` currently locks `screenOrientation="portrait"` on activities, which limits tablet/foldable resize behavior unless relaxed thoughtfully for adaptive layouts while preserving handheld ergonomics.
- Kotlin `2.0.20` + `kapt` (used for Room compiler) must be verified before adding `litertlm-android:0.18.0` (which `litert-lm-SKILL.md` notes ships Kotlin 2.4 metadata).

## 10. Compatibility Issues
- **Verified Toolchain:** AGP `8.7.2`, Kotlin `2.0.20`, `compileSdk = 35`, `targetSdk = 34`, `minSdk = 26`, Node.js `v22.23.4`, npm `10.9.9`, Python `3`.
- **Container Constraint:** No ADB / Android Emulator available in the build container; UI/lifecycle tests run via Robolectric SDK 34 JVM suite, while hardware features (mic, Bluetooth mouse, Accessibility gestures, MediaProjection) require physical Android device verification.

## 11. Restore Checkpoint & Rollback Procedure
- Git is not initialized in this workspace; therefore a clean, self-contained archive checkpoint was created before any Phase 1–8 code changes:
  - **Backup File:** `.heading_backups/heading_pre_expansion_baseline.tar.gz` (`65M`)
  - **Restore Command:**
    `tar -xzf .heading_backups/heading_pre_expansion_baseline.tar.gz -C . && gradle :app:testDebugUnitTest :app:assembleDebug`
