# HEADING AI — Option 2 Migration & Phase Plan (HTML5 / CSS3 / Vanilla JS Primary UI)

## Architectural Principle
HEADING AI uses **HTML5 + CSS3 + Vanilla JavaScript** served via **`androidx.webkit.WebViewAssetLoader`** (`https://appassets.androidplatform.net/assets/...`) as the **primary user interface**. Kotlin serves strictly as platform glue for WebView hosting, Android lifecycle, Foreground Services, Audio/Gemini Live WebSocket, Room SQLite, Keystore crypto, SAF storage, Device Telemetry, Safety Policy enforcement, and LAN companion communication.

---

## Migration & Implementation Strategy (Phases 1–9)

1. **Phase 1 — Codebase Audit & Checkpoints (Completed):**
   - Documented complete file-by-file inventory (`HEADING_EXISTING_FEATURE_INVENTORY.md`), risk register (`HEADING_GAP_AND_RISK_REGISTER.md`), and `CHANGELOG.md`.
2. **Phase 2 — HTML/CSS/Vanilla JS Primary UI Migration:**
   - Set `AppPreferences.useComposeUi` default to `false` and `activity_main.xml` `webViewOrb` visible by default (`composeView` gone).
   - Preserve exact dark-navy + electric-cyan HUD identity from the uploaded reference screenshots across `hud/index.html`, `chat/chat.html`, and `settings/settings.html`, and add `hub/hub.html` + shared offline-ready tokens/CSS/JS so **Offline AI**, **Tasks & Approvals**, **Memory Core**, **Device Intel**, **MCP Hub**, **Desktop Companion**, and **Diagnostics** are first-class HTML screens.
   - Remove blocking external font assumptions (clean system/monospace stacks alongside optional styles) and fix inline chat Mic, Photo/Document attachments, 7-provider settings, 4 network modes, and individual Instagram developer links.
3. **Phase 3 — Android WebView Bridge & Security Hardening:**
   - Introduce `HeadingWebViewHelper` using `WebViewAssetLoader` (`https://appassets.androidplatform.net/assets/...`).
   - Disable `allowFileAccess`, `allowContentAccess`, `allowFileAccessFromFileURLs`, `allowUniversalAccessFromFileURLs` on **every** WebView (`OrbHelper`, `ChatActivity`, `SettingsActivity`, `HeadingHubActivity`, and legacy `RemoteDesktopActivity`).
   - Enforce origin allowlists in `WebViewClient` (external `https://` links like Instagram launch external browser via `Intent.ACTION_VIEW`; never load remote untrusted pages into a privileged bridge WebView).
   - Maintain Android `OnBackPressedCallback`, edge-to-edge WindowInsets + IME keyboard resize handling, and screen-off/service separation.
4. **Phase 4 — Network Modes & Provider Router Fixes:**
   - Implement `NetworkMode` (`OFFLINE_ONLY`, `LAN_ONLY`, `ONLINE_ALLOWED`, `ASK_BEFORE_CLOUD`).
   - Remove silent Gemini fallback from `ProviderRouter.sendMessage()` / `streamMessage()`; require explicit fallback consent flag and surface clear consent prompts in UI.
   - Resolve model-name and capability metadata mismatches (`GeminiConstants` Live WebSocket models vs `GeminiProvider` REST `generateContent` + `:streamGenerateContent?alt=sse` streaming models).
5. **Phase 5 — Genuine Offline Conversation & Task Execution:**
   - Add `OfflineConversationEngine` (local intent/memory/tool/calculation/file router, no fake cloud fallback), `SafWorkspaceManager` (scoped `OpenDocumentTree` read/write inside user-selected folders), and upgrade `TaskExecutionStore` (task history, postcondition checks, crash reconciliation `unknown_after_disconnect`).
6. **Phase 6 — MCP & Tool Registry Hardening:**
   - Add deterministic `T0–T3` risk tiers, argument validation, schema pinning/drift hash checks, and untrusted tool-output wrapping in `SafetyPolicyEngine` & `McpHubManager`.
7. **Phase 7 & 8 — Independent Desktop Agent (Ubuntu & Windows) & Computer Use / Website Automation:**
   - Keep Desktop Control decoupled from Android UI inside `desktop_agent/`:
     - Cross-platform Linux (Ubuntu AT-SPI / XDG Portal / X11 + `xdotool`) & Windows (UIAutomation / Win32 `SendInput` / `ImageGrab`), default `127.0.0.1` bind, ephemeral PIN pairing, scoped workspaces, app discovery, Playwright isolated-profile automation with T2 submission confirmation gates, MCP endpoint, and local Ollama adapter.
   - Add `DesktopCompanionClient.kt` on Android to pair/inspect/approve tasks on real LAN agents when allowed by `NetworkMode`.
8. **Phase 9 — Verification, Regression Tests & APK Validation:**
   - Run Robolectric/JVM unit tests (`SecurityAndProvidersTest`, `MemoryAndOfflineTest`, `SafetyAndMcpTest`, `WebViewSecurityAndBridgeTest`), Python `unittest` for `desktop_agent/`, `gradle :app:assembleDebug`, and `compile_applet`, updating `CHANGELOG.md` and `BUILD_AND_TEST_REPORT.md` honestly.
