package app.scope.recon.data

import android.content.Context

/**
 * Wordlists baked into the APK so the phone never needs a PC.
 *
 * Source: SecLists (danielmiessler/SecLists).
 *   assets/wl/common.txt    - Discovery/Web-Content/common.txt
 *   assets/wl/quickhits.txt - Discovery/Web-Content/quickhits.txt
 *   assets/wl/subdomains.txt- Discovery/DNS/subdomains-top1million-5000.txt
 *
 * The full lists are shipped, but the probe picks a curated, bounded slice so a
 * phone scan stays quick and low-noise.
 */
object Wordlists {

    private var commonCache: List<String>? = null
    private var quickCache: List<String>? = null
    private var subCache: List<String>? = null

    private fun read(ctx: Context, name: String): List<String> = try {
        ctx.assets.open("wl/$name").bufferedReader().useLines { lines ->
            lines.map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .toList()
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun common(ctx: Context): List<String> =
        commonCache ?: read(ctx, "common.txt").also { commonCache = it }

    private fun quick(ctx: Context): List<String> =
        quickCache ?: read(ctx, "quickhits.txt").also { quickCache = it }

    fun subdomains(ctx: Context): List<String> =
        subCache ?: read(ctx, "subdomains.txt").also { subCache = it }

    /**
     * Curated path list. Priority terms first (admin, api, config, backups,
     * source control, docs), then a deterministic sample of the rest, then
     * extension-bearing quick hits. Hard cap keeps the pass under ~380 requests.
     */
    fun paths(ctx: Context): List<String> {
        val common = common(ctx).filter { it.length < 48 && !it.contains('*') && !it.contains(' ') }
        val quick = quick(ctx).filter { it.length < 48 && !it.contains('*') && !it.contains(' ') }

        val keys = listOf(
            "admin", "login", "api", "config", "backup", "db", "sql", "dump",
            "env", "git", "svn", "swagger", "graphql", "actuator", "status",
            "phpinfo", "server-status", "console", "debug", "test", "dev",
            "upload", "backup", "old", "private", "internal", "secret",
            "storage", "logs", "metrics", "health", "version", "robots", "sitemap",
            "wp-admin", "wp-json", "phpmyadmin", "adminer", "jenkins", "jira",
            "manager", "monitor", "dashboard", "panel", "portal", "user"
        )

        val priority = common.filter { p -> keys.any { p.lowercase().contains(it) } }
            .distinct()
            .take(210)

        val fillerSource = common.distinct()
        val filler = if (fillerSource.size <= 110) fillerSource else {
            // deterministic even sample, no randomness so scans are reproducible
            val step = fillerSource.size / 110
            (0 until fillerSource.size step step).map { fillerSource[it] }.take(110)
        }

        val ext = listOf(
            ".php", ".asp", ".aspx", ".jsp", ".json", ".env", ".git", ".sql",
            ".bak", ".zip", ".tar", ".gz", ".log", ".yml", ".yaml", ".xml",
            ".txt", ".old", ".swp", ".ini", ".conf", ".config", ".key", ".pem"
        )
        val quickHits = quick.filter { p -> ext.any { p.lowercase().endsWith(it) } }
            .distinct()
            .take(70)

        return (priority + filler + quickHits)
            .distinct()
            .map { if (it.startsWith("/")) it else "/$it" }
            .take(380)
    }
}
