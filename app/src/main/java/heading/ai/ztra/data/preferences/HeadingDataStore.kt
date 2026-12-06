package heading.ai.ztra.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import heading.ai.ztra.ui.theme.HeadingUiStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.headingSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "heading_ui_datastore"
)

data class HeadingUiSettingsSnapshot(
    val uiStyle: HeadingUiStyle = HeadingUiStyle.CYBER_JARVIS_HUD,
    val reducedMotion: Boolean = false,
    val motionIntensity: MotionIntensity = MotionIntensity.BALANCED,
    val networkMode: NetworkMode = NetworkMode.ONLINE_ALLOWED,
    val ttsSpeechRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val disabledProviders: Set<String> = emptySet()
)

/**
 * Jetpack DataStore Preferences store for non-secret reactive application preferences
 * (appearance, reduced motion, network policy, TTS rate/pitch, provider toggles).
 * Secrets remain strictly inside Keystore-backed EncryptedSharedPreferences.
 */
class HeadingDataStore(private val context: Context) {

    private object Keys {
        val UI_STYLE = stringPreferencesKey("ui_style")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val MOTION_INTENSITY = stringPreferencesKey("motion_intensity")
        val NETWORK_MODE = stringPreferencesKey("network_mode")
        val TTS_RATE = floatPreferencesKey("tts_speech_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val DISABLED_PROVIDERS = stringSetPreferencesKey("disabled_providers")
    }

    val settingsFlow: Flow<HeadingUiSettingsSnapshot> = context.headingSettingsDataStore.data.map { prefs ->
        val reduced = prefs[Keys.REDUCED_MOTION] ?: false
        HeadingUiSettingsSnapshot(
            uiStyle = HeadingUiStyle.fromKey(prefs[Keys.UI_STYLE]),
            reducedMotion = reduced,
            motionIntensity = if (reduced) MotionIntensity.LOW else MotionIntensity.fromKey(prefs[Keys.MOTION_INTENSITY]),
            networkMode = NetworkMode.fromString(prefs[Keys.NETWORK_MODE]),
            ttsSpeechRate = (prefs[Keys.TTS_RATE] ?: 1.0f).coerceIn(0.5f, 2.0f),
            ttsPitch = (prefs[Keys.TTS_PITCH] ?: 1.0f).coerceIn(0.5f, 1.5f),
            disabledProviders = prefs[Keys.DISABLED_PROVIDERS] ?: emptySet()
        )
    }

    suspend fun syncFromAppPreferences(appPrefs: AppPreferences) {
        context.headingSettingsDataStore.edit { prefs ->
            prefs[Keys.UI_STYLE] = appPrefs.uiStyle.name
            prefs[Keys.REDUCED_MOTION] = appPrefs.reducedMotion
            prefs[Keys.MOTION_INTENSITY] = appPrefs.motionIntensity.name
            prefs[Keys.NETWORK_MODE] = appPrefs.networkMode.name
            prefs[Keys.TTS_RATE] = appPrefs.ttsSpeechRate
            prefs[Keys.TTS_PITCH] = appPrefs.ttsPitch
            prefs[Keys.DISABLED_PROVIDERS] = appPrefs.disabledProviderIds
        }
    }

    suspend fun saveUiStyle(style: HeadingUiStyle) {
        context.headingSettingsDataStore.edit { it[Keys.UI_STYLE] = style.name }
    }

    suspend fun saveReducedMotion(enabled: Boolean) {
        context.headingSettingsDataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun saveMotionIntensity(intensity: MotionIntensity) {
        context.headingSettingsDataStore.edit {
            it[Keys.MOTION_INTENSITY] = intensity.name
            it[Keys.REDUCED_MOTION] = intensity == MotionIntensity.LOW
        }
    }

    suspend fun saveNetworkMode(mode: NetworkMode) {
        context.headingSettingsDataStore.edit { it[Keys.NETWORK_MODE] = mode.name }
    }

    suspend fun saveTtsParams(rate: Float, pitch: Float) {
        context.headingSettingsDataStore.edit {
            it[Keys.TTS_RATE] = rate.coerceIn(0.5f, 2.0f)
            it[Keys.TTS_PITCH] = pitch.coerceIn(0.5f, 1.5f)
        }
    }

    suspend fun saveDisabledProviders(disabledIds: Set<String>) {
        context.headingSettingsDataStore.edit { it[Keys.DISABLED_PROVIDERS] = disabledIds }
    }
}
