package app.scope.recon.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLEncoder
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

private const val UA =
    "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

class Scanner(private val step: (String) -> Unit) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .callTimeout(16, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private fun emit(tag: String, msg: String) {
        step(tag.uppercase().padEnd(6) + " " + msg)
    }

    suspend fun scan(input: String): Dossier = withContext(Dispatchers.IO) {
        val host = normalize(input)
        val valid = host.isNotEmpty() && host.length < 254 &&
            host.matches(Regex("^[a-z0-9._-]+$")) && host.contains(".")
        require(valid) { "That doesn't look like a domain" }

        emit("init", "target $host")

        // ---------------------------------------------------------------- DNS
        emit("dns", "querying cloudflare")
        val a = doh(host, "A")
        val aaaa = doh(host, "AAAA")
        val cname = doh(host, "CNAME")
        val mx = doh(host, "MX")
        val ns = doh(host, "NS")
        val txt = doh(host, "TXT").take(6)
        val caa = doh(host, "CAA")

        val records = buildList {
            a.forEach { add(DnsRecord("A", it)) }
            aaaa.forEach { add(DnsRecord("AAAA", it)) }
            cname.forEach { add(DnsRecord("CNAME", it)) }
            mx.forEach { add(DnsRecord("MX", it)) }
            ns.forEach { add(DnsRecord("NS", it)) }
            txt.forEach { add(DnsRecord("TXT", it)) }
            caa.forEach { add(DnsRecord("CAA", it)) }
        }
        emit("dns", "${records.size} records")

        val ip = a.firstOrNull() ?: runCatching { InetAddress.getByName(host).hostAddress }.getOrNull()
        emit("dns", "a → ${ip ?: "none"}")

        // -------------------------------------------------------------- intel
        val intel = ip?.let { ipIntel(it) } ?: JSONObject()
        val ptr = ip?.let { ptrOf(it) }
        if (!intel.isNull("org")) emit("intel", intel.optString("org").take(46))

        // ------------------------------------------------- parallel deep probe
        val (tls, httpPair, ports) = coroutineScope {
            val tlsJob = async { tlsProbe(host) }
            val httpJob = async { httpProbe(host) }
            val portJob = async { ip?.let { probePorts(it) } ?: emptyList() }
            Triple(tlsJob.await(), httpJob.await(), portJob.await())
        }
        val http = httpPair.first
        val hdrs = httpPair.second

        // ------------------------------------------------------------- robots
        val robots = try {
            val req = Request.Builder().url("https://$host/robots.txt").header("User-Agent", UA).build()
            client.newCall(req).execute().use { r -> r.isSuccessful && r.peekBody(4096).string().isNotBlank() }
        } catch (_: Exception) {
            false
        }
        if (robots) emit("http", "robots.txt present")

        // ---------------------------------------------------------- hardening
        val checks = hardeningChecks(hdrs)
        var hardening = 0
        checks.forEachIndexed { i, c ->
            if (c.present) hardening += when (i) {
                0, 1 -> 25
                2, 3 -> 15
                else -> 10
            }
        }
        emit("harden", "score $hardening/100")

        val risky = ports.filter { it.open && it.port in listOf(21, 3306, 3389, 5432) }

        var score = (hardening * 0.70).toInt()
        if (tls.valid && tls.hostnameOk) score += 18 else if (tls.valid) score += 8
        if (tls.valid && tls.daysLeft in 30..9999) score += 12
        score -= risky.size * 12
        score = score.coerceIn(0, 100)

        val warnings = buildList {
            if (!tls.valid) add("No working TLS on :443")
            if (tls.valid && tls.daysLeft < 30) add("Certificate expires in ${tls.daysLeft}d")
            if (tls.valid && !tls.hostnameOk) add("Certificate does not match hostname")
            if (!checks[0].present) add("No HSTS — downgrade possible")
            if (!checks[1].present) add("No CSP — wider XSS surface")
            risky.forEach { add("${it.label} exposed on :${it.port}") }
            if (http.status >= 500) add("Server error ${http.status}")
        }

        emit("done", "grade ${gradeFor(score)} (${score}/100)")

        Dossier(
            host = host,
            scannedAt = System.currentTimeMillis(),
            dns = records,
            identity = Identity(
                ip = ip.orEmpty(),
                ipv6 = aaaa.firstOrNull().orEmpty(),
                ptr = ptr.orEmpty(),
                asn = intel.optString("asn").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                org = intel.optString("org").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                country = intel.optString("country_name").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                city = intel.optString("city").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
            ),
            tls = tls,
            http = http,
            headers = checks,
            hardening = hardening,
            ports = ports,
            score = score,
            robots = robots,
            warnings = warnings
        )
    }

    // ------------------------------------------------------------------ dns

    private fun normalize(raw: String): String {
        var s = raw.trim().lowercase()
        s = s.removePrefix("https://").removePrefix("http://")
        s = s.substringBefore('/').substringBefore('?').substringBefore('#').trim()
        if (s.count { it == ':' } == 1) s = s.substringBefore(':')
        return s.trimEnd('.')
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun doh(name: String, type: String): List<String> {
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
                    val json = JSONObject(r.peekBody(512_000).string())
                    val ans = json.optJSONArray("Answer") ?: return@use
                    val out = (0 until ans.length()).mapNotNull { i ->
                        ans.optJSONObject(i)?.optString("data")?.takeIf { it.isNotBlank() }
                    }
                    if (out.isNotEmpty()) return out
                }
            } catch (_: Exception) {
                // next provider
            }
        }
        return emptyList()
    }

    private fun ptrOf(ip: String): String? {
        val parts = ip.split(".")
        if (parts.size != 4) return null
        val name = parts.reversed().joinToString(".") + ".in-addr.arpa"
        return doh(name, "PTR").firstOrNull()?.trimEnd('.')
    }

    private fun ipIntel(ip: String): JSONObject = try {
        val req = Request.Builder()
            .url("https://ipapi.co/$ip/json/")
            .header("User-Agent", UA)
            .build()
        client.newCall(req).execute().use { r ->
            if (r.isSuccessful) JSONObject(r.peekBody(256_000).string()) else JSONObject()
        }
    } catch (_: Exception) {
        JSONObject()
    }

    private fun JSONObject.isNull(key: String): Boolean {
        val v = optString(key)
        return v.isBlank() || v == "null"
    }

    // ------------------------------------------------------------------ tls

    private fun tlsProbe(host: String): TlsInfo {
        emit("tls", "handshake :443")
        return try {
            val ctx = SSLContext.getInstance("TLS")
            ctx.init(null, null, null)
            val socket = ctx.socketFactory.createSocket() as SSLSocket
            socket.connect(InetSocketAddress(host, 443), 8000)
            socket.soTimeout = 8000
            socket.startHandshake()
            val session = socket.session
            val cert = session.peerCertificates.firstOrNull() as? X509Certificate
            val protocol = session.protocol.orEmpty()
            val cipher = session.cipherSuite.orEmpty()
            val hostOk = try {
                HttpsURLConnection.getDefaultHostnameVerifier().verify(host, session)
            } catch (_: Exception) {
                false
            }
            runCatching { socket.close() }

            if (cert == null) return TlsInfo(valid = false, error = "no certificate")

            val days = (cert.notAfter.time - System.currentTimeMillis()) / 86_400_000L
            val sans = try {
                cert.subjectAlternativeNames?.size ?: 0
            } catch (_: Exception) {
                0
            }
            val issuer = orgOf(cert.issuerDN.name)
            emit("tls", "$protocol · $issuer")

            TlsInfo(
                subject = cnOf(cert.subjectDN.name),
                issuer = issuer,
                expiresAt = cert.notAfter.time,
                daysLeft = days,
                protocol = protocol,
                cipher = cipher,
                sigAlg = cert.sigAlgName.orEmpty(),
                sanCount = sans,
                hostnameOk = hostOk,
                valid = true
            )
        } catch (e: Exception) {
            emit("tls", "failed · ${e.javaClass.simpleName}")
            TlsInfo(valid = false, error = e.message ?: e.javaClass.simpleName)
        }
    }

    private fun cnOf(dn: String): String =
        Regex("CN=([^,]+)").find(dn)?.groupValues?.getOrNull(1)?.trim() ?: dn

    private fun orgOf(dn: String): String =
        Regex("O=([^,]+)").find(dn)?.groupValues?.getOrNull(1)?.trim() ?: cnOf(dn)

    // ----------------------------------------------------------------- http

    private fun httpProbe(host: String): Pair<HttpInfo, Map<String, String>> {
        emit("http", "GET https://$host")
        try {
            val req = Request.Builder().url("https://$host/").header("User-Agent", UA).build()
            client.newCall(req).execute().use { r ->
                val map = LinkedHashMap<String, String>()
                for (n in r.headers.names()) map[n.lowercase()] = r.headers[n].orEmpty()
                val body = try {
                    r.peekBody(200_000).string()
                } catch (_: Exception) {
                    ""
                }
                var redirects = 0
                var p = r.priorResponse
                while (p != null) {
                    redirects++
                    p = p.priorResponse
                }
                val tech = detectTech(map, body)
                emit("http", "${r.code} · ${map["server"].orEmpty().take(24)}")
                return HttpInfo(
                    status = r.code,
                    finalUrl = r.request.url.toString(),
                    server = map["server"].orEmpty(),
                    redirects = redirects,
                    bytes = body.length,
                    tech = tech
                ) to map
            }
        } catch (e: Exception) {
            emit("http", "https failed · ${e.javaClass.simpleName}")
        }

        // plain http fallback
        return try {
            val req = Request.Builder().url("http://$host/").header("User-Agent", UA).build()
            client.newCall(req).execute().use { r ->
                val map = LinkedHashMap<String, String>()
                for (n in r.headers.names()) map[n.lowercase()] = r.headers[n].orEmpty()
                emit("http", "${r.code} · no tls")
                HttpInfo(
                    status = r.code,
                    finalUrl = r.request.url.toString(),
                    server = map["server"].orEmpty(),
                    error = "no TLS"
                ) to map
            }
        } catch (e: Exception) {
            HttpInfo(error = e.message ?: "unreachable") to emptyMap()
        }
    }

    private fun detectTech(h: Map<String, String>, body: String): List<String> {
        val t = linkedSetOf<String>()
        val server = h["server"].orEmpty().lowercase()
        val powered = h["x-powered-by"].orEmpty().lowercase()
        val cookies = h["set-cookie"].orEmpty().lowercase()

        if (server.contains("cloudflare") || h.containsKey("cf-ray")) t += "CLOUDFLARE"
        if (server.contains("vercel") || h.containsKey("x-vercel-id")) t += "VERCEL"
        if (server.contains("netlify")) t += "NETLIFY"
        if (server.contains("akamai")) t += "AKAMAI"
        if (h.containsKey("x-amz-cf-id") || server.contains("amazons3")) t += "AWS"
        if (server.contains("nginx")) t += "NGINX"
        if (server.contains("openresty")) t += "OPENRESTY"
        if (server.contains("apache")) t += "APACHE"
        if (server.contains("iis")) t += "IIS"
        if (server.contains("envoy")) t += "ENVOY"
        if (server.contains("gunicorn")) t += "GUNICORN"
        if (server.contains("caddy")) t += "CADDY"
        if (h.containsKey("x-github-request-id")) t += "GITHUB PAGES"
        if (powered.contains("php")) t += "PHP"
        if (powered.contains("express")) t += "EXPRESS"
        if (powered.contains("asp.net")) t += "ASP.NET"
        if (powered.contains("next.js")) t += "NEXT.JS"
        if (cookies.contains("phpsessid")) t += "PHP"
        if (cookies.contains("jsessionid")) t += "JAVA"
        if (cookies.contains("laravel_session")) t += "LARAVEL"
        if (cookies.contains("_rails")) t += "RAILS"
        if (cookies.contains("csrftoken")) t += "DJANGO"
        if (body.contains("wp-content") || cookies.contains("wordpress")) t += "WORDPRESS"
        if (body.contains("__NEXT_DATA__")) t += "NEXT.JS"
        if (body.contains("_nuxt")) t += "NUXT"
        if (body.contains("ng-version")) t += "ANGULAR"
        if (body.contains("data-reactroot")) t += "REACT"
        if (body.contains("cdn.shopify")) t += "SHOPIFY"
        if (body.contains("squarespace")) t += "SQUARESPACE"
        return t.take(9)
    }

    // ---------------------------------------------------------------- ports

    private suspend fun probePorts(ipAddr: String): List<PortResult> = coroutineScope {
        val targets = listOf(
            21 to "FTP", 22 to "SSH", 25 to "SMTP", 80 to "HTTP", 443 to "HTTPS",
            3306 to "MYSQL", 3389 to "RDP", 5432 to "POSTGRES", 8080 to "HTTP-ALT", 8443 to "HTTPS-ALT"
        )
        val results = targets.map { (port, label) ->
            async(Dispatchers.IO) {
                val open = try {
                    val addr = InetAddress.getByName(ipAddr)
                    Socket().use { s ->
                        s.connect(InetSocketAddress(addr, port), 450)
                        true
                    }
                } catch (_: Exception) {
                    false
                }
                PortResult(port, label, open)
            }
        }.awaitAll()

        val open = results.filter { it.open }
        emit("ports", if (open.isEmpty()) "no exposed services" else open.joinToString(" ") { ":${it.port}" })
        results
    }

    // ------------------------------------------------------------ hardening

    private fun hardeningChecks(h: Map<String, String>): List<HeaderCheck> {
        val hsts = h["strict-transport-security"]
        val csp = h["content-security-policy"]
        val xfo = h["x-frame-options"]
        val xcto = h["x-content-type-options"]
        val rp = h["referrer-policy"]
        val pp = h["permissions-policy"]

        return listOf(
            HeaderCheck("HSTS", hsts != null, hsts.orEmpty().take(40)),
            HeaderCheck("CSP", csp != null, if (csp != null) "present" else ""),
            HeaderCheck("X-FRAME-OPTIONS", xfo != null || csp?.contains("frame-ancestors") == true, xfo.orEmpty()),
            HeaderCheck("X-CONTENT-TYPE", xcto?.contains("nosniff") == true, xcto.orEmpty()),
            HeaderCheck("REFERRER-POLICY", rp != null, rp.orEmpty()),
            HeaderCheck("PERMISSIONS-POLICY", pp != null, if (pp != null) "present" else "")
        )
    }
}
