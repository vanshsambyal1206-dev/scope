package app.scope.recon.data

import android.content.Context
import org.json.JSONObject

// ------------------------------------------------------------------ models
data class VaultLine(val tone: String, val text: String)

data class VaultSection(val title: String, val lines: List<VaultLine>)

data class VaultProject(
    val id: String,
    val name: String,
    val host: String,
    val status: String,
    val tag: String,
    val date: String,
    val headline: String,
    val sections: List<VaultSection>
) {
    val lineCount: Int get() = sections.sumOf { it.lines.size }
}

// ------------------------------------------------------------------ loader
/**
 * Loads the baked, phone-resident copy of the RE vault from assets/vault.json.
 * The phone cannot read the PC filesystem, so the durable knowledge lives in the APK.
 */
object OpsVault {

    @Volatile
    private var cached: List<VaultProject>? = null

    fun load(context: Context): List<VaultProject> {
        cached?.let { return it }
        val parsed = parse(readAsset(context))
        cached = parsed
        return parsed
    }

    fun find(context: Context, id: String): VaultProject? =
        load(context).firstOrNull { it.id == id }

    private fun readAsset(context: Context): String =
        context.assets.open("vault.json").bufferedReader(Charsets.UTF_8).use { it.readText() }

    private fun parse(raw: String): List<VaultProject> {
        val root = JSONObject(raw)
        val arr = root.optJSONArray("projects") ?: return emptyList()
        val out = ArrayList<VaultProject>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val sectionsArr = o.optJSONArray("sections")
            val sections = ArrayList<VaultSection>()
            if (sectionsArr != null) {
                for (s in 0 until sectionsArr.length()) {
                    val so = sectionsArr.optJSONObject(s) ?: continue
                    val linesArr = so.optJSONArray("lines")
                    val lines = ArrayList<VaultLine>()
                    if (linesArr != null) {
                        for (l in 0 until linesArr.length()) {
                            val pair = linesArr.optJSONArray(l) ?: continue
                            val tone = pair.optString(0, "dim")
                            val text = pair.optString(1, "")
                            if (text.isNotEmpty()) lines.add(VaultLine(tone, text))
                        }
                    }
                    sections.add(VaultSection(so.optString("title", ""), lines))
                }
            }
            out.add(
                VaultProject(
                    id = o.optString("id"),
                    name = o.optString("name", "UNKNOWN"),
                    host = o.optString("host", ""),
                    status = o.optString("status", "ARCHIVED"),
                    tag = o.optString("tag", ""),
                    date = o.optString("date", ""),
                    headline = o.optString("headline", ""),
                    sections = sections
                )
            )
        }
        return out
    }
}
