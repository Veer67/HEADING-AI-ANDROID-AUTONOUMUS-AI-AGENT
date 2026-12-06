package heading.ai.ztra.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.audio.ElevenLabsModel
import heading.ai.ztra.audio.ElevenLabsVoiceClient
import heading.ai.ztra.ui.theme.HeadingColors
import kotlinx.coroutines.launch

/**
 * Modular ElevenLabs BYOK API & Credits management section embedded inside Voice Center.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VoiceElevenLabsCreditPanel(
    extensions: HeadingAppExtensions,
    quotaNote: String,
    onQuotaNoteChanged: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var keyDraft by remember { mutableStateOf("") }
    var keyVisible by remember { mutableStateOf(false) }
    var voiceIdDraft by remember(extensions.elevenLabsVoiceId) {
        mutableStateOf(extensions.elevenLabsVoiceId.ifBlank { ElevenLabsVoiceClient.DEFAULT_VOICE_ID })
    }
    var activePreviewUrl by remember { mutableStateOf("") }
    var activeVoiceLabel by remember { mutableStateOf("") }
    var statusBanner by remember { mutableStateOf("") }
    var busyAction by remember { mutableStateOf(false) }

    val limit = extensions.elevenLabsCreditsLimit
    val used = extensions.elevenLabsCreditsUsed
    val remaining = (limit - used).coerceAtLeast(0)
    val usageFraction = if (limit > 0) (used.toFloat() / limit.toFloat()).coerceIn(0f, 1f) else 0f
    val creditsExhausted = limit > 0 && remaining <= 0
    val barColor = when {
        creditsExhausted -> HeadingColors.NeonRed
        limit > 0 && remaining < (limit * 0.2f) -> HeadingColors.TelemetryGold
        else -> HeadingColors.NeonGreen
    }

    Spacer(modifier = Modifier.height(10.dp))
    HudCard(
        borderColor = if (creditsExhausted) HeadingColors.NeonRed else HeadingColors.BorderCyanBright,
        chamferDp = 12,
        modifier = Modifier.testTag("elevenlabs_credit_panel")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Key, contentDescription = null, tint = HeadingColors.CyanBright, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "ElevenLabs API & Credits",
                    color = HeadingColors.CyanBright,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            HeadingStatusPill(
                text = when {
                    !extensions.elevenLabsConfigured -> "Key Needed"
                    creditsExhausted -> "0 Credits Left"
                    limit > 0 -> "$remaining Left"
                    else -> "BYOK Ready"
                },
                accent = when {
                    !extensions.elevenLabsConfigured -> HeadingColors.TelemetryGold
                    creditsExhausted -> HeadingColors.NeonRed
                    else -> HeadingColors.NeonGreen
                }
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Keystore Status: ${if (extensions.elevenLabsConfigured) extensions.elevenLabsMaskedKey else "Not configured"}",
            color = HeadingColors.TextMuted,
            fontSize = 11.sp,
            modifier = Modifier.testTag("elevenlabs_key_status")
        )

        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = keyDraft,
            onValueChange = { keyDraft = it },
            label = { Text("Paste ElevenLabs API Key (sk_...)", color = HeadingColors.TextMuted, fontSize = 12.sp) },
            singleLine = true,
            visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                Row {
                    IconButton(onClick = {
                        val pasted = clipboard.getText()?.text.orEmpty().trim()
                        if (pasted.isNotEmpty()) keyDraft = pasted
                    }) {
                        Icon(Icons.Default.ContentPaste, contentDescription = "Paste ElevenLabs key", tint = HeadingColors.CyanBright, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { keyVisible = !keyVisible }) {
                        Icon(
                            imageVector = if (keyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle key visibility",
                            tint = HeadingColors.TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = HeadingColors.CyanGlow,
                unfocusedBorderColor = HeadingColors.BorderCyan,
                focusedTextColor = HeadingColors.TextPrimary,
                unfocusedTextColor = HeadingColors.TextPrimary
            ),
            modifier = Modifier.fillMaxWidth().testTag("elevenlabs_api_key_input")
        )

        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                enabled = keyDraft.trim().isNotEmpty() && !busyAction,
                onClick = {
                    val clean = keyDraft.trim()
                    extensions.onSaveElevenLabsApiKey(clean)
                    keyDraft = ""
                    busyAction = true
                    statusBanner = "API key saved to Keystore; refreshing credit balance..."
                    scope.launch {
                        val msg = extensions.onRefreshElevenLabsQuota()
                        onQuotaNoteChanged(msg)
                        statusBanner = msg
                        busyAction = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("elevenlabs_save_key_btn")
            ) {
                Text("Save Key & Check", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            if (extensions.elevenLabsConfigured) {
                OutlinedButton(
                    onClick = {
                        extensions.onClearElevenLabsApiKey()
                        onQuotaNoteChanged("")
                        activePreviewUrl = ""
                        statusBanner = "Cleared ElevenLabs key; Android Offline TTS active."
                    },
                    border = BorderStroke(1.dp, HeadingColors.NeonRed),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("elevenlabs_clear_key_btn")
                ) {
                    Text("Clear", color = HeadingColors.NeonRed, fontSize = 12.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = quotaNote.ifBlank {
                        if (extensions.elevenLabsConfigured) "Tap Refresh to load ElevenLabs balance"
                        else "Add your ElevenLabs API key above to track credits"
                    },
                    color = if (creditsExhausted) HeadingColors.NeonRed else HeadingColors.TextPrimary,
                    fontSize = 11.sp,
                    modifier = Modifier.testTag("elevenlabs_quota_label")
                )
                if (extensions.elevenLabsLastCharsCharged > 0) {
                    Text(
                        text = "Last spoken reply: -${extensions.elevenLabsLastCharsCharged} credits",
                        color = HeadingColors.TelemetryGold,
                        fontSize = 11.sp,
                        modifier = Modifier.testTag("elevenlabs_last_charge_label")
                    )
                }
            }
            OutlinedButton(
                enabled = !busyAction,
                onClick = {
                    busyAction = true
                    scope.launch {
                        val msg = extensions.onRefreshElevenLabsQuota()
                        onQuotaNoteChanged(msg)
                        busyAction = false
                    }
                },
                border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("elevenlabs_check_quota_btn")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = HeadingColors.CyanBright, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Refresh", color = HeadingColors.CyanBright, fontSize = 11.sp)
            }
        }

        if (limit > 0) {
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { usageFraction },
                color = barColor,
                trackColor = HeadingColors.VoidBackground,
                modifier = Modifier.fillMaxWidth().height(6.dp).testTag("elevenlabs_credits_progress")
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Tier: ${extensions.elevenLabsTier.ifBlank { "active" }} • $remaining / $limit credits remaining",
                color = HeadingColors.TextMuted,
                fontSize = 10.sp
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text("Synthesis Model", color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ElevenLabsModel.entries.forEach { m ->
                FilterChip(
                    selected = extensions.elevenLabsModelId == m.modelId,
                    onClick = { extensions.onChangeElevenLabsModel(m.modelId) },
                    label = { Text(m.label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.24f),
                        selectedLabelColor = HeadingColors.CyanBright,
                        labelColor = HeadingColors.TextMuted
                    ),
                    modifier = Modifier.testTag("elevenlabs_model_chip_${m.modelId}")
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text("Voice ID & 0-Credit Sample Audition", color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedTextField(
            value = voiceIdDraft,
            onValueChange = { voiceIdDraft = it },
            label = { Text("ElevenLabs Voice ID", color = HeadingColors.TextMuted, fontSize = 12.sp) },
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = {
                    val pasted = clipboard.getText()?.text.orEmpty().trim()
                    if (pasted.isNotEmpty()) voiceIdDraft = pasted
                }) {
                    Icon(Icons.Default.ContentPaste, contentDescription = "Paste Voice ID", tint = HeadingColors.CyanBright, modifier = Modifier.size(18.dp))
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = HeadingColors.CyanGlow,
                unfocusedBorderColor = HeadingColors.BorderCyan,
                focusedTextColor = HeadingColors.TextPrimary,
                unfocusedTextColor = HeadingColors.TextPrimary
            ),
            modifier = Modifier.fillMaxWidth().testTag("elevenlabs_voice_id_input")
        )

        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                enabled = voiceIdDraft.trim().isNotEmpty() && !busyAction,
                onClick = {
                    val id = voiceIdDraft.trim()
                    extensions.onSetElevenLabsVoiceId(id)
                    if (!extensions.elevenLabsConfigured) {
                        statusBanner = "Saved Voice ID $id locally. Add API key to verify name & demo sample."
                        return@OutlinedButton
                    }
                    busyAction = true
                    scope.launch {
                        val res = extensions.onLookupElevenLabsVoice(id)
                        busyAction = false
                        res.fold(
                            onSuccess = { voice ->
                                activeVoiceLabel = "${voice.name} (${voice.category})"
                                activePreviewUrl = voice.previewUrl
                                statusBanner = if (voice.previewUrl.isNotBlank()) {
                                    "Applied ${voice.name}. Free demo clip ready (0 credits)."
                                } else {
                                    "Applied ${voice.name} (${voice.voiceId})."
                                }
                            },
                            onFailure = { err ->
                                statusBanner = err.message ?: "Voice lookup failed"
                            }
                        )
                    }
                },
                border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("elevenlabs_apply_voice_btn")
            ) {
                Text("Apply Voice ID", color = HeadingColors.CyanBright, fontSize = 11.sp)
            }

            OutlinedButton(
                enabled = extensions.elevenLabsConfigured && !busyAction,
                onClick = {
                    busyAction = true
                    scope.launch {
                        val res = extensions.onLoadElevenLabsVoices()
                        busyAction = false
                        res.fold(
                            onSuccess = { list -> statusBanner = "Loaded ${list.size} voice(s) from ElevenLabs account." },
                            onFailure = { err -> statusBanner = err.message ?: "Unable to list voices" }
                        )
                    }
                },
                border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("elevenlabs_load_voices_btn")
            ) {
                Text("Load My Voices", color = HeadingColors.CyanBright, fontSize = 11.sp)
            }
        }

        if (activePreviewUrl.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    val res = extensions.onPlayElevenLabsPreviewUrl(activePreviewUrl)
                    statusBanner = res.fold(
                        onSuccess = { "$it ${if (activeVoiceLabel.isNotBlank()) "• $activeVoiceLabel" else ""}" },
                        onFailure = { it.message ?: "Unable to play preview clip" }
                    )
                },
                border = BorderStroke(1.dp, HeadingColors.NeonGreen),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("elevenlabs_play_preview_btn")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = HeadingColors.NeonGreen, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Play Free Voice Demo (0 Credits)", color = HeadingColors.NeonGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (extensions.elevenLabsAccountVoices.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                extensions.elevenLabsAccountVoices.take(8).forEach { voice ->
                    FilterChip(
                        selected = voice.voiceId == voiceIdDraft.trim(),
                        onClick = {
                            voiceIdDraft = voice.voiceId
                            activePreviewUrl = voice.previewUrl
                            activeVoiceLabel = "${voice.name} (${voice.category})"
                            extensions.onSetElevenLabsVoiceId(voice.voiceId)
                            statusBanner = "Selected ${voice.name}${if (voice.previewUrl.isNotBlank()) " • Free demo ready" else ""}"
                        },
                        label = {
                            Text(
                                voice.name.ifBlank { voice.voiceId },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 11.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.24f),
                            selectedLabelColor = HeadingColors.CyanBright,
                            labelColor = HeadingColors.TextMuted
                        ),
                        modifier = Modifier.testTag("elevenlabs_voice_chip_${voice.voiceId}")
                    )
                }
            }
        }

        if (statusBanner.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(statusBanner, color = HeadingColors.CyanBright, fontSize = 11.sp, modifier = Modifier.testTag("elevenlabs_status_banner"))
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Demo samples use 0 credits. Speaking AI replies deducts 1 ElevenLabs credit per character; switch TTS to Android Offline anytime for 0-credit replies.",
            color = HeadingColors.TextMuted,
            fontSize = 10.sp
        )
    }
}
