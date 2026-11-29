package id.panduku

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Riwayat hasil AI PanduKu, disimpan lokal (maks 30 entri terbaru). */
object History {

    data class Entry(val ts: Long, val tab: String, val title: String, val body: String)

    private const val MAX = 30

    private fun sp(ctx: Context) = ctx.getSharedPreferences("panduku_history", Context.MODE_PRIVATE)

    fun add(ctx: Context, tab: String, body: String) {
        if (body.isBlank()) return
        val title = body.lineSequence().firstOrNull { it.isNotBlank() }?.take(60) ?: tab
        val list = list(ctx).toMutableList()
        list.add(0, Entry(System.currentTimeMillis(), tab, title, body))
        save(ctx, list.take(MAX))
    }

    fun list(ctx: Context): List<Entry> {
        val raw = sp(ctx).getString("entries", "[]") ?: "[]"
        val out = mutableListOf<Entry>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Entry(o.optLong("ts"), o.optString("tab"), o.optString("title"), o.optString("body")))
            }
        } catch (_: Exception) {}
        return out
    }

    private fun save(ctx: Context, entries: List<Entry>) {
        val arr = JSONArray()
        entries.forEach {
            arr.put(
                JSONObject().put("ts", it.ts).put("tab", it.tab).put("title", it.title).put("body", it.body)
            )
        }
        sp(ctx).edit().putString("entries", arr.toString()).apply()
    }

    fun clear(ctx: Context) = sp(ctx).edit().remove("entries").apply()

    fun formatTime(ts: Long): String =
        SimpleDateFormat("dd/MM HH:mm", Locale("id", "ID")).format(Date(ts))

    fun exportText(ctx: Context): String {
        val entries = list(ctx)
        if (entries.isEmpty()) return "Riwayat PanduKu kosong."
        return entries.joinToString("\n\n-----\n\n") {
            "[${formatTime(it.ts)}] ${it.tab}\n${it.body}"
        }
    }
}
