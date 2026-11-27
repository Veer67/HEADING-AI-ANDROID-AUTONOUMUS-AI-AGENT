package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.device.HardwareMetrics
import heading.ai.ztra.network.provider.ProviderHealth
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingHudShape
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec

/**
 * Screen 13: Screen Awareness matching Reference Image 1 (col 3 row 3).
 * Uses OS MediaProjection consent flow with explicit disclosure and active stop controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScreenAwarenessScreen(
    isScreenSharing: Boolean,
    onStartSession: () -> Unit,
    onStopSession: () -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    extensions: HeadingAppExtensions = HeadingAppExtensions()
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    var showLearnMore by remember { mutableStateOf(false) }
    var inspectSummary by remember { mutableStateOf<String?>(null) }
    var inspectSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var inspecting by remember { mutableStateOf(false) }
    val layout = LocalHeadingLayoutSpec.current
    val compactVertical = layout.isLandscapeCompact || layout.windowHeight < 640.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HeadingTopBar(
            title = "Screen Awareness",
            showBack = true,
            showOrbBadge = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 12.dp, overrideMaxWidth = 640.dp) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(if (compactVertical) 10.dp else 28.dp))

                HeadingEyeGraphic(isActive = isScreenSharing)

                Spacer(modifier = Modifier.height(if (compactVertical) 14.dp else 24.dp))

                Text(
                    text = "Screen Sharing",
                    color = HeadingColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (isScreenSharing) {
                        "Screen Sharing session is currently active. HEADING AI only sees frames while you keep this session open."
                    } else {
                        "Allow HEADING AI to access screen content with your consent."
                    },
                    color = HeadingColors.TextMuted,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(if (compactVertical) 16.dp else 26.dp))

                val pillShape = RoundedCornerShape(50)
                Button(
                    onClick = { if (isScreenSharing) onStopSession() else onStartSession() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    shape = pillShape,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .clip(pillShape)
                        .background(
                            Brush.horizontalGradient(
                                if (isScreenSharing) {
                                    listOf(HeadingColors.NeonRed, Color(0xFFB91C1C))
                                } else {
                                    listOf(HeadingColors.CyanCore, HeadingColors.CyanGlow, HeadingColors.CyanCore)
                                }
                            )
                        )
                        .border(1.4.dp, Color.White.copy(alpha = 0.72f), pillShape)
                        .testTag("screen_awareness_session_btn")
                ) {
                    Text(
                        text = if (isScreenSharing) "Stop Session" else "Start Session",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (isScreenSharing) {
                    OutlinedButton(
                        enabled = !inspecting,
                        onClick = {
                            inspecting = true
                            scope.launch {
                                val (summary, followUps) = extensions.onInspectActiveScreen()
                                inspectSummary = summary
                                inspectSuggestions = followUps
                                inspecting = false
                            }
                        },
                        border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("screen_inspect_now_btn")
                    ) {
                        Text(
                            text = if (inspecting) "Inspecting Active Frame..." else "Inspect Active Screen (OCR + Accessibility)",
                            color = HeadingColors.CyanBright,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                inspectSummary?.let { text ->
                    HudCard(
                        borderColor = HeadingColors.CyanGlow,
                        modifier = Modifier.testTag("screen_intel_result_card")
                    ) {
                        Text("Screen Intelligence Snapshot", color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(text, color = HeadingColors.TextPrimary, fontSize = 11.sp, lineHeight = 16.sp)
                        if (inspectSuggestions.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                inspectSuggestions.forEach { suggestion ->
                                    AssistChip(
                                        onClick = { /* Contextual suggestion pill shown for operator guidance */ },
                                        label = { Text(suggestion, fontSize = 10.sp) },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = HeadingColors.CyanCore.copy(alpha = 0.16f),
                                            labelColor = HeadingColors.CyanBright
                                        )
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                HudCard(
                    borderColor = HeadingColors.BorderCyan,
                    chamferDp = 10,
                    onClick = { showLearnMore = true },
                    modifier = Modifier.testTag("screen_awareness_learn_more_btn")
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Text("Learn More", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showLearnMore) {
        AlertDialog(
            onDismissRequest = { showLearnMore = false },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("How Screen Awareness Works", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
            text = {
                Text(
                    "• Consent-First: Uses Android's official MediaProjection system dialog every session.\n" +
                        "• Transparent Indicator: A persistent notification & top STOP banner stay visible while active.\n" +
                        "• Zero Covert Capture: HEADING never records your screen in the background without an active session.",
                    color = HeadingColors.TextMuted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showLearnMore = false }) {
                    Text("Got It", color = HeadingColors.CyanGlow)
                }
            }
        )
    }
}

/**
 * Screen 14: Diagnostics matching Reference Image 1 (col 4 row 3).
 * Displays truthful live diagnostics + "Generate Report" redacted clipboard export.
 */
@Composable
fun DiagnosticsScreen(
    redactedDiagnostics: String,
    hardware: HardwareMetrics?,
    configuredProviderCount: Int,
    providerHealthStates: Map<String, ProviderHealth>,
    voskReady: Boolean,
    onOpenProviders: () -> Unit,
    onOpenDeviceIntel: () -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    extensions: HeadingAppExtensions = HeadingAppExtensions()
) {
    BackHandler(onBack = onBack)
    val clipboard = LocalClipboardManager.current
    var reportCopied by remember { mutableStateOf(false) }

    val healthyCount = providerHealthStates.values.count { it.reachable }
    val appHealthOk = hardware != null && !hardware.isLowMemory

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp)
    ) {
        HeadingTopBar(
            title = "Diagnostics",
            showBack = true,
            showOrbBadge = false,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay,
            trailingContent = {
                IconButton(onClick = onOpenDeviceIntel, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Device Intel", tint = HeadingColors.CyanBright)
                }
            }
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 800.dp) {
            DiagnosticStatusRow(
                title = "App Health",
                subtitle = if (appHealthOk) "All local systems operational" else "Low available RAM detected",
                isHealthy = appHealthOk,
                testTag = "diag_app_health",
                onClick = onOpenDeviceIntel
            )

            DiagnosticStatusRow(
                title = "AI Providers",
                subtitle = "$configuredProviderCount keys saved • $healthyCount tested reachable",
                isHealthy = configuredProviderCount > 0,
                testTag = "diag_ai_providers",
                onClick = onOpenProviders
            )

            DiagnosticStatusRow(
                title = "Runtime",
                subtitle = buildString {
                    append(if (voskReady) "Vosk wake-word & biometrics active" else "Vosk initializing in background")
                    if (extensions.mcpServerRunning) append(" • MCP LAN :${extensions.mcpServerPort}")
                },
                isHealthy = voskReady,
                testTag = "diag_runtime",
                onClick = onOpenDeviceIntel
            )

            DiagnosticStatusRow(
                title = "Performance",
                subtitle = hardware?.let { "${it.availableRamMb} MB free RAM • Thermal: ${it.thermalStatus}" } ?: "Telemetry unavailable",
                isHealthy = hardware != null && !hardware.isLowMemory,
                testTag = "diag_performance",
                onClick = onOpenDeviceIntel
            )

            HeadingPrimaryButton(
                text = "Generate Report",
                testTag = "copy_diagnostics_btn",
                onClick = {
                    clipboard.setText(AnnotatedString(redactedDiagnostics))
                    reportCopied = true
                }
            )

            val recentErrors = remember(providerHealthStates, extensions.providerUsageSnapshots) {
                buildList {
                    providerHealthStates.forEach { (pid, h) ->
                        if (!h.reachable && !h.errorMessage.isNullOrBlank()) add("$pid: ${h.errorMessage}")
                    }
                    extensions.providerUsageSnapshots.forEach { (pid, u) ->
                        if (!u.lastError.isNullOrBlank()) add("$pid (${u.failureCount} fails): ${u.lastError}")
                    }
                }.distinct().take(4)
            }

            if (recentErrors.isNotEmpty()) {
                HudCard(borderColor = HeadingColors.TelemetryGold, modifier = Modifier.testTag("diag_recent_errors_card")) {
                    Text("Recent Provider Notices", color = HeadingColors.TelemetryGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    recentErrors.forEach { msg ->
                        Text("• $msg", color = HeadingColors.TextMuted, fontSize = 11.sp)
                    }
                }
            }

            HudCard {
                Text("Redacted Diagnostic Preview (API Keys Stripped)", color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = HeadingColors.VoidBackground,
                    border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = redactedDiagnostics,
                        color = HeadingColors.TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                if (reportCopied) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Copied redacted diagnostic report to clipboard.", color = HeadingColors.NeonGreen, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun DiagnosticStatusRow(
    title: String,
    subtitle: String,
    isHealthy: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    HudCard(chamferDp = 10, onClick = onClick, modifier = Modifier.testTag(testTag)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (isHealthy) {
                    HudGreenCheckBadge(contentDescription = "Healthy", size = 28.dp)
                } else {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = "Attention needed",
                        tint = HeadingColors.TelemetryGold,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.padding(end = 8.dp)) {
                    Text(title, color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, color = if (isHealthy) HeadingColors.NeonGreen else HeadingColors.TelemetryGold, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(">", color = HeadingColors.CyanBright, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}
