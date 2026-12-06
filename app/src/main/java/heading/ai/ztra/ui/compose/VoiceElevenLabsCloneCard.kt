package heading.ai.ztra.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import heading.ai.ztra.ui.theme.HeadingColors
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

@Composable
internal fun ElevenLabsCloneSectionCard(
    elevenLabsConfigured: Boolean,
    elevenLabsMaskedKey: String,
    beginCapture: (onStarted: () -> Unit) -> Unit,
    stopCapture: () -> ByteArray,
    onEnrollElevenLabsClone: suspend (displayName: String, sampleFile: File, durationSec: Int, consentConfirmed: Boolean) -> Result<String>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var cloneName by remember { mutableStateOf("") }
    var cloneConsent by remember { mutableStateOf(false) }
    var isRecordingClone by remember { mutableStateOf(false) }
    var cloneSampleFile by remember { mutableStateOf<File?>(null) }
    var cloneDurationSec by remember { mutableIntStateOf(0) }
    var cloneStatus by remember { mutableStateOf("") }
    var isUploadingClone by remember { mutableStateOf(false) }

    HudCard(borderColor = HeadingColors.BorderCyan, modifier = Modifier.testTag("voice_enroll_elevenlabs_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.GraphicEq, null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("ElevenLabs Instant Voice Clone (BYOK)", color = HeadingColors.CyanBright, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Key: ${if (elevenLabsConfigured) elevenLabsMaskedKey else "Not configured"} • Requires Starter+ paid plan & >=10s clean voice sample.",
            color = HeadingColors.TextMuted,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = cloneName,
            onValueChange = { cloneName = it },
            label = { Text("Voice Profile Name (e.g. Veer Custom)", color = HeadingColors.TextMuted) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = HeadingColors.CyanGlow,
                unfocusedBorderColor = HeadingColors.BorderCyan,
                focusedTextColor = HeadingColors.TextPrimary,
                unfocusedTextColor = HeadingColors.TextPrimary
            ),
            modifier = Modifier.fillMaxWidth().testTag("elevenlabs_clone_name_input")
        )
        Spacer(Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable { cloneConsent = !cloneConsent }
        ) {
            Checkbox(
                checked = cloneConsent,
                onCheckedChange = { cloneConsent = it },
                colors = CheckboxDefaults.colors(checkedColor = HeadingColors.CyanGlow),
                modifier = Modifier.testTag("elevenlabs_consent_checkbox")
            )
            Text(
                "I confirm this is my own voice (or I have explicit permission) and understand Starter+ cloud billing applies.",
                color = HeadingColors.TextMuted,
                fontSize = 11.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = {
                    if (isRecordingClone) {
                        isRecordingClone = false
                        val pcm = stopCapture()
                        val sec = (pcm.size / (16000 * 2))
                        val wavFile = File(context.cacheDir, "el_clone_sample_${System.currentTimeMillis()}.wav")
                        writePcm16ToWav(pcm, 16000, wavFile)
                        cloneSampleFile = wavFile
                        cloneDurationSec = sec
                        cloneStatus = if (sec >= 10) "Sample ready (${sec}s WAV)" else "Sample too short (${sec}s < 10s min)"
                    } else {
                        beginCapture {
                            isRecordingClone = true
                            cloneStatus = "Recording >=10s voice sample... Speak naturally, then tap Stop."
                        }
                    }
                },
                border = BorderStroke(1.dp, if (isRecordingClone) HeadingColors.TelemetryGold else HeadingColors.BorderCyanBright),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("elevenlabs_record_sample_btn")
            ) {
                Text(if (isRecordingClone) "Stop (${cloneDurationSec}s+)" else "Record 10s+", color = HeadingColors.CyanBright, fontSize = 12.sp)
            }
            Button(
                enabled = elevenLabsConfigured && cloneConsent && cloneName.isNotBlank() && cloneSampleFile != null && cloneDurationSec >= 10 && !isUploadingClone,
                onClick = {
                    val file = cloneSampleFile ?: return@Button
                    isUploadingClone = true
                    cloneStatus = "Uploading sample to ElevenLabs..."
                    scope.launch {
                        val res = onEnrollElevenLabsClone(cloneName.trim(), file, cloneDurationSec, cloneConsent)
                        isUploadingClone = false
                        cloneStatus = res.fold(
                            onSuccess = { "Cloned & saved: $it" },
                            onFailure = { it.message ?: "Clone upload failed" }
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("elevenlabs_upload_clone_btn")
            ) {
                Icon(Icons.Default.CheckCircle, null, tint = HeadingColors.VoidBackground, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Create Clone", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
        if (cloneStatus.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(cloneStatus, color = HeadingColors.CyanBright, fontSize = 11.sp)
        }
    }
}

private fun writePcm16ToWav(pcmData: ByteArray, sampleRate: Int, outFile: File) {
    val totalAudioLen = pcmData.size.toLong()
    val totalDataLen = totalAudioLen + 36L
    val byteRate = (sampleRate * 2).toLong()
    val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray())
        putInt(totalDataLen.toInt())
        put("WAVE".toByteArray())
        put("fmt ".toByteArray())
        putInt(16)
        putShort(1.toShort())
        putShort(1.toShort())
        putInt(sampleRate)
        putInt(byteRate.toInt())
        putShort(2.toShort())
        putShort(16.toShort())
        put("data".toByteArray())
        putInt(totalAudioLen.toInt())
    }.array()
    FileOutputStream(outFile).use { fos ->
        fos.write(header)
        fos.write(pcmData)
    }
}
