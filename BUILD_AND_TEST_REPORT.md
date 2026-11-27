# HEADING AI — Build & Test Report

- **Project:** HEADING AI (`heading.ai.ztra` / `applicationId = ai.heading.assistant`)
- **Version:** `1.9.15` (Settings UI Card) / Gradle `versionName = "1.9.2"`, `versionCode = 192`
- **Primary UI Stack:** HTML5 + CSS3 + Vanilla JavaScript served via `androidx.webkit.WebViewAssetLoader` (`AppPreferences.useComposeUi = false` by default), with adaptive Jetpack Compose fallback parity (`HeadingNavigationRail` on `>=840.dp`)
- **Owner & Developer:** Veer Prajapati
- **Baseline Backup Archive:** `.heading_backups/heading_pre_expansion_baseline.tar.gz`
- **Timestamp:** 2026-11-14T12:13:00Z

---

## 1. Exact Build & Verification Commands Executed

| Verification Step | Exact Command / Tool | Status | Output / Evidence |
| :--- | :--- | :--- | :--- |
| **Android Unit & Robolectric Tests + Debug APK** | `gradle :app:testDebugUnitTest :app:assembleDebug --console=plain` | **PASSED** | `BUILD SUCCESSFUL in 24s` — `23 / 23` Android tests passed across `7` test suites (`0` failed, `0` errors, `0` skipped); APK at `app/build/outputs/apk/debug/app-debug.apk` (`167M`) |
| **Standalone Desktop MCP (`@heading-ai/desktop-mcp`)** | `npm --prefix desktop-mcp run typecheck && npm --prefix desktop-mcp test` | **PASSED** | TypeScript strict typecheck + `tsc` build + `node --test dist/tests/*.test.js`: `4 / 4` passed |
| **Desktop Agent Unit Tests (Python Ubuntu/Windows)** | `python3 -m unittest discover -s desktop_agent/tests -v` | **PASSED** | `Ran 4 tests in 2.074s — OK` (`4 / 4` passed) |
| **Static Asset & Secret Audits** | `grep` CDN, VNC/RDP, and secret regex checks + `wc -l` Compose checks | **PASSED** | `ZERO_CDNS_VERIFIED` across `app/src/main/assets/`; zero hardcoded API keys in `app/src/main/`; zero active VNC/Remote Desktop navigation routes; all created/edited `ui/compose/*.kt` files `< 500` lines |
| **Applet Compilation Gate** | `compile_applet` | **PASSED** | `Build succeeded - the applet is compiled` |
| **Android Emulator / Physical ADB Install** | `N/A (No ADB / Emulator in container)` | **NOT RUN** | Headless container has no ADB daemon or streaming device access; verified on JVM + Robolectric SDK 34 (`w411dp-h891dp` phone & `w960dp-h720dp` tablet) |

---

## 2. Detailed Android Test Suite Results (`app/build/test-results/testDebugUnitTest/`)

| Test Class | Tests | Passed | Failed | Skipped | Duration | Scope Covered |
| :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| `ExpandedFeaturesTest` | 7 | 7 | 0 | 0 | 8.376s | `HeadingToolRegistry` (`40` tools: `13` `READ`, `27` `WRITE`/`AGENT`, search filters), `ControlledAutoClicker` (`>=100ms`, `<=100` repeats, explicit confirm, `emergencyStop()`), `HeadingBrowserController` (scheme & `OFFLINE_ONLY` blocks, password field handoff), `SkillParser`/`SkillManager` (allowlisted tool enforcement, preview-first NL draft, sandboxed execution log, version restore), `MemoryRepository` v2 (`conflictKeptLocalCount`, version bump, batch delete, `flushPendingLocalQueueToSynced`), `VoiceLibraryManager` transparent offline fallback, `McpHubManager` (`resources/*`, `prompts/*`, rate limit `-32008`) |
| `HeadingTabletComposeUiTest` | 1 | 1 | 0 | 0 | 5.407s | Wide-screen (`960x720dp`) `HeadingNavigationRail`, `ToolsScreen` (`40 tools the agent can call`, `Read`/`Write` filters, non-executing detail dialog), `SkillsManagerScreen` (NL draft preview -> explicit save), `VoiceLibraryComposeScreen` offline fallback disclosure |
| `HeadingComposeUiTest` | 1 | 1 | 0 | 0 | 1.072s | Regression test for opt-in phone Compose layout (`Hello Veer`, 3-tab dock navigation, Quick Tools modal, Settings, Memory Center) |
| `WebViewSecurityAndBridgeTest` | 4 | 4 | 0 | 0 | 1.019s | `AppPreferences.useComposeUi == false` default, disabled `allowFileAccess*` flags, `WebViewAssetLoader` asset resolution, trusted-origin / external HTTPS URI filtering, `MainActivity` rendering `webViewOrb` `VISIBLE` with `composeView` `GONE` |
| `MemoryAndOfflineTest` | 3 | 3 | 0 | 0 | 0.367s | Room SQLite memory persistence & secret blocking, redacted JSON export, `OfflineAiManager` Vosk vs LiteRT-LM device suitability gating, `OfflineConversationEngine` deterministic tool routing & `TaskExecutionStore` reconciliation |
| `SecurityAndProvidersTest` | 4 | 4 | 0 | 0 | 0.263s | `SecretStorage` masking/migration, `DiagnosticRedactor`, 7-provider catalog, 4-state `NetworkMode` blocking & consent, zero silent Gemini fallback, valid Gemini Live catalog, `DesktopCompanionClient` LAN URL policy |
| `SafetyAndMcpTest` | 3 | 3 | 0 | 0 | 0.230s | `SafetyPolicyEngine` hard blocks (financial apps, OTP/PIN) & confirmation gate, schema pinning, argument validation, `<untrusted_tool_output>` prompt-injection wrapping, `McpHubManager` PIN pairing & revocation |
| **Total (Android)** | **23** | **23** | **0** | **0** | **16.734s** | — |

---

## 3. Standalone Desktop Companions (`desktop-mcp/` & `desktop_agent/`)

- **Node.js / TypeScript `@heading-ai/desktop-mcp` (`4 / 4` tests passed):** Workspace path-traversal jail & secret-path blocking, read-only command allowlist enforcement, PIN pairing / bearer auth / rate limiting / immediate revocation, and end-to-end MCP JSON-RPC `tools`, `resources`, and `prompts` over real MCP transport.
- **Python `desktop_agent/` (`4 / 4` tests passed in `2.074s`):** Unauthenticated blocking + single-use PIN pairing & revocation, `realpath` workspace jail + SHA-256 verified writes, URL scheme & T2 Playwright submit gating, and T2 UI input confirmation + `<untrusted_tool_output>` wrapping.

---

## 4. Honest Hardware & External Service Boundaries

The following capabilities compile cleanly and are verified up to local SDK/policy/protocol boundaries, but **require physical Android hardware, live API keys, or a desktop graphical session**:

1. **Physical Android / Streaming Emulator Validation:** Live APK execution (`app-debug.apk`), real WebView rendering (`hud/`, `chat/`, `settings/`, `hub/`), hardware microphone capture + Gemini Live WebSocket audio streaming, Vosk wake-word audio loop, `ACTION_OPEN_DOCUMENT_TREE` picker UI, `MediaProjection` capture, `HeadingAccessibilityService` live tap/pointer dispatch, and Android `TalkBack` focus traversal require a real device or interactive emulator.
2. **LiteRT-LM On-Device Inference:** `litertlm-android:0.18.0` and `LiteRtLmRuntimeController` compile cleanly with model download/resume/SHA-256 verification and RAM/storage tiering; live token generation throughput and NPU/GPU delegate behavior require an ARM64 Android device with a downloaded `.litertlm` model file.
3. **ElevenLabs BYOK Voice Cloning:** `ElevenLabsVoiceClient` and `VoiceLibraryManager` validate consent, `>= 10s` speech samples, and `NetworkMode`; live `/v1/voices/add` cloning and synthesis require a user-supplied ElevenLabs API key on a paid Starter+ plan and external network egress.
4. **Live Cloud Providers & Desktop OS Backends:** Live Gemini/OpenAI/Claude/DeepSeek/Qwen/Mistral/OpenRouter requests require user keys in `SecretStorage`; live desktop screenshot/input/Playwright driving requires an active Ubuntu/Windows graphical session.
