package heading.ai.ztra

import android.app.Application
import heading.ai.ztra.agent.AgentOrchestrator
import heading.ai.ztra.agent.ExecutionVerifier
import heading.ai.ztra.agent.TaskMemory
import heading.ai.ztra.agent.TaskPlanner
import heading.ai.ztra.agent.TaskReportGenerator
import heading.ai.ztra.agent.ToolExecutor
import heading.ai.ztra.agent.UserConfirmationManager
import heading.ai.ztra.ai.offline.DeviceCapabilityManager
import heading.ai.ztra.ai.offline.LocalModelManager
import heading.ai.ztra.audio.VoiceLibraryManager
import heading.ai.ztra.audio.VoskModelManager
import heading.ai.ztra.audio.voice.VoiceEngineCoordinator
import heading.ai.ztra.automation.accessibility.HeadingAccessibilityService
import heading.ai.ztra.automation.browser.HeadingBrowserController
import heading.ai.ztra.automation.command.CommandExecutor
import heading.ai.ztra.automation.contacts.ContactResolver
import heading.ai.ztra.automation.device.ControlledAutoClicker
import heading.ai.ztra.automation.device.PointerOverlayController
import heading.ai.ztra.automation.phone.PhoneControlManager
import heading.ai.ztra.automation.skills.SkillManager
import heading.ai.ztra.automation.task.HeadingBackgroundTaskManager
import heading.ai.ztra.automation.task.TaskExecutionStore
import heading.ai.ztra.automation.whatsapp.WhatsAppAssistant
import heading.ai.ztra.automation.youtube.YouTubeAutomationManager
import heading.ai.ztra.data.memory.MemoryDatabase
import heading.ai.ztra.data.memory.MemoryManager
import heading.ai.ztra.data.memory.MemoryRepository
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.YouTubePreferences
import heading.ai.ztra.data.repository.ChatRepository
import heading.ai.ztra.device.DeviceTelemetryManager
import heading.ai.ztra.device.HardwareCapabilityRegistry
import heading.ai.ztra.mcp.DesktopCompanionClient
import heading.ai.ztra.mcp.TermuxBridgeManager
import heading.ai.ztra.mcp.UbuntuAgentManager
import heading.ai.ztra.network.image.CloudflareImageClient
import heading.ai.ztra.network.provider.LiteRtLmProvider
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.offline.HeadingFileShareManager
import heading.ai.ztra.offline.SafWorkspaceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class HeadingApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var preferences: AppPreferences
        private set

    lateinit var chatRepository: ChatRepository
        private set

    lateinit var memoryDatabase: MemoryDatabase
        private set

    lateinit var memoryRepository: MemoryRepository
        private set

    lateinit var memoryManager: MemoryManager
        private set

    lateinit var youTubePreferences: YouTubePreferences
        private set

    lateinit var youTubeAutomationManager: YouTubeAutomationManager
        private set

    lateinit var contactResolver: ContactResolver
        private set

    lateinit var phoneControlManager: PhoneControlManager
        private set

    lateinit var whatsAppAssistant: WhatsAppAssistant
        private set

    lateinit var commandExecutor: CommandExecutor
        private set

    lateinit var taskExecutionStore: TaskExecutionStore
        private set

    lateinit var safWorkspaceManager: SafWorkspaceManager
        private set

    lateinit var skillManager: SkillManager
        private set

    lateinit var voiceLibraryManager: VoiceLibraryManager
        private set

    lateinit var pointerOverlayController: PointerOverlayController
        private set

    lateinit var controlledAutoClicker: ControlledAutoClicker
        private set

    lateinit var headingBrowserController: HeadingBrowserController
        private set

    lateinit var desktopCompanionClient: DesktopCompanionClient
        private set

    lateinit var ubuntuAgentManager: UbuntuAgentManager
        private set

    lateinit var voiceEngineCoordinator: VoiceEngineCoordinator
        private set

    lateinit var userConfirmationManager: UserConfirmationManager
        private set

    lateinit var toolExecutor: ToolExecutor
        private set

    lateinit var taskReportGenerator: TaskReportGenerator
        private set

    lateinit var agentOrchestrator: AgentOrchestrator
        private set

    lateinit var fileShareManager: HeadingFileShareManager
        private set

    lateinit var hardwareCapabilityRegistry: HardwareCapabilityRegistry
        private set

    lateinit var backgroundTaskManager: HeadingBackgroundTaskManager
        private set

    lateinit var deviceCapabilityManager: DeviceCapabilityManager
        private set

    lateinit var localModelManager: LocalModelManager
        private set

    lateinit var liteRtLmProvider: LiteRtLmProvider
        private set

    lateinit var cloudflareImageClient: CloudflareImageClient
        private set

    lateinit var termuxBridgeManager: TermuxBridgeManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        preferences = AppPreferences(this)
        chatRepository = ChatRepository(preferences)

        // Memory System
        memoryDatabase = MemoryDatabase.getInstance(this)
        memoryRepository = MemoryRepository(memoryDatabase.memoryDao())
        memoryManager = MemoryManager(memoryRepository, preferences, chatRepository, appScope)

        // Expanded Workspaces, Skills, Voice, Pointer, Auto-Clicker & Browser Systems
        taskExecutionStore = TaskExecutionStore(this)
        safWorkspaceManager = SafWorkspaceManager(this, preferences)
        skillManager = SkillManager(
            context = this,
            skillDao = memoryDatabase.skillDao(),
            toolLogDao = memoryDatabase.toolExecutionLogDao(),
            memoryManager = memoryManager,
            telemetryManager = DeviceTelemetryManager(this),
            safWorkspaceManager = safWorkspaceManager,
            toolExecutorProvider = { if (::toolExecutor.isInitialized) toolExecutor else null }
        )
        voiceLibraryManager = VoiceLibraryManager(
            context = this,
            preferences = preferences,
            voiceProfileDao = memoryDatabase.voiceProfileDao()
        )
        pointerOverlayController = PointerOverlayController(this).also {
            it.setCursorEnabled(preferences.automationCursorEnabled)
        }
        controlledAutoClicker = ControlledAutoClicker(
            dispatchTap = { x, y -> HeadingAccessibilityService.instance?.dispatchCoordinateTap(x, y) ?: false },
            foregroundPackageProvider = { HeadingAccessibilityService.instance?.currentForegroundPackage() }
        )
        headingBrowserController = HeadingBrowserController()
        desktopCompanionClient = DesktopCompanionClient(preferences)
        ubuntuAgentManager = UbuntuAgentManager(
            companionClient = desktopCompanionClient,
            preferences = preferences,
            toolLogDao = memoryDatabase.toolExecutionLogDao(),
            scope = appScope
        )

        // Automation Systems
        youTubePreferences = YouTubePreferences(this)
        youTubeAutomationManager = YouTubeAutomationManager(this, youTubePreferences)
        contactResolver = ContactResolver(this)
        phoneControlManager = PhoneControlManager(this, contactResolver)
        whatsAppAssistant = WhatsAppAssistant(this, contactResolver)

        // Command Engine
        commandExecutor = CommandExecutor(
            phoneManager = phoneControlManager,
            youtubeManager = youTubeAutomationManager,
            whatsappAssistant = whatsAppAssistant,
            memoryManager = memoryManager
        )

        voiceEngineCoordinator = VoiceEngineCoordinator(this, preferences).also {
            it.initialize()
        }

        userConfirmationManager = UserConfirmationManager()
        taskReportGenerator = TaskReportGenerator(
            reportDao = memoryDatabase.taskReportDao(),
            scope = appScope
        ).also {
            it.attachDao(memoryDatabase.taskReportDao())
        }
        fileShareManager = HeadingFileShareManager(this, preferences)
        hardwareCapabilityRegistry = HardwareCapabilityRegistry(this, preferences.secretStorage)
        backgroundTaskManager = HeadingBackgroundTaskManager(this)
        deviceCapabilityManager = DeviceCapabilityManager(this)
        localModelManager = LocalModelManager(
            context = this,
            dao = memoryDatabase.localModelDao(),
            capabilityManager = deviceCapabilityManager
        )
        liteRtLmProvider = LiteRtLmProvider(
            context = this,
            capabilityManager = deviceCapabilityManager
        ).also {
            ProviderRouter.instance.registerOfflineProvider(it)
        }
        cloudflareImageClient = CloudflareImageClient(
            context = this,
            secretStorage = preferences.secretStorage,
            usageDao = memoryDatabase.usageRecordDao()
        )
        termuxBridgeManager = TermuxBridgeManager(
            context = this,
            preferences = preferences
        )

        toolExecutor = ToolExecutor(
            context = this,
            confirmationManager = userConfirmationManager,
            telemetryManager = DeviceTelemetryManager(this),
            memoryManager = memoryManager,
            safWorkspaceManager = safWorkspaceManager,
            browserController = headingBrowserController,
            toolLogDao = memoryDatabase.toolExecutionLogDao(),
            fileShareManager = fileShareManager,
            backgroundTaskManager = backgroundTaskManager,
            hardwareCapabilityRegistry = hardwareCapabilityRegistry,
            cloudflareImageClient = cloudflareImageClient,
            termuxBridgeManager = termuxBridgeManager
        )
        heading.ai.ztra.mcp.McpHubManager.getInstance(this, preferences).apply {
            attachToolExecutor(toolExecutor)
            setDesktopClaimListener { req, resolvedUrl ->
                ubuntuAgentManager.registerClaimedDesktopDevice(
                    deviceId = req.deviceId,
                    name = req.deviceName,
                    baseUrl = resolvedUrl,
                    os = req.osName,
                    sessionType = req.sessionType,
                    desktopToken = req.desktopToken,
                    capabilities = req.capabilities
                ).map { it.baseUrl }
            }
        }
        agentOrchestrator = AgentOrchestrator(
            planner = TaskPlanner(),
            toolExecutor = toolExecutor,
            verifier = ExecutionVerifier(),
            taskMemory = TaskMemory(taskExecutionStore, memoryRepository),
            reportGenerator = taskReportGenerator
        )

        VoskModelManager.init(this, CoroutineScope(Dispatchers.Default))
        appScope.launch(Dispatchers.IO) {
            skillManager.ensureBuiltInSkillsSeeded()
            voiceLibraryManager.ensureBuiltInVoicesSeeded()
            localModelManager.ensureCatalogSeeded()
            taskExecutionStore.reconcileInterruptedTask()
            backgroundTaskManager.reconcilePendingTasks()
        }
    }

    companion object {
        lateinit var instance: HeadingApp
            private set
    }
}

