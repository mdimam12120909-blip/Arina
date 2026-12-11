package com.arina.assistant.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Entrix's team of helper agents: any number, each with a nickname, a description of who it is, and its own voice. Kept on this phone. */
object AgentRoster {
    class Agent(var id: String, var name: String, var desc: String, var prov: String, var voice: String)

    private val VOICES = listOf("Puck", "Kore", "Charon", "Aoede", "Fenrir", "Leda", "Orus", "Zephyr")
    val MAX = 8

    private fun seed(c: Context): List<Agent> {
        val l = EntrixLocal
        val d = listOf(
            "A careful researcher who loves facts and checking things; precise, calm, occasionally dry-humoured.",
            "A quick-thinking planner and writer; organised, direct, and the one who pushes the group to a decision.",
            "A warm, practical helper for daily life and the phone; friendly, down to earth, jokes only when the mood is light.",
        )
        return (1..3).map { n ->
            Agent("a$n", "Agent $n", d[n - 1], l.setting(c, "vp_agent$n", "gemini"), l.setting(c, "vv_agent$n").ifBlank { VOICES[n % VOICES.size] })
        }
    }

    fun load(c: Context): List<Agent> {
        val raw = EntrixLocal.setting(c, "roster")
        if (raw.isBlank()) return seed(c)
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).map { i -> a.getJSONObject(i).let { Agent(it.getString("id"), it.getString("name"), it.optString("desc"), it.optString("prov", "gemini"), it.optString("voice")) } }
                .ifEmpty { seed(c) }
        } catch (e: Exception) { seed(c) }
    }

    fun save(c: Context, list: List<Agent>) {
        val a = JSONArray()
        list.take(MAX).forEach { a.put(JSONObject().put("id", it.id).put("name", it.name.trim()).put("desc", it.desc.trim()).put("prov", it.prov).put("voice", it.voice.trim())) }
        EntrixLocal.setSetting(c, "roster", a.toString())
    }

    fun newAgent(list: List<Agent>, name: String, desc: String, voice: String = ""): Agent {
        var n = list.size + 1
        while (list.any { it.id == "a$n" }) n++
        return Agent("a$n", name.trim().ifBlank { "Agent $n" }, desc.trim(), "gemini", voice.ifBlank { VOICES[(list.size + 1) % VOICES.size] })
    }

    /** Finds an agent by nickname, number (1-based) or id. */
    fun indexOf(list: List<Agent>, ref: String): Int {
        val r = ref.trim().lowercase()
        if (r.isEmpty()) return -1
        list.indexOfFirst { it.name.lowercase() == r || it.id == r }.let { if (it >= 0) return it }
        r.toIntOrNull()?.let { if (it in 1..list.size) return it - 1 }
        return list.indexOfFirst { it.name.lowercase().contains(r) || r.contains(it.name.lowercase()) }
    }

    fun notes(c: Context, id: String): List<String> = EntrixLocal.setting(c, "notes_$id").split("\n---\n").filter { it.isNotBlank() }
    fun addNote(c: Context, id: String, line: String) {
        val all = (notes(c, id) + line.replace("\n", " ").take(300)).takeLast(6)
        EntrixLocal.setSetting(c, "notes_$id", all.joinToString("\n---\n"))
    }
    fun forget(c: Context, id: String) = EntrixLocal.setSetting(c, "notes_$id", "")
}
