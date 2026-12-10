package com.arina.assistant.ai

/** Builds the group-call screens for Entrix's meetings. Three layouts (call, chat, table) and four colour themes, so each meeting can look different. */
object MeetingPage {
    class Turn(val who: String, val text: String)

    private val palette = listOf("#7dd3fc", "#86efac", "#fcd34d", "#f9a8d4", "#c4b5fd", "#fdba74", "#5eead4", "#fca5a5")

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun theme(t: String): String = when (t) {
        "neon" -> "--bg:#0a0614;--fg:#fbeaff;--ac:#ff3df0;--card:rgba(255,61,240,.12);--bd:rgba(255,61,240,.5);--glow:rgba(0,229,255,.35)"
        "amber" -> "--bg:#140d04;--fg:#fff4e0;--ac:#ffb84d;--card:rgba(255,184,77,.12);--bd:rgba(255,184,77,.5);--glow:rgba(255,120,40,.35)"
        "violet" -> "--bg:#0d0820;--fg:#f0e8ff;--ac:#b388ff;--card:rgba(179,136,255,.14);--bd:rgba(179,136,255,.5);--glow:rgba(110,80,255,.4)"
        else -> "--bg:#06101f;--fg:#e8f4ff;--ac:#6fd0ff;--card:rgba(60,140,255,.14);--bd:rgba(80,170,255,.45);--glow:rgba(40,120,255,.4)"
    }

    /** [agents] are (nickname, short role) pairs; Entrix is always added as the leader. */
    fun build(layout: String, theme: String, topic: String, turns: List<Turn>, speaking: String?, ended: Boolean, agents: List<Pair<String, String>>): String {
        val people = listOf("Entrix") + agents.map { it.first }
        val roleOf = mapOf("Entrix" to "leader", "Sir" to "you") + agents.toMap()
        val tint = mapOf("Entrix" to "#6fd0ff", "Sir" to "#ffffff") + agents.mapIndexed { i, a -> a.first to palette[i % palette.size] }

        val css = """
            *{box-sizing:border-box}body{margin:0;padding:14px;background:radial-gradient(120% 80% at 50% 0%,var(--glow),var(--bg) 60%);color:var(--fg);font-family:sans-serif;min-height:100vh}
            .t{letter-spacing:3px;font-size:11px;color:var(--ac)}h1{font-size:19px;margin:4px 0 14px;line-height:1.3}
            .card{background:var(--card);border:1px solid var(--bd);border-radius:16px;padding:10px 12px}
            .av{width:54px;height:54px;border-radius:50%;display:flex;align-items:center;justify-content:center;font-weight:700;font-size:18px;color:#04070d;margin:0 auto 6px;position:relative}
            .sp .av::after{content:'';position:absolute;inset:-6px;border-radius:50%;border:2px solid currentColor;animation:p 1s ease-out infinite}
            @keyframes p{from{opacity:.9;transform:scale(.9)}to{opacity:0;transform:scale(1.35)}}
            @keyframes i{from{opacity:0;transform:translateY(8px)}to{opacity:1}}
            .new{animation:i .5s ease both}.n{font-size:12px;opacity:.75;text-align:center}.sp{box-shadow:0 0 22px var(--glow)}
            .bars{display:flex;gap:3px;justify-content:center;height:14px;align-items:flex-end;margin-top:4px}.bars i{width:3px;background:var(--ac);animation:b .7s ease-in-out infinite}
            .bars i:nth-child(2){animation-delay:.15s}.bars i:nth-child(3){animation-delay:.3s}@keyframes b{0%,100%{height:3px}50%{height:14px}}
            .line{margin:0 0 10px;font-size:15px;line-height:1.5}.line b{font-size:12px;letter-spacing:1px}
        """.trimIndent()
        val head = "<div class=t>${if (ended) "MEETING ENDED" else "LIVE MEETING"}</div><h1>${esc(topic)}</h1>"
        val last = turns.lastIndex
        fun tile(p: String): String {
            val on = p == speaking
            val c = tint[p] ?: "#fff"
            return "<div class='card${if (on) " sp" else ""}' style='color:$c'><div class=av style='background:$c'>${p.take(1).uppercase()}</div><div class=n style='color:var(--fg)'>$p<br><small>${roleOf[p]}</small></div>${if (on) "<div class=bars><i></i><i></i><i></i></div>" else ""}</div>"
        }
        val body = when (layout) {
            "chat" -> {
                val sb = StringBuilder("<div style='display:flex;flex-direction:column;gap:10px'>")
                turns.forEachIndexed { i, t ->
                    val me = t.who == "Sir"
                    sb.append("<div class='card${if (i == last) " new" else ""}' style='max-width:86%;align-self:${if (me) "flex-end" else "flex-start"};border-color:${tint[t.who]}'><b style='font-size:11px;letter-spacing:1px;color:${tint[t.who]}'>${esc(t.who)}</b><div style='font-size:15px;line-height:1.5;margin-top:3px'>${esc(t.text)}</div></div>")
                }
                sb.append("</div>"); sb.toString()
            }
            "table" -> {
                val sb = StringBuilder("<div style='position:relative;height:420px;margin:6px 0 12px'><div style='position:absolute;inset:60px 34px;border-radius:50%;border:1px solid var(--bd);background:var(--card);display:flex;align-items:center;justify-content:center;padding:26px;text-align:center'>")
                val cur = turns.lastOrNull()
                sb.append(if (cur != null) "<div class=new style='font-size:15px;line-height:1.45'>${esc(cur.text)}</div>" else "<div class=n>Starting…</div>")
                sb.append("</div>")
                people.forEachIndexed { i, p ->
                    val ang = Math.toRadians(-90.0 + i * 360.0 / people.size)
                    val x = 50 + 43 * Math.cos(ang); val y = 50 + 45 * Math.sin(ang)
                    sb.append("<div style='position:absolute;width:84px;left:${"%.1f".format(x)}%;top:${"%.1f".format(y)}%;transform:translate(-50%,-50%)'>${tile(p)}</div>")
                }
                sb.append("</div>"); sb.toString()
            }
            else -> {
                val sb = StringBuilder("<div style='display:grid;grid-template-columns:1fr 1fr;gap:10px;margin-bottom:12px'>")
                people.forEach { sb.append(tile(it)) }
                sb.append("</div>")
                turns.takeLast(4).forEachIndexed { i, t ->
                    sb.append("<p class='line${if (i == turns.takeLast(4).lastIndex) " new" else ""}'><b style='color:${tint[t.who]}'>${esc(t.who).uppercase()}</b><br>${esc(t.text)}</p>")
                }
                sb.toString()
            }
        }
        return "<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'><style>:root{${theme(theme)}}$css</style>$head$body"
    }
}
