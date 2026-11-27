package heading.ai.ztra.device

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class BatteryMetrics(
    val levelPercent: Int,
    val isCharging: Boolean,
    val temperatureCelsius: Float,
    val health: String,
    val powerSource: String
)

data class HardwareMetrics(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val isLowMemory: Boolean,
    val totalStorageGb: Float,
    val freeStorageGb: Float,
    val thermalStatus: String,
    val model: String,
    val brand: String,
    val androidVersion: String,
    val abi: String
)

data class NetworkMetrics(
    val networkType: String,
    val isConnected: Boolean,
    val rxBytesTotal: Long,
    val txBytesTotal: Long,
    val latencyMs: Long? = null
)

data class UsbDeviceInfo(
    val count: Int,
    val devices: List<String>
)

class DeviceTelemetryManager(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    fun getBatteryMetrics(): BatteryMetrics {
        val ifilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val batteryStatus: Intent? = context.registerReceiver(null, ifilter)

        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0

        val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

        val tempRaw = batteryStatus?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempCelsius = tempRaw / 10.0f

        val healthRaw = batteryStatus?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN) ?: 0
        val health = when (healthRaw) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            else -> "Normal"
        }

        val plugged = batteryStatus?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: -1
        val powerSource = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Charger"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB Port"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Battery"
        }

        return BatteryMetrics(
            levelPercent = pct,
            isCharging = isCharging,
            temperatureCelsius = tempCelsius,
            health = health,
            powerSource = powerSource
        )
    }

    fun getHardwareMetrics(): HardwareMetrics {
        val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        actManager.getMemoryInfo(memInfo)

        val totalRamMb = memInfo.totalMem / (1024 * 1024)
        val availableRamMb = memInfo.availMem / (1024 * 1024)

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalStorageGb = (stat.blockCountLong * stat.blockSizeLong).toFloat() / (1024f * 1024f * 1024f)
        val freeStorageGb = (stat.availableBlocksLong * stat.blockSizeLong).toFloat() / (1024f * 1024f * 1024f)

        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            when (powerManager.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Nominal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Light"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
                else -> "Normal"
            }
        } else {
            "Normal"
        }

        return HardwareMetrics(
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            isLowMemory = memInfo.lowMemory,
            totalStorageGb = String.format("%.1f", totalStorageGb).toFloatOrNull() ?: totalStorageGb,
            freeStorageGb = String.format("%.1f", freeStorageGb).toFloatOrNull() ?: freeStorageGb,
            thermalStatus = thermalStatus,
            model = Build.MODEL,
            brand = Build.BRAND.replaceFirstChar { it.uppercase() },
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        )
    }

    fun getNetworkMetrics(): NetworkMetrics {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNet = cm.activeNetwork
        val caps = cm.getNetworkCapabilities(activeNet)

        val isConnected = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val netType = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "5G / Cellular"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
            else -> "Disconnected"
        }

        val rxBytes = TrafficStats.getTotalRxBytes()
        val txBytes = TrafficStats.getTotalTxBytes()

        return NetworkMetrics(
            networkType = netType,
            isConnected = isConnected,
            rxBytesTotal = if (rxBytes >= 0) rxBytes else 0L,
            txBytesTotal = if (txBytes >= 0) txBytes else 0L
        )
    }

    suspend fun measurePingLatency(): Long? = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val req = Request.Builder()
                .url("https://www.google.com/generate_204")
                .head()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    System.currentTimeMillis() - start
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun getUsbDevices(): UsbDeviceInfo {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
        val deviceList = usbManager?.deviceList ?: emptyMap()
        val names = deviceList.values.map { dev ->
            "${dev.deviceName} (${dev.vendorId}:${dev.productId})"
        }
        return UsbDeviceInfo(
            count = deviceList.size,
            devices = names
        )
    }
}
