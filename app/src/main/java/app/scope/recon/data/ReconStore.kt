package app.scope.recon.data

import android.content.Context
import java.io.File

/** One deep-recon JSON file per host, beside the archive. */
object ReconStore {

    private fun file(ctx: Context, host: String): File {
        val safe = host.lowercase().replace(Regex("[^a-z0-9._-]"), "_").take(80)
        return File(ctx.filesDir, "recon_$safe.json")
    }

    fun save(ctx: Context, result: ReconResult) {
        runCatching { file(ctx, result.host).writeText(ReconCodec.encode(result)) }
    }

    fun load(ctx: Context, host: String): ReconResult? {
        val f = file(ctx, host)
        if (!f.exists()) return null
        return runCatching { ReconCodec.decode(f.readText()) }.getOrNull()
    }

    fun clear(ctx: Context) {
        runCatching {
            ctx.filesDir.listFiles { f -> f.name.startsWith("recon_") }
                ?.forEach { it.delete() }
        }
    }
}
