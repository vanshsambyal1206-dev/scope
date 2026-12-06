package app.scope.recon.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat

data class Ap(
    val ssid: String,
    val bssid: String,
    val level: Int,
    val frequency: Int,
    val channel: Int,
    val band: String,
    val security: String,
    val open: Boolean,
    val wps: Boolean,
    val hidden: Boolean
)

object WifiScanner {

    fun hasPermission(ctx: Context): Boolean {
        val nearby = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                ctx, Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val fine = ContextCompat.checkSelfPermission(
            ctx, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return nearby && fine
    }

    fun requestPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.NEARBY_WIFI_DEVICES,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun triggerScan(ctx: Context) {
        try {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
            @Suppress("DEPRECATION")
            wm.startScan()
        } catch (_: Exception) {
            // system-throttled; cached results still update
        }
    }

    fun snapshot(ctx: Context): List<Ap> {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return emptyList()
        val results = try {
            wm.scanResults
        } catch (e: SecurityException) {
            return emptyList()
        } catch (e: Exception) {
            return emptyList()
        }

        return results.mapNotNull { r ->
            val caps = r.capabilities ?: ""
            val secured = caps.contains("WPA") || caps.contains("WEP") || caps.contains("EAP") || caps.contains("SAE")
            val security = when {
                caps.contains("SAE") || caps.contains("WPA3") -> "WPA3"
                caps.contains("RSN") || caps.contains("WPA2") -> "WPA2"
                caps.contains("WPA") -> "WPA"
                caps.contains("WEP") -> "WEP"
                else -> "OPEN"
            }
            val bssid = r.BSSID ?: return@mapNotNull null
            Ap(
                ssid = r.SSID?.takeIf { it.isNotBlank() } ?: "<hidden>",
                bssid = bssid,
                level = r.level,
                frequency = r.frequency,
                channel = channelOf(r.frequency),
                band = bandOf(r.frequency),
                security = security,
                open = !secured,
                wps = caps.contains("WPS"),
                hidden = r.SSID.isNullOrBlank()
            )
        }.sortedByDescending { it.level }
    }

    private fun channelOf(freq: Int): Int = when {
        freq == 2484 -> 14
        freq in 2412..2472 -> (freq - 2407) / 5
        freq in 5000..5895 -> (freq - 5000) / 5
        freq in 5955..7115 -> (freq - 5950) / 5
        else -> 0
    }

    private fun bandOf(freq: Int): String = when {
        freq in 2400..2500 -> "2.4G"
        freq in 4900..5900 -> "5G"
        freq in 5925..7125 -> "6G"
        else -> "?"
    }
}
