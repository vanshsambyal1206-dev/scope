package app.scope.recon.data

import org.json.JSONArray
import org.json.JSONObject

data class DnsRecord(val type: String, val value: String)

data class Identity(
    val ip: String = "",
    val ipv6: String = "",
    val ptr: String = "",
    val asn: String = "",
    val org: String = "",
    val country: String = "",
    val city: String = ""
)

data class TlsInfo(
    val subject: String = "",
    val issuer: String = "",
    val expiresAt: Long = 0L,
    val daysLeft: Long = 0L,
    val protocol: String = "",
    val cipher: String = "",
    val sigAlg: String = "",
    val sanCount: Int = 0,
    val hostnameOk: Boolean = false,
    val valid: Boolean = false,
    val error: String = ""
)

data class HttpInfo(
    val status: Int = 0,
    val finalUrl: String = "",
    val server: String = "",
    val redirects: Int = 0,
    val bytes: Int = 0,
    val tech: List<String> = emptyList(),
    val error: String = ""
)

data class HeaderCheck(val name: String, val present: Boolean, val value: String = "")

data class PortResult(val port: Int, val label: String, val open: Boolean)

data class Dossier(
    val host: String,
    val scannedAt: Long,
    val dns: List<DnsRecord> = emptyList(),
    val identity: Identity = Identity(),
    val tls: TlsInfo = TlsInfo(),
    val http: HttpInfo = HttpInfo(),
    val headers: List<HeaderCheck> = emptyList(),
    val hardening: Int = 0,
    val ports: List<PortResult> = emptyList(),
    val score: Int = 0,
    val robots: Boolean = false,
    val warnings: List<String> = emptyList()
) {
    val grade: String get() = gradeFor(score)
    val hardeningGrade: String get() = gradeFor(hardening)
}

fun gradeFor(score: Int): String = when {
    score >= 90 -> "A"
    score >= 75 -> "B"
    score >= 55 -> "C"
    score >= 35 -> "D"
    else -> "F"
}

// ---------------------------------------------------------------- persistence

private fun Dossier.toJson(): JSONObject = JSONObject().apply {
    put("host", host)
    put("scannedAt", scannedAt)
    put("dns", JSONArray().apply { dns.forEach { put(JSONObject().put("t", it.type).put("v", it.value)) } })
    put("identity", JSONObject().apply {
        put("ip", identity.ip); put("ipv6", identity.ipv6); put("ptr", identity.ptr)
        put("asn", identity.asn); put("org", identity.org)
        put("country", identity.country); put("city", identity.city)
    })
    put("tls", JSONObject().apply {
        put("subject", tls.subject); put("issuer", tls.issuer)
        put("expiresAt", tls.expiresAt); put("daysLeft", tls.daysLeft)
        put("protocol", tls.protocol); put("cipher", tls.cipher)
        put("sigAlg", tls.sigAlg); put("sanCount", tls.sanCount)
        put("hostnameOk", tls.hostnameOk); put("valid", tls.valid); put("error", tls.error)
    })
    put("http", JSONObject().apply {
        put("status", http.status); put("finalUrl", http.finalUrl); put("server", http.server)
        put("redirects", http.redirects); put("bytes", http.bytes); put("error", http.error)
        put("tech", JSONArray(http.tech))
    })
    put("headers", JSONArray().apply {
        headers.forEach { put(JSONObject().put("n", it.name).put("p", it.present).put("v", it.value)) }
    })
    put("hardening", hardening)
    put("ports", JSONArray().apply { ports.forEach { put(JSONObject().put("p", it.port).put("l", it.label).put("o", it.open)) } })
    put("score", score)
    put("robots", robots)
    put("warnings", JSONArray(warnings))
}

private fun dossierFrom(json: JSONObject): Dossier {
    fun arr(k: String) = json.optJSONArray(k) ?: JSONArray()
    val dnsArr = arr("dns")
    val idObj = json.optJSONObject("identity") ?: JSONObject()
    val tlsObj = json.optJSONObject("tls") ?: JSONObject()
    val httpObj = json.optJSONObject("http") ?: JSONObject()
    val hArr = arr("headers")
    val pArr = arr("ports")
    val wArr = arr("warnings")
    val techArr = httpObj.optJSONArray("tech") ?: JSONArray()

    return Dossier(
        host = json.optString("host"),
        scannedAt = json.optLong("scannedAt"),
        dns = (0 until dnsArr.length()).mapNotNull { dnsArr.optJSONObject(it) }
            .map { DnsRecord(it.optString("t"), it.optString("v")) },
        identity = Identity(
            ip = idObj.optString("ip"), ipv6 = idObj.optString("ipv6"), ptr = idObj.optString("ptr"),
            asn = idObj.optString("asn"), org = idObj.optString("org"),
            country = idObj.optString("country"), city = idObj.optString("city")
        ),
        tls = TlsInfo(
            subject = tlsObj.optString("subject"), issuer = tlsObj.optString("issuer"),
            expiresAt = tlsObj.optLong("expiresAt"), daysLeft = tlsObj.optLong("daysLeft"),
            protocol = tlsObj.optString("protocol"), cipher = tlsObj.optString("cipher"),
            sigAlg = tlsObj.optString("sigAlg"), sanCount = tlsObj.optInt("sanCount"),
            hostnameOk = tlsObj.optBoolean("hostnameOk"), valid = tlsObj.optBoolean("valid"),
            error = tlsObj.optString("error")
        ),
        http = HttpInfo(
            status = httpObj.optInt("status"), finalUrl = httpObj.optString("finalUrl"),
            server = httpObj.optString("server"), redirects = httpObj.optInt("redirects"),
            bytes = httpObj.optInt("bytes"), error = httpObj.optString("error"),
            tech = (0 until techArr.length()).map { techArr.optString(it) }
        ),
        headers = (0 until hArr.length()).mapNotNull { hArr.optJSONObject(it) }
            .map { HeaderCheck(it.optString("n"), it.optBoolean("p"), it.optString("v")) },
        hardening = json.optInt("hardening"),
        ports = (0 until pArr.length()).mapNotNull { pArr.optJSONObject(it) }
            .map { PortResult(it.optInt("p"), it.optString("l"), it.optBoolean("o")) },
        score = json.optInt("score"),
        robots = json.optBoolean("robots"),
        warnings = (0 until wArr.length()).map { wArr.optString(it) }
    )
}

object DossierCodec {
    fun encode(d: Dossier): String = d.toJson().toString()
    fun decode(raw: String): Dossier? = try {
        dossierFrom(JSONObject(raw))
    } catch (_: Exception) {
        null
    }
}
