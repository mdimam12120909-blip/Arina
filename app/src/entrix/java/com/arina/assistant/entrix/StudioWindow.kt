package com.arina.assistant.entrix

import android.content.ContentValues
import android.graphics.Bitmap
import android.os.SystemClock
import android.provider.MediaStore
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arina.assistant.entrix.Fx3d.shade
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.arina.assistant.ai.CamStudio
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private val SCyan = Color(0xFF35E6FF)
private val SAmber = Color(0xFFFFB84D)
private val SGreen = Color(0xFF3DFFA0)
private val SGlass = Color(0xE60B1420)
private val SMono = FontFamily.Monospace

// ---- Gesture signs: names, defaults and the remappable actions ----

val GESTURE_ACTIONS = listOf(
    "voice" to "VOICE screen", "memory" to "MEMORY screen", "device" to "DEVICE screen", "vision" to "VISION screen",
    "screens" to "SAVED SCREENS", "camera" to "CAMERA STUDIO", "mic" to "TURN MIC ON/OFF", "none" to "NOTHING",
)
val GESTURE_DEFAULTS = mapOf("Thumb_Up" to "voice", "Victory" to "memory", "ILoveYou" to "device", "Thumb_Down" to "vision")
val SIGN_NAMES = mapOf(
    "Thumb_Up" to "THUMB UP", "Thumb_Down" to "THUMB DOWN", "Victory" to "VICTORY (two fingers)", "ILoveYou" to "I LOVE YOU (thumb, index, little)",
    "Open_Palm" to "OPEN PALM", "Closed_Fist" to "CLOSED FIST",
)

fun gestureAction(prefs: android.content.SharedPreferences, sign: String): String =
    prefs.getString("gmap_$sign", null) ?: GESTURE_DEFAULTS[sign] ?: "none"

fun actionLabel(id: String) = GESTURE_ACTIONS.firstOrNull { it.first == id }?.second ?: "NOTHING"

/** What a sign means right now: inside the camera studio the signs work as camera shortcuts. */
fun signMeaning(prefs: android.content.SharedPreferences, sign: String, studio: Boolean): String? = when {
    sign == "Open_Palm" -> "STOP SPEAKING"
    sign == "Closed_Fist" -> "CLOSE EVERYTHING"
    studio && sign == "Victory" -> "TAKE PHOTO"
    studio && sign == "Thumb_Up" -> "SWITCH CAMERA"
    studio && sign == "Thumb_Down" -> "CLEAR EFFECTS"
    sign in GESTURE_DEFAULTS -> actionLabel(gestureAction(prefs, sign))
    else -> null
}

/** The list of hand signs. Tap the action beside a sign to change what it does. */
@Composable
fun GestureLegend(prefs: android.content.SharedPreferences, onClose: () -> Unit) {
    var tick by remember { mutableFloatStateOf(0f) }
    if (tick < 0f) return
    Box(Modifier.fillMaxSize().background(Color(0xCC04070D)).clickable(enabled = false) {}) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(14.dp)
                .clip(RoundedCornerShape(20.dp)).background(SGlass).border(1.dp, SCyan.copy(alpha = .5f), RoundedCornerShape(20.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("HAND SIGNS", color = SCyan, fontFamily = SMono, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 3.sp)
                Text("CLOSE", color = SCyan, fontFamily = SMono, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, SCyan.copy(alpha = .6f), RoundedCornerShape(50)).clickable { onClose() }.padding(horizontal = 14.dp, vertical = 7.dp))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Hold a sign for a moment. A bar fills at the top while you hold it. Tap the action on the right to change it.", color = Color.White.copy(alpha = .7f), fontSize = 12.sp)
                GESTURE_DEFAULTS.keys.forEach { sign ->
                    val cur = gestureAction(prefs, sign)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x331B3A4D)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(SIGN_NAMES[sign] ?: sign, color = Color.White, fontFamily = SMono, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text("in camera studio: " + (signMeaning(prefs, sign, true) ?: ""), color = Color.White.copy(alpha = .5f), fontSize = 10.sp)
                        }
                        Text(actionLabel(cur), color = SAmber, fontFamily = SMono, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                            modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, SAmber.copy(alpha = .7f), RoundedCornerShape(50))
                                .clickable {
                                    val i = GESTURE_ACTIONS.indexOfFirst { it.first == cur }
                                    prefs.edit().putString("gmap_$sign", GESTURE_ACTIONS[(i + 1) % GESTURE_ACTIONS.size].first).apply()
                                    tick += 1f
                                }.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                }
                Text("ALWAYS THE SAME", color = SCyan, fontFamily = SMono, fontSize = 11.sp, letterSpacing = 2.sp, modifier = Modifier.padding(top = 6.dp))
                listOf(
                    "OPEN PALM (hold)" to "Stops Entrix talking",
                    "CLOSED FIST" to "Closes every window and panel",
                    "POINT with index finger" to "Moves a cursor. Keep it on a tile for a moment to open it",
                    "PUSH hand toward camera" to "Opens the panel",
                    "PULL hand back" to "Closes the panel or screen",
                    "TURN open hand" to "Turns the orb",
                    "THUMB UP or DOWN" to "Yes or no when Entrix asks for approval",
                ).forEach { (a, b) ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x221B3A4D)).padding(12.dp)) {
                        Text(a, color = Color.White, fontFamily = SMono, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(b, color = Color.White.copy(alpha = .7f), fontSize = 12.sp)
                    }
                }
                Text("RESET SIGNS TO DEFAULT", color = SAmber, fontFamily = SMono, fontSize = 11.sp,
                    modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(50)).border(1.dp, SAmber.copy(alpha = .7f), RoundedCornerShape(50))
                        .clickable { prefs.edit().apply { GESTURE_DEFAULTS.keys.forEach { remove("gmap_$it") } }.apply(); tick += 1f }.padding(horizontal = 14.dp, vertical = 8.dp))
                Text("You can also just ask: \"Entrix, what does this sign do?\"", color = Color.White.copy(alpha = .55f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** A small live hint while a sign is being held: its name, what it will do, and a bar that fills. */
@Composable
fun SignHint(sign: String, prog: Float, prefs: android.content.SharedPreferences, studio: Boolean, modifier: Modifier) {
    val m = signMeaning(prefs, sign, studio) ?: return
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(SGlass).border(1.dp, SCyan.copy(alpha = .6f), RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text((SIGN_NAMES[sign] ?: sign).substringBefore(" ("), color = SCyan, fontFamily = SMono, fontSize = 10.sp, letterSpacing = 2.sp)
        Text(m, color = Color.White, fontFamily = SMono, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(3.dp).background(Color(0x331B3A4D))) {
            Box(Modifier.fillMaxWidth(prog.coerceIn(0f, 1f)).height(3.dp).background(if (prog >= 1f) SGreen else SCyan))
        }
    }
}

// ---- The camera studio ----

@Composable
fun StudioWindow(engine: GestureEngine, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var clock by remember { mutableFloatStateOf(0f) }
    var preview by remember { mutableStateOf<androidx.camera.view.PreviewView?>(null) }
    var flash by remember { mutableFloatStateOf(0f) }
    val smooth = remember { HashMap<String, Offset>() }

    LaunchedEffect(Unit) {
        val t0 = SystemClock.uptimeMillis()
        while (true) {
            androidx.compose.runtime.withFrameNanos { clock = (SystemClock.uptimeMillis() - t0) / 1000f }
        }
    }
    DisposableEffect(Unit) { onDispose { CamStudio.reset() } }

    // A photo is requested by voice or by the Victory sign: the picture plus the effects on it, saved to the gallery.
    LaunchedEffect(CamStudio.photoReq.intValue) {
        if (CamStudio.photoReq.intValue == 0) return@LaunchedEffect
        flash = 1f
        CamStudio.photoResult = try {
            savePhoto(ctx, preview, engine, smooth)
        } catch (e: Throwable) {
            "ERROR: the photo could not be saved (${(e.message ?: e.javaClass.simpleName).take(80)})."
        }
        kotlinx.coroutines.delay(180)
        flash = 0f
    }

    Box(Modifier.fillMaxSize().background(Color.Black).clickable(enabled = false) {}) {
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = if (CamStudio.flip.value) -1f else 1f }) {
            AndroidView(
                factory = { c ->
                    androidx.camera.view.PreviewView(c).apply {
                        implementationMode = androidx.camera.view.PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = androidx.camera.view.PreviewView.ScaleType.FILL_CENTER
                        engine.surface = surfaceProvider
                        preview = this
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            Canvas(Modifier.fillMaxSize()) {
                clock // redraw every frame
                drawStudio(engine, SystemClock.uptimeMillis(), clock, smooth)
            }
        }

        // Building and done hints.
        val building = CamStudio.building.value
        val sinceDone = SystemClock.uptimeMillis() - CamStudio.doneAt.longValue
        if (building.isNotBlank()) {
            Canvas(Modifier.fillMaxSize()) {
                val y = size.height * (0.12f + 0.76f * ((clock * 0.7f) % 1f))
                drawLine(Brush.horizontalGradient(listOf(Color.Transparent, SCyan, Color.Transparent)), Offset(0f, y), Offset(size.width, y), strokeWidth = 4f)
            }
            Hint("BUILDING  ·  " + building.uppercase(), SAmber, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 40.dp))
        } else if (CamStudio.doneAt.longValue > 0 && sinceDone in 0..2600) {
            clock // keeps this check fresh while it fades
            Hint("READY", SGreen, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 40.dp))
        }

        // Small status line and close.
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                (if (CamStudio.back.value) "BACK" else "FRONT") + (if (CamStudio.zoom.floatValue > 1.05f) "  ${"%.1f".format(CamStudio.zoom.floatValue)}x" else "") +
                    (if (CamStudio.torch.value) "  TORCH" else "") + (if (engine.error.value.isNotBlank()) "  " + engine.error.value else if (!engine.running.value) "  starting" else ""),
                color = Color.White.copy(alpha = .75f), fontFamily = SMono, fontSize = 10.sp, letterSpacing = 2.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x66000000)).padding(horizontal = 10.dp, vertical = 5.dp),
            )
            Text("CLOSE", color = SCyan, fontFamily = SMono, fontSize = 11.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x66000000)).border(1.dp, SCyan.copy(alpha = .6f), RoundedCornerShape(50)).clickable { onClose() }.padding(horizontal = 14.dp, vertical = 7.dp))
        }
        if (flash > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = .55f)))
    }
}

@Composable
private fun Hint(text: String, color: Color, modifier: Modifier) {
    Text(text, color = color, fontFamily = SMono, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 3.sp,
        modifier = modifier.clip(RoundedCornerShape(50)).background(Color(0xAA04070D)).border(1.dp, color.copy(alpha = .8f), RoundedCornerShape(50)).padding(horizontal = 18.dp, vertical = 10.dp))
}

private fun savePhoto(ctx: android.content.Context, pv: androidx.camera.view.PreviewView?, engine: GestureEngine, smooth: HashMap<String, Offset>): String {
    val base = pv?.bitmap ?: return "ERROR: the camera picture is not ready yet."
    val out = base.copy(Bitmap.Config.ARGB_8888, true)
    val w = out.width.toFloat()
    val h = out.height.toFloat()
    val ib = androidx.compose.ui.graphics.ImageBitmap(out.width, out.height)
    val cv = androidx.compose.ui.graphics.Canvas(ib)
    Fx3d.hq = false
    try {
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, cv, Size(w, h)) {
            drawStudio(engine, SystemClock.uptimeMillis(), SystemClock.uptimeMillis() / 1000f, HashMap(smooth))
        }
    } finally { Fx3d.hq = true }
    android.graphics.Canvas(out).drawBitmap(ib.asAndroidBitmap(), 0f, 0f, null)
    val final = if (CamStudio.flip.value) {
        val m = android.graphics.Matrix().apply { preScale(-1f, 1f) }
        Bitmap.createBitmap(out, 0, 0, out.width, out.height, m, true)
    } else out
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "Entrix_" + System.currentTimeMillis() + ".jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Entrix")
    }
    val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return "ERROR: the gallery refused the photo."
    ctx.contentResolver.openOutputStream(uri)?.use { final.compress(Bitmap.CompressFormat.JPEG, 92, it) } ?: return "ERROR: the photo could not be written."
    return "OK: photo taken with the effects on it and saved in the gallery, folder Pictures/Entrix."
}

// ---- Drawing the effects ----

private fun ease(x: Float) = 1f - (1f - x.coerceIn(0f, 1f)).let { it * it * it }

private fun fxColor(fx: CamStudio.Fx, t: Float, shift: Float = 0f): Color =
    if (fx.color == 0L) Color.hsv(((t * 90f + shift * 60f) % 360f + 360f) % 360f, .85f, 1f) else Color(fx.color)

/** Maps a 0..1 point of the analysed picture onto the view, the same way the preview fills the screen. */
private fun DrawScope.at(e: GestureEngine, nx: Float, ny: Float): Offset {
    val iw = e.imgW.toFloat()
    val ih = e.imgH.toFloat()
    val s = max(size.width / iw, size.height / ih)
    return Offset(nx * iw * s - (iw * s - size.width) / 2f, ny * ih * s - (ih * s - size.height) / 2f)
}

private fun DrawScope.viewScale(e: GestureEngine) = max(size.width / e.imgW, size.height / e.imgH)

private fun sm(map: HashMap<String, Offset>, key: String, to: Offset): Offset {
    val p = map[key]
    val n = if (p == null || (p - to).getDistance() > 260f) to else Offset(p.x + (to.x - p.x) * .45f, p.y + (to.y - p.y) * .45f)
    map[key] = n
    return n
}

private fun DrawScope.drawStudio(e: GestureEngine, now: Long, t: Float, smooth: HashMap<String, Offset>) {
    val faces = e.faces.value
    val hands = e.all.value
    for (fx in CamStudio.effects.toList()) {
        val grow = ease((now - fx.born) / 900f)
        when (fx.target) {
            "eyes" -> faces.forEachIndexed { fi, f ->
                val kp = f.kp
                val fw = (f.r - f.l) * e.imgW * viewScale(e)
                val r = fw * 0.075f * fx.power * grow
                val pts = if (kp.size >= 2) listOf(kp[0], kp[1]) else listOf(Pair(f.l + (f.r - f.l) * .3f, f.t + (f.b - f.t) * .38f), Pair(f.l + (f.r - f.l) * .7f, f.t + (f.b - f.t) * .38f))
                pts.sortedBy { it.first }.forEachIndexed { i, p ->
                    val c = sm(smooth, "eye$fi$i", at(e, p.first, p.second))
                    drawEye(c, r, fx, t + i * .3f, "eye${fx.id}_${fi}_$i")
                }
            }
            "face" -> faces.forEachIndexed { fi, f ->
                val tl = at(e, f.l, f.t)
                val br = at(e, f.r, f.b)
                val c = sm(smooth, "face$fi", Offset((tl.x + br.x) / 2f, (tl.y + br.y) / 2f))
                drawFace(c, abs2(br.x - tl.x), abs2(br.y - tl.y), fx, t, grow)
            }
            "screen" -> drawScreenFx(fx, t, grow)
            else -> {
                val wantRight = fx.target == "hand_right"
                val pick = when (fx.target) {
                    "hand" -> hands.firstOrNull()
                    // The model assumes a mirrored picture, so on the raw camera frame the labels are swapped.
                    else -> hands.firstOrNull { it.label == (if (wantRight) "Left" else "Right") } ?: if (hands.size == 1) hands[0] else null
                }
                if (pick != null) {
                    val p = pick.pts
                    val cx = (p[0].first + p[5].first + p[9].first + p[13].first + p[17].first) / 5f
                    val cy = (p[0].second + p[5].second + p[9].second + p[13].second + p[17].second) / 5f
                    val up = Pair(p[9].first - p[0].first, p[9].second - p[0].second)
                    val c = sm(smooth, "hand${fx.id}", at(e, cx + up.first * .3f, cy + up.second * .3f))
                    val handPx = hypot(up.first * e.imgW, up.second * e.imgH) * viewScale(e)
                    drawOrb(c, handPx * 0.85f * fx.power * grow, fx, t, grow)
                }
            }
        }
    }
}

private fun abs2(v: Float) = if (v < 0) -v else v

private fun DrawScope.glow(c: Offset, r: Float, col: Color, a: Float) {
    drawCircle(Brush.radialGradient(listOf(col.copy(alpha = a), col.copy(alpha = a * .35f), Color.Transparent), center = c, radius = r), r, c)
}

private fun DrawScope.drawEye(c: Offset, r: Float, fx: CamStudio.Fx, t: Float, key: String) {
    if (r < 2f) return
    val col = fxColor(fx, t)
    glow(c, r * 2.1f, col, .55f)
    when (fx.style) {
        "tomoe" -> {
            if (!shade(key, c, r, 3f, col, t, 1f, false)) drawCircle(col, r, c)
            drawCircle(Color.Black.copy(alpha = .85f), r, c, style = Stroke(r * .1f))
            drawCircle(Color.Black.copy(alpha = .75f), r * .62f, c, style = Stroke(r * .06f))
            drawCircle(Color.Black, r * .2f, c)
            for (k in 0 until 3) {
                val a = t * 1.6f + k * (2f * PI.toFloat() / 3f)
                val rad = Offset(cos(a), sin(a))
                val tan = Offset(-sin(a), cos(a))
                val pos = c + rad * (r * .62f)
                drawCircle(Color.Black, r * .17f, pos)
                val path = Path().apply {
                    moveTo(pos.x, pos.y)
                    quadraticBezierTo(pos.x + tan.x * r * .22f + rad.x * r * .14f, pos.y + tan.y * r * .22f + rad.y * r * .14f, pos.x + tan.x * r * .42f, pos.y + tan.y * r * .42f)
                }
                drawPath(path, Color.Black, style = Stroke(r * .11f, cap = StrokeCap.Round))
            }
        }
        "ring" -> {
            for (k in 0 until 3) drawCircle(col, r * (1f - k * .28f), c, style = Stroke(r * .09f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(r * .4f, r * .25f), t * 40f * (k + 1) * if (k % 2 == 0) 1f else -1f)))
            drawCircle(Color.White, r * .16f, c)
        }
        "slit" -> {
            if (!shade(key, c, r, 3f, col, t, 1f, false)) drawCircle(col, r, c)
            drawCircle(Color.Black.copy(alpha = .5f), r, c, style = Stroke(r * .08f))
            drawOval(Color.Black, Offset(c.x - r * .16f, c.y - r * .9f), Size(r * .32f, r * 1.8f))
            drawCircle(Color.White.copy(alpha = .8f), r * .1f, Offset(c.x - r * .35f, c.y - r * .35f))
        }
        "star" -> {
            drawCircle(col.copy(alpha = .9f), r, c)
            val path = Path()
            for (k in 0 until 10) {
                val rr = if (k % 2 == 0) r * .85f else r * .35f
                val a = -PI.toFloat() / 2f + k * PI.toFloat() / 5f + t * .8f
                val x = c.x + cos(a) * rr
                val y = c.y + sin(a) * rr
                if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, Color.White.copy(alpha = .95f))
        }
        "spiral" -> {
            drawCircle(col.copy(alpha = .35f), r, c)
            val path = Path()
            val n = 70
            for (k in 0..n) {
                val f = k / n.toFloat()
                val a = f * 3.2f * 2f * PI.toFloat() + t * 3f
                val rr = r * f
                val x = c.x + cos(a) * rr
                val y = c.y + sin(a) * rr
                if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, col, style = Stroke(r * .12f, cap = StrokeCap.Round))
            drawCircle(Color.Black, r * .14f, c)
        }
        "ripple" -> {
            drawCircle(col.copy(alpha = .35f), r * .5f, c)
            for (k in 0 until 3) {
                val f = (t * .9f + k / 3f) % 1f
                drawCircle(col.copy(alpha = (1f - f) * .9f), r * (.3f + f * .9f), c, style = Stroke(r * .08f))
            }
            drawCircle(Color.Black, r * .15f, c)
        }
        "heart" -> {
            val beat = 1f + .12f * sin(t * 6f)
            val u = r * .55f * beat
            val path = Path().apply {
                moveTo(c.x, c.y + u * 1.1f)
                cubicTo(c.x - u * 2.2f, c.y - u * .2f, c.x - u * 1.1f, c.y - u * 1.6f, c.x, c.y - u * .6f)
                cubicTo(c.x + u * 1.1f, c.y - u * 1.6f, c.x + u * 2.2f, c.y - u * .2f, c.x, c.y + u * 1.1f)
                close()
            }
            drawPath(path, col)
            drawPath(path, Color.White.copy(alpha = .6f), style = Stroke(r * .06f))
        }
        else -> {
            val pulse = .85f + .15f * sin(t * 4f)
            if (!shade(key, c, r * pulse, 3f, col, t, 1f, false)) drawCircle(col, r * pulse, c)
            drawCircle(Color.White.copy(alpha = .9f), r * .3f, c)
        }
    }
}

private fun DrawScope.drawFace(c: Offset, w: Float, h: Float, fx: CamStudio.Fx, t: Float, grow: Float) {
    val col = fxColor(fx, t)
    when (fx.style) {
        "halo" -> {
            val cx = c.x
            val cy = c.y - h * .78f
            val rx = w * .55f * fx.power * grow
            val ry = rx * .28f
            for (k in 0 until 3) drawOval(col.copy(alpha = .8f - k * .22f), Offset(cx - rx - k * 3f, cy - ry - k * 3f), Size((rx + k * 3f) * 2f, (ry + k * 3f) * 2f), style = Stroke(5f - k, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(26f, 14f), t * 60f)))
            glow(Offset(cx, cy), rx * 1.2f, col, .3f)
        }
        "sparkles" -> {
            for (k in 0 until 26) {
                val a = t * (.6f + (k % 5) * .15f) + k * 2.4f
                val d = (w * .55f + (k % 7) * w * .06f) * grow
                val p = Offset(c.x + cos(a) * d, c.y + sin(a * 1.1f) * d * 1.15f)
                val s = (3f + (k % 4) * 2f) * fx.power * (0.5f + 0.5f * sin(t * 5f + k))
                drawLine(col, Offset(p.x - s * 1.6f, p.y), Offset(p.x + s * 1.6f, p.y), strokeWidth = 2.5f)
                drawLine(col, Offset(p.x, p.y - s * 1.6f), Offset(p.x, p.y + s * 1.6f), strokeWidth = 2.5f)
                drawCircle(Color.White, s * .5f, p)
            }
        }
        else -> {
            val pulse = .92f + .08f * sin(t * 3f)
            if (shade("aura${fx.id}", c, max(w, h) * .62f * pulse * fx.power, 4f, col, t, grow, true)) return
            for (k in 0 until 4) glow(c, max(w, h) * (.8f + k * .18f) * pulse * fx.power * grow, col, .22f)
            drawOval(col.copy(alpha = .7f), Offset(c.x - w * .62f * grow, c.y - h * .68f * grow), Size(w * 1.24f * grow, h * 1.36f * grow), style = Stroke(4f))
        }
    }
}

private fun DrawScope.drawScreenFx(fx: CamStudio.Fx, t: Float, grow: Float) {
    val col = fxColor(fx, t)
    when (fx.style) {
        "sparkles" -> for (k in 0 until 40) {
            val x = ((k * 73) % 100) / 100f * size.width
            val y = ((k * 37 + (t * 20f).toInt() * 0) % 100) / 100f * size.height
            val a = (0.5f + 0.5f * sin(t * 3f + k * 1.7f)) * grow
            val s = (4f + (k % 5) * 3f) * fx.power
            drawLine(col.copy(alpha = a), Offset(x - s, y), Offset(x + s, y), strokeWidth = 2.5f)
            drawLine(col.copy(alpha = a), Offset(x, y - s), Offset(x, y + s), strokeWidth = 2.5f)
        }
        "rain" -> for (k in 0 until 60) {
            val x = ((k * 53) % 100) / 100f * size.width
            val y = (((k * 29) % 100) / 100f + t * (.5f + (k % 4) * .15f)) % 1f * size.height
            drawLine(col.copy(alpha = .6f * grow), Offset(x, y), Offset(x - 6f, y + 34f * fx.power), strokeWidth = 3f)
        }
        "snow" -> for (k in 0 until 50) {
            val x = (((k * 61) % 100) / 100f + .04f * sin(t + k)) * size.width
            val y = (((k * 31) % 100) / 100f + t * (.08f + (k % 4) * .03f)) % 1f * size.height
            drawCircle(Color.White.copy(alpha = .85f * grow), (2.5f + (k % 4)) * fx.power, Offset(x, y))
        }
        else -> {
            drawRect(col.copy(alpha = .16f * fx.power * grow))
            drawRect(Brush.radialGradient(listOf(Color.Transparent, col.copy(alpha = .35f * grow)), center = Offset(size.width / 2, size.height / 2), radius = max(size.width, size.height) * .8f))
        }
    }
}

private fun DrawScope.drawOrb(c: Offset, r: Float, fx: CamStudio.Fx, t: Float, grow: Float) {
    if (r < 4f) return
    val col = fxColor(fx, t)
    val tau = 2f * PI.toFloat()
    val style = when (fx.style) { "spiral" -> 0f; "plasma", "lightning" -> 1f; "fire" -> 2f; else -> -1f }
    if (style >= 0f && shade("orb${fx.id}", c, r * 1.1f, style, col, t, grow, true)) return
    glow(c, r * 1.9f, col, .5f)
    when (fx.style) {
        "plasma" -> {
            for (k in 0 until 5) {
                val a = t * (1.2f + k * .4f) + k
                val rr = r * (.55f + .12f * sin(t * 3f + k))
                glow(Offset(c.x + cos(a) * r * .22f, c.y + sin(a * 1.3f) * r * .22f), rr, fxColor(fx, t, k.toFloat()), .55f)
            }
            drawCircle(Color.White.copy(alpha = .9f), r * .22f, c)
        }
        "fire" -> {
            glow(c, r * 1.1f, Color(0xFFFFD54F), .6f)
            for (k in 0 until 18) {
                val life = ((t * 1.4f + k * .13f) % 1f)
                val a = k * 2.399f
                val p = Offset(c.x + cos(a) * r * .45f * (1f - life), c.y - life * r * 1.3f + sin(a) * r * .1f)
                drawCircle(Color.hsv(10f + 40f * (1f - life), 1f, 1f).copy(alpha = (1f - life) * .9f), r * .3f * (1f - life * .7f), p)
            }
        }
        "ice" -> {
            for (k in 0 until 6) {
                val a = t * .8f + k * tau / 6f
                val tip = Offset(c.x + cos(a) * r * 1.05f, c.y + sin(a) * r * 1.05f)
                drawLine(col, c, tip, strokeWidth = 5f, cap = StrokeCap.Round)
                val mid = Offset(c.x + cos(a) * r * .65f, c.y + sin(a) * r * .65f)
                drawLine(col, mid, Offset(mid.x + cos(a + .8f) * r * .25f, mid.y + sin(a + .8f) * r * .25f), strokeWidth = 3f, cap = StrokeCap.Round)
                drawLine(col, mid, Offset(mid.x + cos(a - .8f) * r * .25f, mid.y + sin(a - .8f) * r * .25f), strokeWidth = 3f, cap = StrokeCap.Round)
            }
            drawCircle(Color.White.copy(alpha = .85f), r * .22f, c)
        }
        "lightning" -> {
            drawCircle(col.copy(alpha = .5f), r * .45f, c)
            val seed = (t * 14f).toInt()
            for (k in 0 until 6) {
                var a = (k * tau / 6f) + seed * .37f
                var p = c
                val path = Path().apply { moveTo(p.x, p.y) }
                for (j in 0 until 5) {
                    a += (((seed * 7 + k * 13 + j * 5) % 9) - 4) * .12f
                    p = Offset(p.x + cos(a) * r * .22f, p.y + sin(a) * r * .22f)
                    path.lineTo(p.x, p.y)
                }
                drawPath(path, Color.White, style = Stroke(4f, cap = StrokeCap.Round))
                drawPath(path, col, style = Stroke(9f, cap = StrokeCap.Round), alpha = .45f)
            }
        }
        "galaxy" -> {
            drawCircle(Color.Black.copy(alpha = .45f), r * .9f, c)
            for (k in 0 until 60) {
                val f = k / 60f
                val a = t * (1.6f - f) + f * 9f
                val rr = r * (.1f + f * .85f)
                drawCircle(fxColor(fx, t, f * 3f).copy(alpha = .9f), r * (.03f + .03f * ((k * 7) % 3)), Offset(c.x + cos(a) * rr, c.y + sin(a) * rr))
            }
            drawCircle(Color.White, r * .12f, c)
        }
        else -> { // spiral: a spinning energy orb
            drawCircle(Brush.radialGradient(listOf(Color.White, col, col.copy(alpha = .2f)), center = c, radius = r), r * .8f, c)
            for (k in 0 until 4) {
                val dir = if (k % 2 == 0) 1f else -1f
                drawArc(Color.White.copy(alpha = .85f), t * 380f * dir + k * 90f, 110f, false, Offset(c.x - r * (.45f + k * .13f), c.y - r * (.45f + k * .13f)), Size(r * (.9f + k * .26f), r * (.9f + k * .26f)), style = Stroke(r * .07f, cap = StrokeCap.Round))
            }
            for (k in 0 until 10) {
                val a = t * 3f + k * tau / 10f
                drawCircle(col, r * .05f, Offset(c.x + cos(a) * r * 1.05f, c.y + sin(a) * r * 1.05f))
            }
        }
    }
}
