package com.arina.assistant.entrix

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.SolidColor
import com.arina.assistant.ai.AgentRoster
import com.arina.assistant.ai.EntrixLocal
import com.arina.assistant.ui.ArinaEngine

private val Ink = Color(0xFF04070D)
private val Cyan = Color(0xFF35E6FF)
private val Amber = Color(0xFFFFB84D)
private val Mono = FontFamily.Monospace

/** Entrix's own Admin screen: a PIN, then the keys and voice. Everything stays on this phone. */
@Composable
fun EntrixAdmin(vm: ArinaEngine, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var unlocked by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().background(Ink).statusBarsPadding().navigationBarsPadding().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("ADMIN", color = Cyan, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 4.sp)
            Chip("CLOSE", Cyan) { onClose() }
        }
        if (!unlocked) {
            val hasPin = remember { EntrixLocal.hasPin(ctx) }
            var pin by remember { mutableStateOf("") }
            var pin2 by remember { mutableStateOf("") }
            Text(if (hasPin) "Enter your PIN." else "First time: choose a PIN (4 to 8 digits). It locks this screen.", color = Color.White, fontSize = 14.sp)
            Field("PIN", pin, true, number = true) { pin = it }
            if (!hasPin) Field("PIN again", pin2, true, number = true) { pin2 = it }
            Chip(if (hasPin) "UNLOCK" else "SET PIN", Amber) {
                if (hasPin) {
                    if (EntrixLocal.checkPin(ctx, pin)) { unlocked = true; msg = "" } else msg = "Wrong PIN."
                } else if (pin.length in 4..8 && pin.all { it.isDigit() } && pin == pin2) {
                    EntrixLocal.setPin(ctx, pin); unlocked = true; msg = ""
                } else msg = "PIN must be 4 to 8 digits, typed the same twice."
            }
            if (msg.isNotBlank()) Text(msg, color = Amber, fontSize = 13.sp)
            return@Column
        }

        val typed = remember { mutableStateMapOf<String, String>() }
        val prov = remember { mutableStateMapOf<String, String>() }
        fun saved(name: String) = EntrixLocal.get(ctx, name).isNotBlank()
        val roster = remember { mutableStateListOf<AgentRoster.Agent>().apply { addAll(AgentRoster.load(ctx)) } }
        fun provOf(spk: String) = prov[spk] ?: EntrixLocal.setting(ctx, "vp_$spk", "gemini")

        Text("Gemini voice: type the voice name (for example Puck, Kore, Charon, Aoede, Fenrir, Leda, Orus, Zephyr). Cartesia or Fish: type the voice ID.", color = Color.White.copy(alpha = .65f), fontSize = 12.sp)
        Text("Entrix (main)", color = Cyan, fontFamily = Mono, fontSize = 13.sp)
        run {
            val spk = "entrix"
            val gk = "gemini_$spk"
            Field("Gemini API key" + if (saved(gk)) "  - saved" else "", typed[gk].orEmpty(), true) { typed[gk] = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("gemini" to "GEMINI", "cartesia" to "CARTESIA", "fish" to "FISH").forEach { (id, l) ->
                    Chip(l, if (provOf(spk) == id) Amber else Cyan.copy(alpha = .5f)) { prov[spk] = id }
                }
            }
            val vk = "vv_$spk"
            Field(if (provOf(spk) == "gemini") "Voice name" else "Voice ID", typed[vk] ?: EntrixLocal.setting(ctx, vk), false) { typed[vk] = it }
        }

        Text("Agent keys (agents take these in turn, so more agents than keys is fine)", color = Cyan, fontFamily = Mono, fontSize = 13.sp)
        listOf("gemini_agent1" to "Key 1 (research jobs)", "gemini_agent2" to "Key 2 (planning and writing)", "gemini_agent3" to "Key 3 (phone and daily life)").forEach { (gk, label) ->
            Field(label + if (saved(gk)) "  - saved" else "", typed[gk].orEmpty(), true) { typed[gk] = it }
        }

        Text("Team", color = Cyan, fontFamily = Mono, fontSize = 13.sp)
        roster.forEach { a ->
            var nm by remember(a.id) { mutableStateOf(a.name) }
            var ds by remember(a.id) { mutableStateOf(a.desc) }
            var pv by remember(a.id) { mutableStateOf(a.prov) }
            var vc by remember(a.id) { mutableStateOf(a.voice) }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, Cyan.copy(alpha = .3f), RoundedCornerShape(16.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Field("Nickname (what Sir calls it)", nm, false) { nm = it; a.name = it }
                Field("Who it is: job, expertise, personality", ds, false) { ds = it; a.desc = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("gemini" to "GEMINI", "cartesia" to "CARTESIA", "fish" to "FISH").forEach { (id, l) ->
                        Chip(l, if (pv == id) Amber else Cyan.copy(alpha = .5f)) { pv = id; a.prov = id }
                    }
                }
                Field(if (pv == "gemini") "Voice name" else "Voice ID", vc, false) { vc = it; a.voice = it }
                if (roster.size > 1) Chip("REMOVE", Amber) { roster.remove(a); AgentRoster.forget(ctx, a.id) }
            }
        }
        if (roster.size < AgentRoster.MAX) Chip("+ ADD AGENT", Cyan) { roster.add(AgentRoster.newAgent(roster, "", "")) }

        Text("Voice service keys (only if you use them)", color = Cyan, fontFamily = Mono, fontSize = 13.sp)
        listOf("key_cartesia" to "Cartesia API key", "key_fish" to "Fish Audio API key").forEach { (k, label) ->
            Field(label + if (saved(k)) "  - saved" else "", typed[k].orEmpty(), true) { typed[k] = it }
        }

        Field("Cartesia model (leave empty for the newest, Sonic 3.6)", typed["vv_cartesia_model"] ?: EntrixLocal.setting(ctx, "vv_cartesia_model"), false) { typed["vv_cartesia_model"] = it }

        Chip("SAVE", Amber) {
            typed.forEach { (name, v) ->
                if (name.startsWith("vv_")) EntrixLocal.setSetting(ctx, name, v)
                else if (v.isNotBlank()) EntrixLocal.put(ctx, name, v)
            }
            prov.forEach { (spk, v) -> EntrixLocal.setSetting(ctx, "vp_$spk", v) }
            typed.keys.filter { it.startsWith("gemini_") || it.startsWith("key_") }.forEach { typed[it] = "" }
            AgentRoster.save(ctx, roster.toList())
            vm.reloadLocalKeys()
            msg = "Saved on this phone. Restart the voice (tap the orb twice) to use the new voice."
        }
        if (msg.isNotBlank()) Text(msg, color = Cyan, fontSize = 13.sp)
        Text("Keys are encrypted and stay on this phone. They go only to the company that owns each key.", color = Color.White.copy(alpha = .55f), fontSize = 12.sp)
    }
}

@Composable
private fun Chip(label: String, color: Color, onClick: () -> Unit) {
    Text(label, color = color, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 12.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, color, RoundedCornerShape(50)).clickable { onClick() }.padding(horizontal = 14.dp, vertical = 8.dp))
}

@Composable
private fun Field(label: String, value: String, secret: Boolean, number: Boolean = false, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Color.White.copy(alpha = .7f), fontSize = 12.sp)
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontFamily = Mono),
            cursorBrush = SolidColor(Cyan),
            visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.NumberPassword else if (secret) KeyboardType.Password else KeyboardType.Text),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x33FFFFFF)).border(1.dp, Cyan.copy(alpha = .35f), RoundedCornerShape(12.dp)).padding(12.dp),
        )
    }
}
