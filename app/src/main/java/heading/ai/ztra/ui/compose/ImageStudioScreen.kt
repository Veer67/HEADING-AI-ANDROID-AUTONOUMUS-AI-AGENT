package heading.ai.ztra.ui.compose

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.network.image.CloudflareImageClient
import heading.ai.ztra.network.image.GeneratedImageResult
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors
import kotlinx.coroutines.launch

/**
 * Cloudflare Workers AI Image Studio screen (FLUX.1 Schnell, SDXL Lightning, SDXL Base, Lucid Origin)
 * with Keystore credential management, Neuron quota gauge, PNG preview, MediaStore Save, and FileProvider Share.
 */
@Composable
fun ImageStudioScreen(
    initialPrompt: String = "",
    hasCredentials: Boolean,
    maskedAccountId: String,
    maskedToken: String,
    neuronsUsedToday: Long,
    onSaveCredentials: (accountId: String, apiToken: String) -> Unit,
    onClearCredentials: () -> Unit,
    onGenerateImage: suspend (prompt: String, negativePrompt: String, modelId: String, width: Int, height: Int, steps: Int) -> Result<GeneratedImageResult>,
    onSaveToGallery: (String) -> String,
    onShareGeneratedImage: (String) -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()

    var prompt by remember(initialPrompt) { mutableStateOf(initialPrompt) }
    var negativePrompt by remember { mutableStateOf("") }
    var selectedModelId by remember { mutableStateOf(CloudflareImageClient.DEFAULT_MODEL_ID) }
    var selectedSize by remember { mutableIntStateOf(768) }
    var selectedSteps by remember { mutableIntStateOf(4) }
    var showCredentialsEditor by remember { mutableStateOf(!hasCredentials) }
    var accountDraft by remember { mutableStateOf("") }
    var tokenDraft by remember { mutableStateOf("") }
    var isGenerating by remember { mutableStateOf(false) }
    var lastResult by remember { mutableStateOf<GeneratedImageResult?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val previewBitmap = remember(lastResult?.filePath) {
        lastResult?.filePath?.let { path -> runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull() }
    }
    val quotaProgress = (neuronsUsedToday.toFloat() / CloudflareImageClient.DAILY_FREE_NEURON_LIMIT.toFloat()).coerceIn(0f, 1f)

    Column(modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 20.dp).testTag("image_studio_screen")) {
        HeadingTopBar(
            title = "Image Studio",
            showBack = true,
            showOrbBadge = false,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp) {
            // Credential & Quota Card
            HudCard(borderColor = if (hasCredentials) HeadingColors.BorderCyanBright else HeadingColors.TelemetryGold, chamferDp = 12) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Key, null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Cloudflare Workers AI", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { showCredentialsEditor = !showCredentialsEditor }) {
                        Text(if (showCredentialsEditor) "Hide Keys" else if (hasCredentials) "Edit Keys" else "Configure", color = HeadingColors.CyanBright, fontSize = 11.sp)
                    }
                }
                Text(
                    text = if (hasCredentials) "Account: $maskedAccountId • Token: $maskedToken (Keystore)" else "Configure Account ID + API Token (10,000 Neurons/day free tier)",
                    color = HeadingColors.TextMuted,
                    fontSize = 11.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "24h Usage: $neuronsUsedToday / ${CloudflareImageClient.DAILY_FREE_NEURON_LIMIT} est. Neurons",
                    color = if (neuronsUsedToday >= 8500L) HeadingColors.TelemetryGold else HeadingColors.CyanGlow,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { quotaProgress },
                    color = if (neuronsUsedToday >= 8500L) HeadingColors.TelemetryGold else HeadingColors.CyanGlow,
                    trackColor = HeadingColors.DeepNavy,
                    modifier = Modifier.fillMaxWidth()
                )

                if (showCredentialsEditor) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = accountDraft,
                        onValueChange = { accountDraft = it },
                        label = { Text("Cloudflare Account ID", color = HeadingColors.TextMuted) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HeadingColors.CyanGlow, unfocusedBorderColor = HeadingColors.BorderCyan,
                            focusedTextColor = HeadingColors.TextPrimary, unfocusedTextColor = HeadingColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("cf_account_input")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = tokenDraft,
                        onValueChange = { tokenDraft = it },
                        label = { Text("Workers AI API Token", color = HeadingColors.TextMuted) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HeadingColors.CyanGlow, unfocusedBorderColor = HeadingColors.BorderCyan,
                            focusedTextColor = HeadingColors.TextPrimary, unfocusedTextColor = HeadingColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("cf_token_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (accountDraft.isNotBlank() || tokenDraft.isNotBlank()) {
                                    onSaveCredentials(accountDraft.trim(), tokenDraft.trim())
                                    accountDraft = ""
                                    tokenDraft = ""
                                    showCredentialsEditor = false
                                    statusBanner = "Saved Cloudflare credentials in Android Keystore."
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp).testTag("cf_save_creds_btn")
                        ) { Text("Save in Keystore", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        if (hasCredentials) {
                            OutlinedButton(
                                onClick = {
                                    onClearCredentials()
                                    statusBanner = "Cleared Cloudflare credentials."
                                },
                                border = BorderStroke(1.dp, HeadingColors.NeonRed),
                                modifier = Modifier.defaultMinSize(minHeight = 46.dp)
                            ) { Text("Clear", color = HeadingColors.NeonRed, fontSize = 12.sp) }
                        }
                    }
                }
            }

            // Model Selector
            Text("Model", color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CloudflareImageClient.supportedModels.forEach { m ->
                    FilterChip(
                        selected = selectedModelId == m.id,
                        onClick = {
                            selectedModelId = m.id
                            selectedSteps = m.defaultSteps
                        },
                        label = { Text("${m.displayName} (~${m.estimatedNeurons}N)", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.25f),
                            selectedLabelColor = HeadingColors.CyanBright,
                            labelColor = HeadingColors.TextMuted
                        ),
                        modifier = Modifier.testTag("cf_model_${m.id}")
                    )
                }
            }

            // Prompt & Options
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Describe the image to generate...", color = HeadingColors.TextMuted) },
                minLines = 3,
                maxLines = 5,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HeadingColors.CyanGlow, unfocusedBorderColor = HeadingColors.BorderCyan,
                    focusedTextColor = HeadingColors.TextPrimary, unfocusedTextColor = HeadingColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth().testTag("image_studio_prompt_input")
            )

            OutlinedTextField(
                value = negativePrompt,
                onValueChange = { negativePrompt = it },
                label = { Text("Negative prompt (optional)", color = HeadingColors.TextMuted) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HeadingColors.CyanGlow, unfocusedBorderColor = HeadingColors.BorderCyan,
                    focusedTextColor = HeadingColors.TextPrimary, unfocusedTextColor = HeadingColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Size:", color = HeadingColors.TextMuted, fontSize = 11.sp)
                listOf(512, 768, 1024).forEach { sz ->
                    FilterChip(
                        selected = selectedSize == sz,
                        onClick = { selectedSize = sz },
                        label = { Text("${sz}×$sz", fontSize = 11.sp) }
                    )
                }
                Text("Steps: $selectedSteps", color = HeadingColors.CyanBright, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }

            Button(
                onClick = {
                    scope.launch {
                        isGenerating = true
                        statusBanner = "Generating with Cloudflare Workers AI..."
                        val res = onGenerateImage(prompt, negativePrompt, selectedModelId, selectedSize, selectedSize, selectedSteps)
                        isGenerating = false
                        res.fold(
                            onSuccess = {
                                lastResult = it
                                statusBanner = "Generated ${it.width}×${it.height} PNG in ${it.latencyMs} ms (~${it.estimatedNeurons} Neurons)."
                            },
                            onFailure = {
                                statusBanner = it.message ?: "Image generation failed"
                            }
                        )
                    }
                },
                enabled = !isGenerating && prompt.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("image_studio_generate_btn")
            ) {
                Icon(Icons.Default.AutoAwesome, null, tint = HeadingColors.VoidBackground, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isGenerating) "Rendering..." else "Generate Image", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
            }

            if (isGenerating) {
                LinearProgressIndicator(color = HeadingColors.CyanGlow, trackColor = HeadingColors.DeepNavy, modifier = Modifier.fillMaxWidth())
            }

            if (statusBanner != null) {
                Text(statusBanner.orEmpty(), color = HeadingColors.CyanBright, fontSize = 11.5.sp)
            }

            if (previewBitmap != null && lastResult != null) {
                val res = lastResult!!
                HudCard(borderColor = HeadingColors.BorderCyanBright, chamferDp = 12, modifier = Modifier.testTag("image_studio_preview_card")) {
                    Image(
                        bitmap = previewBitmap,
                        contentDescription = res.prompt,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { statusBanner = onSaveToGallery(res.filePath) },
                            border = BorderStroke(1.dp, HeadingColors.NeonGreen),
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp).testTag("image_studio_save_btn")
                        ) {
                            Icon(Icons.Default.SaveAlt, null, tint = HeadingColors.NeonGreen, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save PNG", color = HeadingColors.NeonGreen, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { onShareGeneratedImage(res.filePath) },
                            border = BorderStroke(1.dp, HeadingColors.CyanBright),
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp).testTag("image_studio_share_btn")
                        ) {
                            Icon(Icons.Default.Share, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share", color = HeadingColors.CyanBright, fontSize = 12.sp)
                        }
                    }
                }
            } else {
                HudCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Image, null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generated PNGs preview here and save cleanly via Android MediaStore or FileProvider.", color = HeadingColors.TextMuted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
