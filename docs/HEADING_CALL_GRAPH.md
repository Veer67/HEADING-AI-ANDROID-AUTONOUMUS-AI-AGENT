# HEADING AI — Runtime Call Graph & Navigation Flow

## 1. Application Boot & Dependency Initialization
```text
Android System
 └─ HeadingApp.onCreate()
     ├─ preferences = AppPreferences(context)
     │   └─ secretStorage = SecretStorage(context) [migrates legacy key_api_key -> Keystore]
     ├─ chatRepository = ChatRepository(preferences)
     ├─ memoryDatabase = MemoryDatabase.getInstance(context)
     ├─ memoryRepository = MemoryRepository(memoryDao)
     ├─ memoryManager = MemoryManager(memoryRepository, preferences, chatRepository, appScope)
     ├─ PhoneControlManager / WhatsAppAssistant / YouTubeAutomationManager / ContactResolver
     ├─ commandExecutor = CommandExecutor(...)
     └─ VoskModelManager.init(context, backgroundScope)
```

## 2. Activity & Foreground Service Lifecycle
```text
MainActivity.onCreate()
 ├─ enableEdgeToEdge()
 ├─ ProviderRouter.instance.syncFromPreferences(preferences)
 ├─ setupUiEngine()
 │   ├─ [useComposeUi == true] -> setupComposeView() -> HeadingAiApp(...)
 │   └─ [useComposeUi == false] -> OrbHelper(binding.webViewOrb) [Milestone 2 fallback]
 └─ observeViewModel() -> MainViewModel collects HeadingConversationService StateFlows

HeadingConversationService (Foreground Service: microphone | mediaPlayback | mediaProjection)
 ├─ AudioRecorder (16kHz PCM) ─► GeminiLiveWebSocket ─► AudioPlayer
 ├─ Standby Mode ─► Vosk SpeechService ─► SpeakerVerifier (X-Vector) ─► ACTION_START_CONVERSATION
 └─ ScreenCaptureManager (MediaProjection) ─► JPEG chunks ─► GeminiLiveWebSocket
```

## 3. Typed Chat & 7-Provider Routing Call Graph
```text
ChatWorkspaceScreen / HomeDashboardScreen
 └─ MainActivity.handleChatPromptSubmit(rawPrompt)
     ├─ [provider == "gemini" && service.isSessionOn] -> HeadingConversationService.sendTextMessage()
     ├─ [offlineOnlyMode == true] -> Honest offline notice appended to ChatRepository
     └─ [REST/SSE Provider] -> Dispatchers.IO:
         ├─ MemoryManager.getSystemPromptContext()
         ├─ ProviderRouter.instance.sendMessage(messages, activeKey, fallbackGeminiKey)
         │   ├─ GeminiProvider (generativelanguage.googleapis.com)
         │   ├─ OpenAiCompatibleProvider (openai / deepseek / qwen / mistral / openrouter)
         │   └─ ClaudeProvider (api.anthropic.com)
         ├─ ChatRepository.addTurn(prompt, reply)
         └─ MemoryManager.learnPreferencesFromConversation(prompt) [filtered against secrets]
```

## 4. Automation, Safety Gate & MCP LAN Call Graph
```text
McpHubManager (disabled by default; LAN-only)
 └─ approvePairing(pin) -> verifies 2-min 6-digit PIN -> issues UUID token in SecretStorage
 └─ handleJsonRpcRequest(clientId, token, json)
     ├─ Verifies isEnabled & SecretStorage token match
     ├─ "tools/list" -> filters SafetyPolicyEngine.toolCatalog by client.allowedScopes
     └─ "tools/call" -> SafetyPolicyEngine.evaluateAction(toolId, pkg, payload)
         ├─ Blocks UPI / banking / authenticator packages & OTP / password / PIN strings
         ├─ Refuses remote auto-confirm on confirmation-gated tools (whatsapp_send, phone_call, etc.)
         └─ Logs ALLOW / BLOCK to auditLog StateFlow
```

## 5. Compose UI Screen Graph (3-Tab Bottom Dock)
- **Tab 1 (`nav_home`) -> `HomeDashboardScreen`**
  - `tile_chat` -> `ChatWorkspaceScreen`
  - `tile_voice` / Orb -> `VoiceAssistantOverlay`
  - `tile_tools` -> `QuickToolsModal` (Generate Image, Read PDF, Search Web, Run Code, Control Phone, System Info)
  - `tile_tasks` -> `TasksAndSafetyScreen` (`BackHandler` -> Home)
  - `home_chip_memory` -> `MemoryCenterScreen` (`BackHandler` -> Settings/Home)
  - `home_chip_device` -> `DeviceIntelligenceScreen`
  - `home_chip_offline` -> `OfflineAiLibraryScreen`
- **Tab 2 (`nav_chat`) -> `ChatWorkspaceScreen`**
  - Photo Picker (`PickVisualMedia`), SAF Document Picker (`OpenDocument`), 6 Starter Chips, Provider Switcher
- **Tab 3 (`nav_settings`) -> `SettingsHomeScreen`**
  - Sub-routes (all guarded with `BackHandler`): `PROVIDERS`, `VOICE`, `MEMORY`, `OFFLINE`, `TASKS`, `DEVICE_INTEL`, `MCP_HUB`, `PERMISSIONS`, `APP_INFO`, `SUPPORT`
