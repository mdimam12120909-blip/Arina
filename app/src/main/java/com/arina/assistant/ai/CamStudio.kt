package com.arina.assistant.ai

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf

/**
 * The camera studio's shared state. Entrix (by voice tools) writes it, the studio window and the gesture
 * engine read it. Effects are drawn by the window from simple parametric templates over tracked eyes, hands
 * and face; they are generic looks, never copies of a particular character's design.
 */
object CamStudio {
    class Fx(val id: Int, val target: String, val style: String, val color: Long, val power: Float, val born: Long)

    val back = mutableStateOf(false)
    val flip = mutableStateOf(false)
    val zoom = mutableFloatStateOf(1f)
    val torch = mutableStateOf(false)
    val effects = mutableStateListOf<Fx>()
    val building = mutableStateOf("")
    val doneAt = mutableLongStateOf(0L)
    val photoReq = mutableIntStateOf(0)

    @Volatile var photoResult = ""
    @Volatile var faceCount = 0
    @Volatile var handCount = 0
    @Volatile var handDesc = ""
    @Volatile var maxZoom = 1f
    @Volatile var snapshot: (() -> ByteArray?)? = null
    private var nextId = 1

    val EYE_STYLES = listOf("tomoe", "ring", "slit", "star", "spiral", "glow", "ripple", "heart")
    val HAND_STYLES = listOf("spiral", "plasma", "fire", "ice", "lightning", "galaxy")
    val FACE_STYLES = listOf("aura", "halo", "sparkles")
    val SCREEN_STYLES = listOf("tint", "sparkles", "rain", "snow")

    fun reset() {
        back.value = false; flip.value = false; zoom.floatValue = 1f; torch.value = false
        effects.clear(); building.value = ""
        faceCount = 0; handCount = 0; handDesc = ""
    }

    fun targetOf(raw: String): String? {
        val t = raw.trim().lowercase().replace(' ', '_')
        return when {
            t.startsWith("eye") -> "eyes"
            t.startsWith("face") || t == "head" -> "face"
            t.startsWith("right") -> "hand_right"
            t.startsWith("left") -> "hand_left"
            t.contains("hand") -> "hand"
            t.startsWith("screen") || t.startsWith("background") || t.startsWith("everything") -> "screen"
            else -> null
        }
    }

    fun stylesFor(target: String) = when (target) {
        "eyes" -> EYE_STYLES
        "face" -> FACE_STYLES
        "screen" -> SCREEN_STYLES
        else -> HAND_STYLES
    }

    fun styleOf(target: String, raw: String): String {
        val list = stylesFor(target)
        val s = raw.trim().lowercase()
        return list.firstOrNull { it == s } ?: list.firstOrNull { s.contains(it) } ?: list.first()
    }

    fun colorOf(raw: String, target: String, style: String): Long {
        val s = raw.trim().lowercase()
        val named = mapOf(
            "red" to 0xFFE53935, "blue" to 0xFF2979FF, "cyan" to 0xFF00E5FF, "green" to 0xFF00E676,
            "purple" to 0xFFAA00FF, "violet" to 0xFFAA00FF, "pink" to 0xFFFF4081, "orange" to 0xFFFF9100,
            "yellow" to 0xFFFFEA00, "gold" to 0xFFFFC400, "white" to 0xFFFFFFFF, "rainbow" to 0L,
        )
        named.entries.firstOrNull { s.contains(it.key) }?.let { return it.value }
        return when (style) {
            "tomoe" -> 0xFFE53935
            "fire" -> 0xFFFF6D00
            "ice" -> 0xFF80D8FF
            "lightning" -> 0xFFB388FF
            "plasma" -> 0xFFFF4081
            "spiral" -> if (target == "eyes") 0xFFAA00FF else 0xFF2979FF
            "aura", "halo" -> 0xFF00E5FF
            "heart" -> 0xFFFF4081
            "galaxy" -> 0xFF7C4DFF
            "ripple" -> 0xFF00E5FF
            else -> 0xFF00E5FF
        }
    }

    fun add(target: String, style: String, color: Long, power: Float): Fx {
        // One effect per body part: a new one replaces the old one on the same target.
        if (target != "screen" && target != "face") effects.removeAll { it.target == target }
        else effects.removeAll { it.target == target && it.style == style }
        val fx = Fx(nextId++, target, style, color, power.coerceIn(0.4f, 1.8f), android.os.SystemClock.uptimeMillis())
        effects.add(fx)
        return fx
    }

    fun seen(target: String): Boolean = when (target) {
        "eyes", "face" -> faceCount > 0
        "screen" -> true
        else -> handCount > 0
    }

    fun status(): String {
        val fx = if (effects.isEmpty()) "none" else effects.joinToString(", ") { "${it.style} on ${it.target.replace('_', ' ')}" }
        return "Camera: ${if (back.value) "back" else "front"}, zoom ${"%.1f".format(zoom.floatValue)}x, torch ${if (torch.value) "on" else "off"}. " +
            "Live tracking right now: faces seen ${faceCount}, hands seen ${handCount}${if (handDesc.isNotBlank()) " ($handDesc)" else ""}. Effects on screen: $fx. " +
            "This is the tracker's live count, so it is a true answer to 'can you see my face/hand'. For what the scene looks like, call look_camera."
    }
}
