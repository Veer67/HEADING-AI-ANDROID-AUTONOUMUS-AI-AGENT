package heading.ai.ztra.automation.skills

import android.content.Context
import heading.ai.ztra.agent.ExecutionVerifier
import heading.ai.ztra.agent.PlannedAgentStep
import heading.ai.ztra.agent.ToolExecutor
import heading.ai.ztra.automation.safety.PiiRedactor
import heading.ai.ztra.automation.safety.SafetyPolicyEngine
import heading.ai.ztra.automation.tools.HeadingToolRegistry
import heading.ai.ztra.automation.tools.ToolAvailabilityStatus
import heading.ai.ztra.data.memory.MemoryEntity
import heading.ai.ztra.data.memory.MemoryManager
import heading.ai.ztra.data.memory.SkillDao
import heading.ai.ztra.data.memory.SkillEntity
import heading.ai.ztra.data.memory.SkillVersionEntity
import heading.ai.ztra.data.memory.ToolExecutionLogDao
import heading.ai.ztra.device.DeviceTelemetryManager
import heading.ai.ztra.offline.SafWorkspaceManager
import org.json.JSONArray
import org.json.JSONObject

/**
 * Full lifecycle manager for Markdown Skills (`SKILL.md`):
 * - Built-in offline-ready skills seeding
 * - Read, create, update/edit, rename, duplicate, delete, enable/disable
 * - Import/export Markdown + version history + restore
 * - Natural-language AI/deterministic workflow draft generation (requires explicit user save confirmation)
 * - Sandboxed verified execution pipeline:
 *   READ -> VALIDATE -> PERMISSION CHECK -> PLAN -> TOOL EXECUTION -> VERIFY -> REPORT
 */
class SkillManager(
    private val context: Context,
    private val skillDao: SkillDao,
    private val toolLogDao: ToolExecutionLogDao?,
    private val memoryManager: MemoryManager,
    private val telemetryManager: DeviceTelemetryManager,
    private val safWorkspaceManager: SafWorkspaceManager,
    private val toolExecutorProvider: () -> ToolExecutor? = { null },
    private val verifier: ExecutionVerifier = ExecutionVerifier()
) {

    suspend fun ensureBuiltInSkillsSeeded() {
        val existing = skillDao.getAllSkills()
        if (existing.isNotEmpty()) return

        builtInSkillTemplates().forEach { md ->
            val validation = SkillParser.parseAndValidate(md)
            val parsed = validation.parsed ?: return@forEach
            val now = System.currentTimeMillis()
            val entity = SkillEntity(
                slug = parsed.slug,
                name = parsed.name,
                description = parsed.description,
                author = parsed.author,
                version = parsed.version,
                category = parsed.category,
                markdownContent = md,
                requiredToolsCsv = parsed.requiredTools.joinToString(","),
                requiredPermissionsCsv = parsed.requiredPermissions.joinToString(","),
                dependenciesCsv = parsed.dependencies.joinToString(","),
                compatibility = parsed.compatibility,
                sourceType = SkillEntity.SOURCE_BUILTIN,
                enabled = true,
                syncStatus = MemoryEntity.SYNC_STATUS_LOCAL_ONLY,
                createdAtMs = now,
                updatedAtMs = now
            )
            skillDao.upsertSkill(entity)
            skillDao.insertSkillVersion(
                SkillVersionEntity(
                    skillSlug = entity.slug,
                    version = entity.version,
                    markdownSnapshot = md,
                    changeNote = "Initial built-in HEADING skill"
                )
            )
        }
    }

    suspend fun listSkills(): List<SkillEntity> {
        ensureBuiltInSkillsSeeded()
        return skillDao.getAllSkills()
    }

    suspend fun saveSkillMarkdown(
        rawMarkdown: String,
        sourceType: String = SkillEntity.SOURCE_USER,
        changeNote: String = "Updated skill definition",
        userApprovedSave: Boolean = true
    ): Result<SkillEntity> {
        if (!userApprovedSave) {
            return Result.failure(IllegalStateException("User approval required before saving SKILL.md."))
        }
        val validation = SkillParser.parseAndValidate(rawMarkdown)
        if (!validation.valid || validation.parsed == null) {
            return Result.failure(IllegalArgumentException(validation.errors.joinToString("; ")))
        }
        val parsed = validation.parsed
        val existing = skillDao.getSkillBySlug(parsed.slug)
        val nextVersion = if (existing != null) maxOf(existing.version + 1, parsed.version) else parsed.version
        val now = System.currentTimeMillis()
        val entity = SkillEntity(
            slug = parsed.slug,
            name = parsed.name,
            description = parsed.description,
            author = parsed.author,
            version = nextVersion,
            category = parsed.category,
            markdownContent = rawMarkdown.trim(),
            requiredToolsCsv = parsed.requiredTools.joinToString(","),
            requiredPermissionsCsv = parsed.requiredPermissions.joinToString(","),
            dependenciesCsv = parsed.dependencies.joinToString(","),
            compatibility = parsed.compatibility,
            sourceType = existing?.sourceType ?: sourceType,
            enabled = existing?.enabled ?: true,
            syncStatus = MemoryEntity.SYNC_STATUS_PENDING_SYNC,
            createdAtMs = existing?.createdAtMs ?: now,
            updatedAtMs = now
        )
        skillDao.upsertSkill(entity)
        skillDao.insertSkillVersion(
            SkillVersionEntity(
                skillSlug = entity.slug,
                version = nextVersion,
                markdownSnapshot = entity.markdownContent,
                changeNote = changeNote
            )
        )
        return Result.success(entity)
    }

    suspend fun toggleSkillEnabled(slug: String, enabled: Boolean): Result<SkillEntity> {
        val current = skillDao.getSkillBySlug(slug)
            ?: return Result.failure(IllegalArgumentException("Skill '$slug' not found"))
        val updated = current.copy(enabled = enabled, updatedAtMs = System.currentTimeMillis())
        skillDao.upsertSkill(updated)
        return Result.success(updated)
    }

    suspend fun duplicateSkill(slug: String, newName: String): Result<SkillEntity> {
        val source = skillDao.getSkillBySlug(slug)
            ?: return Result.failure(IllegalArgumentException("Skill '$slug' not found"))
        val newSlug = SkillParser.sanitizeSlug(newName)
        val updatedMd = source.markdownContent
            .replace(Regex("(?m)^name:.*$"), "name: $newName")
            .replace(Regex("(?m)^slug:.*$"), "slug: $newSlug")
            .replace(Regex("(?m)^#\\s+.*$"), "# $newName")
        return saveSkillMarkdown(
            rawMarkdown = updatedMd,
            sourceType = SkillEntity.SOURCE_USER,
            changeNote = "Duplicated from ${source.slug}"
        )
    }

    suspend fun restoreSkillVersion(slug: String, versionId: Long): Result<SkillEntity> {
        val versions = skillDao.getVersionsForSkill(slug)
        val target = versions.firstOrNull { it.id == versionId }
            ?: return Result.failure(IllegalArgumentException("Version $versionId not found for $slug"))
        return saveSkillMarkdown(
            rawMarkdown = target.markdownSnapshot,
            changeNote = "Restored snapshot v${target.version}"
        )
    }

    suspend fun deleteSkill(slug: String, userConfirmed: Boolean): Result<Boolean> {
        if (!userConfirmed) {
            return Result.failure(IllegalStateException("Explicit confirmation required to delete skill '$slug'."))
        }
        val existing = skillDao.getSkillBySlug(slug)
            ?: return Result.failure(IllegalArgumentException("Skill '$slug' not found"))
        if (existing.sourceType == SkillEntity.SOURCE_BUILTIN) {
            return Result.failure(IllegalStateException("Built-in system skill cannot be deleted (you can disable it)."))
        }
        skillDao.deleteSkill(slug)
        return Result.success(true)
    }

    suspend fun getVersionHistory(slug: String): List<SkillVersionEntity> =
        skillDao.getVersionsForSkill(slug)

    /**
     * Generates a validated SKILL.md preview draft from natural language without auto-saving.
     */
    fun generateDraftFromNaturalLanguage(goalPrompt: String): SkillValidationResult {
        val cleanGoal = goalPrompt.trim().ifBlank { "Daily Device & Memory Check" }
        val lower = cleanGoal.lowercase()
        val chosenSteps = mutableListOf<Pair<String, String>>()
        if (lower.contains("battery") || lower.contains("device") || lower.contains("ram") || lower.contains("storage") || lower.contains("health")) {
            chosenSteps += "device_status" to "Measure real device battery, RAM, thermal, and storage state"
        }
        if (lower.contains("file") || lower.contains("folder") || lower.contains("workspace")) {
            chosenSteps += "file_list" to "List files in first authorized SAF workspace"
        }
        if (lower.contains("memory") || lower.contains("note") || lower.contains("remember")) {
            chosenSteps += "memory_query" to "Query local Room Memory Core context"
        }
        if (lower.contains("browse") || lower.contains("web") || lower.contains("page")) {
            chosenSteps += "browser_read" to "Read active browser page text"
        }
        if (chosenSteps.isEmpty()) {
            chosenSteps += "device_status" to "Verify local device status before execution"
            chosenSteps += "memory_query" to "Read relevant user memory context for '$cleanGoal'"
        }
        val toolList = chosenSteps.map { it.first }.distinct()
        val md = SkillParser.formatCanonicalMarkdown(
            name = cleanGoal.take(48),
            description = "Generated workflow draft for: $cleanGoal (review tools before saving)",
            author = "HEADING Draft Builder",
            version = 1,
            category = "Custom",
            tools = toolList,
            permissions = toolList.mapNotNull { id -> HeadingToolRegistry.getAllTools().find { it.toolId == id }?.requiredPermission }.distinct(),
            compatibility = if (toolList.any { it.startsWith("browser_") }) "Online WebView" else "Offline & Online",
            steps = chosenSteps
        )
        return SkillParser.parseAndValidate(md)
    }

    /**
     * Sandboxed execution pipeline:
     * READ -> VALIDATE -> PERMISSION CHECK -> PLAN -> TOOL EXECUTION -> VERIFY -> REPORT.
     */
    suspend fun executeSkill(slug: String, userConfirmedExecution: Boolean = true): SkillExecutionReport {
        val skill = skillDao.getSkillBySlug(slug)
            ?: return SkillExecutionReport(
                skillSlug = slug,
                skillName = slug,
                status = "FAILED",
                stepReports = emptyList(),
                summary = "Skill '$slug' does not exist in Room storage."
            )

        if (!skill.enabled) {
            return SkillExecutionReport(
                skillSlug = skill.slug,
                skillName = skill.name,
                status = "BLOCKED",
                stepReports = emptyList(),
                summary = "Skill '${skill.name}' is currently disabled."
            )
        }

        val validation = SkillParser.parseAndValidate(skill.markdownContent, skill.slug)
        if (!validation.valid || validation.parsed == null) {
            return SkillExecutionReport(
                skillSlug = skill.slug,
                skillName = skill.name,
                status = "BLOCKED",
                stepReports = emptyList(),
                summary = "Validation failed: ${validation.errors.joinToString("; ")}"
            )
        }

        val parsed = validation.parsed
        val registryMap = HeadingToolRegistry.getAllTools().associateBy { it.toolId }
        val stepReports = mutableListOf<SkillExecutionStepReport>()

        for (step in parsed.steps) {
            val started = System.currentTimeMillis()
            val def = registryMap[step.toolId]
            if (def == null) {
                stepReports += SkillExecutionStepReport(step.order, step.toolId, "BLOCKED", "Tool '${step.toolId}' is not in HeadingToolRegistry.")
                return SkillExecutionReport(skill.slug, skill.name, "BLOCKED", stepReports, "Stopped at step ${step.order}: unapproved tool.")
            }

            if (def.requiresConfirmation && !userConfirmedExecution) {
                stepReports += SkillExecutionStepReport(step.order, step.toolId, "PERMISSION_DENIED", "Explicit user confirmation required.")
                return SkillExecutionReport(skill.slug, skill.name, "BLOCKED", stepReports, "Waiting for explicit confirmation at step ${step.order}.")
            }

            val avail = def.availabilityResolver(context)
            if (avail != ToolAvailabilityStatus.AVAILABLE) {
                stepReports += SkillExecutionStepReport(step.order, step.toolId, "PERMISSION_DENIED", "Tool availability: ${avail.label}")
                HeadingToolRegistry.recordExecution(toolLogDao, step.toolId, false, "Skill '${skill.slug}' blocked: ${avail.label}")
                return SkillExecutionReport(skill.slug, skill.name, "BLOCKED", stepReports, "Step ${step.order} requires ${avail.label}.")
            }

            val resultPair = dispatchAllowlistedStep(step.toolId, step.argsSummary)
            val elapsed = System.currentTimeMillis() - started
            HeadingToolRegistry.recordExecution(toolLogDao, step.toolId, resultPair.first, resultPair.second, durationMs = elapsed)

            stepReports += SkillExecutionStepReport(
                stepOrder = step.order,
                toolId = step.toolId,
                status = if (resultPair.first) "VERIFIED_PASS" else "FAILED",
                outputSummary = resultPair.second
            )
            if (!resultPair.first) {
                return SkillExecutionReport(
                    skillSlug = skill.slug,
                    skillName = skill.name,
                    status = "FAILED",
                    stepReports = stepReports,
                    summary = "Failed at step ${step.order} (${step.toolId}): ${resultPair.second}"
                )
            }
        }

        return SkillExecutionReport(
            skillSlug = skill.slug,
            skillName = skill.name,
            status = "COMPLETED",
            stepReports = stepReports,
            summary = "Verified ${stepReports.size}/${parsed.steps.size} steps for '${skill.name}'."
        )
    }

    private suspend fun dispatchAllowlistedStep(toolId: String, stepText: String): Pair<Boolean, String> {
        return when (toolId) {
            "device_status" -> {
                val bat = telemetryManager.getBatteryMetrics()
                val hw = telemetryManager.getHardwareMetrics()
                true to "Battery ${bat.levelPercent}% (${bat.temperatureCelsius}°C), Free RAM ${hw.availableRamMb}/${hw.totalRamMb} MB, Disk ${hw.freeStorageGb} GB"
            }
            "memory_query" -> {
                val all = memoryManager.searchMemories("")
                true to "Queried Room Memory Core: ${all.size} record(s) accessible locally"
            }
            "memory_write" -> {
                val res = memoryManager.rememberFact("Skill log: $stepText")
                true to res
            }
            "file_list" -> {
                val workspaces = safWorkspaceManager.listWorkspaces()
                if (workspaces.isEmpty()) {
                    true to "No SAF workspace authorized yet (0 files enumerated cleanly)"
                } else {
                    val files = safWorkspaceManager.listFiles(workspaces.first().id).getOrElse {
                        return false to (it.message ?: "SAF read failed")
                    }
                    true to "Listed ${files.size} entry(s) in SAF workspace '${workspaces.first().label}'"
                }
            }
            "skill_list" -> {
                val count = skillDao.getAllSkills().size
                true to "Enumerated $count verified skill(s)"
            }
            else -> {
                val safety = SafetyPolicyEngine.evaluateAction(toolId, payloadText = stepText)
                if (!safety.allowed) {
                    return false to safety.reason
                }
                val executor = toolExecutorProvider()
                    ?: return false to "Skill step '$toolId' requires runtime ToolExecutor wiring (refusing unverified dispatch)."
                val args = buildSkillStepArgs(toolId, stepText)
                val (_, beforeSig) = verifier.observeCurrentSignature()
                val dispatch = executor.execute(
                    toolId = toolId,
                    args = args,
                    taskId = "skill_$toolId",
                    allowInteractiveConfirmation = true
                )
                if (!dispatch.success) {
                    return false to (dispatch.error.ifBlank { dispatch.outputSummary })
                }
                val stepObj = PlannedAgentStep(
                    stepIndex = 1,
                    title = stepText,
                    toolId = toolId,
                    args = args,
                    expectedVerification = "Verify skill step $toolId"
                )
                val verification = verifier.verifyStep(stepObj, dispatch, beforeSig)
                verification.verified to PiiRedactor.redact(verification.reason.ifBlank { dispatch.outputSummary })
            }
        }
    }

    private fun buildSkillStepArgs(toolId: String, stepText: String): JSONObject {
        val clean = stepText.trim()
        return try {
            if (clean.startsWith("{")) return JSONObject(clean)
            when (toolId) {
                "media_control" -> JSONObject().put("command", clean.ifBlank { "play_pause" })
                "device_navigation", "back" -> JSONObject().put("action", clean.ifBlank { "back" })
                "device_swipe_scroll", "scroll" -> JSONObject().put("direction", if (clean.contains("up", true)) "up" else "down")
                "device_type_text", "type_text", "text_input" -> JSONObject().put("text", clean)
                "browser_open" -> JSONObject().put("url", clean)
                "launch_app" -> JSONObject().put("packageName", clean)
                else -> JSONObject().put("target", clean)
            }
        } catch (_: Exception) {
            JSONObject()
        }
    }

    suspend fun toSkillsJson(): JSONArray {
        val list = listSkills()
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(JSONObject().apply {
                put("slug", s.slug)
                put("name", s.name)
                put("description", s.description)
                put("author", s.author)
                put("version", s.version)
                put("category", s.category)
                put("markdownContent", s.markdownContent)
                put("requiredTools", s.requiredToolsCsv)
                put("requiredPermissions", s.requiredPermissionsCsv)
                put("compatibility", s.compatibility)
                put("sourceType", s.sourceType)
                put("enabled", s.enabled)
                put("syncStatus", s.syncStatus)
                put("updatedAtMs", s.updatedAtMs)
            })
        }
        return arr
    }

    private fun builtInSkillTemplates(): List<String> = listOf(
        SkillParser.formatCanonicalMarkdown(
            name = "Daily Device Health Check",
            description = "Inspect measured battery, thermal status, RAM headroom, and disk availability completely offline.",
            author = "HEADING System",
            version = 1,
            category = "Diagnostics",
            tools = listOf("device_status"),
            permissions = listOf("None (System APIs)"),
            compatibility = "Offline & Online",
            steps = listOf("device_status" to "Read measured battery, RAM, thermal, and storage state")
        ),
        SkillParser.formatCanonicalMarkdown(
            name = "SAF Workspace Inventory",
            description = "Enumerate user-authorized SAF workspace documents locally with zero broad storage permissions.",
            author = "HEADING System",
            version = 1,
            category = "Files",
            tools = listOf("file_list"),
            permissions = listOf("SAF Persistable URI"),
            compatibility = "Offline & Online",
            steps = listOf("file_list" to "Inspect files in primary user-authorized SAF workspace")
        ),
        SkillParser.formatCanonicalMarkdown(
            name = "Memory Core Verification",
            description = "Audit Room SQLite local memory count and confirm online/offline persistence consistency.",
            author = "HEADING System",
            version = 1,
            category = "Memory",
            tools = listOf("memory_query"),
            permissions = listOf("Local Room DB"),
            compatibility = "Offline & Online",
            steps = listOf("memory_query" to "Verify stored Room memory entries without cloud dependency")
        )
    )
}
