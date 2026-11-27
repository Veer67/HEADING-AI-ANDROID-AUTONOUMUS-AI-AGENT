package heading.ai.ztra.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.mcp.UbuntuAuditEntry
import heading.ai.ztra.mcp.UbuntuDirectoryListing
import heading.ai.ztra.mcp.UbuntuFileContent
import heading.ai.ztra.mcp.UbuntuProcessInfo
import heading.ai.ztra.mcp.UbuntuSecurityPolicy
import heading.ai.ztra.mcp.UbuntuSystemResources
import heading.ai.ztra.mcp.UbuntuTerminalEntry
import heading.ai.ztra.ui.theme.HeadingColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun UbuntuResourcesTab(
    resources: UbuntuSystemResources?,
    hasPairedDevice: Boolean,
    onRefresh: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Host System Telemetry", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            OutlinedButton(
                onClick = onRefresh,
                enabled = hasPairedDevice,
                border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("ubuntu_refresh_resources_btn")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh resources", tint = HeadingColors.CyanGlow, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Refresh", color = HeadingColors.CyanBright, fontSize = 12.sp)
            }
        }

        if (resources == null) {
            HudCard {
                Text(
                    text = if (hasPairedDevice) "Tap Refresh to query live Ubuntu CPU, RAM, disk, and uptime."
                    else "Pair an Ubuntu companion host above to inspect live system resources.",
                    color = HeadingColors.TextMuted,
                    fontSize = 12.sp
                )
            }
            return@Column
        }

        HudCard(borderColor = HeadingColors.BorderCyanBright) {
            Text("${resources.hostname} • ${resources.distro}", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("Kernel ${resources.kernel} • Arch ${resources.architecture} • ${resources.cpuCount} vCPU", color = HeadingColors.TextMuted, fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))
            Text("CPU Load Avg (1m / 5m / 15m): ${resources.loadAverage1m} / ${resources.loadAverage5m} / ${resources.loadAverage15m}", color = HeadingColors.CyanBright, fontSize = 12.sp)
            Text(
                text = "Uptime: ${resources.uptimeSeconds?.let { "${it / 3600}h ${(it % 3600) / 60}m" } ?: "Unavailable"} • CPU Temp: ${resources.cpuTempCelsius?.let { "$it °C" } ?: "Unavailable"}",
                color = HeadingColors.TextMuted,
                fontSize = 11.sp
            )
        }

        val memPct = ((resources.memPercent ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
        HudCard {
            Text("RAM Utilization", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { memPct },
                color = if (memPct > 0.85f) HeadingColors.TelemetryGold else HeadingColors.CyanGlow,
                trackColor = HeadingColors.DeepNavy,
                modifier = Modifier.fillMaxWidth().height(8.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (resources.memTotalMb != null) {
                    "${resources.memUsedMb} MB used / ${resources.memTotalMb} MB total (${resources.memPercent}%)"
                } else "Unavailable on host",
                color = HeadingColors.TextMuted,
                fontSize = 11.sp
            )
        }

        val diskPct = (resources.diskPercent / 100.0).toFloat().coerceIn(0f, 1f)
        HudCard {
            Text("Disk Workspace Storage", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { diskPct },
                color = HeadingColors.NeonGreen,
                trackColor = HeadingColors.DeepNavy,
                modifier = Modifier.fillMaxWidth().height(8.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "${resources.diskUsedGb} GB used / ${resources.diskTotalGb} GB total (${resources.diskFreeGb} GB free)",
                color = HeadingColors.TextMuted,
                fontSize = 11.sp
            )
            Text("Root Jail: ${resources.workspaceDir}", color = HeadingColors.TextMuted, fontSize = 10.sp)
        }
    }
}

@Composable
internal fun UbuntuFilesTab(
    listing: UbuntuDirectoryListing?,
    openedFile: UbuntuFileContent?,
    hasPairedDevice: Boolean,
    onBrowseDir: (String) -> Unit,
    onReadFile: (String) -> Unit,
    onWriteFile: (String, String) -> Unit,
    onDeleteFile: (String) -> Unit
) {
    var editPath by remember(openedFile?.path) { mutableStateOf(openedFile?.path ?: "notes/status.txt") }
    var editContent by remember(openedFile?.path, openedFile?.content) { mutableStateOf(openedFile?.content.orEmpty()) }
    val currentRel = listing?.currentRelPath.orEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HudCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Workspace Path: /${currentRel.ifBlank { "." }}", color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Strict realpath() jail • SHA-256 verified writes", color = HeadingColors.TextMuted, fontSize = 10.sp)
                }
                if (currentRel.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            val parent = currentRel.substringBeforeLast('/', "")
                            onBrowseDir(parent)
                        },
                        enabled = hasPairedDevice,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("ubuntu_files_up_btn")
                    ) {
                        Text("Up", color = HeadingColors.CyanBright, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = { onBrowseDir(currentRel) },
                    enabled = hasPairedDevice,
                    modifier = Modifier.size(48.dp).testTag("ubuntu_files_refresh_btn")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh directory", tint = HeadingColors.CyanGlow)
                }
            }
            Spacer(Modifier.height(6.dp))

            val items = listing?.items.orEmpty()
            if (items.isEmpty()) {
                Text(
                    if (hasPairedDevice) "Workspace folder is empty or not yet loaded (tap Refresh)." else "Connect an Ubuntu host first.",
                    color = HeadingColors.TextMuted,
                    fontSize = 12.sp
                )
            } else {
                items.take(20).forEachIndexed { idx, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable(enabled = hasPairedDevice) {
                                if (item.isDir) onBrowseDir(item.path) else onReadFile(item.path)
                            }
                            .testTag("ubuntu_file_item_${item.name}")
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (item.isDir) Icons.Default.Folder else Icons.Default.Description,
                                contentDescription = null,
                                tint = if (item.isDir) HeadingColors.TelemetryGold else HeadingColors.CyanBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(item.name, color = HeadingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    if (item.isDir) "Directory" else "${item.sizeBytes} B • mode ${item.mode.ifBlank { "644" }}",
                                    color = HeadingColors.TextMuted,
                                    fontSize = 10.sp
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDeleteFile(item.path) },
                            enabled = hasPairedDevice,
                            modifier = Modifier.size(48.dp).testTag("ubuntu_delete_item_${item.name}")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete ${item.name}", tint = HeadingColors.NeonRed, modifier = Modifier.size(18.dp))
                        }
                    }
                    if (idx < items.lastIndex && idx < 19) {
                        HorizontalDivider(color = HeadingColors.BorderCyan.copy(alpha = 0.4f))
                    }
                }
            }
        }

        HudCard(borderColor = HeadingColors.BorderCyanBright) {
            Text("Read / Write Workspace File", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = editPath,
                onValueChange = { editPath = it },
                label = { Text("Relative path (e.g. notes/todo.txt)") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HeadingColors.CyanGlow,
                    unfocusedBorderColor = HeadingColors.BorderCyan,
                    focusedTextColor = HeadingColors.TextPrimary,
                    unfocusedTextColor = HeadingColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth().testTag("ubuntu_file_path_input")
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = editContent,
                onValueChange = { editContent = it },
                label = { Text("File contents") },
                minLines = 3,
                maxLines = 6,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HeadingColors.CyanGlow,
                    unfocusedBorderColor = HeadingColors.BorderCyan,
                    focusedTextColor = HeadingColors.TextPrimary,
                    unfocusedTextColor = HeadingColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth().testTag("ubuntu_file_content_input")
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onReadFile(editPath.trim()) },
                    enabled = hasPairedDevice && editPath.isNotBlank(),
                    border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("ubuntu_file_read_btn")
                ) {
                    Text("Read", color = HeadingColors.CyanBright, fontSize = 12.sp)
                }
                Button(
                    onClick = { onWriteFile(editPath.trim(), editContent) },
                    enabled = hasPairedDevice && editPath.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("ubuntu_file_write_btn")
                ) {
                    Text("Write File", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
internal fun UbuntuTerminalTab(
    history: List<UbuntuTerminalEntry>,
    hasPairedDevice: Boolean,
    busy: Boolean,
    onExecuteCommand: (String) -> Unit
) {
    var commandInput by remember { mutableStateOf("") }
    val verdict = remember(commandInput) {
        if (commandInput.isBlank()) null else UbuntuSecurityPolicy.evaluateTerminalCommand(commandInput)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HudCard(borderColor = HeadingColors.BorderCyanBright) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Terminal, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Ubuntu Terminal Command Runner", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("uname -a", "df -h", "free -m", "ls -la").forEach { quick ->
                    FilterChip(
                        selected = false,
                        onClick = { commandInput = quick },
                        label = { Text(quick, fontSize = 11.sp, fontFamily = FontFamily.Monospace) },
                        colors = FilterChipDefaults.filterChipColors(labelColor = HeadingColors.CyanBright),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                }
            }
            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                placeholder = { Text("Enter Ubuntu shell command (e.g. df -h)") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HeadingColors.CyanGlow,
                    unfocusedBorderColor = HeadingColors.BorderCyan,
                    focusedTextColor = HeadingColors.TextPrimary,
                    unfocusedTextColor = HeadingColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth().testTag("ubuntu_terminal_input")
            )
            if (verdict != null) {
                Spacer(Modifier.height(6.dp))
                val badgeColor = when {
                    !verdict.allowed -> HeadingColors.NeonRed
                    verdict.isPrivileged -> HeadingColors.TelemetryGold
                    verdict.requiresConfirmation -> HeadingColors.CyanBright
                    else -> HeadingColors.NeonGreen
                }
                Text(
                    text = "[${verdict.riskTier.code}${if (verdict.isPrivileged) " PRIVILEGED" else ""}] ${verdict.reason}",
                    color = badgeColor,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val cmd = commandInput.trim()
                    if (cmd.isNotEmpty()) {
                        onExecuteCommand(cmd)
                        commandInput = ""
                    }
                },
                enabled = hasPairedDevice && !busy && commandInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("ubuntu_terminal_exec_btn")
            ) {
                Text(if (busy) "Executing..." else "Execute Command", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
            }
        }

        if (history.isEmpty()) {
            HudCard {
                Text("No terminal commands run yet. Read-only inspection commands (ls, df, free, uname) execute directly; mutating & sudo commands prompt confirmation.", color = HeadingColors.TextMuted, fontSize = 11.sp)
            }
        } else {
            history.forEach { entry ->
                HudCard(
                    borderColor = if (entry.isError) HeadingColors.NeonRed else HeadingColors.BorderCyan
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("$ ${entry.command}", color = HeadingColors.CyanBright, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("${entry.riskBadge} • exit ${entry.exitCode}", color = if (entry.isError) HeadingColors.NeonRed else HeadingColors.NeonGreen, fontSize = 10.sp)
                    }
                    if (entry.stdout.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(entry.stdout.trimEnd(), color = HeadingColors.TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                    if (entry.stderr.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(entry.stderr.trimEnd(), color = HeadingColors.NeonRed, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

@Composable
internal fun UbuntuProcessesTab(
    processes: List<UbuntuProcessInfo>,
    hasPairedDevice: Boolean,
    onRefresh: (String) -> Unit,
    onSignalProcess: (UbuntuProcessInfo, String) -> Unit
) {
    var query by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HudCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Filter PID, user, or command") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeadingColors.CyanGlow,
                        unfocusedBorderColor = HeadingColors.BorderCyan,
                        focusedTextColor = HeadingColors.TextPrimary,
                        unfocusedTextColor = HeadingColors.TextPrimary
                    ),
                    modifier = Modifier.weight(1f).testTag("ubuntu_proc_search_input")
                )
                OutlinedButton(
                    onClick = { onRefresh(query) },
                    enabled = hasPairedDevice,
                    border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("ubuntu_proc_refresh_btn")
                ) {
                    Text("Load", color = HeadingColors.CyanBright, fontSize = 12.sp)
                }
            }
        }

        if (processes.isEmpty()) {
            HudCard {
                Text("No processes loaded. Tap Load to inspect running Ubuntu processes.", color = HeadingColors.TextMuted, fontSize = 12.sp)
            }
        } else {
            processes.take(25).forEach { proc ->
                HudCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${proc.command} (PID ${proc.pid})", color = HeadingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("user=${proc.user} • CPU ${proc.cpuPercent}% • MEM ${proc.memPercent}% • ${proc.stat}", color = HeadingColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSignalProcess(proc, "SIGTERM") },
                            border = BorderStroke(1.dp, HeadingColors.TelemetryGold),
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("ubuntu_proc_term_${proc.pid}")
                        ) {
                            Text("SIGTERM", color = HeadingColors.TelemetryGold, fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { onSignalProcess(proc, "SIGKILL") },
                            border = BorderStroke(1.dp, HeadingColors.NeonRed),
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("ubuntu_proc_kill_${proc.pid}")
                        ) {
                            Text("SIGKILL (Priv)", color = HeadingColors.NeonRed, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}
