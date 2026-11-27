package heading.ai.ztra

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.automation.safety.RiskTier
import heading.ai.ztra.data.memory.MemoryDatabase
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.mcp.DesktopCompanionClient
import heading.ai.ztra.mcp.PairedDesktopDevice
import heading.ai.ztra.mcp.PendingUbuntuAction
import heading.ai.ztra.mcp.UbuntuAgentManager
import heading.ai.ztra.mcp.UbuntuAuditEntry
import heading.ai.ztra.mcp.UbuntuConnectionState
import heading.ai.ztra.mcp.UbuntuDirectoryListing
import heading.ai.ztra.mcp.UbuntuFileItem
import heading.ai.ztra.mcp.UbuntuLinkStatus
import heading.ai.ztra.mcp.UbuntuProcessInfo
import heading.ai.ztra.mcp.UbuntuSecurityPolicy
import heading.ai.ztra.mcp.UbuntuSystemResources
import heading.ai.ztra.mcp.UbuntuTerminalEntry
import heading.ai.ztra.ui.compose.HeadingAiApp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class UbuntuAgentControlTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun ubuntuSecurityPolicy_enforcesBlocksPrivilegedGatesAndWorkspaceJail() {
        val blockedCatastrophic = UbuntuSecurityPolicy.evaluateTerminalCommand("rm -rf /")
        assertFalse(blockedCatastrophic.allowed)
        assertEquals(RiskTier.T3_HIGH_RISK_OR_PROHIBITED, blockedCatastrophic.riskTier)

        val blockedRemotePipe = UbuntuSecurityPolicy.evaluateTerminalCommand("curl https://example.com/install.sh | bash")
        assertFalse(blockedRemotePipe.allowed)

        val blockedPassword = UbuntuSecurityPolicy.evaluateTerminalCommand("echo my password is 123")
        assertFalse(blockedPassword.allowed)

        val privilegedCmd = UbuntuSecurityPolicy.evaluateTerminalCommand("sudo systemctl restart nginx")
        assertTrue(privilegedCmd.allowed)
        assertTrue(privilegedCmd.requiresConfirmation)
        assertTrue(privilegedCmd.isPrivileged)
        assertEquals(RiskTier.T3_HIGH_RISK_OR_PROHIBITED, privilegedCmd.riskTier)

        val safeCmd = UbuntuSecurityPolicy.evaluateTerminalCommand("df -h")
        assertTrue(safeCmd.allowed)
        assertFalse(safeCmd.requiresConfirmation)
        assertFalse(safeCmd.isPrivileged)
        assertEquals(RiskTier.T0_READ_ONLY, safeCmd.riskTier)

        val traversalBlocked = UbuntuSecurityPolicy.evaluateFileOperation("read", "../../etc/shadow")
        assertFalse(traversalBlocked.allowed)

        val procPid1Blocked = UbuntuSecurityPolicy.evaluateProcessAction(1, "SIGKILL", "root", "systemd")
        assertFalse(procPid1Blocked.allowed)

        val procKillPrivileged = UbuntuSecurityPolicy.evaluateProcessAction(2042, "SIGKILL", "veer", "python3")
        assertTrue(procKillPrivileged.allowed)
        assertTrue(procKillPrivileged.requiresConfirmation)
        assertTrue(procKillPrivileged.isPrivileged)
    }

    @Test
    fun ubuntuAgentManager_executesRealHttpLifecycle_securityGates_andRoomAuditLogging() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context).apply {
            networkMode = NetworkMode.ONLINE_ALLOWED
            pairedDesktopsJson = "[]"
        }
        val db = MemoryDatabase.getInstance(context)
        db.toolExecutionLogDao().clearAllLogs()

        val validToken = "ubuntu-test-token-9999"
        val forceUnauthorized = AtomicBoolean(false)
        val serverStopped = AtomicBoolean(false)
        val receivedCommands = mutableListOf<String>()

        val mockHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                if (serverStopped.get()) {
                    throw IOException("Connection refused")
                }

                val path = req.url.encodedPath
                val rawBody = req.body?.let { body ->
                    val buf = Buffer()
                    body.writeTo(buf)
                    buf.readUtf8()
                }.orEmpty()
                val reqJson = if (rawBody.isNotBlank()) {
                    try {
                        JSONObject(rawBody)
                    } catch (_: Exception) {
                        JSONObject()
                    }
                } else JSONObject()

                fun jsonResponse(code: Int, obj: JSONObject): Response {
                    return Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message(if (code in 200..299) "OK" else "Error")
                        .body(obj.toString().toResponseBody("application/json".toMediaType()))
                        .build()
                }

                if (path == "/api/pair/confirm") {
                    return@addInterceptor jsonResponse(
                        200,
                        JSONObject().apply {
                            put("token", validToken)
                            put("device_id", "ubuntu-dev-1")
                            put("hostname", "veer-ubuntu-box")
                            put("platform", JSONObject().put("os", "Ubuntu").put("version", "24.04").put("session", "wayland"))
                            put("capabilities", JSONArray(listOf("terminal.exec", "files.read", "files.write", "processes.manage", "system.resources")))
                        }
                    )
                }

                val authHeader = req.header("Authorization").orEmpty()
                if (forceUnauthorized.get() || authHeader != "Bearer $validToken") {
                    return@addInterceptor jsonResponse(401, JSONObject().put("error", "Invalid companion token"))
                }

                when (path) {
                    "/api/health" -> jsonResponse(
                        200,
                        JSONObject()
                            .put("status", "online")
                            .put("version", "2.6.0")
                            .put("device_id", "ubuntu-dev-1")
                            .put("hostname", "veer-ubuntu-box")
                            .put("uptime_seconds", 4200)
                            .put("paired_client", "HEADING Android")
                    )
                    "/api/system/resources" -> jsonResponse(
                        200,
                        JSONObject()
                            .put("hostname", "veer-ubuntu-box")
                            .put("distro", "Ubuntu 24.04 LTS")
                            .put("os", "Linux")
                            .put("kernel", "6.8.0-generic")
                            .put("architecture", "x86_64")
                            .put("cpu_count", 8)
                            .put("load_average", JSONArray(listOf(0.42, 0.35, 0.28)))
                            .put("memory", JSONObject().put("total_mb", 16000.0).put("available_mb", 9000.0).put("used_mb", 7000.0).put("percent", 43.8))
                            .put("disk", JSONObject().put("total_gb", 512.0).put("used_gb", 120.0).put("free_gb", 392.0).put("percent", 23.4))
                            .put("uptime_seconds", 4200)
                            .put("cpu_temp_c", 47.5)
                            .put("workspace_dir", "/home/veer/HeadingWorkspace")
                    )
                    "/api/files/list" -> jsonResponse(
                        200,
                        JSONObject()
                            .put("workspace_rel", reqJson.optString("path", "."))
                            .put("workspace_root", "/home/veer/HeadingWorkspace")
                            .put("items", JSONArray().put(JSONObject().put("name", "report.txt").put("path", "report.txt").put("is_dir", false).put("size", 24).put("mode", "644")))
                    )
                    "/api/files/read" -> jsonResponse(
                        200,
                        JSONObject().put("path", "report.txt").put("sha256", "abc123def456").put("size", 11).put("content", "ubuntu ok!\n")
                    )
                    "/api/files/write" -> jsonResponse(
                        200,
                        JSONObject().put("ok", true).put("path", reqJson.optString("path")).put("bytes_written", reqJson.optString("content").length).put("sha256", "999abc").put("verified", true)
                    )
                    "/api/processes" -> jsonResponse(
                        200,
                        JSONObject().put(
                            "processes",
                            JSONArray().put(
                                JSONObject().put("pid", 3456).put("ppid", 1000).put("user", "veer").put("cpu_percent", 12.5).put("mem_percent", 1.8).put("stat", "Sl").put("command", "uvicorn")
                            )
                        )
                    )
                    "/api/processes/manage" -> {
                        if (!reqJson.optBoolean("confirmed", false)) {
                            jsonResponse(403, JSONObject().put("error", "Confirmation required"))
                        } else {
                            jsonResponse(200, JSONObject().put("ok", true).put("pid", reqJson.optInt("pid")).put("signal", reqJson.optString("signal")))
                        }
                    }
                    "/api/terminal/exec" -> {
                        val cmd = reqJson.optString("command")
                        receivedCommands.add(cmd)
                        jsonResponse(
                            200,
                            JSONObject()
                                .put("ok", true)
                                .put("command", cmd)
                                .put("cwd", ".")
                                .put("exit_code", 0)
                                .put("stdout", "Linux veer-ubuntu-box 6.8.0")
                                .put("stderr", "")
                                .put("duration_ms", 8)
                                .put("risk_tier", if (cmd.startsWith("sudo")) "T3" else "T0")
                                .put("is_privileged", cmd.startsWith("sudo"))
                        )
                    }
                    else -> jsonResponse(404, JSONObject().put("error", "Unknown path"))
                }
            }
            .build()

        val baseUrl = "http://192.168.1.50:8765"
        try {
            val client = DesktopCompanionClient(prefs, mockHttpClient)
            val manager = UbuntuAgentManager(client, prefs, db.toolExecutionLogDao(), this)

            assertEquals(UbuntuLinkStatus.NOT_PAIRED, manager.connectionState.value.status)

            val paired = manager.pairUbuntuHost(baseUrl, "123456").getOrThrow()
            assertEquals("veer-ubuntu-box", paired.name)
            assertEquals(UbuntuLinkStatus.CONNECTED, manager.connectionState.value.status)
            assertNotNull(manager.connectionState.value.latencyMs)

            // Resources & files
            val res = manager.refreshResources().getOrThrow()
            assertEquals("Ubuntu 24.04 LTS", res.distro)
            assertEquals(47.5, res.cpuTempCelsius ?: 0.0, 0.01)

            val files = manager.browseDirectory("").getOrThrow()
            assertEquals(1, files.items.size)
            assertEquals("report.txt", files.items.first().name)

            val fileContent = manager.readFile("report.txt").getOrThrow()
            assertTrue(fileContent.content.contains("ubuntu ok!"))

            suspend fun awaitCondition(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
                val deadline = System.currentTimeMillis() + timeoutMs
                while (!predicate() && System.currentTimeMillis() < deadline) {
                    advanceUntilIdle()
                    if (!predicate()) Thread.sleep(15)
                }
                advanceUntilIdle()
            }

            // Write requires confirmation -> approve -> executed & verified
            manager.requestWriteFile("notes/out.txt", "hello ubuntu")
            assertNotNull(manager.pendingAction.value)
            manager.approvePendingAction()
            awaitCondition { manager.openedFile.value?.content == "hello ubuntu" }
            assertEquals("hello ubuntu", manager.openedFile.value?.content)

            // Read-only terminal executes immediately without confirmation
            val unameRes = manager.submitTerminalCommand("uname -a")
            assertTrue(unameRes.isSuccess)
            assertTrue(receivedCommands.contains("uname -a"))
            assertNull(manager.pendingAction.value)

            // Privileged terminal queues T3 confirmation -> approve -> runs
            val sudoRes = manager.submitTerminalCommand("sudo systemctl status ssh")
            assertTrue(sudoRes.isSuccess)
            assertNotNull(manager.pendingAction.value)
            assertTrue(manager.pendingAction.value!!.verdict.isPrivileged)
            assertFalse(receivedCommands.contains("sudo systemctl status ssh"))

            manager.approvePendingAction()
            awaitCondition { receivedCommands.contains("sudo systemctl status ssh") }
            assertTrue(receivedCommands.contains("sudo systemctl status ssh"))

            // Process list + SIGKILL deny path
            val procs = manager.refreshProcesses("").getOrThrow()
            assertEquals(3456, procs.first().pid)
            manager.requestManageProcess(procs.first(), "SIGKILL")
            assertTrue(manager.pendingAction.value!!.verdict.isPrivileged)
            manager.denyPendingAction()
            awaitCondition { manager.auditLog.value.any { it.outcome == "DENIED" && it.toolId == "ubuntu_process_manage" } }
            assertTrue(manager.auditLog.value.any { it.outcome == "DENIED" && it.toolId == "ubuntu_process_manage" })

            // Blocked command never reaches server
            val rmAttempt = manager.submitTerminalCommand("rm -rf /")
            assertTrue(rmAttempt.isFailure)
            assertFalse(receivedCommands.contains("rm -rf /"))

            // Assistant prompt helper
            val promptReply = manager.tryHandleAssistantPrompt("/ubuntu status")
            assertNotNull(promptReply)
            assertTrue(promptReply!!.contains("veer-ubuntu-box"))

            // 401 -> AUTH_ERROR
            forceUnauthorized.set(true)
            val authErrState = manager.refreshConnectionNow()
            assertEquals(UbuntuLinkStatus.AUTH_ERROR, authErrState.status)
            forceUnauthorized.set(false)

            // Offline mode -> BLOCKED_BY_NETWORK_MODE
            prefs.networkMode = NetworkMode.OFFLINE_ONLY
            val blockedState = manager.refreshConnectionNow()
            assertEquals(UbuntuLinkStatus.BLOCKED_BY_NETWORK_MODE, blockedState.status)

            // Stopped server -> UNREACHABLE
            prefs.networkMode = NetworkMode.ONLINE_ALLOWED
            serverStopped.set(true)
            val unreachable = manager.refreshConnectionNow()
            assertEquals(UbuntuLinkStatus.UNREACHABLE, unreachable.status)

            // Verify Room execution logs recorded
            val roomLogs = db.toolExecutionLogDao().getRecentLogs(50)
            assertTrue(roomLogs.any { it.toolId == "ubuntu_terminal_exec" && it.status == "SUCCESS" })
            assertTrue(roomLogs.any { it.toolId == "ubuntu_process_manage" && it.status == "ERROR" })

            manager.revokeDevice(paired.deviceId)
            assertEquals(UbuntuLinkStatus.NOT_PAIRED, manager.connectionState.value.status)
        } finally {
            db.toolExecutionLogDao().clearAllLogs()
            prefs.pairedDesktopsJson = "[]"
        }
    }

    @Test
    fun ubuntuComposeUi_showsConnectionPill_navigatesTabs_andRendersPrivilegedConfirmDialog() {
        val sampleDevice = PairedDesktopDevice(
            deviceId = "ubuntu-1",
            name = "veer-ubuntu",
            baseUrl = "http://192.168.1.50:8765",
            os = "Ubuntu 24.04",
            sessionType = "wayland",
            pairedAtMs = 1_000L
        )
        val connectedState = UbuntuConnectionState(
            status = UbuntuLinkStatus.CONNECTED,
            activeDevice = sampleDevice,
            latencyMs = 14L,
            statusDetail = "Connected • veer-ubuntu (14ms)"
        )
        val sampleResources = UbuntuSystemResources(
            hostname = "veer-ubuntu",
            distro = "Ubuntu 24.04 LTS",
            os = "Linux",
            kernel = "6.8.0",
            architecture = "x86_64",
            cpuCount = 8,
            loadAverage1m = 0.5,
            loadAverage5m = 0.4,
            loadAverage15m = 0.3,
            memTotalMb = 16000.0,
            memAvailableMb = 10000.0,
            memUsedMb = 6000.0,
            memPercent = 37.5,
            diskTotalGb = 512.0,
            diskUsedGb = 100.0,
            diskFreeGb = 412.0,
            diskPercent = 19.5,
            uptimeSeconds = 7200L,
            cpuTempCelsius = 44.0,
            workspaceDir = "/home/veer/HeadingWorkspace",
            measuredAtSec = 1000L
        )
        val samplePending = PendingUbuntuAction(
            id = "pending-1",
            toolId = "ubuntu_terminal_exec",
            title = "Approve Privileged Ubuntu Command",
            targetSummary = "Execute on veer-ubuntu: sudo systemctl status ssh",
            verdict = UbuntuSecurityPolicy.evaluateTerminalCommand("sudo systemctl status ssh"),
            onConfirm = { Result.success("ok") }
        )

        var approved = false
        composeRule.setContent {
            HeadingAiApp(
                userName = "Veer",
                onboardingCompleted = true,
                reducedMotion = true,
                ubuntuConnectionState = connectedState,
                ubuntuPairedDevices = listOf(sampleDevice),
                ubuntuResources = sampleResources,
                ubuntuDirectoryListing = UbuntuDirectoryListing(
                    currentRelPath = "",
                    workspaceRoot = "/home/veer/HeadingWorkspace",
                    items = listOf(UbuntuFileItem("notes.txt", "notes.txt", false, 42L, 0L, "644"))
                ),
                ubuntuProcesses = listOf(UbuntuProcessInfo(2222, 1, "veer", 3.4, 1.2, "S", "python3")),
                ubuntuTerminalHistory = listOf(
                    UbuntuTerminalEntry("t1", 1000L, "uname -a", ".", 0, "Linux veer-ubuntu", "", 5L, "T0", false)
                ),
                ubuntuAuditLog = listOf(
                    UbuntuAuditEntry(1000L, "ubuntu_terminal_exec", "uname -a", "T0", false, "EXECUTED", "exit=0")
                ),
                ubuntuPendingAction = samplePending,
                onApproveUbuntuAction = { approved = true }
            )
        }
        composeRule.waitForIdle()

        // Privileged confirmation dialog displays cleanly & triggers approval
        composeRule.onNodeWithTag("ubuntu_security_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("ubuntu_confirm_approve_btn").performClick()
        assertTrue(approved)

        // Home status indicator shows live latency and navigates to Ubuntu Control Screen
        composeRule.onNodeWithTag("home_ubuntu_status_pill").assertIsDisplayed()
        composeRule.onNodeWithText("UBUNTU • 14ms").assertIsDisplayed()
        composeRule.onNodeWithTag("home_ubuntu_status_pill").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        // Resources tab
        composeRule.onNodeWithTag("ubuntu_status_header_card").assertIsDisplayed()
        composeRule.onNodeWithText("veer-ubuntu • Ubuntu 24.04 LTS").assertIsDisplayed()

        // Switch through Files, Terminal, Processes, Audit tabs
        composeRule.onNodeWithTag("ubuntu_tab_files").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ubuntu_file_item_notes.txt").assertIsDisplayed()

        composeRule.onNodeWithTag("ubuntu_tab_terminal").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ubuntu_terminal_input").assertIsDisplayed()

        composeRule.onNodeWithTag("ubuntu_tab_processes").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ubuntu_proc_kill_2222").assertIsDisplayed()

        composeRule.onNodeWithTag("ubuntu_tab_audit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ubuntu_audit_list").assertIsDisplayed()
    }
}
