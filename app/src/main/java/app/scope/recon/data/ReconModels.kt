package app.scope.recon.data

import org.json.JSONArray
import org.json.JSONObject

/** One hostname found during passive subdomain enumeration. */
data class SubHost(
    val name: String,
    val ip: String = "",
    val source: String = "",
    val status: Int = 0,
    val server: String = "",
    val title: String = "",
    val redirect: String = ""
)

/** One probed path on the primary host. */
data class PathHit(
    val path: String,
    val status: Int,
    val size: Int,
    val note: String = ""
)

/** One credential-shaped string recovered from page or script source. */
data class SecretHit(
    val kind: String,
    val masked: String,
    val where: String,
    val severity: String
)

/** One CVE matched against the detected stack. */
data class CveHit(
    val id: String,
    val score: Double,
    val summary: String,
    val hasPoc: Boolean,
    val url: String
)

/** Everything the deep pass produced. Persisted beside the archive. */
data class ReconResult(
    val host: String = "",
    val at: Long = 0L,
    val subs: List<SubHost> = emptyList(),
    val paths: List<PathHit> = emptyList(),
    val endpoints: List<String> = emptyList(),
    val secrets: List<SecretHit> = emptyList(),
    val cves: List<CveHit> = emptyList(),
    val requests: Int = 0,
    val elapsed: Long = 0L
) {
    val liveSubs: Int get() = subs.count { it.ip.isNotBlank() }
    val interestingPaths: Int get() = paths.count { it.status in 200..399 }
    val criticalSecrets: Int get() = secrets.count { it.severity == "critical" || it.severity == "high" }
}

// ---------------------------------------------------------------- persistence

private fun ReconResult.toJson(): JSONObject = JSONObject().apply {
    put("host", host)
    put("at", at)
    put("requests", requests)
    put("elapsed", elapsed)
    put("subs", JSONArray().apply {
        subs.forEach {
            put(
                JSONObject()
                    .put("n", it.name).put("i", it.ip).put("s", it.source)
                    .put("st", it.status).put("sv", it.server)
                    .put("t", it.title).put("r", it.redirect)
            )
        }
    })
    put("paths", JSONArray().apply {
        paths.forEach {
            put(JSONObject().put("p", it.path).put("st", it.status).put("sz", it.size).put("no", it.note))
        }
    })
    put("endpoints", JSONArray(endpoints))
    put("secrets", JSONArray().apply {
        secrets.forEach {
            put(JSONObject().put("k", it.kind).put("m", it.masked).put("w", it.where).put("s", it.severity))
        }
    })
    put("cves", JSONArray().apply {
        cves.forEach {
            put(JSONObject().put("id", it.id).put("sc", it.score).put("su", it.summary).put("poc", it.hasPoc).put("u", it.url))
        }
    })
}

private fun reconFrom(json: JSONObject): ReconResult {
    fun arr(k: String) = json.optJSONArray(k) ?: JSONArray()
    val subArr = arr("subs")
    val pathArr = arr("paths")
    val secArr = arr("secrets")
    val cveArr = arr("cves")
    val epArr = arr("endpoints")

    return ReconResult(
        host = json.optString("host"),
        at = json.optLong("at"),
        requests = json.optInt("requests"),
        elapsed = json.optLong("elapsed"),
        subs = (0 until subArr.length()).mapNotNull { subArr.optJSONObject(it) }.map {
            SubHost(
                name = it.optString("n"),
                ip = it.optString("i"),
                source = it.optString("s"),
                status = it.optInt("st"),
                server = it.optString("sv"),
                title = it.optString("t"),
                redirect = it.optString("r")
            )
        },
        paths = (0 until pathArr.length()).mapNotNull { pathArr.optJSONObject(it) }.map {
            PathHit(it.optString("p"), it.optInt("st"), it.optInt("sz"), it.optString("no"))
        },
        endpoints = (0 until epArr.length()).map { epArr.optString(it) },
        secrets = (0 until secArr.length()).mapNotNull { secArr.optJSONObject(it) }.map {
            SecretHit(it.optString("k"), it.optString("m"), it.optString("w"), it.optString("s"))
        },
        cves = (0 until cveArr.length()).mapNotNull { cveArr.optJSONObject(it) }.map {
            CveHit(it.optString("id"), it.optDouble("sc"), it.optString("su"), it.optBoolean("poc"), it.optString("u"))
        }
    )
}

object ReconCodec {
    fun encode(r: ReconResult): String = r.toJson().toString()
    fun decode(raw: String): ReconResult? = try {
        reconFrom(JSONObject(raw))
    } catch (_: Exception) {
        null
    }
}
