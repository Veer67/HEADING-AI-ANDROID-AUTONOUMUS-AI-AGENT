package heading.ai.ztra

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.audio.VoskModelManager
import heading.ai.ztra.automation.task.TaskExecutionStore
import heading.ai.ztra.data.memory.MemoryDatabase
import heading.ai.ztra.data.memory.MemoryManager
import heading.ai.ztra.data.memory.MemoryRepository
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.repository.ChatRepository
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MemoryAndOfflineTest {

    @Test
    fun memoryManager_blocksSensitiveCredentials_persistsValidFacts_andExportsRedactedJson() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = MemoryDatabase.getInstance(context)
        val repo = MemoryRepository(db.memoryDao())
        repo.clearAll()

        val prefs = AppPreferences(context)
        val chatRepo = ChatRepository(prefs)
        val manager = MemoryManager(repo, prefs, chatRepo, TestScope())

        val blockedPassword = manager.rememberFact("remember that my bank password is Secret123!")
        assertTrue(blockedPassword.startsWith("Blocked"))

        val blockedOtp = manager.rememberFact("remember my OTP 482910")
        assertTrue(blockedOtp.startsWith("Blocked"))

        val savedReply = manager.rememberFact("remember that my favorite IDE is Android Studio")
        assertTrue(savedReply.contains("Memory Core"))

        val all = repo.getAllMemories()
        assertTrue(all.isNotEmpty())
        assertTrue(all.any { it.rawText.contains("Android Studio") })
        assertFalse(all.any { it.rawText.contains("Secret123") || it.rawText.contains("482910") })

        val exportedJson = manager.exportRedactedMemoriesJson()
        assertTrue(exportedJson.contains("Android Studio"))
        assertFalse(exportedJson.contains("Secret123"))

        repo.clearAll()
    }

    @Test
    fun voskAssetsAndOfflineLlmRemoval_preserveWakeWordWhileRemovingLiteRtLm() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val hasWakeWordModel = runCatching {
            context.assets.open("model-en-us/am/final.mdl").use { it.read() != -1 }
        }.getOrDefault(false)
        val hasSpeakerModel = runCatching {
            context.assets.open("model-spk/final.ext.raw").use { it.read() != -1 }
        }.getOrDefault(false)
        assertTrue("Bundled Vosk wake word model must remain", hasWakeWordModel)
        assertTrue("Bundled Vosk speaker biometrics model must remain", hasSpeakerModel)
        assertFalse(
            "OfflineAiManager must be cleanly removed",
            runCatching { Class.forName("heading.ai.ztra.offline.OfflineAiManager") }.isSuccess
        )
        assertFalse(
            "LiteRtLmRuntimeController must be cleanly removed",
            runCatching { Class.forName("heading.ai.ztra.offline.LiteRtLmRuntimeController") }.isSuccess
        )
        assertTrue(VoskModelManager::class.java.simpleName == "VoskModelManager")
    }

    @Test
    fun taskExecutionStore_recordsAndReconcilesCrashState() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val taskStore = TaskExecutionStore(context)
        taskStore.clearTaskHistory()

        taskStore.startOrResume("Verify notification settings", allowNeedsUserResume = true)
        taskStore.savePlan("Verify notification settings", listOf("Open Settings", "Inspect Status"))
        taskStore.recordAction("launch_app", true, "Settings screen opened", "Settings", false, "Root window visible")
        taskStore.completeStep(1, "Root window visible")

        // Simulate crash reconciliation on interrupted RUNNING task
        val reconciled = taskStore.reconcileInterruptedTask()
        assertEquals(TaskExecutionStore.STATUS_PAUSED, reconciled?.status)
        assertTrue(reconciled?.blocker.orEmpty().contains("unknown_after_disconnect"))

        taskStore.cancel("Cleanup test task")
        assertTrue(taskStore.getTaskHistory().isNotEmpty())
        taskStore.clearTaskHistory()
    }
}
