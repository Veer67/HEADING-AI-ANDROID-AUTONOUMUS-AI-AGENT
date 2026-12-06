package heading.ai.ztra.data.repository

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import heading.ai.ztra.data.preferences.AppPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class AgentProfileItem(
    val id: String,
    val name: String,
    val roleTitle: String,
    val description: String,
    val systemPrompt: String,
    val scopes: List<String>,
    val isBuiltIn: Boolean = false,
    val enabled: Boolean = true
)

data class ProjectWorkspaceItem(
    val id: String = "proj-${UUID.randomUUID().toString().take(8)}",
    val name: String,
    val summary: String,
    val assignedAgentId: String = "agent-orchestrator",
    val linkedSessionIds: List<String> = emptyList(),
    val linkedFileLabels: List<String> = emptyList(),
    val workflowNote: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

class AgentProfileStore(private val preferences: AppPreferences) {
    private val gson = Gson()
    private val _profiles = MutableStateFlow(loadAllProfiles())
    val profiles: StateFlow<List<AgentProfileItem>> = _profiles.asStateFlow()

    fun saveCustomAgent(
        id: String?,
        name: String,
        roleTitle: String,
        description: String,
        systemPrompt: String,
        scopes: List<String>,
        enabled: Boolean = true
    ): AgentProfileItem {
        val cleanName = name.trim().ifBlank { "Custom Agent" }
        val cleanId = id?.takeIf { it.isNotBlank() && !it.startsWith("agent-") }
            ?: "custom-${UUID.randomUUID().toString().take(8)}"
        val existingCustom = loadCustomAgents().filterNot { it.id == cleanId }.toMutableList()
        val saved = AgentProfileItem(
            id = cleanId,
            name = cleanName,
            roleTitle = roleTitle.trim().ifBlank { "Specialist" },
            description = description.trim().ifBlank { "Custom scoped agent role." },
            systemPrompt = systemPrompt.trim().ifBlank { "Execute assigned tasks within permitted scopes and verify results." },
            scopes = scopes.distinct(),
            isBuiltIn = false,
            enabled = enabled
        )
        existingCustom.add(saved)
        preferences.customAgentsJson = gson.toJson(existingCustom)
        _profiles.value = loadAllProfiles()
        return saved
    }

    fun deleteCustomAgent(agentId: String) {
        val remaining = loadCustomAgents().filterNot { it.id == agentId }
        preferences.customAgentsJson = gson.toJson(remaining)
        _profiles.value = loadAllProfiles()
    }

    private fun loadAllProfiles(): List<AgentProfileItem> = builtInAgents() + loadCustomAgents()

    private fun loadCustomAgents(): List<AgentProfileItem> {
        val raw = preferences.customAgentsJson
        if (raw.isBlank() || raw == "[]") return emptyList()
        return runCatching {
            val type = object : TypeToken<List<AgentProfileItem>>() {}.type
            gson.fromJson<List<AgentProfileItem>>(raw, type).orEmpty()
        }.getOrDefault(emptyList())
    }

    companion object {
        fun builtInAgents(): List<AgentProfileItem> = listOf(
            AgentProfileItem(
                id = "agent-orchestrator",
                name = "Orchestrator Agent",
                roleTitle = "Planner & Coordinator",
                description = "Breaks down multi-step objectives, selects tools, and verifies completion.",
                systemPrompt = "Plan concise steps, delegate safely to specialized tools, and verify each outcome.",
                scopes = listOf("Planning", "Tools", "Memory", "Confirmation Gate"),
                isBuiltIn = true
            ),
            AgentProfileItem(
                id = "agent-research",
                name = "Research Agent",
                roleTitle = "Web & Document Analyst",
                description = "Searches documentation, summarizes articles, and extracts verifiable citations.",
                systemPrompt = "Research thoroughly via Safe Browser and inspected documents; cite sources clearly.",
                scopes = listOf("Safe Browser", "PDF/Doc Inspect", "Memory Read"),
                isBuiltIn = true
            ),
            AgentProfileItem(
                id = "agent-coding",
                name = "Coding Agent",
                roleTitle = "Code & Architecture",
                description = "Writes Kotlin, Python, TS, reviews bugs, and drafts structured implementations.",
                systemPrompt = "Produce clean, idiomatic code with clear error handling and tests.",
                scopes = listOf("Code Draft", "SAF Read", "Desktop Delegation"),
                isBuiltIn = true
            ),
            AgentProfileItem(
                id = "agent-planning",
                name = "Planning Agent",
                roleTitle = "Roadmap & Schedule",
                description = "Structures milestones, checklists, dependencies, and WorkManager reminders.",
                systemPrompt = "Decompose goals into ordered milestones with realistic constraints and checkpoints.",
                scopes = listOf("Projects", "WorkManager Schedule", "Memory Write"),
                isBuiltIn = true
            ),
            AgentProfileItem(
                id = "agent-browser",
                name = "Browser Agent",
                roleTitle = "Safe Web Session",
                description = "Navigates HTTPS links, summarizes open tabs, and isolates untrusted HTML.",
                systemPrompt = "Assist on the active browser session while respecting HTTPS-only and untrusted isolation.",
                scopes = listOf("WebView Navigation", "Page Summary", "Bookmarks"),
                isBuiltIn = true
            ),
            AgentProfileItem(
                id = "agent-android",
                name = "Android Agent",
                roleTitle = "Device Intelligence",
                description = "Inspects battery, RAM, sensors, and runs confirmed accessibility UI actions.",
                systemPrompt = "Verify device telemetry and request explicit approval before UI taps or app launches.",
                scopes = listOf("Telemetry", "Accessibility Bridge", "Intents"),
                isBuiltIn = true
            ),
            AgentProfileItem(
                id = "agent-desktop",
                name = "Desktop Agent",
                roleTitle = "Windows & Ubuntu PC",
                description = "Delegates scoped commands, file inspections, and terminal checks to paired PCs.",
                systemPrompt = "Operate strictly inside the paired desktop's jailed workspace with human confirmation.",
                scopes = listOf("Paired LAN/USB Host", "Jailed Workspace", "Process Audit"),
                isBuiltIn = true
            ),
            AgentProfileItem(
                id = "agent-files",
                name = "File Management Agent",
                roleTitle = "SAF & Exports",
                description = "Summarizes user-selected PDFs, notes, and builds FileProvider share exports.",
                systemPrompt = "Access only explicit user-picked SAF documents and never request broad storage scopes.",
                scopes = listOf("SAF Picker", "PDF Inspect", "FileProvider Share"),
                isBuiltIn = true
            ),
            AgentProfileItem(
                id = "agent-workflow",
                name = "Workflow Agent",
                roleTitle = "Skills & Pipelines",
                description = "Runs validated Markdown Skills, dependency steps, and scheduled checks.",
                systemPrompt = "Execute validated Skill steps in order and surface logs for every checkpoint.",
                scopes = listOf("Markdown Skills", "Background Tasks", "Audit Logs"),
                isBuiltIn = true
            )
        )
    }
}

class ProjectsWorkspaceStore(private val preferences: AppPreferences) {
    private val gson = Gson()
    private val _projects = MutableStateFlow(loadProjects())
    val projects: StateFlow<List<ProjectWorkspaceItem>> = _projects.asStateFlow()

    fun saveProject(project: ProjectWorkspaceItem): ProjectWorkspaceItem {
        val current = loadProjects().filterNot { it.id == project.id }.toMutableList()
        val updated = project.copy(
            name = project.name.trim().ifBlank { "Untitled Project" },
            summary = project.summary.trim(),
            workflowNote = project.workflowNote.trim(),
            updatedAtMs = System.currentTimeMillis()
        )
        current.add(0, updated)
        preferences.projectsWorkspaceJson = gson.toJson(current)
        _projects.value = current
        return updated
    }

    fun linkChatSession(projectId: String, sessionId: String) {
        val existing = _projects.value.firstOrNull { it.id == projectId } ?: return
        if (sessionId in existing.linkedSessionIds) return
        saveProject(existing.copy(linkedSessionIds = existing.linkedSessionIds + sessionId))
    }

    fun deleteProject(projectId: String) {
        val next = loadProjects().filterNot { it.id == projectId }
        preferences.projectsWorkspaceJson = gson.toJson(next)
        _projects.value = next
    }

    private fun loadProjects(): List<ProjectWorkspaceItem> {
        val raw = preferences.projectsWorkspaceJson
        if (raw.isBlank() || raw == "[]") return emptyList()
        return runCatching {
            val type = object : TypeToken<List<ProjectWorkspaceItem>>() {}.type
            gson.fromJson<List<ProjectWorkspaceItem>>(raw, type).orEmpty()
        }.getOrDefault(emptyList())
    }
}
