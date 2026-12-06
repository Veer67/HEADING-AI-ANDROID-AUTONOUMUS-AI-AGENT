package heading.ai.ztra.ui.home

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import heading.ai.ztra.HeadingApp
import heading.ai.ztra.data.repository.AgentProfileStore
import heading.ai.ztra.data.repository.ProjectsWorkspaceStore
import heading.ai.ztra.ui.compose.HeadingAppExtensions
import kotlinx.coroutines.launch

@Composable
internal fun enrichWorkspaceExtensions(
    activity: MainActivity,
    base: HeadingAppExtensions,
    refreshTick: Int
): HeadingAppExtensions {
    val app = HeadingApp.instance
    val prefs = app.preferences

    val agentStore = remember { AgentProfileStore(prefs) }
    val projectStore = remember { ProjectsWorkspaceStore(prefs) }
    val agentProfiles by agentStore.profiles.collectAsStateWithLifecycle()
    val projects by projectStore.projects.collectAsStateWithLifecycle()

    var freeTierPreferred by remember(refreshTick) { mutableStateOf(prefs.freeTierPreferred) }
    var paidApiWarning by remember(refreshTick) { mutableStateOf(prefs.paidApiWarningEnabled) }
    var routingMode by remember(refreshTick) { mutableStateOf(prefs.routingPriorityMode) }
    var biometricLock by remember(refreshTick) { mutableStateOf(prefs.biometricAppLockEnabled) }
    var offlineCtxTokens by remember(refreshTick) { mutableIntStateOf(prefs.offlineContextTokens) }

    return base.copy(
        agentProfiles = agentProfiles,
        onSaveCustomAgent = { id, name, role, desc, prompt, scopes ->
            agentStore.saveCustomAgent(id, name, role, desc, prompt, scopes)
            Toast.makeText(activity, "Saved agent: $name", Toast.LENGTH_SHORT).show()
        },
        onDeleteCustomAgent = { agentId ->
            agentStore.deleteCustomAgent(agentId)
            Toast.makeText(activity, "Deleted custom agent", Toast.LENGTH_SHORT).show()
        },
        onLaunchAgentTask = { agentName, objective ->
            val cleanGoal = objective.trim()
            if (cleanGoal.isNotBlank()) {
                activity.lifecycleScope.launch {
                    Toast.makeText(activity, "$agentName started task", Toast.LENGTH_SHORT).show()
                    app.agentOrchestrator.runObjective("[$agentName] $cleanGoal")
                }
            }
        },
        projectWorkspaces = projects,
        onSaveProjectWorkspace = { item ->
            projectStore.saveProject(item)
            Toast.makeText(activity, "Saved project: ${item.name}", Toast.LENGTH_SHORT).show()
        },
        onDeleteProjectWorkspace = { projectId ->
            projectStore.deleteProject(projectId)
            Toast.makeText(activity, "Deleted project", Toast.LENGTH_SHORT).show()
        },
        onLinkSessionToProject = { projectId, sessionId ->
            projectStore.linkChatSession(projectId, sessionId)
        },
        freeTierPreferred = freeTierPreferred,
        onToggleFreeTierPreferred = { enabled ->
            prefs.freeTierPreferred = enabled
            freeTierPreferred = enabled
            activity.bumpRefreshTick()
        },
        paidApiWarningEnabled = paidApiWarning,
        onTogglePaidApiWarning = { enabled ->
            prefs.paidApiWarningEnabled = enabled
            paidApiWarning = enabled
            activity.bumpRefreshTick()
        },
        routingPriorityMode = routingMode,
        onChangeRoutingPriorityMode = { mode ->
            prefs.routingPriorityMode = mode
            routingMode = prefs.routingPriorityMode
            activity.bumpRefreshTick()
        },
        biometricAppLockEnabled = biometricLock,
        onToggleBiometricAppLock = { enabled ->
            prefs.biometricAppLockEnabled = enabled
            biometricLock = enabled
            activity.bumpRefreshTick()
        },
        offlineContextTokens = offlineCtxTokens,
        onChangeOfflineContextTokens = { tokens ->
            prefs.offlineContextTokens = tokens
            offlineCtxTokens = prefs.offlineContextTokens
            activity.bumpRefreshTick()
        }
    )
}
