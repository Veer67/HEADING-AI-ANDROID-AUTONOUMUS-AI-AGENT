package heading.ai.ztra.ui.compose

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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.model.GeminiConstants
import heading.ai.ztra.ui.theme.HeadingColors

@Composable
internal fun VoiceActionRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailingLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    HudCard(
        onClick = onClick,
        chamferDp = 12,
        modifier = Modifier.defaultMinSize(minHeight = 64.dp).testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HudSquareIconBadge(
                icon = icon,
                contentDescription = title,
                size = 40.dp,
                iconSize = 20.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = title,
                    color = HeadingColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = HeadingColors.TextMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = trailingLabel, color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Icon(imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = HeadingColors.CyanBright, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
internal fun VoiceProfilePickerDialog(
    selectedVoice: String,
    onSelect: (String) -> Unit,
    onOpenFullLibrary: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HeadingColors.SurfaceCard,
        title = { Text("Select Voice Timbre", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
        text = {
            Column {
                GeminiConstants.SUPPORTED_VOICES.forEach { voice ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedVoice == voice,
                            onClick = {
                                onSelect(voice)
                                onDismiss()
                            },
                            colors = RadioButtonDefaults.colors(selectedColor = HeadingColors.CyanGlow)
                        )
                        Text(voice, color = HeadingColors.TextPrimary, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onOpenFullLibrary()
            }) {
                Text("Open Full Library", color = HeadingColors.CyanBright)
            }
        }
    )
}

@Composable
internal fun VoiceLanguagePickerDialog(
    selectedLanguage: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HeadingColors.SurfaceCard,
        title = { Text("Select Language", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
        text = {
            Column {
                GeminiConstants.SUPPORTED_LANGUAGES.take(7).forEach { lang ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedLanguage == lang,
                            onClick = {
                                onSelect(lang)
                                onDismiss()
                            },
                            colors = RadioButtonDefaults.colors(selectedColor = HeadingColors.CyanGlow)
                        )
                        Text(lang, color = HeadingColors.TextPrimary, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = HeadingColors.CyanGlow)
            }
        }
    )
}
