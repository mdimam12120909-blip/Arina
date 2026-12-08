package com.arina.assistant.entrix

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arina.assistant.ui.ArinaEngine
import com.arina.assistant.ui.startGoogleSignIn

private val Ink = Color(0xFF04070D)
private val Blue = Color(0xFF4DA3FF)
private val Cyan = Color(0xFF35E6FF)

/** Entrix's own mark: a bright core held by three orbits, one for each helper agent. */
@Composable
fun EntrixMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val rx = size.width * 0.44f
        val ry = size.width * 0.17f
        listOf(0f, 60f, 120f).forEach { deg ->
            rotate(deg, c) {
                drawOval(Blue.copy(alpha = .9f), Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2), style = Stroke(width = size.width * 0.035f))
            }
        }
        drawCircle(Brush.radialGradient(listOf(Color.White, Cyan, Color.Transparent), center = c, radius = size.width * 0.16f), radius = size.width * 0.16f, center = c)
    }
}

@Composable
fun EntrixSignIn(vm: ArinaEngine) {
    val activity = LocalContext.current as Activity
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Ink, Color(0xFF071A33), Ink)))) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            EntrixMark(Modifier.size(150.dp))
            Spacer(Modifier.height(18.dp))
            Text("ENTRIX", color = Cyan, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 30.sp, letterSpacing = 10.sp)
            Spacer(Modifier.height(8.dp))
            Text("Your personal AI assistant.\nIt speaks, sees, remembers and gets things done.", color = Color.White.copy(alpha = .75f), fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(36.dp))
            Text(
                if (vm.signInBusy.value) "SIGNING IN" else "CONTINUE WITH GOOGLE",
                color = Ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 2.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Cyan)
                    .clickable(enabled = !vm.signInBusy.value) { startGoogleSignIn(activity, vm, scope) }.padding(vertical = 16.dp),
            )
            vm.notice.value?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = Color(0xFFFFB84D), fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "CONTINUE WITHOUT SIGNING IN", color = Color.White.copy(alpha = .7f), fontFamily = FontFamily.Monospace, fontSize = 12.sp, letterSpacing = 1.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).border(1.dp, Blue.copy(alpha = .5f), RoundedCornerShape(50))
                    .clickable { vm.skipSignIn() }.padding(vertical = 14.dp),
            )
            Spacer(Modifier.height(26.dp))
            Text("A Pravat creation", color = Color.White.copy(alpha = .4f), fontSize = 12.sp)
        }
    }
}
