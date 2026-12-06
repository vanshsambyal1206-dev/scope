package app.scope.recon.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder

/** DNS over HTTPS with a provider fallback. Shared by the deep recon engine. */
object Dns {

    private const val UA =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    fun query(client: OkHttpClient, name: String, type: String): List<String> {
        val providers = listOf(
            "https://cloudflare-dns.com/dns-query?name=${enc(name)}&type=$type" to true,
            "https://dns.google/resolve?name=${enc(name)}&type=$type" to false
        )
        for ((url, wantsJson) in providers) {
            try {
                val builder = Request.Builder().url(url).header("User-Agent", UA)
                if (wantsJson) builder.header("accept", "application/dns-json")
                client.newCall(builder.build()).execute().use { r ->
                    if (!r.isSuccessful) return@use
                    val json = JSONObject(r.peekBody(256_000).string())
                    val ans = json.optJSONArray("Answer") ?: return@use
                    val out = (0 until ans.length()).mapNotNull { i ->
                        ans.optJSONObject(i)?.optString("data")?.takeIf { it.isNotBlank() }
                    }
                    // Never hand back CNAME chain entries as addresses.
                    if (type != "CNAME") {
                        val filtered = out.filterNot { it.endsWith(".") && out.size > 1 }
                        if (filtered.isNotEmpty()) return filtered
                    }
                    if (out.isNotEmpty()) return out
                }
            } catch (_: Exception) {
                // next provider
            }
        }
        return emptyList()
    }

    fun a(client: OkHttpClient, name: String): List<String> =
        query(client, name, "A").filter { it.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")) }
}
