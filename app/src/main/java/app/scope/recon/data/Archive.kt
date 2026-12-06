package app.scope.recon.data

import android.content.Context
import org.json.JSONArray

object Archive {

    private const val PREFS = "scope_store"
    private const val KEY = "dossiers"
    private const val MAX = 60

    fun load(ctx: Context): List<Dossier> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optString(i).let { DossierCodec.decode(it) }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(ctx: Context, dossier: Dossier) {
        val current = load(ctx).filterNot { it.host == dossier.host }
        val next = (listOf(dossier) + current).take(MAX)
        val arr = JSONArray()
        next.forEach { arr.put(DossierCodec.encode(it)) }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    fun remove(ctx: Context, host: String) {
        val next = load(ctx).filterNot { it.host == host }
        val arr = JSONArray()
        next.forEach { arr.put(DossierCodec.encode(it)) }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
