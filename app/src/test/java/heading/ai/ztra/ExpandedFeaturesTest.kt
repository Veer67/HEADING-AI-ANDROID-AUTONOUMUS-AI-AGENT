package heading.ai.ztra

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.audio.VoiceLibraryManager
import heading.ai.ztra.automation.browser.HeadingBrowserController
import heading.ai.ztra.automation.device.AutoClickerConfig
import heading.ai.ztra.automation.device.AutoClickerStatus
import heading.ai.ztra.automation.device.ControlledAutoClicker
import heading.ai.ztra.automation.skills.SkillManager
import heading.ai.ztra.automation.skills.SkillParser
import heading.ai.ztra.automation.tools.HeadingToolRegistry
import heading.ai.ztra.automation.tools.ToolAccessType
import heading.ai.ztra.data.memory.MemoryDatabase
import heading.ai.ztra.data.memory.MemoryEntity
import heading.ai.ztra.data.memory.MemoryManager
import heading.ai.ztra.data.memory.MemoryRepository
import heading.ai.ztra.data.memory.VoiceProfileEntity
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.data.repository.ChatRepository
import heading.ai.ztra.device.DeviceTelemetryManager
import heading.ai.ztra.mcp.McpHubManager
import heading.ai.ztra.offline.SafWorkspaceManager
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExpandedFeaturesTest {

    @Test
    fun toolRegistry_countsReadWriteAgent_andFiltersSearch() {
        val all = HeadingToolRegistry.getAllTools()
        assertEquals(57, all.size)
        assertEquals(all.size, HeadingToolRegistry.getDynamicToolCount())

        val read = HeadingToolRegistry.filterTools("READ", "")
        val write = HeadingToolRegistry.filterTools("WRITE", "")
        assertEquals(19, read.size)
        assertEquals(38, write.size)
        assertEquals(all.size, read.size + write.size)
        assertTrue(read.all { it.accessType == ToolAccessType.READ })
        assertTrue(write.all { it.accessType == ToolAccessType.WRITE || it.accessType == ToolAccessType.AGENT })

        val browserSearch = HeadingToolRegistry.filterTools("ALL", "browser_")
        assertEquals(12, browserSearch.size)

        val ubuntuSearch = HeadingToolRegistry.filterTools("ALL", "ubuntu_")
        assertEquals(6, ubuntuSearch.size)
    }

    @Test
    fun controlledAutoClicker_enforcesBoundsAndEmergencyStop() {
        val clicker = ControlledAutoClicker(
            dispatchTap = { _, _ -> true },
            foregroundPackageProvider = { "com.example.reader" }
        )

        val unconfirmed = clicker.start(
            AutoClickerConfig(100f, 200f, 500L, 5, 5_000L),
            userConfirmed = false
        )
        assertTrue(unconfirmed.isFailure)

        val tooFast = clicker.start(
            AutoClickerConfig(100f, 200f, 50L, 5, 5_000L),
            userConfirmed = true
        )
        assertTrue(tooFast.isFailure)

        val tooMany = clicker.start(
            AutoClickerConfig(100f, 200f, 500L, 150, 5_000L),
            userConfirmed = true
        )
        assertTrue(tooMany.isFailure)

        val started = clicker.start(
            AutoClickerConfig(100f, 200f, 500L, 10, 5_000L),
            userConfirmed = true
        )
        assertTrue(started.isSuccess)
        assertTrue(clicker.state.value.activeIndicatorVisible)

        clicker.emergencyStop()
        assertEquals(AutoClickerStatus.STOPPED, clicker.state.value.status)
        assertFalse(clicker.state.value.activeIndicatorVisible)
    }

    @Test
    fun browserController_blocksUnsafeSchemesOfflineMode_andPasswordFields() {
        val browser = HeadingBrowserController()

        assertTrue(browser.validateUrl("file:///etc/passwd", NetworkMode.ONLINE_ALLOWED).isFailure)
        assertTrue(browser.validateUrl("javascript:alert(1)", NetworkMode.ONLINE_ALLOWED).isFailure)
        assertTrue(browser.validateUrl("https://example.com", NetworkMode.OFFLINE_ONLY).isFailure)

        val opened = browser.openTab("https://example.com", mode = NetworkMode.ONLINE_ALLOWED)
        assertTrue(opened.isSuccess)
        assertEquals(1, browser.session.value.tabs.size)

        val passwordAct = browser.buildDomActionScript("#password", "type", "mysecret")
        assertTrue(passwordAct.isFailure)
        assertNotNull(browser.session.value.pendingHandoffReason)
    }

    @Test
    fun skillParserAndManager_validateSandboxedExecution_andVersionRestore() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = MemoryDatabase.getInstance(context)
        val prefs = AppPreferences(context)
        val memRepo = MemoryRepository(db.memoryDao())
        memRepo.clearAll()
        val chatRepo = ChatRepository(prefs)
        val memManager = MemoryManager(memRepo, prefs, chatRepo, TestScope())
        val skillManager = SkillManager(
            context = context,
            skillDao = db.skillDao(),
            toolLogDao = db.toolExecutionLogDao(),
            memoryManager = memManager,
            telemetryManager = DeviceTelemetryManager(context),
            safWorkspaceManager = SafWorkspaceManager(context, prefs)
        )

        val badMarkdown = """
            ---
            name: Bad Skill
            tools: evil_exec
            ---
            # Bad Skill
            1. [evil_exec] Run arbitrary shell — Verify: done
        """.trimIndent()
        val invalid = SkillParser.parseAndValidate(badMarkdown)
        assertFalse(invalid.valid)

        skillManager.ensureBuiltInSkillsSeeded()
        val initialSkills = skillManager.listSkills()
        val initialCount = initialSkills.size
        assertTrue(initialCount >= 3)

        // NL draft builder returns preview without auto-saving to DB
        val draft = skillManager.generateDraftFromNaturalLanguage("Check battery and memory health")
        assertTrue(draft.valid)
        assertEquals(initialCount, skillManager.listSkills().size)

        // Explicit user-approved save + edit + version restore
        val savedV1 = skillManager.saveSkillMarkdown(draft.parsed!!.rawMarkdown, userApprovedSave = true).getOrThrow()
        assertEquals(1, savedV1.version)

        val v2Md = savedV1.markdownContent.replace("Check battery and memory health", "Updated Battery Health Description")
        val savedV2 = skillManager.saveSkillMarkdown(v2Md, changeNote = "v2 update", userApprovedSave = true).getOrThrow()
        assertEquals(2, savedV2.version)

        val versions = skillManager.getVersionHistory(savedV1.slug)
        assertTrue(versions.size >= 2)
        val v1Entry = versions.first { it.version == 1 }
        val restored = skillManager.restoreSkillVersion(savedV1.slug, v1Entry.id).getOrThrow()
        assertTrue(restored.markdownContent.contains("Check battery and memory health"))

        val execReport = skillManager.executeSkill("daily-device-health-check", userConfirmedExecution = true)
        assertEquals("COMPLETED", execReport.status)
        assertTrue(execReport.stepReports.isNotEmpty())
        assertEquals("VERIFIED_PASS", execReport.stepReports.first().status)

        skillManager.deleteSkill(savedV1.slug, userConfirmed = true)
        memRepo.clearAll()
    }

    @Test
    fun memoryRepositoryV2_handlesConflictsVersioningBatchDeleteAndFlush() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = MemoryDatabase.getInstance(context)
        val repo = MemoryRepository(db.memoryDao())
        repo.clearAll()

        val id1 = repo.saveMemory(
            rawText = "Build project HEADING safely",
            category = MemoryEntity.CATEGORY_PREFERENCES,
            key = "heading_pref",
            value = "Build project HEADING safely",
            projectScope = "HEADING",
            syncStatus = MemoryEntity.SYNC_STATUS_PENDING_SYNC
        )
        val beforeConflict = repo.getAllMemories().first { it.id == id1 }
        val staleRemoteTs = beforeConflict.updatedAt - 60_000L

        val appliedRemote = repo.mergeRemoteRecord(
            localId = id1,
            category = MemoryEntity.CATEGORY_PREFERENCES,
            key = "heading_pref",
            value = "Stale Cloud Text",
            rawText = "Stale Cloud Text",
            remoteVersion = 1,
            remoteUpdatedAt = staleRemoteTs,
            projectScope = "HEADING"
        )
        assertFalse("Newer local edit must be kept over stale remote record", appliedRemote)

        val afterConflict = repo.getSyncSummary()
        assertEquals(1, afterConflict.conflictKeptLocalCount)

        val id2 = repo.saveMemory("Second offline queued item", projectScope = "ZOTRA", syncStatus = MemoryEntity.SYNC_STATUS_PENDING_SYNC)
        val flushed = repo.flushPendingLocalQueueToSynced()
        assertTrue(flushed >= 1)

        val afterFlush = repo.getAllMemories().first { it.id == id2 }
        assertEquals(MemoryEntity.SYNC_STATUS_SYNCED, afterFlush.syncStatus)

        repo.updateMemory(afterFlush.copy(rawText = "Edited local item"))
        val bumped = repo.getAllMemories().first { it.id == id2 }
        assertTrue(bumped.version > afterFlush.version)

        val deletedCount = repo.deleteMemoriesByIds(listOf(id1, id2))
        assertEquals(2, deletedCount)
        assertEquals(0, repo.getAllMemories().size)
    }

    @Test
    fun voiceLibraryManager_fallsBackTransparentlyFromClonedVoiceInOfflineMode() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = MemoryDatabase.getInstance(context)
        val prefs = AppPreferences(context)
        val manager = VoiceLibraryManager(context, prefs, db.voiceProfileDao())

        manager.ensureBuiltInVoicesSeeded()
        db.voiceProfileDao().upsertProfile(
            VoiceProfileEntity(
                profileId = "el-custom-veer",
                displayName = "Veer Custom Voice",
                provider = "ELEVENLABS",
                remoteVoiceId = "el_voice_123",
                languageTag = "en-US",
                isCloned = true,
                offlineSupported = false,
                consentAcceptedAtMs = System.currentTimeMillis(),
                sampleDurationSec = 15
            )
        )

        val plan = manager.resolvePlaybackPlan(
            selectedProfileId = "el-custom-veer",
            networkMode = NetworkMode.OFFLINE_ONLY,
            isNetworkConnected = false
        )
        assertTrue(plan.fellBackToOfflineTts)
        assertEquals("ANDROID_OFFLINE", plan.effectiveProvider)
        assertTrue(plan.notice.contains("cloud-only", ignoreCase = true))

        manager.deleteVoiceProfile("el-custom-veer")
    }

    @Test
    fun mcpHub_supportsResourcesPrompts_andEnforcesRateLimit() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        val mcp = McpHubManager.getInstance(context, prefs)
        mcp.setEnabled(true)
        val pin = mcp.generatePairingPin()
        val token = mcp.approvePairing("Test Workstation", pin.pin, setOf("device_status")).getOrThrow()
        val clientId = mcp.pairedClients.value.last().clientId

        val resList = JSONObject(
            mcp.handleJsonRpcRequest(clientId, token, """{"jsonrpc":"2.0","id":1,"method":"resources/list"}""")
        )
        assertEquals(2, resList.getJSONObject("result").getJSONArray("resources").length())

        val resRead = JSONObject(
            mcp.handleJsonRpcRequest(clientId, token, """{"jsonrpc":"2.0","id":2,"method":"resources/read","params":{"uri":"heading://tools/catalog"}}""")
        )
        val catalogText = resRead.getJSONObject("result").getJSONArray("contents").getJSONObject(0).getString("text")
        assertEquals(HeadingToolRegistry.getDynamicToolCount(), JSONObject(catalogText).getInt("totalCount"))

        val promptsList = JSONObject(
            mcp.handleJsonRpcRequest(clientId, token, """{"jsonrpc":"2.0","id":3,"method":"prompts/list"}""")
        )
        assertEquals(2, promptsList.getJSONObject("result").getJSONArray("prompts").length())

        val promptGet = JSONObject(
            mcp.handleJsonRpcRequest(clientId, token, """{"jsonrpc":"2.0","id":4,"method":"prompts/get","params":{"name":"heading_safety_audit"}}""")
        )
        assertTrue(promptGet.has("result"))

        // Exhaust remaining 26 calls of 30/10s window, then verify rate limit error (-32008)
        for (i in 5..30) {
            mcp.handleJsonRpcRequest(clientId, token, """{"jsonrpc":"2.0","id":$i,"method":"prompts/list"}""")
        }
        val limited = JSONObject(
            mcp.handleJsonRpcRequest(clientId, token, """{"jsonrpc":"2.0","id":31,"method":"prompts/list"}""")
        )
        assertEquals(-32008, limited.getJSONObject("error").getInt("code"))

        mcp.revokeClient(clientId)
        mcp.setEnabled(false)
    }
}
