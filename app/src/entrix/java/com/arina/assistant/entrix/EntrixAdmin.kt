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
        var provider by remember { mutableStateOf(EntrixLocal.setting(ctx, "voice_provider", "gemini")) }
        fun saved(name: String) = EntrixLocal.get(ctx, name).isNotBlank()

        Text("Gemini keys", color = Cyan, fontFamily = Mono, fontSize = 13.sp)
        listOf("Entrix (main brain and voice)" to "gemini_entrix", "Agent 1 (research)" to "gemini_agent1", "Agent 2 (workflows)" to "gemini_agent2", "Agent 3 (phone and background)" to "gemini_agent3").forEach { (label, name) ->
            Field(label + if (saved(name)) "  - saved" else "", typed[name].orEmpty(), true) { typed[name] = it }
        }

        Text("Voice", color = Cyan, fontFamily = Mono, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("gemini" to "GEMINI", "eleven" to "ELEVEN", "cartesia" to "CARTESIA", "fish" to "FISH").forEach { (id, label) ->
                Chip(label, if (provider == id) Amber else Cyan.copy(alpha = .5f)) { provider = id }
            }
        }
        if (provider == "gemini") {
            Text("Entrix speaks with the Gemini voice.", color = Color.White.copy(alpha = .7f), fontSize = 13.sp)
        } else {
            val k = "key_$provider"
            Field("$provider API key" + if (saved(k)) "  - saved" else "", typed[k].orEmpty(), true) { typed[k] = it }
            val vid = "voice_id_$provider"
            Field("Voice ID", typed[vid] ?: EntrixLocal.setting(ctx, vid), false) { typed[vid] = it }
            Text("Helper agents speak with the same key; give each its own voice ID.", color = Color.White.copy(alpha = .6f), fontSize = 12.sp)
            (1..3).forEach { n ->
                val an = "agent${n}_voice_$provider"
                Field("Agent $n voice ID", typed[an] ?: EntrixLocal.setting(ctx, an), false) { typed[an] = it }
            }
            val vm2 = "voice_model_$provider"
            Field("Model (leave empty for the default)", typed[vm2] ?: EntrixLocal.setting(ctx, vm2), false) { typed[vm2] = it }
        }

        Chip("SAVE", Amber) {
            typed.forEach { (name, v) ->
                when {
                    name.startsWith("voice_id_") || name.startsWith("voice_model_") || name.startsWith("agent") -> EntrixLocal.setSetting(ctx, name, v)
                    v.isNotBlank() -> EntrixLocal.put(ctx, name, v)
                }
            }
            EntrixLocal.setSetting(ctx, "voice_provider", provider)
            typed.keys.filter { it.startsWith("gemini_") || it.startsWith("key_") }.forEach { typed[it] = "" }
            vm.reloadLocalKeys()
            msg = "Saved on this phone."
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
