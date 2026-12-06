package app.scope.recon.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * CVE matching against the detected stack.
 *
 * NVD API 2.0 keyword search (keyless: ~5 requests / 30 s, so we stay at two),
 * then a PoC-availability check against nomi-sec/PoC-in-GitHub. Everything is
 * offline-tolerant: any failure just yields fewer rows.
 */
object Cve {

    private const val UA = "SCOPE-recon/1.0 (Android)"

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")

    /** Terms worth querying, ordered by how specific they are. */
    fun termsFor(d: Dossier): List<String> {
        val raw = buildList {
            addAll(d.http.tech)
            val server = d.http.server.lowercase()
            when {
                server.contains("nginx") -> add("nginx")
                server.contains("apache") -> add("apache http server")
                server.contains("iis") || server.contains("microsoft-iis") -> add("iis")
                server.contains("openresty") -> add("openresty")
                server.contains("caddy") -> add("caddy")
                server.contains("envoy") -> add("envoy")
            }
        }
        val cleaned = raw.map { it.lowercase().trim() }
            .filter { it.length in 3..28 }
            .map {
                when (it) {
                    "next.js" -> "next.js"
                    "asp.net" -> "asp.net"
                    "wordpress" -> "wordpress"
                    "laravel" -> "laravel"
                    "django" -> "django"
                    "express" -> "express.js"
                    "react" -> "react"
                    "shopify" -> "shopify"
                    "cloudflare" -> ""
                    "vercel" -> ""
                    "netlify" -> ""
                    "akamai" -> ""
                    "aws" -> ""
                    else -> it
                }
            }
            .filter { it.isNotBlank() }
            .distinct()
        return cleaned.take(2)
    }

    suspend fun lookup(
        client: OkHttpClient,
        terms: List<String>,
        log: (String) -> Unit
    ): List<CveHit> = withContext(Dispatchers.IO) {
        if (terms.isEmpty()) {
            log("no fingerprint to match")
            return@withContext emptyList()
        }

        val found = LinkedHashMap<String, CveHit>()

        // NVD 2.0 quirk: a lone pubStartDate is rejected with HTTP 404 and an
        // empty body. You must send BOTH bounds, and they may span at most 120
        // days. It also sorts oldest-first, so an unbounded query returns 2009.
        // So: ask for the newest window that still fits, and only fall back to
        // the preceding window when the newest one came back empty.
        val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS")
        val today = java.time.LocalDate.now()
        val windows = listOf(
            today.minusDays(118) to today,
            today.minusDays(236) to today.minusDays(118)
        )

        var requests = 0
        terms.forEach { term ->
            for ((from, to) in windows) {
                if (requests > 0) delay(6_500)
                requests++
                log("nvd · $term · ${to.year}")
                val url = "https://services.nvd.nist.gov/rest/json/cves/2.0" +
                    "?keywordSearch=${enc(term)}&resultsPerPage=20&noRejected" +
                    "&pubStartDate=${from.atStartOfDay().format(fmt)}" +
                    "&pubEndDate=${to.atStartOfDay().format(fmt)}"
                var hits = 0
                try {
                    val req = Request.Builder().url(url).header("User-Agent", UA).build()
                    client.newCall(req).execute().use { r ->
                        if (!r.isSuccessful) {
                            log("nvd ${r.code} · skipped")
                            return@use
                        }
                        val json = JSONObject(r.peekBody(2_000_000).string())
                        val vulns = json.optJSONArray("vulnerabilities") ?: return@use
                        for (i in 0 until vulns.length()) {
                            val cve = vulns.optJSONObject(i)?.optJSONObject("cve") ?: continue
                            val id = cve.optString("id")
                            if (id.isBlank() || found.containsKey(id)) continue

                            val desc = cve.optJSONArray("descriptions")
                                ?.let { arr ->
                                    (0 until arr.length())
                                        .mapNotNull { arr.optJSONObject(it) }
                                        .firstOrNull { it.optString("lang") == "en" }
                                        ?.optString("value")
                                }
                                .orEmpty()

                            val score = scoreOf(cve)
                            if (score < 6.5) continue

                            found[id] = CveHit(
                                id = id,
                                score = score,
                                summary = desc.replace(Regex("\\s+"), " ").take(220),
                                hasPoc = false,
                                url = "https://nvd.nist.gov/vuln/detail/$id"
                            )
                            hits++
                        }
                    }
                } catch (e: Exception) {
                    log("nvd failed · ${e.javaClass.simpleName}")
                }
                if (hits > 0) break          // newest window paid off; stop here
            }
        }

        val top = found.values.sortedByDescending { it.score }.take(10)
        if (top.isEmpty()) {
            log("no high-severity matches")
            return@withContext emptyList()
        }

        log("checking poc for ${top.size}")
        val withPoc = coroutineScope {
            top.map { cve ->
                async(Dispatchers.IO) {
                    val year = Regex("CVE-(\\d{4})-").find(cve.id)?.groupValues?.getOrNull(1)
                    if (year == null) cve else {
                        val poc = hasPoc(client, year, cve.id)
                        if (poc) cve.copy(hasPoc = true) else cve
                    }
                }
            }.awaitAll()
        }
        withPoc
    }

    private fun scoreOf(cve: JSONObject): Double {
        val metrics = cve.optJSONObject("metrics") ?: return 0.0
        for (key in listOf("cvssMetricV31", "cvssMetricV30", "cvssMetricV40", "cvssMetricV2")) {
            val arr = metrics.optJSONArray(key) ?: continue
            val first = arr.optJSONObject(0) ?: continue
            val data = first.optJSONObject("cvssData") ?: continue
            val score = data.optDouble("baseScore", 0.0)
            if (score > 0.0) return score
        }
        return 0.0
    }

    private fun hasPoc(client: OkHttpClient, year: String, id: String): Boolean = try {
        val url = "https://raw.githubusercontent.com/nomi-sec/PoC-in-GitHub/master/$year/$id.json"
        val req = Request.Builder().url(url).header("User-Agent", UA).build()
        client.newCall(req).execute().use { it.isSuccessful }
    } catch (_: Exception) {
        false
    }
}
