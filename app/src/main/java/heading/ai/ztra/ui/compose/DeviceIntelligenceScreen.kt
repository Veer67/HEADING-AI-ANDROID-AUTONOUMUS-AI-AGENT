package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.device.BatteryMetrics
import heading.ai.ztra.device.HardwareMetrics
import heading.ai.ztra.device.NetworkMetrics
import heading.ai.ztra.device.UsbDeviceInfo
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec
import kotlinx.coroutines.launch

import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.TextButton

/**
 * Screen 11: Device & Runtime matching Reference Image 1 (col 1 row 3) with measured OS telemetry
 * and adaptive side-by-side cards on medium/expanded displays.
 */
@Composable
fun DeviceIntelligenceScreen(
    battery: BatteryMetrics?,
    hardware: HardwareMetrics?,
    network: NetworkMetrics?,
    usb: UsbDeviceInfo?,
    voskReady: Boolean,
    onMeasurePing: suspend () -> Long?,
    onOpenDiagnostics: () -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    extensions: HeadingAppExtensions = HeadingAppExtensions()
) {
    BackHandler(onBack = onBack)
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val layout = LocalHeadingLayoutSpec.current
    var pingMs by remember(network?.latencyMs) { mutableStateOf(network?.latencyMs) }
    var isTestingPing by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(bottom = 20.dp)
    ) {
        HeadingTopBar(
            title = "Device & Runtime",
            showBack = true,
            showOrbBadge = false,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay,
            trailingContent = {
                IconButton(onClick = onOpenDiagnostics, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Diagnostics", tint = HeadingColors.CyanBright)
                }
            }
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 840.dp) {
            HudCard(borderColor = HeadingColors.BorderCyanBright) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HudSquareIconBadge(icon = Icons.Default.PhoneAndroid, contentDescription = "Device", size = 46.dp, iconSize = 26.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (hardware != null) "${hardware.brand} ${hardware.model}" else "Device Unavailable",
                            color = HeadingColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = hardware?.androidVersion ?: "OS version unavailable",
                            color = HeadingColors.CyanBright,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HardwareSplitCard(
                    icon = Icons.Default.Memory,
                    label = "RAM",
                    primaryValue = hardware?.let { String.format("%.1f GB", it.totalRamMb / 1024f) } ?: "N/A",
                    secondaryValue = hardware?.let { "${it.availableRamMb} MB free" } ?: "Unavailable",
                    modifier = Modifier.weight(1f)
                )
                HardwareSplitCard(
                    icon = Icons.Default.Storage,
                    label = "Storage",
                    primaryValue = hardware?.let { "${it.totalStorageGb.toInt()} GB" } ?: "N/A",
                    secondaryValue = hardware?.let { "${it.freeStorageGb} GB free" } ?: "Unavailable",
                    modifier = Modifier.weight(1f)
                )
            }

            HudCard {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text("Runtime Status", color = HeadingColors.TextMuted, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .background(if (voskReady) HeadingColors.NeonGreen else HeadingColors.TelemetryGold, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = if (voskReady) "Ready" else "Initializing",
                            color = HeadingColors.TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = if (voskReady) "Vosk wake-word & owner biometrics ready" else "Wake-word engine initializing",
                        color = HeadingColors.CyanBright,
                        fontSize = 11.sp
                    )
                }
            }

            HeadingPrimaryButton(
                text = "View Diagnostics >",
                testTag = "device_view_diagnostics_btn",
                onClick = onOpenDiagnostics
            )

            if (layout.useTwoColumnCards) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BatteryThermalTelemetryCard(battery = battery, hardware = hardware, modifier = Modifier.weight(1f))
                    NetworkUsbTelemetryCard(
                        network = network,
                        usb = usb,
                        pingMs = pingMs,
                        isTestingPing = isTestingPing,
                        onMeasurePingClick = {
                            scope.launch {
                                isTestingPing = true
                                pingMs = onMeasurePing()
                                isTestingPing = false
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                BatteryThermalTelemetryCard(battery = battery, hardware = hardware)
                NetworkUsbTelemetryCard(
                    network = network,
                    usb = usb,
                    pingMs = pingMs,
                    isTestingPing = isTestingPing,
                    onMeasurePingClick = {
                        scope.launch {
                            isTestingPing = true
                            pingMs = onMeasurePing()
                            isTestingPing = false
                        }
                    }
                )
            }

            extensions.hardwareCapabilityReport?.let { capReport ->
                HudCard(modifier = Modifier.testTag("hardware_capability_card")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Sensors, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Hardware Capability Audit [Measured]", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val camSummary = if (capReport.cameras.isEmpty()) "None reported" else capReport.cameras.joinToString { "${it.lensFacing} (${it.hardwareLevel})" }
                    TelemetryLine("Camera2 Modules (${capReport.cameras.size})", camSummary)
                    val sensorSummary = if (capReport.sensors.isEmpty()) "None reported" else capReport.sensors.take(4).joinToString { it.typeLabel }
                    TelemetryLine("Sensors (${capReport.sensors.size})", sensorSummary)
                    TelemetryLine("Vibrator / Amp Control", if (capReport.hasVibrator) "Yes (amp=${capReport.vibratorAmplitudeControl})" else "Unavailable")
                    TelemetryLine("Media Volume", "${capReport.musicStreamCurrentVolume}/${capReport.musicStreamMaxVolume}")
                    TelemetryLine("Hardware Keystore", if (capReport.hardwareKeystoreActive) "Active (AES-GCM)" else "App-Scoped Fallback")
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (capReport.canWriteSystemSettings) "WRITE_SETTINGS: Granted" else "WRITE_SETTINGS: Disabled",
                            color = if (capReport.canWriteSystemSettings) HeadingColors.NeonGreen else HeadingColors.TelemetryGold,
                            fontSize = 12.sp
                        )
                        if (!capReport.canWriteSystemSettings) {
                            TextButton(
                                onClick = extensions.onRequestWriteSettingsPermission,
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp).testTag("hw_grant_write_settings_btn")
                            ) {
                                Text("Grant", color = HeadingColors.CyanBright, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryThermalTelemetryCard(
    battery: BatteryMetrics?,
    hardware: HardwareMetrics?,
    modifier: Modifier = Modifier
) {
    HudCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = HeadingColors.NeonGreen, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Battery & Thermal [Measured]", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (battery != null) {
            TelemetryLine("Charge & Source", "${battery.levelPercent}% (${battery.powerSource})")
            TelemetryLine("Battery Temp / Health", "${battery.temperatureCelsius}°C • ${battery.health}")
        }
        TelemetryLine("Thermal Headroom", hardware?.thermalStatus ?: "Unavailable")
    }
}

@Composable
private fun NetworkUsbTelemetryCard(
    network: NetworkMetrics?,
    usb: UsbDeviceInfo?,
    pingMs: Long?,
    isTestingPing: Boolean,
    onMeasurePingClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    HudCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.NetworkPing, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Network & USB [Measured]", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (network != null) {
            TelemetryLine("Transport", "${network.networkType} (${if (network.isConnected) "Connected" else "Offline"})")
            TelemetryLine("Measured Latency", pingMs?.let { "$it ms (HTTP 204)" } ?: "Not measured yet")
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Icon(Icons.Default.Usb, contentDescription = null, tint = HeadingColors.TextMuted, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (usb == null || usb.count == 0) "USB/OTG: None attached" else "USB/OTG: ${usb.devices.joinToString()}",
                color = HeadingColors.TextMuted,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onMeasurePingClick,
            border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("measure_ping_btn")
        ) {
            Text(if (isTestingPing) "Measuring Ping..." else "Run Live Latency Test", color = HeadingColors.CyanBright, fontSize = 12.sp)
        }
    }
}

@Composable
private fun HardwareSplitCard(icon: ImageVector, label: String, primaryValue: String, secondaryValue: String, modifier: Modifier) {
    HudCard(modifier = modifier, chamferDp = 10) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HudSquareIconBadge(icon = icon, contentDescription = label, size = 34.dp, iconSize = 18.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(label, color = HeadingColors.TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(primaryValue, color = HeadingColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(secondaryValue, color = HeadingColors.CyanBright, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TelemetryLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = HeadingColors.TextMuted, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(modifier = Modifier.width(8.dp))
        Text(value, color = HeadingColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
