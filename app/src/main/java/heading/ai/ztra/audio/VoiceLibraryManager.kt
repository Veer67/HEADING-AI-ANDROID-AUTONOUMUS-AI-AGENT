package heading.ai.ztra.audio

import android.content.Context
import android.os.Build
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import heading.ai.ztra.data.memory.VoiceProfileDao
import heading.ai.ztra.data.memory.VoiceProfileEntity
import heading.ai.ztra.data.model.GeminiConstants
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class OfflineTtsVoiceInfo(
    val name: String,
    val locale: String,
    val quality: String,
    val offlineReady: Boolean
)

data class VoicePlaybackPlan(
    val requestedProfileId: String,
    val effectiveProvider: String, // ELEVENLABS, GEMINI_LIVE, ANDROID_OFFLINE
    val effectiveVoiceLabel: String,
    val fellBackToOfflineTts: Boolean,
    val notice: String
)

/**
 * Unified Online/Offline Voice Library & Cloning Governance Manager.
 * Combines:
 * - Gemini Live preset voices
 * - Consented BYOK ElevenLabs voices (cloud-only; transparent paid-plan disclosure)
 * - Real Android offline TTS voices (checked via !voice.isNetworkConnectionRequired)
 * - Honest fallback notifications when a cloned cloud voice cannot run offline
 */
class VoiceLibraryManager(
    private val context: Context,
    private val preferences: AppPreferences,
    private val voiceProfileDao: VoiceProfileDao,
    private val elevenLabsClient: ElevenLabsVoiceClient = ElevenLabsVoiceClient()
) {

    suspend fun ensureBuiltInVoicesSeeded() {
        val existing = voiceProfileDao.getAllProfiles()
        if (existing.isNotEmpty()) return

        val defaults = listOf(
            VoiceProfileEntity(
                profileId = "gemini-puck",
                displayName = "Puck (Gemini Live Neutral)",
                provider = "GEMINI_LIVE",
                remoteVoiceId = "Puck",
                languageTag = "multi",
                isCloned = false,
                offlineSupported = false,
                notes = "Real-time Gemini Live voice"
            ),
            VoiceProfileEntity(
                profileId = "gemini-kore",
                displayName = "Kore (Gemini Live Warm)",
                provider = "GEMINI_LIVE",
                remoteVoiceId = "Kore",
                languageTag = "multi",
                isCloned = false,
                offlineSupported = false,
                notes = "Real-time Gemini Live voice"
            ),
            VoiceProfileEntity(
                profileId = "android-offline-en",
                displayName = "Android On-Device English TTS",
                provider = "ANDROID_OFFLINE",
                remoteVoiceId = "en-US",
                languageTag = "en-US",
                isCloned = false,
                offlineSupported = true,
                notes = "Local Android TTS fallback (requires downloaded offline TTS voice pack)"
            ),
            VoiceProfileEntity(
                profileId = "android-offline-hi",
                displayName = "Android On-Device Hindi / Hinglish TTS",
                provider = "ANDROID_OFFLINE",
                remoteVoiceId = "hi-IN",
                languageTag = "hi-IN",
                isCloned = false,
                offlineSupported = true,
                notes = "Local Android Hindi TTS fallback (if offline Hindi pack installed on device)"
            )
        )
        defaults.forEach { voiceProfileDao.upsertProfile(it) }
    }

    suspend fun listProfiles(): List<VoiceProfileEntity> {
        ensureBuiltInVoicesSeeded()
        return voiceProfileDao.getAllProfiles()
    }

    fun isOnDeviceSpeechRecognizerAvailable(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return try {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        } catch (_: Throwable) {
            false
        }
    }

    fun inspectOfflineTtsVoices(tts: TextToSpeech?): List<OfflineTtsVoiceInfo> {
        if (tts == null) return emptyList()
        return try {
            tts.voices.orEmpty()
                .filter { !it.isNetworkConnectionRequired }
                .filter {
                    val lang = it.locale?.language.orEmpty()
                    lang == "en" || lang == "hi"
                }
                .map { v ->
                    OfflineTtsVoiceInfo(
                        name = v.name,
                        locale = v.locale?.toLanguageTag() ?: "unknown",
                        quality = if (v.quality >= android.speech.tts.Voice.QUALITY_HIGH) "High" else "Normal",
                        offlineReady = !v.isNetworkConnectionRequired
                    )
                }
                .sortedBy { it.locale }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun resolvePlaybackPlan(
        selectedProfileId: String,
        networkMode: NetworkMode = preferences.networkMode,
        isNetworkConnected: Boolean = true
    ): VoicePlaybackPlan {
        ensureBuiltInVoicesSeeded()
        val profile = voiceProfileDao.getProfile(selectedProfileId)
            ?: voiceProfileDao.getProfile("android-offline-en")
            ?: return VoicePlaybackPlan(
                requestedProfileId = selectedProfileId,
                effectiveProvider = "ANDROID_OFFLINE",
                effectiveVoiceLabel = "System Default Offline TTS",
                fellBackToOfflineTts = true,
                notice = "No matching voice profile; using Android offline TTS."
            )

        val offlineEnforced = networkMode == NetworkMode.OFFLINE_ONLY ||
            networkMode == NetworkMode.LAN_ONLY ||
            !isNetworkConnected

        if (offlineEnforced && !profile.offlineSupported) {
            val fallbackLang = if (preferences.language.contains("Hindi", ignoreCase = true) || preferences.language.contains("Hinglish", ignoreCase = true)) {
                "Android On-Device Hindi/English TTS"
            } else {
                "Android On-Device English TTS"
            }
            val reason = if (profile.isCloned) {
                "Cloned voice '${profile.displayName}' is cloud-only and cannot run offline; falling back transparently to $fallbackLang."
            } else {
                "Cloud voice '${profile.displayName}' blocked by ${networkMode.label}; using $fallbackLang."
            }
            return VoicePlaybackPlan(
                requestedProfileId = profile.profileId,
                effectiveProvider = "ANDROID_OFFLINE",
                effectiveVoiceLabel = fallbackLang,
                fellBackToOfflineTts = true,
                notice = reason
            )
        }

        if (profile.provider == "ELEVENLABS" && !preferences.secretStorage.hasProviderApiKey("elevenlabs")) {
            return VoicePlaybackPlan(
                requestedProfileId = profile.profileId,
                effectiveProvider = "ANDROID_OFFLINE",
                effectiveVoiceLabel = "Android On-Device TTS",
                fellBackToOfflineTts = true,
                notice = "ElevenLabs BYOK key missing; using local Android TTS until an ElevenLabs API key is configured."
            )
        }

        return VoicePlaybackPlan(
            requestedProfileId = profile.profileId,
            effectiveProvider = profile.provider,
            effectiveVoiceLabel = profile.displayName,
            fellBackToOfflineTts = false,
            notice = "Active voice: ${profile.displayName} (${profile.provider})"
        )
    }

    suspend fun enrollConsentedElevenLabsVoice(
        displayName: String,
        sampleFile: File,
        durationSec: Int,
        explicitConsentConfirmed: Boolean,
        languageTag: String = "en-US"
    ): Result<VoiceProfileEntity> {
        val apiKey = preferences.getProviderApiKey("elevenlabs")
        if (apiKey.isBlank()) {
            return Result.failure(IllegalStateException("Save your ElevenLabs BYOK API key in Keystore settings first."))
        }
        val created = elevenLabsClient.createClonedVoice(
            apiKey = apiKey,
            voiceName = displayName,
            description = "User-consented voice profile inside HEADING AI ($languageTag)",
            sampleFile = sampleFile,
            durationSec = durationSec,
            explicitConsentConfirmed = explicitConsentConfirmed,
            networkMode = preferences.networkMode
        ).getOrElse { return Result.failure(it) }

        val entity = VoiceProfileEntity(
            profileId = "el-${created.voiceId}",
            displayName = created.name,
            provider = "ELEVENLABS",
            remoteVoiceId = created.voiceId,
            languageTag = languageTag,
            isCloned = true,
            offlineSupported = false,
            consentAcceptedAtMs = System.currentTimeMillis(),
            sampleDurationSec = durationSec,
            notes = "BYOK ElevenLabs consented voice clone (requires internet & paid Starter+ plan)",
            updatedAtMs = System.currentTimeMillis()
        )
        voiceProfileDao.upsertProfile(entity)
        return Result.success(entity)
    }

    suspend fun deleteVoiceProfile(profileId: String): Boolean {
        val target = voiceProfileDao.getProfile(profileId) ?: return false
        if (target.profileId.startsWith("gemini-") || target.profileId.startsWith("android-")) {
            return false // Built-in presets cannot be deleted
        }
        voiceProfileDao.deleteProfile(profileId)
        return true
    }

    suspend fun toLibraryJson(activeProfileId: String = "gemini-puck"): JSONObject {
        val profiles = listProfiles()
        val arr = JSONArray()
        profiles.forEach { p ->
            arr.put(JSONObject().apply {
                put("profileId", p.profileId)
                put("displayName", p.displayName)
                put("provider", p.provider)
                put("remoteVoiceId", p.remoteVoiceId)
                put("languageTag", p.languageTag)
                put("isCloned", p.isCloned)
                put("offlineSupported", p.offlineSupported)
                put("consentAcceptedAtMs", p.consentAcceptedAtMs)
                put("sampleDurationSec", p.sampleDurationSec)
                put("notes", p.notes)
            })
        }
        return JSONObject().apply {
            put("activeProfileId", activeProfileId)
            put("hasElevenLabsKey", preferences.secretStorage.hasProviderApiKey("elevenlabs"))
            put("elevenLabsMaskedKey", preferences.secretStorage.maskedKey("elevenlabs"))
            put("voskOfflineSttReady", VoskModelManager.isModelReady.value)
            put("onDeviceSpeechRecognizerAvailable", isOnDeviceSpeechRecognizerAvailable())
            put("geminiPresetVoices", JSONArray(GeminiConstants.SUPPORTED_VOICES))
            put("profiles", arr)
        }
    }
}
