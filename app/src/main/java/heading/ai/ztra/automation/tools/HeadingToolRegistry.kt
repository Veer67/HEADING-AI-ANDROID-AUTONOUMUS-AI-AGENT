package heading.ai.ztra.automation.tools

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import heading.ai.ztra.automation.accessibility.HeadingAccessibilityService
import heading.ai.ztra.automation.safety.RiskTier
import heading.ai.ztra.automation.safety.SafetyPolicyEngine
import heading.ai.ztra.data.memory.ToolExecutionLogDao
import heading.ai.ztra.data.memory.ToolExecutionLogEntity
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.util.PermissionHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class ToolAccessType(val badge: String) {
    READ("READ"),
    WRITE("WRITE"),
    AGENT("AGENT")
}

enum class ToolAvailabilityStatus(val label: String) {
    AVAILABLE("Available"),
    PERMISSION_REQUIRED("Permission Required"),
    SERVICE_DISABLED("Enable Service Required"),
    BLOCKED_BY_NETWORK_MODE("Blocked by Network Mode"),
    UNAVAILABLE("Unavailable")
}

data class ToolParamSpec(
    val name: String,
    val type: String,
    val required: Boolean,
    val description: String
)

data class ToolDefinition(
    val toolId: String,
    val title: String,
    val category: String,
    val accessType: ToolAccessType,
    val description: String,
    val parameters: List<ToolParamSpec>,
    val requiredPermission: String,
    val riskTier: RiskTier,
    val requiresConfirmation: Boolean,
    val supportsOffline: Boolean = true,
    val supportsOnline: Boolean = true,
    val availabilityResolver: (Context) -> ToolAvailabilityStatus = { ToolAvailabilityStatus.AVAILABLE }
)

data class ToolInspectRecord(
    val definition: ToolDefinition,
    val availability: ToolAvailabilityStatus,
    val totalRuns: Int,
    val errorCount: Int,
    val lastStatus: String,
    val lastSummary: String,
    val lastRunMs: Long
)

/**
 * Dynamic, single-source-of-truth Agent Tool Registry for HEADING AI.
 * Drives the Tools UI page (total dynamic count, Read/Write/All tabs, search, schema inspector)
 * and unifies Device Control, Auto-Clicker, Pointer, 12 Browser tools, SAF Files, Skills, Memory,
 * Voice, Offline Models, and MCP Hub tools.
 */
object HeadingToolRegistry {

    private val _executionLogs = MutableStateFlow<List<ToolExecutionLogEntity>>(emptyList())
    val executionLogs: StateFlow<List<ToolExecutionLogEntity>> = _executionLogs.asStateFlow()

    private val hasAccessibility: (Context) -> ToolAvailabilityStatus = { ctx ->
        if (PermissionHelper.isAccessibilityServiceEnabled(ctx)) ToolAvailabilityStatus.AVAILABLE
        else ToolAvailabilityStatus.SERVICE_DISABLED
    }

    private val hasMic: (Context) -> ToolAvailabilityStatus = { ctx ->
        if (PermissionHelper.hasRecordAudioPermission(ctx)) ToolAvailabilityStatus.AVAILABLE
        else ToolAvailabilityStatus.PERMISSION_REQUIRED
    }

    private val requiresPublicNet: (Context) -> ToolAvailabilityStatus = { _ ->
        val mode = ProviderRouter.instance.networkMode.value
        if (mode == NetworkMode.OFFLINE_ONLY || mode == NetworkMode.LAN_ONLY) {
            ToolAvailabilityStatus.BLOCKED_BY_NETWORK_MODE
        } else {
            ToolAvailabilityStatus.AVAILABLE
        }
    }

    val registeredTools: List<ToolDefinition> = listOf(
        // --- Device & Screen Observation ---
        ToolDefinition(
            toolId = "perceive_screen",
            title = "Screen Node Inspector",
            category = "Device Control",
            accessType = ToolAccessType.READ,
            description = "Inspect the active Accessibility UI node hierarchy (blocked in financial/banking/OTP views).",
            parameters = listOf(ToolParamSpec("includeBounds", "boolean", false, "Include node screen bounds")),
            requiredPermission = "AccessibilityService",
            riskTier = RiskTier.T0_READ_ONLY,
            requiresConfirmation = false,
            availabilityResolver = hasAccessibility
        ),
        ToolDefinition(
            toolId = "screen_ocr_inspect",
            title = "On-Device OCR Screen Scan",
            category = "Screen Vision",
            accessType = ToolAccessType.READ,
            description = "Extract transient text + bounds from active consented MediaProjection frame using on-device ML Kit OCR.",
            parameters = emptyList(),
            requiredPermission = "MediaProjection (Active Session)",
            riskTier = RiskTier.T0_READ_ONLY,
            requiresConfirmation = false
        ),
        ToolDefinition(
            toolId = "device_status",
            title = "Device Telemetry & Battery",
            category = "Device Intel",
            accessType = ToolAccessType.READ,
            description = "Read measured battery level, temperature, thermal throttling, free RAM, disk storage, and USB devices.",
            parameters = emptyList(),
            requiredPermission = "None (System APIs)",
            riskTier = RiskTier.T0_READ_ONLY,
            requiresConfirmation = false
        ),
        ToolDefinition(
            toolId = "media_control",
            title = "Media Playback Controller",
            category = "Device Control",
            accessType = ToolAccessType.WRITE,
            description = "Dispatch standard Play, Pause, Next, Previous, or Stop media transport keys.",
            parameters = listOf(ToolParamSpec("command", "string", true, "play_pause | play | pause | next | previous | stop")),
            requiredPermission = "None (AudioManager)",
            riskTier = RiskTier.T1_LOCAL_REVERSIBLE,
            requiresConfirmation = false
        ),
        ToolDefinition(
            toolId = "device_tap",
            title = "Tap UI Element / Coordinates",
            category = "Device Control",
            accessType = ToolAccessType.WRITE,
            description = "Dispatch single gesture tap at verified target coordinates or node (banking/UPI blocked).",
            parameters = listOf(
                ToolParamSpec("x", "number", true, "Horizontal coordinate in pixels"),
                ToolParamSpec("y", "number", true, "Vertical coordinate in pixels")
            ),
            requiredPermission = "AccessibilityService",
            riskTier = RiskTier.T1_LOCAL_REVERSIBLE,
            requiresConfirmation = false,
            availabilityResolver = hasAccessibility
        ),
        ToolDefinition(
            toolId = "device_long_press",
            title = "Long-Press UI Element / Coordinates",
            category = "Device Control",
            accessType = ToolAccessType.WRITE,
            description = "Dispatch accessibility long-press gesture on target coordinates or element.",
            parameters = listOf(
                ToolParamSpec("x", "number", false, "Horizontal coordinate in pixels"),
                ToolParamSpec("y", "number", false, "Vertical coordinate in pixels"),
                ToolParamSpec("target", "string", false, "Target element label"),
                ToolParamSpec("durationMs", "number", false, "Press duration in ms")
            ),
            requiredPermission = "AccessibilityService",
            riskTier = RiskTier.T1_LOCAL_REVERSIBLE,
            requiresConfirmation = false,
            availabilityResolver = hasAccessibility
        ),
        ToolDefinition(
            toolId = "device_swipe_scroll",
            title = "Swipe or Scroll Viewport",
            category = "Device Control",
            accessType = ToolAccessType.WRITE,
            description = "Perform directional swipe or scroll in non-sensitive windows with viewport verification.",
            parameters = listOf(
                ToolParamSpec("direction", "string", true, "up, down, left, or right")
            ),
            requiredPermission = "AccessibilityService",
            riskTier = RiskTier.T1_LOCAL_REVERSIBLE,
            requiresConfirmation = false,
            availabilityResolver = hasAccessibility
        ),
        ToolDefinition(
            toolId = "device_type_text",
            title = "Input Non-Sensitive Text",
            category = "Device Control",
            accessType = ToolAccessType.WRITE,
            description = "Type non-sensitive text into focused editable input (passwords/OTPs/cards strictly blocked).",
            parameters = listOf(ToolParamSpec("text", "string", true, "Text to insert")),
            requiredPermission = "AccessibilityService",
            riskTier = RiskTier.T2_EXTERNAL_CONFIRMABLE,
            requiresConfirmation = true,
            availabilityResolver = hasAccessibility
        ),
        ToolDefinition(
            toolId = "device_navigation",
            title = "Global Nav (Back / Home / Recents)",
            category = "Device Control",
            accessType = ToolAccessType.WRITE,
            description = "Perform Android global navigation actions (Back, Home, Recents, or Notifications).",
            parameters = listOf(ToolParamSpec("action", "string", true, "back | home | recents")),
            requiredPermission = "AccessibilityService",
            riskTier = RiskTier.T1_LOCAL_REVERSIBLE,
            requiresConfirmation = false,
            availabilityResolver = hasAccessibility
        ),
        ToolDefinition(
            toolId = "launch_app",
            title = "Launch Installed App",
            category = "Device Control",
            accessType = ToolAccessType.WRITE,
            description = "Launch an installed non-financial Android app and verify foreground transition.",
            parameters = listOf(ToolParamSpec("packageName", "string", true, "Android application package ID")),
            requiredPermission = "QUERY_ALL_PACKAGES",
            riskTier = RiskTier.T1_LOCAL_REVERSIBLE,
            requiresConfirmation = false
        ),
        ToolDefinition(
            toolId = "whatsapp_send",
            title = "WhatsApp Message Assistant",
            category = "Comms",
            accessType = ToolAccessType.WRITE,
            description = "Compose WhatsApp message to resolved contact (requires explicit user confirmation before send).",
            parameters = listOf(
                ToolParamSpec("contact", "string", true, "Contact display name or number"),
                ToolParamSpec("text", "string", true, "Message body")
            ),
            requiredPermission = "READ_CONTACTS + AccessibilityService",
            riskTier = RiskTier.T2_EXTERNAL_CONFIRMABLE,
            requiresConfirmation = true
        ),
        ToolDefinition(
            toolId = "phone_call",
            title = "Place Phone Call",
            category = "Comms",
            accessType = ToolAccessType.WRITE,
            description = "Initiate cellular call after explicit confirmation gate.",
            parameters = listOf(ToolParamSpec("target", "string", true, "Contact name or number")),
            requiredPermission = "CALL_PHONE + READ_CONTACTS",
            riskTier = RiskTier.T2_EXTERNAL_CONFIRMABLE,
            requiresConfirmation = true,
            availabilityResolver = { ctx ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    ctx.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED
                ) ToolAvailabilityStatus.PERMISSION_REQUIRED else ToolAvailabilityStatus.AVAILABLE
            }
        ),

        // --- Controlled Auto-Clicker & Pointer ---
        ToolDefinition(
            toolId = "auto_clicker_start",
            title = "Start Bounded Auto-Clicker",
            category = "Pointer & Tap",
            accessType = ToolAccessType.AGENT,
            description = "Run safety-bounded rapid tapper (interval >=100ms, max 100 taps, max 60s, live emergency stop).",
            parameters = listOf(
                ToolParamSpec("x", "number", true, "Target X"),
                ToolParamSpec("y", "number", true, "Target Y"),
                ToolParamSpec("intervalMs", "number", true, "Delay >= 100ms"),
                ToolParamSpec("maxRepeats", "number", true, "1..100")
            ),
            requiredPermission = "AccessibilityService + Explicit Confirm",
            riskTier = RiskTier.T2_EXTERNAL_CONFIRMABLE,
            requiresConfirmation = true,
            availabilityResolver = hasAccessibility
        ),
        ToolDefinition(
            toolId = "auto_clicker_stop",
            title = "Emergency Stop Auto-Clicker",
            category = "Pointer & Tap",
            accessType = ToolAccessType.WRITE,
            description = "Immediately halt all automated repeated clicking and hide active badge.",
            parameters = emptyList(),
            requiredPermission = "None",
            riskTier = RiskTier.T1_LOCAL_REVERSIBLE,
            requiresConfirmation = false
        ),
        ToolDefinition(
            toolId = "pointer_control",
            title = "Automation Cursor & Visual Pointer",
            category = "Pointer & Tap",
            accessType = ToolAccessType.AGENT,
            description = "Show, move, tap, double-tap, long-press, drag, or focus & type via the live cyan automation cursor overlay (and inspect hardware mouse status).",
            parameters = listOf(
                ToolParamSpec("action", "string", true, "show | move | tap | double_tap | long_press | drag | focus_type | hide | status"),
                ToolParamSpec("x", "number", false, "Target horizontal X pixel"),
                ToolParamSpec("y", "number", false, "Target vertical Y pixel"),
                ToolParamSpec("x_percent", "number", false, "Normalized horizontal coordinate (0..100)"),
                ToolParamSpec("y_percent", "number", false, "Normalized vertical coordinate (0..100)"),
                ToolParamSpec("target", "string", false, "Optional target UI label or input hint"),
                ToolParamSpec("text", "string", false, "Optional non-sensitive text when action is focus_type")
            ),
            requiredPermission = "AccessibilityService",
            riskTier = RiskTier.T1_LOCAL_REVERSIBLE,
            requiresConfirmation = false
        ),
        ToolDefinition(
            toolId = "move_cursor",
            title = "Move Virtual Cursor",
            category = "Pointer & Tap",
            accessType = ToolAccessType.AGENT,
            description = "Position the optional virtual cursor overlay at screen coordinates or a labeled UI element.",
            parameters = listOf(
                ToolParamSpec("x", "number", false, "Horizontal pixel coordinate"),
                ToolParamSpec("y", "number", false, "Vertical pixel coordinate"),
                ToolParamSpec("x_percent", "number", false, "Normalized X percent (0..100)"),
                ToolParamSpec("y_percent", "number", false, "Normalized Y percent (0..100)"),
                ToolParamSpec("target", "string", false, "Optional target UI element label")
            ),
            requiredPermission = "Overlay / AccessibilityService",
            riskTier = RiskTier.T1_LOCAL_REVERSIBLE,
            requiresConfirmation = false
        ),
        ToolDefinition(
            toolId = "click_cursor",
            title = "Click Virtual Cursor",
            category = "Pointer & Tap",
            accessType = ToolAccessType.WRITE,
            description = "Perform a tap or double-tap at the virtual cursor position or specified target.",
            parameters = listOf(
                ToolParamSpec("x", "number", false, "Optional pixel X"),
                ToolParamSpec("y", "number", false, "Optional pixel Y"),
                ToolParamSpec("target", "string", false, "Optional UI target label"),
                ToolParamSpec("double_tap", "boolean", false, "Perform double-tap instead of single tap")
            ),
            requiredPermission = "AccessibilityService",
            riskTier = RiskTier.T1_LOCAL_REVERSIBLE,
            requiresConfirmation = false,
            availabilityResolver = hasAccessibility
        ),
        ToolDefinition(
            toolId = "share_file",
            title = "Native File Sharesheet (FileProvider)",
            category = "Files (SAF)",
            accessType = ToolAccessType.WRITE,
            description = "Verify user-authorized or generated files and open Android's native Sharesheet via FileProvider.",
            parameters = listOf(
                ToolParamSpec("uri", "string", false, "Single authorized content:// URI"),
                ToolParamSpec("fileName", "string", false, "Scoped export filename in shared_exports/"),
                ToolParamSpec("generatedFileName", "string", false, "Filename to create and share"),
                ToolParamSpec("generatedContent", "string", false, "Content to write into generated file")
            ),
            requiredPermission = "FileProvider + User Confirm",
            riskTier = RiskTier.T2_EXTERNAL_CONFIRMABLE,
            requiresConfirmation = true
        ),
        ToolDefinition(
            toolId = "start_background_task",
            title = "Schedule Durable Background Task",
            category = "Device Control",
            accessType = ToolAccessType.AGENT,
            description = "Enqueue WorkManager background work or AlarmManager timed execution with process-death reconciliation.",
            parameters = listOf(
                ToolParamSpec("title", "string", true, "Human-readable task label"),
                ToolParamSpec("taskType", "string", false, "health_snapshot | saf_reindex | memory_compaction | reminder_notify | agent_objective"),
                ToolParamSpec("delaySeconds", "number", false, "Optional execution delay in seconds"),
                ToolParamSpec("useAlarm", "boolean", false, "Schedule via AlarmManager + WorkManager handoff")
            ),
            requiredPermission = "POST_NOTIFICATIONS",
            riskTier = RiskTier.T1_LOCAL_REVERSIBLE,
            requiresConfirmation = false
        ),
        ToolDefinition(
            toolId = "hardware_capabilities",
            title = "Hardware Capability Audit",
            category = "Device Intel",
            accessType = ToolAccessType.READ,
            description = "Inspect Camera2 lenses/flash, SensorManager hardware sensors, Vibrator, Audio, WRITE_SETTINGS, and Keystore protection.",
            parameters = listOf(
                ToolParamSpec("category", "string", false, "all | camera | sensors | settings | audio")
            ),
            requiredPermission = "None (System APIs)",
            riskTier = RiskTier.T0_READ_ONLY,
            requiresConfirmation = false
        ),
        ToolDefinition(
            toolId = "capture_camera_photo",
            title = "Camera Photo Capture",
            category = "Device Control",
            accessType = ToolAccessType.WRITE,
            description = "Request user-authorized camera capture via scoped FileProvider so HEADING AI can inspect or analyze the captured photo.",
            parameters = listOf(
                ToolParamSpec("prompt", "string", false, "Optional visual question or context for the captured photo")
            ),
            requiredPermission = "CAMERA",
            riskTier = RiskTier.T1_LOCAL_REVERSIBLE,
            requiresConfirmation = false,
            availabilityResolver = { ctx ->
                if (PermissionHelper.hasCameraPermission(ctx)) ToolAvailabilityStatus.AVAILABLE
                else ToolAvailabilityStatus.PERMISSION_REQUIRED
            }
        ),

        // --- 12 DOM-First Browser Automation Tools ---
        ToolDefinition("browser_open", "Browser Open Tab", "Browser", ToolAccessType.WRITE, "Open verified HTTP/HTTPS URL inside isolated HEADING WebView tab.", listOf(ToolParamSpec("url", "string", true, "http/https URL")), "INTERNET", RiskTier.T1_LOCAL_REVERSIBLE, false, supportsOffline = false, availabilityResolver = requiresPublicNet),
        ToolDefinition("browser_read", "Browser Read DOM", "Browser", ToolAccessType.READ, "Read visible page text and sanitized interactive DOM controls.", emptyList(), "INTERNET", RiskTier.T0_READ_ONLY, false, supportsOffline = false, availabilityResolver = requiresPublicNet),
        ToolDefinition("browser_act", "Browser DOM Act", "Browser", ToolAccessType.WRITE, "Click or fill non-sensitive DOM elements by selector (credentials/OTP blocked).", listOf(ToolParamSpec("selector", "string", true, "CSS selector"), ToolParamSpec("action", "string", true, "click | type | submit")), "INTERNET", RiskTier.T2_EXTERNAL_CONFIRMABLE, true, supportsOffline = false, availabilityResolver = requiresPublicNet),
        ToolDefinition("browser_extract", "Browser Structured Extract", "Browser", ToolAccessType.READ, "Extract visible table/list/link metadata from the open DOM.", listOf(ToolParamSpec("selector", "string", false, "CSS selector scope")), "INTERNET", RiskTier.T0_READ_ONLY, false, supportsOffline = false, availabilityResolver = requiresPublicNet),
        ToolDefinition("browser_find", "Browser Find Element", "Browser", ToolAccessType.READ, "Locate visible interactive nodes matching text or ARIA role.", listOf(ToolParamSpec("query", "string", true, "Search query")), "INTERNET", RiskTier.T0_READ_ONLY, false, supportsOffline = false, availabilityResolver = requiresPublicNet),
        ToolDefinition("browser_wait", "Browser Wait Selector", "Browser", ToolAccessType.READ, "Wait cleanly up to timeoutMs for a DOM selector to stabilize.", listOf(ToolParamSpec("selector", "string", true, "CSS selector")), "INTERNET", RiskTier.T0_READ_ONLY, false, supportsOffline = false, availabilityResolver = requiresPublicNet),
        ToolDefinition("browser_tabs", "Browser Tab Manager", "Browser", ToolAccessType.READ, "List or switch open HEADING browser tabs cleanly.", emptyList(), "None", RiskTier.T0_READ_ONLY, false),
        ToolDefinition("browser_upload", "Browser File Upload Handoff", "Browser", ToolAccessType.WRITE, "Trigger explicit user document chooser for <input type=file>.", listOf(ToolParamSpec("selector", "string", true, "File input selector")), "SAF / PhotoPicker + Confirm", RiskTier.T2_EXTERNAL_CONFIRMABLE, true, supportsOffline = false, availabilityResolver = requiresPublicNet),
        ToolDefinition("browser_download", "Browser Queue Safe Download", "Browser", ToolAccessType.WRITE, "Queue verified HTTP/HTTPS download after user confirmation.", listOf(ToolParamSpec("url", "string", true, "Download URL")), "INTERNET + Confirm", RiskTier.T2_EXTERNAL_CONFIRMABLE, true, supportsOffline = false, availabilityResolver = requiresPublicNet),
        ToolDefinition("browser_handoff", "Browser User Handoff", "Browser", ToolAccessType.AGENT, "Pause automation and hand control to user for login/CAPTCHA/2FA.", listOf(ToolParamSpec("reason", "string", true, "Reason shown to user")), "None", RiskTier.T0_READ_ONLY, false),
        ToolDefinition("browser_screenshot", "Browser Visible Viewport Capture", "Browser", ToolAccessType.READ, "Capture visible WebView frame for local inspection.", emptyList(), "None", RiskTier.T0_READ_ONLY, false),
        ToolDefinition("browser_close", "Browser Close Tab", "Browser", ToolAccessType.WRITE, "Close active or specified browser tab cleanly.", listOf(ToolParamSpec("tabId", "string", false, "Tab ID")), "None", RiskTier.T1_LOCAL_REVERSIBLE, false),

        // --- Scoped SAF File Manager Tools ---
        ToolDefinition("file_list", "SAF Browse / List Files", "Files (SAF)", ToolAccessType.READ, "List documents inside user-authorized Storage Access Framework folder.", listOf(ToolParamSpec("workspaceId", "string", true, "Authorized workspace ID")), "SAF Persistable URI", RiskTier.T0_READ_ONLY, false),
        ToolDefinition("file_search", "SAF Search & Filter Files", "Files (SAF)", ToolAccessType.READ, "Search files inside SAF workspace by name or MIME type.", listOf(ToolParamSpec("workspaceId", "string", true, "Workspace ID"), ToolParamSpec("query", "string", true, "Name filter")), "SAF Persistable URI", RiskTier.T0_READ_ONLY, false),
        ToolDefinition("file_read", "SAF Read Text / Preview", "Files (SAF)", ToolAccessType.READ, "Read document text inside authorized SAF workspace.", listOf(ToolParamSpec("uri", "string", true, "SAF document URI")), "SAF Persistable URI", RiskTier.T0_READ_ONLY, false),
        ToolDefinition("file_write", "SAF Create / Edit File", "Files (SAF)", ToolAccessType.WRITE, "Create or edit text file inside SAF workspace with SHA-256 verification.", listOf(ToolParamSpec("workspaceId", "string", true, "Workspace ID"), ToolParamSpec("fileName", "string", true, "File name"), ToolParamSpec("content", "string", true, "File text")), "SAF Persistable URI", RiskTier.T1_LOCAL_REVERSIBLE, false),
        ToolDefinition("file_rename_move", "SAF Rename / Copy / Move", "Files (SAF)", ToolAccessType.WRITE, "Rename, copy, or move documents across authorized SAF folders.", listOf(ToolParamSpec("uri", "string", true, "Document URI"), ToolParamSpec("targetName", "string", true, "Target name")), "SAF Persistable URI + Confirm", RiskTier.T2_EXTERNAL_CONFIRMABLE, true),
        ToolDefinition("file_delete", "SAF Delete Document", "Files (SAF)", ToolAccessType.WRITE, "Delete a user-selected document inside SAF workspace after confirmation.", listOf(ToolParamSpec("uri", "string", true, "Document URI")), "SAF Persistable URI + Confirm", RiskTier.T3_HIGH_RISK_OR_PROHIBITED, true),

        // --- Markdown Skills Engine Tools ---
        ToolDefinition("skill_list", "List Markdown Skills", "Skills", ToolAccessType.READ, "Read all built-in and user-created SKILL.md workflows.", emptyList(), "App Local Room DB", RiskTier.T0_READ_ONLY, false),
        ToolDefinition("skill_save", "Create / Edit SKILL.md", "Skills", ToolAccessType.WRITE, "Create, validate, version, or update a Markdown SKILL.md workflow.", listOf(ToolParamSpec("slug", "string", true, "Skill identifier"), ToolParamSpec("markdown", "string", true, "Valid SKILL.md text")), "App Local Room DB", RiskTier.T1_LOCAL_REVERSIBLE, false),
        ToolDefinition("skill_run", "Execute Verified Skill", "Skills", ToolAccessType.AGENT, "Run validated SKILL.md steps through allowlisted tools with verification.", listOf(ToolParamSpec("slug", "string", true, "Skill slug")), "Skill Declared Tools", RiskTier.T2_EXTERNAL_CONFIRMABLE, true),

        // --- Memory, Voice, Offline AI & MCP ---
        ToolDefinition("memory_query", "Search Memory Core", "Memory", ToolAccessType.READ, "Search unified Room memories across online & offline conversations.", listOf(ToolParamSpec("query", "string", false, "Search filter")), "Local Room DB", RiskTier.T0_READ_ONLY, false),
        ToolDefinition("memory_write", "Save / Update Memory", "Memory", ToolAccessType.WRITE, "Persist non-sensitive user facts/preferences to local-first Room DB.", listOf(ToolParamSpec("fact", "string", true, "Memory text")), "Local Room DB", RiskTier.T1_LOCAL_REVERSIBLE, false),
        ToolDefinition("memory_delete", "Forget / Delete Memory", "Memory", ToolAccessType.WRITE, "Erase specific memories after user confirmation.", listOf(ToolParamSpec("id", "number", true, "Memory row ID")), "Local Room DB + Confirm", RiskTier.T3_HIGH_RISK_OR_PROHIBITED, true),
        ToolDefinition("voice_listen_speak", "Voice STT / TTS Pipeline", "Voice", ToolAccessType.AGENT, "Capture voice command or speak reply via local Vosk/Android TTS or Gemini Live.", listOf(ToolParamSpec("action", "string", true, "start_listen | speak | stop")), "RECORD_AUDIO", RiskTier.T1_LOCAL_REVERSIBLE, false, availabilityResolver = hasMic),
        ToolDefinition("voice_clone_library", "Manage Voice Library", "Voice", ToolAccessType.WRITE, "Manage consented BYOK ElevenLabs voices & Android offline TTS packs.", listOf(ToolParamSpec("action", "string", true, "list | preview | select")), "Keystore (BYOK) + Consent", RiskTier.T2_EXTERNAL_CONFIRMABLE, true),
        ToolDefinition("mcp_hub_dispatch", "Android & Desktop MCP Hub", "MCP", ToolAccessType.AGENT, "Manage LAN PIN pairing, desktop MCP server targets, and scope revocation.", listOf(ToolParamSpec("action", "string", true, "status | pair | revoke")), "LAN Opt-In + PIN Auth", RiskTier.T2_EXTERNAL_CONFIRMABLE, true),

        // --- Real-Time Ubuntu Companion Agent ---
        ToolDefinition(
            toolId = "ubuntu_resources",
            title = "Ubuntu System Resources",
            category = "Ubuntu Agent",
            accessType = ToolAccessType.READ,
            description = "Read measured CPU cores, load average, RAM, disk, uptime, and thermal state from paired Ubuntu agent.",
            parameters = emptyList(),
            requiredPermission = "Paired LAN Ubuntu Agent + Auth Token",
            riskTier = RiskTier.T0_READ_ONLY,
            requiresConfirmation = false
        ),
        ToolDefinition(
            toolId = "ubuntu_dir_list",
            title = "Ubuntu Directory Browser",
            category = "Ubuntu Agent",
            accessType = ToolAccessType.READ,
            description = "List directories and file metadata inside the workspace-jailed Ubuntu companion root.",
            parameters = listOf(ToolParamSpec("path", "string", false, "Relative workspace directory path")),
            requiredPermission = "Paired LAN Ubuntu Agent + Auth Token",
            riskTier = RiskTier.T0_READ_ONLY,
            requiresConfirmation = false
        ),
        ToolDefinition(
            toolId = "ubuntu_file_read",
            title = "Ubuntu Read Workspace File",
            category = "Ubuntu Agent",
            accessType = ToolAccessType.READ,
            description = "Read file contents with SHA-256 verification inside Ubuntu workspace jail.",
            parameters = listOf(ToolParamSpec("path", "string", true, "Relative file path inside workspace")),
            requiredPermission = "Paired LAN Ubuntu Agent + Auth Token",
            riskTier = RiskTier.T0_READ_ONLY,
            requiresConfirmation = false
        ),
        ToolDefinition(
            toolId = "ubuntu_file_write",
            title = "Ubuntu Write / Delete File",
            category = "Ubuntu Agent",
            accessType = ToolAccessType.WRITE,
            description = "Write (SHA-256 verified) or delete files inside Ubuntu workspace after explicit user confirmation.",
            parameters = listOf(
                ToolParamSpec("path", "string", true, "Relative file path inside workspace"),
                ToolParamSpec("content", "string", false, "Text content to write")
            ),
            requiredPermission = "Paired LAN Ubuntu Agent + Confirm",
            riskTier = RiskTier.T2_EXTERNAL_CONFIRMABLE,
            requiresConfirmation = true
        ),
        ToolDefinition(
            toolId = "ubuntu_process_manage",
            title = "Ubuntu Process Manager",
            category = "Ubuntu Agent",
            accessType = ToolAccessType.AGENT,
            description = "Inspect running Ubuntu processes or send SIGTERM/SIGSTOP/SIGCONT/SIGKILL after security confirmation.",
            parameters = listOf(
                ToolParamSpec("pid", "number", false, "Target PID"),
                ToolParamSpec("signal", "string", false, "SIGTERM | SIGKILL | SIGSTOP | SIGCONT")
            ),
            requiredPermission = "Paired LAN Ubuntu Agent + Privileged Confirm",
            riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
            requiresConfirmation = true
        ),
        ToolDefinition(
            toolId = "ubuntu_terminal_exec",
            title = "Ubuntu Terminal Command",
            category = "Ubuntu Agent",
            accessType = ToolAccessType.AGENT,
            description = "Execute shell commands on paired Ubuntu host with security classification, privileged gates, and audit logging.",
            parameters = listOf(
                ToolParamSpec("command", "string", true, "Shell command to run"),
                ToolParamSpec("cwd", "string", false, "Relative workspace working directory")
            ),
            requiredPermission = "Paired LAN Ubuntu Agent + T2/T3 Security Gate",
            riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
            requiresConfirmation = true
        ),

        // --- Cloudflare Image Studio, Offline LiteRT-LM & Opt-In Termux Bridge ---
        ToolDefinition(
            toolId = "generate_image",
            title = "Cloudflare AI Image Generator",
            category = "Image Studio",
            accessType = ToolAccessType.WRITE,
            description = "Generate high-resolution PNG images using BYOK Cloudflare Workers AI (FLUX.1 Schnell / SDXL).",
            parameters = listOf(
                ToolParamSpec("prompt", "string", true, "Detailed image description"),
                ToolParamSpec("modelId", "string", false, "Cloudflare Workers AI model ID")
            ),
            requiredPermission = "INTERNET + Cloudflare Keystore BYOK",
            riskTier = RiskTier.T1_LOCAL_REVERSIBLE,
            requiresConfirmation = false,
            supportsOffline = false,
            availabilityResolver = requiresPublicNet
        ),
        ToolDefinition(
            toolId = "offline_model_status",
            title = "Offline LiteRT-LM Status",
            category = "Offline AI",
            accessType = ToolAccessType.READ,
            description = "Inspect device RAM/disk/thermal compatibility and active LiteRT-LM local runtime state.",
            parameters = emptyList(),
            requiredPermission = "None (Local System APIs)",
            riskTier = RiskTier.T0_READ_ONLY,
            requiresConfirmation = false
        ),
        ToolDefinition(
            toolId = "termux_bridge_exec",
            title = "Termux Proot Bridge Command",
            category = "Termux Bridge",
            accessType = ToolAccessType.AGENT,
            description = "Run an allowlisted command via opt-in loopback Termux/proot bridge with directory jail and T2 confirmation.",
            parameters = listOf(
                ToolParamSpec("command", "string", true, "get_system_info | list_project_files | read_project_file | check_service_status | run_approved_script"),
                ToolParamSpec("arg", "string", false, "Relative path or script identifier")
            ),
            requiredPermission = "Opt-In Loopback Bridge + Keystore Token + Confirm",
            riskTier = RiskTier.T2_EXTERNAL_CONFIRMABLE,
            requiresConfirmation = true
        )
    )

    fun getAllTools(): List<ToolDefinition> = registeredTools

    fun getDynamicToolCount(): Int = registeredTools.size

    fun filterTools(accessFilter: String, query: String): List<ToolDefinition> {
        val filterUpper = accessFilter.trim().uppercase()
        val q = query.trim().lowercase()
        return registeredTools.filter { tool ->
            val matchesTab = when (filterUpper) {
                "READ" -> tool.accessType == ToolAccessType.READ
                "WRITE" -> tool.accessType == ToolAccessType.WRITE || tool.accessType == ToolAccessType.AGENT
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                tool.title.lowercase().contains(q) ||
                tool.toolId.lowercase().contains(q) ||
                tool.category.lowercase().contains(q) ||
                tool.description.lowercase().contains(q)
            matchesTab && matchesQuery
        }
    }

    fun inspectAll(context: Context): List<ToolInspectRecord> {
        val logs = _executionLogs.value
        return registeredTools.map { def ->
            val toolLogs = logs.filter { it.toolId == def.toolId }
            val latest = toolLogs.firstOrNull()
            ToolInspectRecord(
                definition = def,
                availability = def.availabilityResolver(context),
                totalRuns = toolLogs.size,
                errorCount = toolLogs.count { !it.status.equals("SUCCESS", ignoreCase = true) },
                lastStatus = latest?.status ?: "NEVER_RUN",
                lastSummary = latest?.summary ?: "No executions recorded yet",
                lastRunMs = latest?.timestampMs ?: 0L
            )
        }
    }

    suspend fun recordExecution(
        dao: ToolExecutionLogDao?,
        toolId: String,
        success: Boolean,
        summary: String,
        errorMessage: String = "",
        durationMs: Long = 0L
    ) {
        val entry = ToolExecutionLogEntity(
            toolId = toolId,
            status = if (success) "SUCCESS" else "ERROR",
            summary = summary.take(300),
            errorMessage = errorMessage.take(300),
            durationMs = durationMs.coerceAtLeast(0L),
            timestampMs = System.currentTimeMillis()
        )
        _executionLogs.value = (listOf(entry) + _executionLogs.value).take(200)
        try {
            dao?.insertLog(entry)
        } catch (_: Exception) {
        }
    }

    fun toToolsJson(context: Context): JSONObject {
        val records = inspectAll(context)
        val arr = JSONArray()
        records.forEach { rec ->
            val d = rec.definition
            val paramsArr = JSONArray()
            d.parameters.forEach { p ->
                paramsArr.put(JSONObject().apply {
                    put("name", p.name)
                    put("type", p.type)
                    put("required", p.required)
                    put("description", p.description)
                })
            }
            arr.put(JSONObject().apply {
                put("toolId", d.toolId)
                put("title", d.title)
                put("category", d.category)
                put("accessType", d.accessType.badge)
                put("description", d.description)
                put("parameters", paramsArr)
                put("requiredPermission", d.requiredPermission)
                put("riskTier", d.riskTier.code)
                put("requiresConfirmation", d.requiresConfirmation)
                put("supportsOffline", d.supportsOffline)
                put("supportsOnline", d.supportsOnline)
                put("availability", rec.availability.label)
                put("totalRuns", rec.totalRuns)
                put("errorCount", rec.errorCount)
                put("lastStatus", rec.lastStatus)
                put("lastSummary", rec.lastSummary)
                put("lastRunMs", rec.lastRunMs)
            })
        }
        return JSONObject().apply {
            put("totalCount", registeredTools.size)
            put("readCount", registeredTools.count { it.accessType == ToolAccessType.READ })
            put("writeCount", registeredTools.count { it.accessType != ToolAccessType.READ })
            put("tools", arr)
        }
    }
}
