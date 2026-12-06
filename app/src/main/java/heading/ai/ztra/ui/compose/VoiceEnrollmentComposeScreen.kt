package heading.ai.ztra.ui.compose

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import heading.ai.ztra.HeadingApp
import heading.ai.ztra.audio.OwnerVoiceManager
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

private val ENROLLMENT_PROMPTS = listOf(
    "\"I am ready to help\"",
    "\"Please turn on the flashlight\"",
    "\"What is the weather today?\""
)

/**
 * Native Compose Owner Voice Lock & ElevenLabs Consented Sample Enrollment screen,
 * giving full parity with VoiceEnrollmentActivity inside the unified Cyber-Jarvis HUD.
 */
@Composable
fun VoiceEnrollmentComposeScreen(
    elevenLabsConfigured: Boolean,
    elevenLabsMaskedKey: String,
    onEnrollElevenLabsClone: suspend (displayName: String, sampleFile: File, durationSec: Int, consentConfirmed: Boolean) -> Result<String>,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    onOwnerProfileChanged: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val prefs = remember { HeadingApp.instance.preferences }
    val scope = rememberCoroutineScope()

    var hasProfile by remember { mutableStateOf(prefs.hasOwnerVoiceProfile()) }
    var ownerLockEnabled by remember { mutableStateOf(prefs.isOwnerVoiceEnabled && hasProfile) }
    var threshold by remember { mutableStateOf(prefs.ownerVoiceThreshold) }
    var currentStep by remember { mutableIntStateOf(0) }
    val recordedVectors = remember { mutableStateListOf<FloatArray>() }

    var isRecordingOwner by remember { mutableStateOf(false) }
    var isTestingOwner by remember { mutableStateOf(false) }
    var ownerFeedback by remember { mutableStateOf("Tap Record Sample 1 and speak clearly.") }
    var verifyResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    var audioRecord by remember { mutableStateOf<AudioRecord?>(null) }
    var recordJob by remember { mutableStateOf<Job?>(null) }
    val pcmStream = remember { ByteArrayOutputStream() }

    val stopCapture: () -> ByteArray = {
        recordJob?.cancel()
        recordJob = null
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null
        val bytes = pcmStream.toByteArray()
        pcmStream.reset()
        bytes
    }

    DisposableEffect(Unit) {
        onDispose { stopCapture() }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            ownerFeedback = "Microphone permission is required for voice enrollment."
        }
    }

    @SuppressLint("MissingPermission")
    fun beginCapture(onStarted: () -> Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        stopCapture()
        pcmStream.reset()
        onStarted()
        recordJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val bufSize = maxOf(minBuf * 2, 32000)
            try {
                val rec = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize
                )
                if (rec.state != AudioRecord.STATE_INITIALIZED) {
                    rec.release()
                    withContext(Dispatchers.Main) {
                        ownerFeedback = "AudioRecord unavailable on this device."
                        isRecordingOwner = false
                        isTestingOwner = false
                    }
                    return@launch
                }
                rec.startRecording()
                audioRecord = rec
                val chunk = ByteArray(640)
                while (isActive) {
                    val read = rec.read(chunk, 0, chunk.size)
                    if (read > 0) pcmStream.write(chunk, 0, read)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    ownerFeedback = "Recording failed: ${e.message ?: "error"}"
                    isRecordingOwner = false
                    isTestingOwner = false
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        HeadingTopBar(
            title = "Voice Enrollment",
            showBack = true,
            showOrbBadge = false,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 12.dp, overrideMaxWidth = 800.dp) {
            // Card 1: Owner Voice Lock Status
            HudCard(borderColor = HeadingColors.BorderCyanBright, modifier = Modifier.testTag("voice_enroll_status_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                !hasProfile -> "Owner Voice: Not Enrolled"
                                ownerLockEnabled -> "Owner Voice Lock: Active"
                                else -> "Owner Voice Lock: Paused"
                            },
                            color = if (ownerLockEnabled) HeadingColors.CyanBright else HeadingColors.TelemetryGold,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (hasProfile) {
                                "Calibrated to your voiceprint. Only matching speaker voice commands trigger actions."
                            } else {
                                "Record 3 short voice phrases below to calibrate your local speaker profile."
                            },
                            color = HeadingColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = ownerLockEnabled,
                        enabled = hasProfile,
                        onCheckedChange = { checked ->
                            prefs.isOwnerVoiceEnabled = checked
                            ownerLockEnabled = checked
                            onOwnerProfileChanged()
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("voice_enroll_lock_switch")
                    )
                }
            }

            // Card 2: 3-Step Speaker Enrollment
            HudCard(modifier = Modifier.testTag("voice_enroll_steps_card")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Mic, null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (currentStep < ENROLLMENT_PROMPTS.size) {
                            "Step ${currentStep + 1} of 3 • Speak Phrase"
                        } else {
                            "All 3 Samples Registered"
                        },
                        color = HeadingColors.CyanBright,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (currentStep < ENROLLMENT_PROMPTS.size) ENROLLMENT_PROMPTS[currentStep] else "Owner voice profile calibrated & stored locally.",
                    color = HeadingColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(ownerFeedback, color = HeadingColors.TextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (isRecordingOwner) {
                            isRecordingOwner = false
                            val pcm = stopCapture()
                            if (pcm.size < (16000 * 2 * 0.4).toInt()) {
                                ownerFeedback = "Recording too short. Speak the full phrase and tap Stop."
                            } else {
                                ownerFeedback = "Analyzing acoustic signature..."
                                scope.launch(Dispatchers.Default) {
                                    val vector = OwnerVoiceManager.extractSpeakerVector(pcm)
                                    withContext(Dispatchers.Main) {
                                        if (vector != null && vector.isNotEmpty()) {
                                            recordedVectors.add(vector)
                                            currentStep++
                                            if (currentStep >= ENROLLMENT_PROMPTS.size) {
                                                val master = OwnerVoiceManager.averageVectors(recordedVectors)
                                                if (master != null) {
                                                    prefs.saveOwnerVoiceProfile(master, recordedVectors.toList())
                                                    prefs.isOwnerVoiceEnabled = true
                                                    hasProfile = true
                                                    ownerLockEnabled = true
                                                    ownerFeedback = "Owner voiceprint trained & activated!"
                                                    onOwnerProfileChanged()
                                                } else {
                                                    ownerFeedback = "Could not average samples; please re-record."
                                                }
                                            } else {
                                                ownerFeedback = "Sample $currentStep saved! Tap again for step ${currentStep + 1}."
                                            }
                                        } else {
                                            ownerFeedback = "Clear speech not detected. Speak closer and retry."
                                        }
                                    }
                                }
                            }
                        } else {
                            if (currentStep >= ENROLLMENT_PROMPTS.size) {
                                recordedVectors.clear()
                                currentStep = 0
                            }
                            beginCapture {
                                isRecordingOwner = true
                                ownerFeedback = "Listening... Speak ${ENROLLMENT_PROMPTS[currentStep]} then tap Stop."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecordingOwner) HeadingColors.TelemetryGold else HeadingColors.CyanCore
                    ),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("voice_enroll_record_btn")
                ) {
                    Icon(if (isRecordingOwner) Icons.Default.Stop else Icons.Default.Mic, null, tint = HeadingColors.VoidBackground)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            isRecordingOwner -> "Stop & Analyze Sample"
                            currentStep >= ENROLLMENT_PROMPTS.size -> "Re-Record 3 Samples"
                            else -> "Record Sample ${currentStep + 1}"
                        },
                        color = HeadingColors.VoidBackground,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Card 3: Sensitivity & Live Verification Test
            HudCard(modifier = Modifier.testTag("voice_enroll_verify_card")) {
                Text("Verification Sensitivity", color = HeadingColors.CyanBright, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                listOf(
                    Triple("Strict (High Security)", OwnerVoiceManager.STRICT_THRESHOLD, "strict"),
                    Triple("Balanced (Recommended)", OwnerVoiceManager.DEFAULT_THRESHOLD, "balanced"),
                    Triple("Relaxed (Noisy Room)", OwnerVoiceManager.RELAXED_THRESHOLD, "relaxed")
                ).forEach { (label, value, tag) ->
                    val selected = kotlin.math.abs(threshold - value) < 0.04f
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp)
                            .clickable {
                                threshold = value
                                prefs.ownerVoiceThreshold = value
                            }
                            .testTag("voice_sensitivity_$tag"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = {
                                threshold = value
                                prefs.ownerVoiceThreshold = value
                            },
                            colors = RadioButtonDefaults.colors(selectedColor = HeadingColors.CyanGlow)
                        )
                        Text(label, color = HeadingColors.TextPrimary, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        if (!hasProfile) {
                            verifyResult = false to "Enroll your 3 voice samples first."
                            return@OutlinedButton
                        }
                        if (isTestingOwner) {
                            isTestingOwner = false
                            val pcm = stopCapture()
                            if (pcm.size < (16000 * 2 * 0.4).toInt()) {
                                verifyResult = false to "Recording too short (speak at least 1–2 seconds)."
                            } else {
                                scope.launch(Dispatchers.Default) {
                                    val res = OwnerVoiceManager.verifySpeakerAudio(pcm, prefs)
                                    withContext(Dispatchers.Main) {
                                        verifyResult = res.isMatch to "${if (res.isMatch) "VERIFIED OWNER" else "REJECTED"} (${res.similarityPercent}% match, dist=${String.format(Locale.US, "%.2f", res.distance)})"
                                    }
                                }
                            }
                        } else {
                            beginCapture {
                                isTestingOwner = true
                                verifyResult = null
                            }
                        }
                    },
                    border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("voice_enroll_test_btn")
                ) {
                    Icon(if (isTestingOwner) Icons.Default.Stop else Icons.Default.Security, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isTestingOwner) "Stop & Verify Match" else "Test Voice Match", color = HeadingColors.CyanBright, fontWeight = FontWeight.Bold)
                }
                verifyResult?.let { (ok, msg) ->
                    Spacer(Modifier.height(8.dp))
                    Text(msg, color = if (ok) HeadingColors.NeonGreen else HeadingColors.NeonRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                if (hasProfile) {
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = { showResetConfirm = true },
                        modifier = Modifier.testTag("voice_enroll_reset_btn")
                    ) {
                        Icon(Icons.Default.DeleteOutline, null, tint = HeadingColors.NeonRed, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear Owner Voiceprint", color = HeadingColors.NeonRed, fontSize = 12.sp)
                    }
                }
            }

            // Card 4: Consented ElevenLabs Instant Voice Cloning (Starter+ BYOK)
            ElevenLabsCloneSectionCard(
                elevenLabsConfigured = elevenLabsConfigured,
                elevenLabsMaskedKey = elevenLabsMaskedKey,
                beginCapture = { onStarted -> beginCapture(onStarted) },
                stopCapture = stopCapture,
                onEnrollElevenLabsClone = onEnrollElevenLabsClone
            )
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Reset Owner Voiceprint?", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
            text = { Text("HEADING will respond to all voices until you enroll 3 new samples.", color = HeadingColors.TextMuted, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    prefs.clearOwnerVoiceProfile()
                    recordedVectors.clear()
                    currentStep = 0
                    hasProfile = false
                    ownerLockEnabled = false
                    verifyResult = null
                    ownerFeedback = "Voiceprint cleared."
                    showResetConfirm = false
                    onOwnerProfileChanged()
                }) { Text("Reset", color = HeadingColors.NeonRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel", color = HeadingColors.TextMuted) }
            }
        )
    }
}
