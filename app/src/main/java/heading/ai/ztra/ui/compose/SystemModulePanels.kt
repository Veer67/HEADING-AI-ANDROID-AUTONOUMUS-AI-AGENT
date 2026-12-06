package heading.ai.ztra.ui.compose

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.automation.safety.SafetyPolicyEngine
import heading.ai.ztra.automation.task.BackgroundTaskStatus
import heading.ai.ztra.ui.theme.HeadingColors

@Composable
internal fun VirtualCursorControlCard(
    extensions: HeadingAppExtensions
) {
    HudCard(
        borderColor = if (extensions.cursorEnabled) HeadingColors.BorderCyanBright else HeadingColors.BorderCyan,
        modifier = Modifier.testTag("virtual_cursor_panel")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    Icons.Default.Mouse,
                    contentDescription = null,
                    tint = if (extensions.cursorEnabled) HeadingColors.CyanGlow else HeadingColors.TextMuted,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.padding(end = 8.dp)) {
                    Text("Virtual Cursor Overlay", color = HeadingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(extensions.cursorPositionLabel, color = HeadingColors.TextMuted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Switch(
                checked = extensions.cursorEnabled,
                onCheckedChange = extensions.onToggleCursorEnabled,
                colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                modifier = Modifier.testTag("toggle_virtual_cursor")
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { extensions.onToggleCursorOverlayMode(true) },
                border = BorderStroke(1.dp, if (extensions.cursorUseAccessibilityOverlay) HeadingColors.CyanBright else HeadingColors.BorderCyan),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp).testTag("cursor_mode_a11y_btn")
            ) {
                Text(
                    text = if (extensions.cursorUseAccessibilityOverlay) "● A11y Overlay" else "A11y Overlay",
                    color = if (extensions.cursorUseAccessibilityOverlay) HeadingColors.CyanBright else HeadingColors.TextMuted,
                    fontSize = 11.sp
                )
            }
            OutlinedButton(
                onClick = { extensions.onToggleCursorOverlayMode(false) },
                border = BorderStroke(1.dp, if (!extensions.cursorUseAccessibilityOverlay) HeadingColors.CyanBright else HeadingColors.BorderCyan),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp).testTag("cursor_mode_window_btn")
            ) {
                Text(
                    text = if (!extensions.cursorUseAccessibilityOverlay) "● App Overlay" else "App Overlay",
                    color = if (!extensions.cursorUseAccessibilityOverlay) HeadingColors.CyanBright else HeadingColors.TextMuted,
                    fontSize = 11.sp
                )
            }
        }
        if (extensions.cursorEnabled) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = extensions.onCenterTestCursor,
                    border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("cursor_test_move_btn")
                ) {
                    Text("Show Pointer", color = HeadingColors.CyanBright, fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = extensions.onHideCursor,
                    border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("cursor_hide_btn")
                ) {
                    Text("Hide Pointer", color = HeadingColors.TextMuted, fontSize = 11.sp)
                }
            }
        }
        if (!extensions.cursorUseAccessibilityOverlay && !extensions.overlayPermissionGranted) {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                onClick = extensions.onRequestOverlayPermission,
                border = BorderStroke(1.dp, HeadingColors.TelemetryGold),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("grant_overlay_perm_btn")
            ) {
                Text("Grant Draw Over Apps Permission", color = HeadingColors.TelemetryGold, fontSize = 11.sp)
            }
        }
    }
}

@Composable
internal fun BackgroundTasksQueueCard(
    extensions: HeadingAppExtensions
) {
    HudCard(modifier = Modifier.testTag("background_tasks_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Schedule, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(19.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Background Tasks (${extensions.backgroundTasks.size})",
                    color = HeadingColors.CyanBright,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (extensions.backgroundTasks.any {
                    it.status == BackgroundTaskStatus.COMPLETED ||
                        it.status == BackgroundTaskStatus.CANCELLED ||
                        it.status == BackgroundTaskStatus.FAILED
                }
            ) {
                TextButton(onClick = extensions.onClearCompletedBackgroundTasks, modifier = Modifier.testTag("bg_clear_btn")) {
                    Text("Clear Done", color = HeadingColors.TextMuted, fontSize = 11.sp)
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { extensions.onQueueBackgroundTask("Device Health Snapshot", "health_snapshot", 0L, false) },
                border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("bg_queue_health_btn")
            ) {
                Text("Queue Check", color = HeadingColors.CyanBright, fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = { extensions.onQueueBackgroundTask("10s Timed Reminder", "reminder_notify", 10L, true) },
                border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("bg_schedule_alarm_btn")
            ) {
                Text("Schedule +10s", color = HeadingColors.CyanBright, fontSize = 11.sp)
            }
        }
        if (extensions.backgroundTasks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            extensions.backgroundTasks.take(4).forEach { bg ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                        Text(
                            text = "${bg.title} • ${bg.status.label}",
                            color = HeadingColors.TextPrimary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${bg.scheduler}: ${bg.summary}",
                            color = HeadingColors.TextMuted,
                            fontSize = 10.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (bg.status == BackgroundTaskStatus.ENQUEUED ||
                        bg.status == BackgroundTaskStatus.SCHEDULED_ALARM ||
                        bg.status == BackgroundTaskStatus.RUNNING
                    ) {
                        TextButton(
                            onClick = { extensions.onCancelBackgroundTask(bg.taskId) },
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp).testTag("bg_cancel_${bg.taskId}")
                        ) {
                            Text("Cancel", color = HeadingColors.NeonRed, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AccessibilitySafetyCard(
    accessibilityEnabled: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onShowGuide: () -> Unit
) {
    HudCard(borderColor = if (accessibilityEnabled) HeadingColors.NeonGreen else HeadingColors.BorderCyan) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    Icons.Default.Security,
                    contentDescription = null,
                    tint = if (accessibilityEnabled) HeadingColors.NeonGreen else HeadingColors.CyanGlow,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.padding(end = 8.dp)) {
                    Text(
                        "Accessibility & Financial Safety",
                        color = HeadingColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (accessibilityEnabled) "Active • Banking/OTP apps hard-blocked" else "Optional • Disabled until granted by user",
                        color = HeadingColors.TextMuted,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            OutlinedButton(
                onClick = onOpenAccessibilitySettings,
                border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("tasks_accessibility_btn")
            ) {
                Text(if (accessibilityEnabled) "Manage" else "Enable", color = HeadingColors.CyanBright, fontSize = 12.sp)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Hard-blocked (${SafetyPolicyEngine.toolCatalog.size} guarded tools): banking, UPI, passwords & OTPs.",
            color = HeadingColors.NeonRed,
            fontSize = 11.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedButton(
            onClick = onShowGuide,
            border = BorderStroke(1.dp, HeadingColors.BorderCyan),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("tasks_a11y_onboarding_btn")
        ) {
            Text("Accessibility Purpose, Limits & Disable Guide", color = HeadingColors.CyanBright, fontSize = 11.sp)
        }
    }
}
