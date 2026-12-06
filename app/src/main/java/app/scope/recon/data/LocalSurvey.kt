package app.scope.recon.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

data class LocalNode(
    val transport: String = "offline",
    val ssid: String = "",
    val localIp: String = "",
    val gateway: String = "",
    val dns: List<String> = emptyList(),
    val publicIp: String = "",
    val asn: String = "",
    val org: String = "",
    val country: String = "",
    val gatewayPorts: List<Int> = emptyList(),
    val at: Long = 0L
) {
    val connected: Boolean get() = transport != "offline"

    /** Short verdict for the node panel. */
    val verdict: String
        get() = when {
            !connected -> "no active uplink"
            gateway.isBlank() -> "no default route"
            23 in gatewayPorts || 21 in gatewayPorts -> "router exposes plaintext admin"
            7547 in gatewayPorts -> "isp management port reachable"
            80 in gatewayPorts || 443 in gatewayPorts -> "router admin surface reachable"
            else -> "gateway quiet"
        }
}

/**
 * One live look at the node the phone is sitting on: uplink, addressing,
 * egress identity and what the default gateway is willing to answer.
 * Everything here is the operator's own device and own network.
 */
object LocalSurvey {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .build()

    private val GATEWAY_PORTS = listOf(21, 22, 23, 53, 80, 443, 7547, 8080, 8443)

    suspend fun run(ctx: Context): LocalNode = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        val cm = app.getSystemService(ConnectivityManager::class.java)

        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val link = cm?.activeNetwork?.let { cm.getLinkProperties(it) }

        val transport = when {
            caps == null -> "offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "vpn"
            else -> "connected"
        }

        val localIp = link?.linkAddresses
            ?.firstOrNull { it.address is Inet4Address && !it.address.isLoopbackAddress }
            ?.address?.hostAddress.orEmpty()

        val gateway = link?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress.orEmpty()

        val dns = link?.dnsServers
            ?.mapNotNull { it.hostAddress }
            ?.distinct()
            ?.take(3)
            .orEmpty()

        val ssid = readSsid(app)

        val egress = egressIntel()

        val ports = if (gateway.isNotBlank()) probeGateway(gateway) else emptyList()

        LocalNode(
            transport = transport,
            ssid = ssid,
            localIp = localIp,
            gateway = gateway,
            dns = dns,
            publicIp = egress.optString("ip"),
            asn = egress.optString("asn"),
            org = egress.optString("org"),
            country = egress.optString("country_name"),
            gatewayPorts = ports,
            at = System.currentTimeMillis()
        )
    }

    @Suppress("DEPRECATION")
    private fun readSsid(app: Context): String = try {
        val wm = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val info = wm?.connectionInfo
        val raw = info?.ssid?.trim('"').orEmpty()
        if (raw.isBlank() || raw == "<unknown ssid>") "" else raw
    } catch (_: Exception) {
        ""
    }

    private fun egressIntel(): JSONObject = try {
        val req = Request.Builder()
            .url("https://ipapi.co/json/")
            .header("User-Agent", "scope-recon/1.0")
            .build()
        client.newCall(req).execute().use { r ->
            if (r.isSuccessful) JSONObject(r.peekBody(64_000).string()) else JSONObject()
        }
    } catch (_: Exception) {
        JSONObject()
    }

    private suspend fun probeGateway(ipAddr: String): List<Int> = coroutineScope {
        GATEWAY_PORTS.map { port ->
            async(Dispatchers.IO) {
                try {
                    val addr = InetAddress.getByName(ipAddr)
                    Socket().use { s ->
                        s.connect(InetSocketAddress(addr, port), 320)
                        port
                    }
                } catch (_: Exception) {
                    null
                }
            }
        }.awaitAll().filterNotNull()
    }
}
