package heading.ai.ztra.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import heading.ai.ztra.data.model.ChatTurn
import heading.ai.ztra.data.model.GeminiConstants
import heading.ai.ztra.security.SecretStorage
import heading.ai.ztra.ui.theme.HeadingUiStyle

enum class MotionIntensity(val label: String, val summary: String) {
    LOW("Low", "Minimal pulse, paused orbital rotation & battery saver"),
    BALANCED("Balanced", "Adaptive hardware-aware Cyber-Jarvis HUD motion"),
    HIGH("High", "Full multi-layer glow & smooth orbital telemetry");

    companion object {
        fun fromKey(raw: String?): MotionIntensity =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: BALANCED
    }
}

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    val secretStorage: SecretStorage = SecretStorage(context)
    private val gson = Gson()

    init {
        secretStorage.migrateLegacyApiKey(prefs, KEY_API_KEY)
        val current = prefs.getString(KEY_MODEL, null)
        if (current == null || current == "models/gemini-2.5-flash-native-audio-preview-12-2025" || current !in GeminiConstants.SUPPORTED_MODELS) {
            prefs.edit().putString(KEY_MODEL, GeminiConstants.DEFAULT_MODEL).apply()
        }
    }

    companion object {
        private const val PREF_NAME = "heading_prefs"
        private const val KEY_API_KEY = "key_api_key"
        private const val KEY_MODEL = "key_model"
        private const val KEY_VOICE = "key_voice"
        private const val KEY_PERSONALITY = "key_personality"
        private const val KEY_USER_NAME = "key_user_name"
        private const val KEY_MIC_MUTED = "key_mic_muted"
        private const val KEY_CHAT_HISTORY = "key_chat_history"
        private const val KEY_FAVORITE_SONG = "key_favorite_song"
        private const val KEY_FAVORITE_APP = "key_favorite_app"
        private const val KEY_SONG_COUNTS = "key_song_counts"
        private const val KEY_USER_BIRTHDAY = "key_user_birthday"
        private const val KEY_USER_LOCATION = "key_user_location"
        private const val KEY_USER_AGE = "key_user_age"
        private const val KEY_DAILY_ROUTINE = "key_daily_routine"
        private const val KEY_OWNER_VOICE_ENABLED = "key_owner_voice_enabled"
        private const val KEY_OWNER_VOICE_PROFILE = "key_owner_voice_profile"
        private const val KEY_OWNER_VOICE_SAMPLES = "key_owner_voice_samples"
        private const val KEY_OWNER_VOICE_THRESHOLD = "key_owner_voice_threshold"
        private const val KEY_OWNER_VOICE_SAMPLE_COUNT = "key_owner_voice_sample_count"
        private const val KEY_LANGUAGE = "key_language"
        private const val KEY_USE_COMPOSE_UI = "key_use_compose_ui"
        private const val KEY_ONBOARDING_DONE = "key_onboarding_done"
        private const val KEY_REDUCED_MOTION = "key_reduced_motion"
        private const val KEY_MOTION_INTENSITY = "key_motion_intensity"
        private const val KEY_OFFLINE_ONLY = "key_offline_only"
        private const val KEY_NETWORK_MODE = "key_network_mode"
        private const val KEY_EXPLICIT_FALLBACK_CONSENT = "key_explicit_fallback_consent"
        private const val KEY_ACTIVE_PROVIDER = "key_active_provider"
        private const val KEY_ACTIVE_PROVIDER_MODEL = "key_active_provider_model"
        private const val KEY_MCP_ENABLED = "key_mcp_enabled"
        private const val KEY_SAF_WORKSPACES = "key_saf_workspaces"
        private const val KEY_PAIRED_DESKTOPS = "key_paired_desktops"
        private const val KEY_UI_STYLE = "key_ui_style"
        private const val KEY_TTS_SPEECH_RATE = "key_tts_speech_rate"
        private const val KEY_TTS_PITCH = "key_tts_pitch"
        private const val KEY_DISABLED_PROVIDERS = "key_disabled_providers"
        private const val KEY_CHAT_SESSIONS = "key_chat_sessions_v1"
        private const val KEY_ACTIVE_CHAT_SESSION_ID = "key_active_chat_session_id"
        private const val KEY_PREFERRED_STT_PROVIDER = "key_preferred_stt_provider"
        private const val KEY_PREFERRED_TTS_PROVIDER = "key_preferred_tts_provider"
        private const val KEY_ELEVENLABS_MODEL_ID = "key_elevenlabs_model_id"
        private const val KEY_ELEVENLABS_VOICE_ID = "key_elevenlabs_voice_id"
        private const val KEY_WAKE_WORD_ENABLED = "key_wake_word_enabled"
        private const val KEY_MEMORY_RETENTION_DAYS = "key_memory_retention_days"
        private const val KEY_AUTO_PLAY_TTS = "key_auto_play_tts"
        private const val KEY_OVERLAY_X = "key_task_overlay_x"
        private const val KEY_OVERLAY_Y = "key_task_overlay_y"
        private const val KEY_TASK_HUD_ENABLED = "key_task_hud_enabled"
        private const val KEY_AUTOMATION_CURSOR_ENABLED = "key_automation_cursor_enabled"
        private const val KEY_CURSOR_USE_ACCESSIBILITY_OVERLAY = "key_cursor_use_a11y_overlay"
        private const val KEY_ACCESSIBILITY_CONSENT_EXPLAINED = "key_a11y_consent_explained"
        private const val KEY_SHARE_REQUIRE_CONFIRMATION = "key_share_require_confirmation"
        private const val KEY_SHARE_ALLOW_MULTIPLE = "key_share_allow_multiple"
        private const val KEY_SHARE_INCLUDE_METADATA = "key_share_include_metadata"
        private const val KEY_TERMUX_BRIDGE_ENABLED = "key_termux_bridge_enabled"
        private const val KEY_TERMUX_BRIDGE_URL = "key_termux_bridge_url"
        private const val KEY_FREE_TIER_PREFERRED = "key_free_tier_preferred"
        private const val KEY_PAID_API_WARNING = "key_paid_api_warning"
        private const val KEY_ROUTING_PRIORITY_MODE = "key_routing_priority_mode"
        private const val KEY_BIOMETRIC_APP_LOCK = "key_biometric_app_lock"
        private const val KEY_OFFLINE_CONTEXT_TOKENS = "key_offline_context_tokens"
        private const val KEY_CUSTOM_AGENTS_JSON = "key_custom_agents_json"
        private const val KEY_PROJECTS_WORKSPACE_JSON = "key_projects_workspace_json"
    }

    /**
     * Unified Jetpack Compose + Material 3 Cyber-Jarvis HUD is the primary UI architecture
     * (optional Legacy WebView HUD fallback remains configurable in Appearance Settings).
     */
    var useComposeUi: Boolean
        get() = prefs.getBoolean(KEY_USE_COMPOSE_UI, true)
        set(value) = prefs.edit().putBoolean(KEY_USE_COMPOSE_UI, value).apply()

    var uiStyle: HeadingUiStyle
        get() = HeadingUiStyle.fromKey(prefs.getString(KEY_UI_STYLE, null))
        set(value) = prefs.edit().putString(KEY_UI_STYLE, value.name).apply()

    var onboardingCompleted: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING_DONE, value).apply()

    var reducedMotion: Boolean
        get() = prefs.getBoolean(KEY_REDUCED_MOTION, false)
        set(value) {
            prefs.edit()
                .putBoolean(KEY_REDUCED_MOTION, value)
                .apply()
        }

    var motionIntensity: MotionIntensity
        get() {
            if (reducedMotion) return MotionIntensity.LOW
            return MotionIntensity.fromKey(prefs.getString(KEY_MOTION_INTENSITY, null))
        }
        set(value) {
            prefs.edit()
                .putString(KEY_MOTION_INTENSITY, value.name)
                .putBoolean(KEY_REDUCED_MOTION, value == MotionIntensity.LOW)
                .apply()
        }

    var taskHudEnabled: Boolean
        get() = prefs.getBoolean(KEY_TASK_HUD_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_TASK_HUD_ENABLED, value).apply()

    var automationCursorEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTOMATION_CURSOR_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTOMATION_CURSOR_ENABLED, value).apply()

    var cursorUseAccessibilityOverlay: Boolean
        get() = prefs.getBoolean(KEY_CURSOR_USE_ACCESSIBILITY_OVERLAY, true)
        set(value) = prefs.edit().putBoolean(KEY_CURSOR_USE_ACCESSIBILITY_OVERLAY, value).apply()

    var accessibilityConsentExplained: Boolean
        get() = prefs.getBoolean(KEY_ACCESSIBILITY_CONSENT_EXPLAINED, false)
        set(value) = prefs.edit().putBoolean(KEY_ACCESSIBILITY_CONSENT_EXPLAINED, value).apply()

    var shareRequireConfirmation: Boolean
        get() = prefs.getBoolean(KEY_SHARE_REQUIRE_CONFIRMATION, true)
        set(value) = prefs.edit().putBoolean(KEY_SHARE_REQUIRE_CONFIRMATION, value).apply()

    var shareAllowMultipleFiles: Boolean
        get() = prefs.getBoolean(KEY_SHARE_ALLOW_MULTIPLE, true)
        set(value) = prefs.edit().putBoolean(KEY_SHARE_ALLOW_MULTIPLE, value).apply()

    var shareIncludeMetadataSummary: Boolean
        get() = prefs.getBoolean(KEY_SHARE_INCLUDE_METADATA, true)
        set(value) = prefs.edit().putBoolean(KEY_SHARE_INCLUDE_METADATA, value).apply()

    var termuxBridgeEnabled: Boolean
        get() = prefs.getBoolean(KEY_TERMUX_BRIDGE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_TERMUX_BRIDGE_ENABLED, value).apply()

    var termuxBridgeUrl: String
        get() = prefs.getString(KEY_TERMUX_BRIDGE_URL, "http://127.0.0.1:8787") ?: "http://127.0.0.1:8787"
        set(value) = prefs.edit().putString(KEY_TERMUX_BRIDGE_URL, value.trim()).apply()

    var freeTierPreferred: Boolean
        get() = prefs.getBoolean(KEY_FREE_TIER_PREFERRED, true)
        set(value) = prefs.edit().putBoolean(KEY_FREE_TIER_PREFERRED, value).apply()

    var paidApiWarningEnabled: Boolean
        get() = prefs.getBoolean(KEY_PAID_API_WARNING, true)
        set(value) = prefs.edit().putBoolean(KEY_PAID_API_WARNING, value).apply()

    var routingPriorityMode: String
        get() = prefs.getString(KEY_ROUTING_PRIORITY_MODE, "AUTO") ?: "AUTO"
        set(value) = prefs.edit().putString(KEY_ROUTING_PRIORITY_MODE, value.trim().uppercase()).apply()

    var biometricAppLockEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC_APP_LOCK, false)
        set(value) = prefs.edit().putBoolean(KEY_BIOMETRIC_APP_LOCK, value).apply()

    var offlineContextTokens: Int
        get() = prefs.getInt(KEY_OFFLINE_CONTEXT_TOKENS, 2048).coerceIn(1024, 4096)
        set(value) = prefs.edit().putInt(KEY_OFFLINE_CONTEXT_TOKENS, value.coerceIn(1024, 4096)).apply()

    var customAgentsJson: String
        get() = prefs.getString(KEY_CUSTOM_AGENTS_JSON, "[]") ?: "[]"
        set(value) = prefs.edit().putString(KEY_CUSTOM_AGENTS_JSON, value).apply()

    var projectsWorkspaceJson: String
        get() = prefs.getString(KEY_PROJECTS_WORKSPACE_JSON, "[]") ?: "[]"
        set(value) = prefs.edit().putString(KEY_PROJECTS_WORKSPACE_JSON, value).apply()

    var overlayX: Int
        get() = prefs.getInt(KEY_OVERLAY_X, 24)
        set(value) = prefs.edit().putInt(KEY_OVERLAY_X, value).apply()

    var overlayY: Int
        get() = prefs.getInt(KEY_OVERLAY_Y, 140)
        set(value) = prefs.edit().putInt(KEY_OVERLAY_Y, value).apply()

    var networkMode: NetworkMode
        get() {
            val saved = prefs.getString(KEY_NETWORK_MODE, null)
            if (saved != null) return NetworkMode.fromString(saved)
            return if (prefs.getBoolean(KEY_OFFLINE_ONLY, false)) NetworkMode.OFFLINE_ONLY else NetworkMode.ONLINE_ALLOWED
        }
        set(value) {
            prefs.edit()
                .putString(KEY_NETWORK_MODE, value.name)
                .putBoolean(KEY_OFFLINE_ONLY, value == NetworkMode.OFFLINE_ONLY)
                .apply()
        }

    var offlineOnlyMode: Boolean
        get() = networkMode == NetworkMode.OFFLINE_ONLY
        set(value) {
            networkMode = if (value) NetworkMode.OFFLINE_ONLY else NetworkMode.ONLINE_ALLOWED
        }

    var explicitFallbackConsent: Boolean
        get() = prefs.getBoolean(KEY_EXPLICIT_FALLBACK_CONSENT, false)
        set(value) = prefs.edit().putBoolean(KEY_EXPLICIT_FALLBACK_CONSENT, value).apply()

    var activeProviderId: String
        get() = prefs.getString(KEY_ACTIVE_PROVIDER, "gemini") ?: "gemini"
        set(value) = prefs.edit().putString(KEY_ACTIVE_PROVIDER, value.trim().lowercase()).apply()

    var activeProviderModel: String
        get() = prefs.getString(KEY_ACTIVE_PROVIDER_MODEL, "gemini-2.5-flash") ?: "gemini-2.5-flash"
        set(value) = prefs.edit().putString(KEY_ACTIVE_PROVIDER_MODEL, value.trim()).apply()

    var mcpEnabled: Boolean
        get() = prefs.getBoolean(KEY_MCP_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_MCP_ENABLED, value).apply()

    var safWorkspaceUris: Set<String>
        get() = prefs.getStringSet(KEY_SAF_WORKSPACES, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_SAF_WORKSPACES, value).apply()

    var pairedDesktopsJson: String
        get() = prefs.getString(KEY_PAIRED_DESKTOPS, "[]") ?: "[]"
        set(value) = prefs.edit().putString(KEY_PAIRED_DESKTOPS, value).apply()

    var ttsSpeechRate: Float
        get() = prefs.getFloat(KEY_TTS_SPEECH_RATE, 1.0f).coerceIn(0.5f, 2.0f)
        set(value) = prefs.edit().putFloat(KEY_TTS_SPEECH_RATE, value.coerceIn(0.5f, 2.0f)).apply()

    var ttsPitch: Float
        get() = prefs.getFloat(KEY_TTS_PITCH, 1.0f).coerceIn(0.5f, 1.5f)
        set(value) = prefs.edit().putFloat(KEY_TTS_PITCH, value.coerceIn(0.5f, 1.5f)).apply()

    var disabledProviderIds: Set<String>
        get() = prefs.getStringSet(KEY_DISABLED_PROVIDERS, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_DISABLED_PROVIDERS, value).apply()

    var preferredSttProvider: String
        get() = prefs.getString(KEY_PREFERRED_STT_PROVIDER, "auto") ?: "auto"
        set(value) = prefs.edit().putString(KEY_PREFERRED_STT_PROVIDER, value.trim().lowercase()).apply()

    var preferredTtsProvider: String
        get() = prefs.getString(KEY_PREFERRED_TTS_PROVIDER, "auto") ?: "auto"
        set(value) = prefs.edit().putString(KEY_PREFERRED_TTS_PROVIDER, value.trim().lowercase()).apply()

    var elevenLabsModelId: String
        get() = prefs.getString(KEY_ELEVENLABS_MODEL_ID, "eleven_flash_v2_5") ?: "eleven_flash_v2_5"
        set(value) = prefs.edit().putString(KEY_ELEVENLABS_MODEL_ID, value.trim()).apply()

    var elevenLabsVoiceId: String
        get() = prefs.getString(KEY_ELEVENLABS_VOICE_ID, "") ?: ""
        set(value) = prefs.edit().putString(KEY_ELEVENLABS_VOICE_ID, value.trim()).apply()

    var wakeWordEnabled: Boolean
        get() = prefs.getBoolean(KEY_WAKE_WORD_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_WAKE_WORD_ENABLED, value).apply()

    /** Memory retention TTL in days; 0 means keep forever (never auto-expire). */
    var memoryRetentionDays: Int
        get() = prefs.getInt(KEY_MEMORY_RETENTION_DAYS, 0).coerceAtLeast(0)
        set(value) = prefs.edit().putInt(KEY_MEMORY_RETENTION_DAYS, value.coerceAtLeast(0)).apply()

    var autoPlayTtsResponses: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PLAY_TTS, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_PLAY_TTS, value).apply()

    var activeChatSessionId: String
        get() = prefs.getString(KEY_ACTIVE_CHAT_SESSION_ID, "default") ?: "default"
        set(value) = prefs.edit().putString(KEY_ACTIVE_CHAT_SESSION_ID, value).apply()

    fun loadChatSessionsJson(): String? = prefs.getString(KEY_CHAT_SESSIONS, null)

    fun saveChatSessionsJson(json: String) {
        prefs.edit().putString(KEY_CHAT_SESSIONS, json).apply()
    }

    var isOwnerVoiceEnabled: Boolean
        get() = prefs.getBoolean(KEY_OWNER_VOICE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_OWNER_VOICE_ENABLED, value).apply()

    var ownerVoiceThreshold: Float
        get() {
            val stored = prefs.getFloat(KEY_OWNER_VOICE_THRESHOLD, 0.70f)
            // Auto-migrate older builds that saved overly strict 0.50f threshold
            return if (stored < 0.60f) 0.70f else stored
        }
        set(value) = prefs.edit().putFloat(KEY_OWNER_VOICE_THRESHOLD, value).apply()

    var ownerVoiceSampleCount: Int
        get() = prefs.getInt(KEY_OWNER_VOICE_SAMPLE_COUNT, 0)
        set(value) = prefs.edit().putInt(KEY_OWNER_VOICE_SAMPLE_COUNT, value).apply()

    fun hasOwnerVoiceProfile(): Boolean {
        val str = prefs.getString(KEY_OWNER_VOICE_PROFILE, null)
        return !str.isNullOrBlank()
    }

    fun getOwnerVoiceProfile(): FloatArray? {
        val json = prefs.getString(KEY_OWNER_VOICE_PROFILE, null) ?: return null
        return try {
            val arr = org.json.JSONArray(json)
            FloatArray(arr.length()) { i -> arr.getDouble(i).toFloat() }
        } catch (e: Exception) {
            null
        }
    }

    fun getOwnerVoiceSamples(): List<FloatArray> {
        val json = prefs.getString(KEY_OWNER_VOICE_SAMPLES, null) ?: return emptyList()
        return try {
            val root = org.json.JSONArray(json)
            val list = mutableListOf<FloatArray>()
            for (i in 0 until root.length()) {
                val arr = root.getJSONArray(i)
                val vec = FloatArray(arr.length()) { j -> arr.getDouble(j).toFloat() }
                if (vec.isNotEmpty()) list.add(vec)
            }
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveOwnerVoiceProfile(masterProfile: FloatArray, sampleVectors: List<FloatArray>) {
        val masterArr = org.json.JSONArray()
        for (v in masterProfile) {
            masterArr.put(v.toDouble())
        }

        val samplesArr = org.json.JSONArray()
        for (vec in sampleVectors) {
            val arr = org.json.JSONArray()
            for (v in vec) {
                arr.put(v.toDouble())
            }
            samplesArr.put(arr)
        }

        prefs.edit()
            .putString(KEY_OWNER_VOICE_PROFILE, masterArr.toString())
            .putString(KEY_OWNER_VOICE_SAMPLES, samplesArr.toString())
            .putInt(KEY_OWNER_VOICE_SAMPLE_COUNT, sampleVectors.size)
            .putBoolean(KEY_OWNER_VOICE_ENABLED, true)
            .apply()
    }

    fun saveOwnerVoiceProfile(profile: FloatArray, sampleCount: Int) {
        val arr = org.json.JSONArray()
        for (v in profile) {
            arr.put(v.toDouble())
        }
        prefs.edit()
            .putString(KEY_OWNER_VOICE_PROFILE, arr.toString())
            .putInt(KEY_OWNER_VOICE_SAMPLE_COUNT, sampleCount)
            .putBoolean(KEY_OWNER_VOICE_ENABLED, true)
            .apply()
    }

    fun clearOwnerVoiceProfile() {
        prefs.edit()
            .remove(KEY_OWNER_VOICE_PROFILE)
            .remove(KEY_OWNER_VOICE_SAMPLES)
            .remove(KEY_OWNER_VOICE_SAMPLE_COUNT)
            .putBoolean(KEY_OWNER_VOICE_ENABLED, false)
            .apply()
    }

    var apiKey: String
        get() = secretStorage.getProviderApiKey("gemini")
        set(value) = secretStorage.setProviderApiKey("gemini", value)

    fun getProviderApiKey(providerId: String): String = secretStorage.getProviderApiKey(providerId)

    fun setProviderApiKey(providerId: String, value: String) = secretStorage.setProviderApiKey(providerId, value)

    fun clearProviderApiKey(providerId: String) = secretStorage.clearProviderApiKey(providerId)

    var aiModel: String
        get() {
            val stored = prefs.getString(KEY_MODEL, GeminiConstants.DEFAULT_MODEL) ?: GeminiConstants.DEFAULT_MODEL
            if (stored !in GeminiConstants.SUPPORTED_MODELS) {
                prefs.edit().putString(KEY_MODEL, GeminiConstants.DEFAULT_MODEL).apply()
                return GeminiConstants.DEFAULT_MODEL
            }
            return stored
        }
        set(value) {
            val trimmed = value.trim()
            val valid = if (trimmed in GeminiConstants.SUPPORTED_MODELS) trimmed else GeminiConstants.DEFAULT_MODEL
            prefs.edit().putString(KEY_MODEL, valid).apply()
        }

    var language: String
        get() = prefs.getString(KEY_LANGUAGE, GeminiConstants.DEFAULT_LANGUAGE) ?: GeminiConstants.DEFAULT_LANGUAGE
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value.trim()).apply()

    var voice: String
        get() = prefs.getString(KEY_VOICE, GeminiConstants.DEFAULT_VOICE) ?: GeminiConstants.DEFAULT_VOICE
        set(value) = prefs.edit().putString(KEY_VOICE, value).apply()

    var personality: String
        get() = prefs.getString(KEY_PERSONALITY, GeminiConstants.PERSONALITY_ASSISTANT) ?: GeminiConstants.PERSONALITY_ASSISTANT
        set(value) = prefs.edit().putString(KEY_PERSONALITY, value).apply()

    var userName: String
        get() = prefs.getString(KEY_USER_NAME, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_USER_NAME, value.trim()).commit()
        }

    var userBirthday: String
        get() = prefs.getString(KEY_USER_BIRTHDAY, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_USER_BIRTHDAY, value.trim()).commit()
        }

    var userLocation: String
        get() = prefs.getString(KEY_USER_LOCATION, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_USER_LOCATION, value.trim()).commit()
        }

    var userAge: String
        get() = prefs.getString(KEY_USER_AGE, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_USER_AGE, value.trim()).commit()
        }

    var dailyRoutine: String
        get() = prefs.getString(KEY_DAILY_ROUTINE, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_DAILY_ROUTINE, value.trim()).commit()
        }

    var favoriteSong: String
        get() = prefs.getString(KEY_FAVORITE_SONG, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_FAVORITE_SONG, value.trim()).commit()
        }

    var favoriteApp: String
        get() = prefs.getString(KEY_FAVORITE_APP, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_FAVORITE_APP, value.trim()).commit()
        }

    var isMicMuted: Boolean
        get() = prefs.getBoolean(KEY_MIC_MUTED, false)
        set(value) = prefs.edit().putBoolean(KEY_MIC_MUTED, value).apply()

    fun getSongPlayCounts(): MutableMap<String, Int> {
        val json = prefs.getString(KEY_SONG_COUNTS, null) ?: return mutableMapOf()
        return try {
            val type = object : TypeToken<MutableMap<String, Int>>() {}.type
            gson.fromJson(json, type) ?: mutableMapOf()
        } catch (e: Exception) {
            mutableMapOf()
        }
    }

    fun recordSongPlay(rawSong: String): String {
        val cleanSong = rawSong.trim()
        if (cleanSong.isBlank()) return favoriteSong

        val counts = getSongPlayCounts()
        val currentCount = counts.getOrDefault(cleanSong.lowercase(), 0) + 1
        counts[cleanSong.lowercase()] = currentCount

        // Update stored JSON
        prefs.edit().putString(KEY_SONG_COUNTS, gson.toJson(counts)).apply()

        // Auto-promote to favorite song if played at least 2 times, or if favoriteSong is empty
        val currentFav = favoriteSong
        if (currentFav.isBlank() || currentCount >= 2) {
            // Find most played song
            val topSong = counts.maxByOrNull { it.value }?.key
            if (!topSong.isNullOrBlank()) {
                favoriteSong = cleanSong
            }
        }
        return favoriteSong
    }

    fun loadChatHistory(): List<ChatTurn> {
        val json = prefs.getString(KEY_CHAT_HISTORY, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<ChatTurn>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveChatHistory(history: List<ChatTurn>) {
        val json = gson.toJson(history)
        prefs.edit().putString(KEY_CHAT_HISTORY, json).apply()
    }

    fun clearChatHistory() {
        prefs.edit().remove(KEY_CHAT_HISTORY).apply()
    }
}
