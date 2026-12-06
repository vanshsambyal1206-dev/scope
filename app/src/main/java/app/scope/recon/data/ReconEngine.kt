package app.scope.recon.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Deep recon pass. Everything here runs on-device, unrooted:
 *
 *   passive subdomain enumeration (CertSpotter / HackerTarget / crt.sh)
 *   DNS resolution of every recovered name
 *   HTTP fingerprint of every live host (status, server, title)
 *   bounded path discovery from baked SecLists wordlists
 *   JavaScript endpoint extraction
 *   credential-pattern scanning across every body we already fetched
 *   NVD keyword match against the detected stack, with PoC availability
 *
 * It is deliberately bounded: ~140 resolutions, ~60 HTTP hosts, ~380 paths.
 */
class ReconEngine(private val step: (String) -> Unit) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .callTimeout(9, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(false)
        .build()

    private val requests = AtomicInteger(0)

    private fun emit(tag: String, msg: String) {
        step(tag.uppercase().padEnd(6) + " " + msg)
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    // ------------------------------------------------------------------ run

    suspend fun run(ctx: Context, raw: String, base: Dossier): ReconResult =
        withContext(Dispatchers.IO) {
            val started = System.currentTimeMillis()
            val host = base.host

            emit("deep", "expanding attack surface for $host")

            // ------------------------------------------------ passive sources
            val names = LinkedHashMap<String, String>() // name -> sources
            collect(ctx, host, names)

            // ------------------------------------------------ dns resolution
            val ordered = prioritize(names.keys.toList(), host).take(150)
            emit("subs", "resolving ${ordered.size} candidates")

            val resolved = pmap(ordered, 22) { name ->
                val ips = Dns.a(client, name)
                requests.incrementAndGet()
                name to ips.firstOrNull().orEmpty()
            }.filter { it.second.isNotBlank() }

            emit("subs", "${resolved.size} resolve · ${names.size} total names")

            // ------------------------------------------------ http fingerprint
            val probeTargets = prioritize(resolved.map { it.first }, host).take(64)
            val ipByName = resolved.toMap()
            emit("probe", "fingerprinting ${probeTargets.size} live hosts")

            val subs = pmap(probeTargets, 16) { name ->
                val ip = ipByName[name].orEmpty()
                val (status, server, title, redirect) = httpFingerprint(name)
                SubHost(
                    name = name,
                    ip = ip,
                    source = names[name].orEmpty(),
                    status = status,
                    server = server,
                    title = title,
                    redirect = redirect
                )
            }.sortedWith(compareByDescending<SubHost> { it.status in 200..399 }.thenBy { it.name })

            emit("probe", "${subs.count { it.status > 0 }} answer http")

            // ------------------------------------------------------ path brute
            val wordlist = Wordlists.paths(ctx)
            emit("paths", "${wordlist.size} probes · bounded")
            val paths = pathScan(host, wordlist)
            val interesting = paths.filter { it.status in listOf(200, 201, 204, 301, 302, 307, 308, 401, 403, 405, 500) }
            emit("paths", "${interesting.size} interesting · ${paths.size} probed")

            // ------------------------------------------------------- endpoints
            val (endpoints, bodies) = harvest(host)
            emit("js", "${endpoints.size} endpoints · ${bodies.size} bodies")

            // --------------------------------------------------------- secrets
            val secrets = mutableListOf<SecretHit>()
            val seen = mutableSetOf<String>()
            bodies.forEach { (where, body) ->
                Secrets.scan(body, where, secrets, seen)
            }
            if (base.http.finalUrl.isNotBlank()) {
                // the landing body was already counted in harvest
            }
            emit("secret", "${secrets.size} credential-shaped strings")

            // ------------------------------------------------------------ cve
            val terms = Cve.termsFor(base)
            emit("cve", if (terms.isEmpty()) "no stack to match" else terms.joinToString(" / "))
            val cves = Cve.lookup(client, terms) { line -> emit("cve", line) }
            emit("cve", "${cves.size} high-severity · ${cves.count { it.hasPoc }} with poc")

            val elapsed = System.currentTimeMillis() - started
            emit("done", "deep complete · ${requests.get()} requests · ${elapsed / 1000}s")

            ReconResult(
                host = host,
                at = System.currentTimeMillis(),
                subs = subs.sortedWith(
                    compareByDescending<SubHost> { it.status in 200..399 }
                        .thenByDescending { it.status > 0 }
                        .thenBy { it.name }
                ),
                paths = interesting,
                endpoints = endpoints,
                secrets = secrets.sortedBy { severityRank(it.severity) },
                cves = cves,
                requests = requests.get(),
                elapsed = elapsed
            )
        }

    // ------------------------------------------------------------- passive

    private fun collect(ctx: Context, host: String, into: MutableMap<String, String>) {
        // CertSpotter
        try {
            val url = "https://api.certspotter.com/v1/issuances?domain=$host" +
                "&include_subdomains=true&expand=dns_names"
            val body = get(url, 1_500_000).second
            if (body.isNotBlank()) {
                val arr = JSONArray(body)
                var n = 0
                for (i in 0 until arr.length()) {
                    val names = arr.optJSONObject(i)?.optJSONArray("dns_names") ?: continue
                    for (j in 0 until names.length()) {
                        if (addName(into, names.optString(j), host, "certspotter")) n++
                    }
                }
                emit("subs", "certspotter · $n names")
            }
        } catch (e: Exception) {
            emit("subs", "certspotter · ${e.javaClass.simpleName}")
        }

        // HackerTarget hostsearch
        try {
            val body = get("https://api.hackertarget.com/hostsearch/?q=$host", 500_000).second
            var n = 0
            body.lineSequence().forEach { line ->
                val name = line.substringBefore(',').trim()
                if (addName(into, name, host, "hackertarget")) n++
            }
            if (n > 0) emit("subs", "hackertarget · $n names")
        } catch (e: Exception) {
            emit("subs", "hackertarget · ${e.javaClass.simpleName}")
        }

        // crt.sh (flaky — one retry)
        repeat(2) { attempt ->
            try {
                val body = get("https://crt.sh/?q=%25.$host&output=json", 2_000_000).second
                if (body.isNotBlank()) {
                    val arr = JSONArray(body)
                    var n = 0
                    for (i in 0 until arr.length()) {
                        val value = arr.optJSONObject(i)?.optString("name_value").orEmpty()
                        value.split('\n').forEach { raw ->
                            if (addName(into, raw.trim(), host, "crt.sh")) n++
                        }
                    }
                    emit("subs", "crt.sh · $n names")
                    return
                }
            } catch (_: Exception) {
                if (attempt == 0) Thread.sleep(900)
            }
        }

        // Common-name brute from the baked 5000 list — only when passive is thin.
        if (into.size < 12) {
            val list = Wordlists.subdomains(ctx).take(320)
            var n = 0
            pmapBlocking(list, 24) { prefix ->
                val name = "$prefix.$host"
                if (Dns.a(client, name).isNotEmpty()) {
                    if (addName(into, name, host, "brute")) n++
                }
            }
            emit("subs", "brute · $n additional")
        }
    }

    private fun addName(into: MutableMap<String, String>, raw: String, host: String, source: String): Boolean {
        var name = raw.trim().lowercase().removePrefix("*.").trimEnd('.')
        if (name.isBlank() || name.length > 120) return false
        if (name == host) return false
        if (!name.endsWith(".$host")) return false
        if (!name.matches(Regex("^[a-z0-9]([a-z0-9._-]*[a-z0-9])?$"))) return false
        if (name.count { it == '.' } > 6) return false
        val prev = into[name]
        into[name] = if (prev.isNullOrBlank()) source else "$prev+$source"
        return prev == null
    }

    private fun prioritize(names: List<String>, host: String): List<String> {
        val hot = listOf(
            "admin", "api", "app", "dev", "staging", "stage", "test", "qa", "uat",
            "portal", "dashboard", "panel", "internal", "intranet", "vpn", "git",
            "gitlab", "jenkins", "ci", "cd", "db", "sql", "mail", "webmail", "sso",
            "auth", "login", "account", "billing", "pay", "payment", "cdn", "static",
            "assets", "media", "upload", "files", "docs", "wiki", "status", "monitor"
        )
        val scored = names.map { name ->
            val head = name.removeSuffix(".$host")
            val rank = hot.indexOfFirst { head == it || head.startsWith("$it.") || head.startsWith("$it-") }
            val depth = head.count { it == '.' }
            val score = (if (rank >= 0) rank else 500) + depth * 8
            name to score
        }
        return scored.sortedBy { it.second }.map { it.first }
    }

    // ---------------------------------------------------------------- http

    private data class Finger(
        val status: Int,
        val server: String,
        val title: String,
        val redirect: String
    )

    private fun httpFingerprint(name: String): Finger {
        for (scheme in listOf("https", "http")) {
            try {
                requests.incrementAndGet()
                val req = Request.Builder().url("$scheme://$name/").header("User-Agent", UA).build()
                client.newCall(req).execute().use { r ->
                    val body = try {
                        r.peekBody(60_000).string()
                    } catch (_: Exception) {
                        ""
                    }
                    val title = Regex("<title[^>]*>([^<]{0,120})</title>", RegexOption.IGNORE_CASE)
                        .find(body)?.groupValues?.getOrNull(1)
                        ?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
                    return Finger(r.code, r.header("server").orEmpty().take(32), title, "")
                }
            } catch (_: Exception) {
                // try plain http next
            }
        }
        return Finger(0, "", "", "")
    }

    // ---------------------------------------------------------------- paths

    private suspend fun pathScan(host: String, list: List<String>): List<PathHit> = coroutineScope {
        val soft = softSignature(host)
        val out = java.util.Collections.synchronizedList(mutableListOf<PathHit>())

        list.chunked(28).forEach { chunk ->
            val batch = chunk.map { path ->
                async(Dispatchers.IO) {
                    try {
                        val (code, body) = get("https://$host$path", 6_000)
                        val size = body.length
                        val note = when {
                            code == 404 -> "not found"
                            code in 200..299 && soft > 0 && kotlin.math.abs(size - soft) < 48 -> "soft-404"
                            code in 200..299 -> "ok"
                            code in 300..399 -> "redirect"
                            code == 401 || code == 403 -> "gated"
                            code == 500 -> "server error"
                            else -> ""
                        }
                        if (note == "soft-404" || note == "not found") null
                        else PathHit(path, code, size, note)
                    } catch (_: Exception) {
                        null
                    }
                }
            }.awaitAll()
            batch.filterNotNull().forEach { out.add(it) }
        }
        out.toList().sortedBy { it.path }
    }

    private fun softSignature(host: String): Int = try {
        val (_, body) = get("https://$host/__scope_$RANDOM", 5_000)
        body.length
    } catch (_: Exception) {
        0
    }

    // ------------------------------------------------------------- harvest

    private suspend fun harvest(host: String): Pair<List<String>, List<Pair<String, String>>> =
        withContext(Dispatchers.IO) {
            val bodies = mutableListOf<Pair<String, String>>()
            val endpoints = linkedSetOf<String>()

            val home = try {
                get("https://$host/", 900_000).second
            } catch (_: Exception) {
                ""
            }
            if (home.isNotBlank()) bodies.add("$host/" to home)

            val scripts = Regex(
                """<script[^>]+src=["']([^"']+)["']""",
                RegexOption.IGNORE_CASE
            ).findAll(home)
                .map { it.groupValues[1] }
                .filter { it.contains(".js") }
                .distinct()
                .take(8)
                .toList()

            scripts.forEach { src ->
                val url = absolute(host, src)
                try {
                    val body = get(url, 700_000).second
                    if (body.isNotBlank()) {
                        bodies.add(url to body)
                        extract(url, body, endpoints)
                    }
                } catch (_: Exception) {
                    // ignore one bad script
                }
            }

            if (home.isNotBlank()) extract("$host/", home, endpoints)

            // sitemap + robots give up paths for free
            listOf("/sitemap.xml", "/robots.txt").forEach { path ->
                try {
                    val body = get("https://$host$path", 300_000).second
                    if (body.isNotBlank()) {
                        bodies.add("$host$path" to body)
                        Regex("<loc>([^<]{3,180})</loc>").findAll(body).forEach {
                            runCatching { endpoints.add(java.net.URI(it.groupValues[1]).path) }
                        }
                        if (path == "/robots.txt") {
                            body.lineSequence()
                                .map { it.substringBefore('#').trim() }
                                .filter { it.startsWith("Disallow:") || it.startsWith("Allow:") }
                                .forEach {
                                    val p = it.substringAfter(':').trim()
                                    if (p.length in 2..80 && p != "/") endpoints.add(p)
                                }
                        }
                    }
                } catch (_: Exception) {
                }
            }

            endpoints.toList() to bodies.toList()
        }

    private fun absolute(host: String, src: String): String = when {
        src.startsWith("//") -> "https:$src"
        src.startsWith("http") -> src
        src.startsWith("/") -> "https://$host$src"
        else -> "https://$host/$src"
    }

    private val noise = listOf(
        ".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg", ".ico", ".css",
        ".woff", ".woff2", ".ttf", ".eot", ".mp4", ".webm", ".map"
    )

    private fun extract(where: String, body: String, into: MutableSet<String>) {
        val re = Regex("""["']((?:https?://[^"'\s<>]{6,140})|(?:/[A-Za-z0-9_\-./?=&%]{3,120}))["']""")
        for (m in re.findAll(body)) {
            if (into.size >= 160) return
            val v = m.groupValues[1]
            val low = v.lowercase()
            if (noise.any { low.endsWith(it) }) continue
            if (low.startsWith("data:")) continue
            if (v.length < 4) continue
            into.add(v)
        }
    }

    // ---------------------------------------------------------------- util

    private fun severityRank(s: String): Int = when (s) {
        "critical" -> 0
        "high" -> 1
        "medium" -> 2
        else -> 3
    }

    private fun get(url: String, limit: Int): Pair<Int, String> {
        requests.incrementAndGet()
        val req = Request.Builder().url(url).header("User-Agent", UA).build()
        client.newCall(req).execute().use { r ->
            val body = try {
                r.peekBody(limit.toLong()).string()
            } catch (_: Exception) {
                ""
            }
            return r.code to body
        }
    }

    private suspend fun <T, R> pmap(items: List<T>, concurrency: Int, f: suspend (T) -> R): List<R> =
        coroutineScope {
            val out = ArrayList<R>(items.size)
            items.chunked(concurrency).forEach { chunk ->
                out.addAll(chunk.map { async(Dispatchers.IO) { f(it) } }.awaitAll())
            }
            out
        }

    private fun <T, R> pmapBlocking(items: List<T>, concurrency: Int, f: (T) -> R): List<R> {
        val out = java.util.Collections.synchronizedList(mutableListOf<R>())
        val pool = java.util.concurrent.Executors.newFixedThreadPool(concurrency)
        val latch = java.util.concurrent.CountDownLatch(items.size)
        items.forEach { item ->
            pool.submit {
                try {
                    out.add(f(item))
                } catch (_: Exception) {
                } finally {
                    latch.countDown()
                }
            }
        }
        latch.await(40, TimeUnit.SECONDS)
        pool.shutdownNow()
        return out.toList()
    }

    companion object {
        private const val UA =
            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
        private const val RANDOM = "7f3a1c"
    }
}
