package com.arina.assistant.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Screens Entrix designed are kept on this phone, so Sir can say "show me yesterday's plan" and get it back. */
object ScreenStore {
    class Entry(val file: String, val title: String, val time: Long)
    private const val MAX = 15

    private fun dir(c: Context) = File(c.filesDir, "entrix_screens").also { it.mkdirs() }
    private fun index(c: Context) = File(dir(c), "index.json")

    @Synchronized fun list(c: Context): List<Entry> = try {
        val a = JSONArray(index(c).takeIf { it.exists() }?.readText() ?: "[]")
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Entry(o.getString("f"), o.getString("t"), o.getLong("ts")) } }.filter { File(dir(c), it.file).exists() }.sortedByDescending { it.time }
    } catch (e: Exception) { emptyList() }

    private fun write(c: Context, l: List<Entry>) {
        val a = JSONArray(); l.forEach { a.put(JSONObject().put("f", it.file).put("t", it.title).put("ts", it.time)) }
        index(c).writeText(a.toString())
    }

    @Synchronized fun save(c: Context, title: String, html: String) {
        runCatching {
            val now = System.currentTimeMillis()
            val f = "s$now.html"
            File(dir(c), f).writeText(html)
            val all = (list(c) + Entry(f, title.take(60), now)).sortedByDescending { it.time }
            all.drop(MAX).forEach { File(dir(c), it.file).delete() }
            write(c, all.take(MAX))
        }
    }

    fun load(c: Context, file: String): String? = runCatching { File(dir(c), file).readText() }.getOrNull()

    @Synchronized fun delete(c: Context, file: String) {
        runCatching { File(dir(c), file).delete(); write(c, list(c).filter { it.file != file }) }
    }

    /** Best match for what Sir said: by words in the title, otherwise the newest. */
    fun find(c: Context, ref: String): Entry? {
        val l = list(c); if (l.isEmpty()) return null
        val r = ref.trim().lowercase()
        if (r.isEmpty()) return l.first()
        return l.firstOrNull { it.title.lowercase() == r } ?: l.firstOrNull { it.title.lowercase().contains(r) || r.contains(it.title.lowercase()) }
            ?: r.split(" ").filter { it.length > 2 }.let { ws -> l.maxByOrNull { e -> ws.count { e.title.lowercase().contains(it) } }?.takeIf { e -> ws.any { e.title.lowercase().contains(it) } } }
    }
}
