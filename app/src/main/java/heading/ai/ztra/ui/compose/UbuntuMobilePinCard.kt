package heading.ai.ztra.ui.compose

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import heading.ai.ztra.mcp.DiscoveredDesktopHost
import heading.ai.ztra.mcp.LanDesktopDiscovery
import heading.ai.ztra.mcp.McpPairingPin
import heading.ai.ztra.ui.theme.HeadingColors
import kotlinx.coroutines.delay

/**
 * Displays the phone-generated 6-digit PIN and Phone LAN URL so Windows & Ubuntu
 * HEADING Desktop Companion apps can claim pairing and grant phone-to-PC control.
 */
@Composable
internal fun UbuntuMobilePinPairingCard(
    lanIp: String,
    serverRunning: Boolean,
    serverPort: Int,
    activePin: McpPairingPin?,
    onGenerateMobilePin: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var nowMs by remember(activePin?.pin) { mutableLongStateOf(System.currentTimeMillis()) }
    var showCliCommands by remember { mutableStateOf(false) }

    LaunchedEffect(activePin?.pin, activePin?.expiresAtMs) {
        while (activePin != null && System.currentTimeMillis() < activePin.expiresAtMs) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
        nowMs = System.currentTimeMillis()
    }

    val host = if (lanIp.isBlank() || lanIp.startsWith("127.") || lanIp == "Unavailable") "127.0.0.1" else lanIp
    val resolvedPort = if (serverPort > 0) serverPort else 8765
    val phoneBaseUrl = "http://$host:$resolvedPort"
    val remainingSec = activePin?.let { ((it.expiresAtMs - nowMs) / 1000L).coerceAtLeast(0L) } ?: 0L
    val pinValid = activePin != null && remainingSec > 0L
    val desktopCliCommand = "python3 desktop_agent/heading_desktop_agent.py --lan --pair-mobile $phoneBaseUrl --pin ${if (pinValid) activePin!!.pin else "<PIN>"}"
    val desktopGuiCommand = "python3 desktop_agent/heading_desktop_agent.py --lan --gui"

    HudCard(
        borderColor = if (pinValid) HeadingColors.NeonGreen else HeadingColors.CyanGlow,
        modifier = Modifier.testTag("ubuntu_mobile_pin_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Key, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Phone PIN -> Windows / Ubuntu PC",
                    color = HeadingColors.CyanBright,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Surface(
                color = (if (serverRunning) HeadingColors.NeonGreen else HeadingColors.TelemetryGold).copy(alpha = 0.16f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = if (serverRunning) "PORT $resolvedPort LIVE" else "LISTENER IDLE",
                    color = if (serverRunning) HeadingColors.NeonGreen else HeadingColors.TelemetryGold,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "1. Tap Generate PIN below   2. Open HEADING Desktop on your PC   3. Enter the Phone URL & 6-digit PIN.",
            color = HeadingColors.TextMuted,
            fontSize = 11.5.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Phone URL: $phoneBaseUrl",
            color = HeadingColors.CyanBright,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.testTag("ubuntu_mobile_url_label")
        )
        Spacer(Modifier.height(6.dp))

        if (pinValid) {
            Text(
                text = "PHONE PIN: ${activePin!!.pin}  (${remainingSec}s)",
                color = HeadingColors.NeonGreen,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 3.sp,
                modifier = Modifier.testTag("ubuntu_mobile_pin_value")
            )
        } else {
            Text(
                text = "No active 6-digit Phone PIN.",
                color = HeadingColors.TextMuted,
                fontSize = 12.sp,
                modifier = Modifier.testTag("ubuntu_mobile_pin_empty")
            )
        }

        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onGenerateMobilePin,
            colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("ubuntu_generate_mobile_pin_btn")
        ) {
            Text(
                if (pinValid) "Rotate 6-Digit Phone PIN" else "Generate 6-Digit Phone PIN & Listen",
                color = HeadingColors.VoidBackground,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    clipboard.setText(AnnotatedString(phoneBaseUrl))
                    Toast.makeText(context, "Copied Phone URL", Toast.LENGTH_SHORT).show()
                },
                border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = HeadingColors.CyanBright, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("Copy URL", color = HeadingColors.CyanBright, fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = { showCliCommands = !showCliCommands },
                border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
            ) {
                Text(if (showCliCommands) "Hide CLI Help" else "CLI Commands", color = HeadingColors.CyanBright, fontSize = 11.sp)
            }
        }
        if (showCliCommands) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "CLI: $desktopCliCommand\nGUI: $desktopGuiCommand",
                color = HeadingColors.TextSubtle,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    clipboard.setText(AnnotatedString(desktopCliCommand))
                    Toast.makeText(context, "Copied Desktop Pair CLI", Toast.LENGTH_SHORT).show()
                },
                border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = HeadingColors.CyanBright, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("Copy Pair CLI", color = HeadingColors.CyanBright, fontSize = 11.sp)
            }
        }
    }
}

/**
 * 1-tap Wi-Fi LAN / mDNS host discovery + heading-pair:// URI or JSON payload quick-pair card.
 */
@Composable
internal fun UbuntuDiscoveryAndPayloadCard(
    discoveredHosts: List<DiscoveredDesktopHost>,
    isScanning: Boolean,
    onScanLan: () -> Unit,
    onSelectDiscoveredHost: (DiscoveredDesktopHost) -> Unit,
    onPairPayload: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var payloadInput by remember { mutableStateOf("") }

    HudCard(
        borderColor = HeadingColors.BorderCyanBright,
        modifier = Modifier.testTag("ubuntu_lan_discovery_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Radar, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Auto-Discover PC & Quick Pair URI",
                    color = HeadingColors.CyanBright,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            OutlinedButton(
                enabled = !isScanning,
                onClick = onScanLan,
                border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("ubuntu_scan_lan_btn")
            ) {
                if (isScanning) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = HeadingColors.CyanGlow)
                    Spacer(Modifier.width(6.dp))
                    Text("Scanning...", color = HeadingColors.CyanBright, fontSize = 11.sp)
                } else {
                    Text("Scan LAN", color = HeadingColors.CyanBright, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Automatically finds HEADING Desktop Agents on Wi-Fi (mDNS + /api/pair/info) or accepts a heading-pair:// URI.",
            color = HeadingColors.TextMuted,
            fontSize = 11.sp
        )

        if (discoveredHosts.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            discoveredHosts.forEach { host ->
                Surface(
                    color = HeadingColors.DeepNavy.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onSelectDiscoveredHost(host) }
                        .testTag("ubuntu_discovered_host_${host.name}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Computer, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(host.name, color = HeadingColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("${host.os} • ${host.baseUrl} (${host.via})", color = HeadingColors.TextMuted, fontSize = 10.sp)
                            }
                        }
                        Surface(
                            color = (if (host.pinActive) HeadingColors.NeonGreen else HeadingColors.TelemetryGold).copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (host.pinActive) "Use Host" else "Idle",
                                color = if (host.pinActive) HeadingColors.NeonGreen else HeadingColors.TelemetryGold,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = payloadInput,
            onValueChange = { payloadInput = it },
            label = { Text("Paste heading-pair:// URI or JSON", fontSize = 12.sp) },
            singleLine = true,
            leadingIcon = {
                Icon(Icons.Default.QrCode2, contentDescription = null, tint = HeadingColors.CyanBright, modifier = Modifier.size(18.dp))
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = HeadingColors.CyanGlow,
                unfocusedBorderColor = HeadingColors.BorderCyan,
                focusedTextColor = HeadingColors.TextPrimary,
                unfocusedTextColor = HeadingColors.TextPrimary
            ),
            modifier = Modifier.fillMaxWidth().testTag("ubuntu_pair_payload_input")
        )
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val pasted = clipboard.getText()?.text.orEmpty().trim()
                    if (pasted.isNotEmpty()) {
                        payloadInput = pasted
                        val parsed = LanDesktopDiscovery.parsePairingPayload(pasted)
                        if (parsed != null) onPairPayload(pasted)
                    }
                },
                border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Paste & Apply", color = HeadingColors.CyanBright, fontSize = 11.sp)
            }
            Button(
                enabled = payloadInput.isNotBlank(),
                onClick = { onPairPayload(payloadInput.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("ubuntu_pair_payload_btn")
            ) {
                Text("Apply URI", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }
    }
}
