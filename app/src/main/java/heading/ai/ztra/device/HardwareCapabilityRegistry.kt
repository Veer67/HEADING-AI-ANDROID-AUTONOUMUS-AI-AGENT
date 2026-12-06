package heading.ai.ztra.device

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.os.Vibrator
import android.os.VibratorManager
import heading.ai.ztra.security.SecretStorage
import heading.ai.ztra.util.PermissionHelper
import org.json.JSONArray
import org.json.JSONObject

data class CameraCapabilityEntry(
    val cameraId: String,
    val lensFacing: String,
    val hasFlash: Boolean,
    val hardwareLevel: String
)

data class SensorCapabilityEntry(
    val name: String,
    val type: Int,
    val typeLabel: String,
    val vendor: String,
    val powerMa: Float
)

data class HardwareCapabilityReport(
    val cameras: List<CameraCapabilityEntry>,
    val cameraPermissionGranted: Boolean,
    val sensors: List<SensorCapabilityEntry>,
    val hasVibrator: Boolean,
    val vibratorAmplitudeControl: Boolean,
    val canWriteSystemSettings: Boolean,
    val musicStreamMaxVolume: Int,
    val musicStreamCurrentVolume: Int,
    val batteryOptimizationIgnored: Boolean,
    val hardwareKeystoreActive: Boolean,
    val manufacturer: String,
    val sdkInt: Int
)

/**
 * Structured Hardware Capability Registry using official non-privileged Android APIs.
 * Respects permission and manufacturer boundaries: inspects Camera2 metadata without opening
 * camera capture, lists SensorManager hardware sensors, checks Vibrator/Audio/WRITE_SETTINGS,
 * and reports Android Keystore protection status.
 */
class HardwareCapabilityRegistry(
    private val context: Context,
    private val secretStorage: SecretStorage = SecretStorage(context)
) {
    fun inspectCapabilities(): HardwareCapabilityReport {
        val cameras = inspectCamerasSafe()
        val sensors = inspectSensorsSafe()
        val (hasVib, ampControl) = inspectVibratorSafe()
        val (curVol, maxVol) = inspectAudioVolumeSafe()

        return HardwareCapabilityReport(
            cameras = cameras,
            cameraPermissionGranted = PermissionHelper.hasCameraPermission(context),
            sensors = sensors,
            hasVibrator = hasVib,
            vibratorAmplitudeControl = ampControl,
            canWriteSystemSettings = PermissionHelper.hasWriteSettingsPermission(context),
            musicStreamMaxVolume = maxVol,
            musicStreamCurrentVolume = curVol,
            batteryOptimizationIgnored = PermissionHelper.hasBatteryOptimizationPermission(context),
            hardwareKeystoreActive = secretStorage.isHardwareKeystoreActive(),
            manufacturer = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            sdkInt = Build.VERSION.SDK_INT
        )
    }

    private fun inspectCamerasSafe(): List<CameraCapabilityEntry> {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return emptyList()
            cm.cameraIdList.mapNotNull { id ->
                try {
                    val chars = cm.getCameraCharacteristics(id)
                    val facing = when (chars.get(CameraCharacteristics.LENS_FACING)) {
                        CameraCharacteristics.LENS_FACING_FRONT -> "Front"
                        CameraCharacteristics.LENS_FACING_BACK -> "Back"
                        CameraCharacteristics.LENS_FACING_EXTERNAL -> "External"
                        else -> "Unknown"
                    }
                    val flash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                    val level = when (chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
                        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "Legacy"
                        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "Limited"
                        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "Full"
                        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "Level 3"
                        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "External"
                        else -> "Standard"
                    }
                    CameraCapabilityEntry(id, facing, flash, level)
                } catch (_: Exception) {
                    null
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun inspectSensorsSafe(): List<SensorCapabilityEntry> {
        return try {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return emptyList()
            sm.getSensorList(Sensor.TYPE_ALL).orEmpty().map { s ->
                SensorCapabilityEntry(
                    name = s.name ?: "Sensor",
                    type = s.type,
                    typeLabel = mapSensorType(s.type),
                    vendor = s.vendor ?: "Unknown",
                    powerMa = s.power
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun inspectVibratorSafe(): Pair<Boolean, Boolean> {
        return try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return false to false
            val hasVib = vibrator.hasVibrator()
            val amp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) vibrator.hasAmplitudeControl() else false
            hasVib to amp
        } catch (_: Exception) {
            false to false
        }
    }

    private fun inspectAudioVolumeSafe(): Pair<Int, Int> {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0 to 0
            am.getStreamVolume(AudioManager.STREAM_MUSIC) to am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        } catch (_: Exception) {
            0 to 0
        }
    }

    private fun mapSensorType(type: Int): String = when (type) {
        Sensor.TYPE_ACCELEROMETER -> "Accelerometer"
        Sensor.TYPE_GYROSCOPE -> "Gyroscope"
        Sensor.TYPE_MAGNETIC_FIELD -> "Magnetometer"
        Sensor.TYPE_LIGHT -> "Ambient Light"
        Sensor.TYPE_PROXIMITY -> "Proximity"
        Sensor.TYPE_PRESSURE -> "Barometer"
        Sensor.TYPE_GRAVITY -> "Gravity"
        Sensor.TYPE_LINEAR_ACCELERATION -> "Linear Acceleration"
        Sensor.TYPE_ROTATION_VECTOR -> "Rotation Vector"
        Sensor.TYPE_STEP_COUNTER -> "Step Counter"
        Sensor.TYPE_HEART_RATE -> "Heart Rate"
        else -> "Sensor #$type"
    }

    fun toSummaryString(category: String = "all"): String {
        val r = inspectCapabilities()
        val cat = category.trim().lowercase()
        val parts = mutableListOf("Device ${r.manufacturer} (SDK ${r.sdkInt})")
        if (cat == "all" || cat == "camera") {
            val camList = if (r.cameras.isEmpty()) "none" else r.cameras.joinToString { "${it.cameraId}:${it.lensFacing}(flash=${it.hasFlash},${it.hardwareLevel})" }
            parts.add("Cameras(${r.cameras.size}, CAMERA_PERM=${r.cameraPermissionGranted}): $camList")
        }
        if (cat == "all" || cat == "sensors") {
            val sensorList = if (r.sensors.isEmpty()) "none" else r.sensors.take(8).joinToString { it.typeLabel }
            parts.add("Sensors(${r.sensors.size}): $sensorList")
        }
        if (cat == "all" || cat == "settings" || cat == "audio") {
            parts.add("Settings(WRITE_SETTINGS=${r.canWriteSystemSettings}, Vibrator=${r.hasVibrator}, Volume=${r.musicStreamCurrentVolume}/${r.musicStreamMaxVolume}, BatteryUnrestricted=${r.batteryOptimizationIgnored}, Keystore=${r.hardwareKeystoreActive})")
        }
        return parts.joinToString(" | ")
    }

    fun toJson(category: String = "all"): JSONObject {
        val r = inspectCapabilities()
        return JSONObject().apply {
            put("device", r.manufacturer)
            put("sdkInt", r.sdkInt)
            put("category", category)
            put("cameraPermissionGranted", r.cameraPermissionGranted)
            put("cameraCount", r.cameras.size)
            put("cameras", JSONArray().apply {
                r.cameras.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.cameraId)
                        put("facing", c.lensFacing)
                        put("flash", c.hasFlash)
                        put("level", c.hardwareLevel)
                    })
                }
            })
            put("sensorCount", r.sensors.size)
            put("sensors", JSONArray().apply {
                r.sensors.take(20).forEach { s ->
                    put(JSONObject().apply {
                        put("name", s.name)
                        put("type", s.typeLabel)
                        put("vendor", s.vendor)
                        put("powerMa", s.powerMa)
                    })
                }
            })
            put("canWriteSystemSettings", r.canWriteSystemSettings)
            put("hasVibrator", r.hasVibrator)
            put("vibratorAmplitudeControl", r.vibratorAmplitudeControl)
            put("mediaVolume", "${r.musicStreamCurrentVolume}/${r.musicStreamMaxVolume}")
            put("batteryOptimizationIgnored", r.batteryOptimizationIgnored)
            put("hardwareKeystoreActive", r.hardwareKeystoreActive)
        }
    }
}
