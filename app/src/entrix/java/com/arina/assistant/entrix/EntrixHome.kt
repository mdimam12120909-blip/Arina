package com.arina.assistant.entrix

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.arina.assistant.ui.ArinaEngine
import com.arina.assistant.ui.Status
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val Ink = Color(0xFF04070D)
private val Cyan = Color(0xFF35E6FF)
private val Amber = Color(0xFFFFB84D)
private val Glass = Color(0xE60B1420)
private val Soft = Color(0xFFD7F6FF)
private val Dim = Color(0xFF6B8794)
private val Mono = FontFamily.Monospace

private class Tile(val id: String, val title: String, val hint: String)

private val TILES = listOf(
    Tile("voice", "VOICE", "Talk and replies"),
    Tile("memory", "MEMORY", "What I remember"),
    Tile("device", "DEVICE", "Phone status"),
    Tile("vision", "VISION", "Hands and faces"),
    Tile("classic", "CLASSIC", "All settings"),
)

private val HAND_LINES = listOf(
    0 to 1, 1 to 2, 2 to 3, 3 to 4, 0 to 5, 5 to 6, 6 to 7, 7 to 8, 5 to 9, 9 to 10, 10 to 11, 11 to 12,
    9 to 13, 13 to 14, 14 to 15, 15 to 16, 13 to 17, 17 to 18, 18 to 19, 19 to 20, 0 to 17,
)

/**
 * Entrix: the next generation screen. A wireframe orb in a dark HUD that you can drive three ways:
 * your voice, your hand in front of the camera, or plain touch.
 */
@Composable
fun EntrixHome(vm: ArinaEngine, onMicClick: () -> Unit, onPower: () -> Unit, classic: @Composable () -> Unit, settings: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx as? ComponentActivity

    var yaw by remember { mutableFloatStateOf(0.4f) }
    var pitch by remember { mutableFloatStateOf(0.35f) }
    var panelOpen by remember { mutableStateOf(false) }
    var screen by remember { mutableStateOf<String?>(null) }
    var ptr by remember { mutableStateOf<Offset?>(null) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    var gestureOn by remember { mutableStateOf(vm.uiPrefs.getBoolean("entrix_gesture", false)) }
    val bounds = remember { mutableStateMapOf<String, Rect>() }

    fun openScreen(id: String) {
        if (id == "device") vm.refreshStats()
        screen = id
        panelOpen = false
    }

    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun runAction(a: String) {
        when (a) {
            "voice", "memory", "device", "vision" -> openScreen(a)
            "screens" -> { screen = "screens"; panelOpen = false }
            "camera" -> { if (vm.window.value != "camera") com.arina.assistant.ai.CamStudio.reset(); vm.window.value = "camera" }
            "mic" -> onMicClick()
        }
    }

    val listener = remember {
        object : GestureListener {
            override fun onPush() { if (screen == null) panelOpen = true }
            override fun onPull() { if (screen != null) screen = null else panelOpen = false }
            override fun onRotate(rad: Float) { yaw += rad * 1.8f }
            override fun onSign(name: String) {
                if (vm.approval.value != null && (name == "Thumb_Up" || name == "Thumb_Down")) { vm.answerApproval(name == "Thumb_Up"); return }
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                if (name == "Open_Palm") { if (vm.status.value == Status.Speaking) vm.interrupt(); return }
                if (name == "Closed_Fist") { screen = null; panelOpen = false; vm.window.value = null; return }
                if (vm.window.value == "camera") {
                    // Inside the camera studio the signs are camera shortcuts.
                    when (name) {
                        "Victory" -> { com.arina.assistant.ai.CamStudio.photoReq.intValue += 1; return }
                        "Thumb_Up" -> { com.arina.assistant.ai.CamStudio.back.value = !com.arina.assistant.ai.CamStudio.back.value; com.arina.assistant.ai.CamStudio.zoom.floatValue = 1f; com.arina.assistant.ai.CamStudio.torch.value = false; return }
                        "Thumb_Down" -> { com.arina.assistant.ai.CamStudio.effects.clear(); return }
                    }
                }
                runAction(gestureAction(vm.uiPrefs, name))
            }
            override fun onPoint(x: Float, y: Float) { ptr = Offset(x * area.width, y * area.height) }
            override fun onPointEnd() { ptr = null }
        }
    }
    val engine = remember { GestureEngine(ctx.applicationContext, listener) }

    val camPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { gestureOn = true; vm.uiPrefs.edit().putBoolean("entrix_gesture", true).apply() }
    }
    fun toggleGesture() {
        if (gestureOn) {
            gestureOn = false
            vm.uiPrefs.edit().putBoolean("entrix_gesture", false).apply()
        } else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            gestureOn = true
            vm.uiPrefs.edit().putBoolean("entrix_gesture", true).apply()
        } else camPermission.launch(Manifest.permission.CAMERA)
    }

    // The camera runs only while gestures are on and the classic screen is not covering the HUD.
    val camWindow = vm.window.value == "camera"
    val wantCamera = (gestureOn || camWindow) && screen != "classic" && activity != null
    val useBack = camWindow && com.arina.assistant.ai.CamStudio.back.value
    LaunchedEffect(com.arina.assistant.ai.CamStudio.zoom.floatValue, com.arina.assistant.ai.CamStudio.torch.value, engine.running.value) {
        if (engine.running.value) engine.applyControls(com.arina.assistant.ai.CamStudio.zoom.floatValue, com.arina.assistant.ai.CamStudio.torch.value)
    }
    LaunchedEffect(wantCamera, camWindow, useBack) {
        engine.stop()
        engine.back = useBack
        engine.fast = camWindow
        if (!camWindow) engine.surface = null
        if (wantCamera && activity != null) { if (camWindow) kotlinx.coroutines.delay(200); engine.start(activity) }
    }
    DisposableEffect(Unit) { onDispose { engine.close() } }

    // Pointing at a tile for a moment selects it.
    val hovered = if (panelOpen && screen == null) ptr?.let { p -> bounds.entries.firstOrNull { it.value.contains(p) }?.key } else null
    val dwell = remember { Animatable(0f) }
    LaunchedEffect(hovered) {
        dwell.snapTo(0f)
        if (hovered != null) {
            dwell.animateTo(1f, tween(800, easing = LinearEasing))
            openScreen(hovered)
        }
    }

    LaunchedEffect(vm.status.value) { if (vm.status.value == Status.Listening) vm.morningBriefIfDue() }
    if (screen == "admin") { EntrixAdmin(vm) { screen = null }; return }
    if (screen == "screens") {
        val ctx2 = androidx.compose.ui.platform.LocalContext.current
        var items by remember { mutableStateOf(com.arina.assistant.ai.ScreenStore.list(ctx2)) }
        val fmt = remember { java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.ENGLISH) }
        Column(Modifier.fillMaxSize().background(Ink).statusBarsPadding().navigationBarsPadding().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("SCREENS", color = Cyan, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 4.sp)
                Text("CLOSE", color = Cyan, fontFamily = Mono, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, Cyan.copy(alpha = .6f), RoundedCornerShape(50)).clickable { screen = null }.padding(horizontal = 14.dp, vertical = 8.dp))
            }
            if (items.isEmpty()) Text("Nothing saved yet. Ask Entrix to show you something and it will be kept here.", color = Color.White.copy(alpha = .7f), fontSize = 14.sp)
            items.forEach { e ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Glass).border(1.dp, Cyan.copy(alpha = .35f), RoundedCornerShape(16.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable { if (vm.openSavedScreen(e.file)) screen = null }) {
                        Text(e.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(fmt.format(java.util.Date(e.time)), color = Color.White.copy(alpha = .55f), fontSize = 12.sp)
                    }
                    Text("DELETE", color = Amber, fontFamily = Mono, fontSize = 11.sp, modifier = Modifier.clickable { com.arina.assistant.ai.ScreenStore.delete(ctx2, e.file); items = com.arina.assistant.ai.ScreenStore.list(ctx2) }.padding(8.dp))
                }
            }
        }
        return
    }
    if (screen == "settings") {
        Box(Modifier.fillMaxSize().background(Ink)) {
            Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 52.dp).navigationBarsPadding()) { settings() }
            Text("CLOSE", color = Cyan, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp).clip(RoundedCornerShape(50))
                    .border(1.dp, Cyan.copy(alpha = .6f), RoundedCornerShape(50)).clickable { screen = null }.padding(horizontal = 14.dp, vertical = 8.dp))
            Text("SETTINGS", color = Cyan, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 4.sp,
                modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 16.dp, top = 18.dp))
        }
        return
    }

    if (screen == "classic") {
        Box(Modifier.fillMaxSize()) {
            classic()
            Text(
                "HUD", color = Cyan, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp)
                    .clip(RoundedCornerShape(50)).background(Glass).border(1.dp, Cyan.copy(alpha = .6f), RoundedCornerShape(50))
                    .clickable { screen = null }.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        return
    }

    val status = vm.status.value
    val energy = when (status) { Status.Speaking -> 1f; Status.Listening -> .6f; Status.Thinking -> .8f; else -> .15f }
    val face = engine.faces.value.firstOrNull()
    val shiftX = if (face != null) (((face.l + face.r) / 2f) - .5f) * -30f else 0f
    val shiftY = if (face != null) (((face.t + face.b) / 2f) - .5f) * -20f else 0f

    Box(
        Modifier.fillMaxSize().background(Ink).onSizeChanged { area = it },
    ) {
        Backdrop()
        ActiveGlow(status != Status.Idle)

        // The orb: tap to talk, drag to turn.
        Box(
            Modifier.fillMaxSize()
                .pointerInput(Unit) { detectTapGestures(onTap = { onMicClick() }) }
                .pointerInput(Unit) { detectDragGestures { _, d -> yaw += d.x * 0.01f; pitch = (pitch + d.y * 0.01f).coerceIn(-1.2f, 1.2f) } },
        ) {
            WireOrb(yaw, pitch, energy, Modifier.fillMaxSize(), shiftX, shiftY)
        }

        // Top bar.
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top,
        ) {
            Column {
                Text("ENTRIX", color = Cyan, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = 6.sp)
                Text(
                    when (status) { Status.Listening -> "LISTENING"; Status.Thinking -> "THINKING"; Status.Speaking -> "SPEAKING"; else -> "READY" },
                    color = Dim, fontFamily = Mono, fontSize = 11.sp, letterSpacing = 3.sp,
                )
                if (gestureOn) Text("SIGNS", color = Cyan, fontFamily = Mono, fontSize = 10.sp, letterSpacing = 2.sp,
                    modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(50)).border(1.dp, Cyan.copy(alpha = .5f), RoundedCornerShape(50)).clickable { vm.window.value = "gestures" }.padding(horizontal = 10.dp, vertical = 4.dp))
            }
            if (gestureOn) CameraHud(engine)
            Text("SCREENS", color = Dim, fontFamily = Mono, fontSize = 11.sp, letterSpacing = 2.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { screen = "screens" }.padding(horizontal = 10.dp, vertical = 6.dp))
            Text("SETTINGS", color = Dim, fontFamily = Mono, fontSize = 11.sp, letterSpacing = 2.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { screen = "settings" }.padding(horizontal = 10.dp, vertical = 6.dp))
            Text("ADMIN", color = Dim, fontFamily = Mono, fontSize = 11.sp, letterSpacing = 2.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { screen = "admin" }.padding(horizontal = 10.dp, vertical = 6.dp))
        }

        // Live hint while a hand sign is being held.
        if (gestureOn && engine.signNow.value.isNotBlank() && vm.window.value != "gestures") {
            SignHint(engine.signNow.value, engine.signProg.floatValue, vm.uiPrefs, vm.window.value == "camera",
                Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 96.dp))
        }

        // What Entrix just said or heard.
        val caption = vm.caption.value
        if (caption.isNotBlank()) {
            Text(
                caption, color = Soft, fontSize = 16.sp, lineHeight = 22.sp,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 132.dp, start = 28.dp, end = 28.dp),
            )
        }

        // Bottom controls.
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            Pill(if (gestureOn) "GESTURE ON" else "GESTURE OFF", gestureOn) { toggleGesture() }
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Cyan.copy(alpha = .35f), Color.Transparent)))
                    .border(1.5.dp, Cyan, CircleShape).clickable { onMicClick() },
                contentAlignment = Alignment.Center,
            ) { Text(if (vm.micOn.value) "MIC" else "TAP", color = Cyan, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
            Pill("PANEL", panelOpen) { panelOpen = !panelOpen }
            
        }

        // Floating panel: push to open, pull to close, point at a tile or touch it.
        AnimatedVisibility(
            visible = panelOpen && screen == null,
            enter = scaleIn(tween(320), initialScale = .6f) + fadeIn(tween(320)),
            exit = scaleOut(tween(220), targetScale = .6f) + fadeOut(tween(220)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Column(
                Modifier.padding(24.dp).clip(RoundedCornerShape(22.dp)).background(Glass)
                    .border(1.dp, Cyan.copy(alpha = .55f), RoundedCornerShape(22.dp)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("CONTROL", color = Cyan, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 4.sp)
                TILES.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { t ->
                            TileView(t, hovered == t.id, if (hovered == t.id) dwell.value else 0f,
                                Modifier.onGloballyPositioned { bounds[t.id] = it.boundsInRoot() }) { openScreen(t.id) }
                        }
                    }
                }
            }
        }

        // Dashboards.
        AnimatedVisibility(
            visible = screen != null && screen != "classic",
            enter = fadeIn(tween(260)) + scaleIn(tween(260), initialScale = .92f),
            exit = fadeOut(tween(200)) + scaleOut(tween(200), targetScale = .92f),
        ) {
            Dashboard(vm, screen ?: "voice", engine) { screen = null }
        }

        // Windows opened by voice.
        when (vm.window.value) {
            "plan" -> vm.planDoc.value?.let { PlanWindow(it) { vm.window.value = null } }
            "camera" -> StudioWindow(engine) { vm.window.value = null }
            "gestures" -> GestureLegend(vm.uiPrefs) { vm.window.value = null }
            "ui" -> vm.uiPage.value?.let { UiWindow(it.first, it.second, { t -> vm.askFromScreen(t) }) { vm.window.value = null } }
        }

        // Approval requests can be answered by thumb as well as by touch.
        vm.approval.value?.let { a ->
            Column(
                Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(16.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp)).background(Glass).border(1.dp, Amber, RoundedCornerShape(18.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(a.title, color = Amber, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(a.detail, color = Color.White, fontSize = 13.sp)
                Text("Thumb up = allow   Thumb down = no", color = Cyan, fontFamily = Mono, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("ALLOW", color = Ink, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Cyan).clickable { vm.answerApproval(true) }.padding(horizontal = 18.dp, vertical = 9.dp))
                    Text("NO", color = Color.White, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, Color.White.copy(alpha = .5f), RoundedCornerShape(50)).clickable { vm.answerApproval(false) }.padding(horizontal = 18.dp, vertical = 9.dp))
                }
            }
        }

        // The pointer.
        ptr?.let { p -> Reticle(p, dwell.value) }
    }
}

@Composable
private fun WindowFrame(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xCC04070D)).clickable(enabled = false) {}) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(14.dp)
                .clip(RoundedCornerShape(20.dp)).background(Glass).border(1.dp, Cyan.copy(alpha = .5f), RoundedCornerShape(20.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Cyan, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text("CLOSE", color = Cyan, fontFamily = Mono, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, Cyan.copy(alpha = .6f), RoundedCornerShape(50)).clickable { onClose() }.padding(horizontal = 14.dp, vertical = 7.dp))
            }
            content()
        }
    }
}

@Composable
private fun PlanWindow(doc: ArinaEngine.PlanDoc, onClose: () -> Unit) {
    WindowFrame(doc.title, onClose) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (doc.summary.isNotBlank()) Text(doc.summary, color = Color.White.copy(alpha = .85f), fontSize = 14.sp)
            doc.steps.forEachIndexed { i, (t, d) ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("%02d".format(i + 1), color = Amber, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(t, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        if (d.isNotBlank()) Text(d, color = Color.White.copy(alpha = .75f), fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun UiWindow(title: String, html: String, onAsk: (String) -> Unit, onClose: () -> Unit) {
    WindowFrame(title.uppercase(), onClose) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { c ->
                android.webkit.WebView(c).apply {
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.domStorageEnabled = false
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    addJavascriptInterface(object {
                        @android.webkit.JavascriptInterface
                        fun ask(text: String) { post { onAsk(text) } }
                    }, "Entrix")
                    // The screen Entrix writes is closed in: nothing can be loaded from or sent to the network.
                    webViewClient = object : android.webkit.WebViewClient() {
                        override fun shouldInterceptRequest(v: android.webkit.WebView?, r: android.webkit.WebResourceRequest?): android.webkit.WebResourceResponse? {
                            val u = r?.url?.toString().orEmpty()
                            return if (u.startsWith("data:") || u == "about:blank") null
                            else android.webkit.WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))
                        }
                        override fun shouldOverrideUrlLoading(v: android.webkit.WebView?, r: android.webkit.WebResourceRequest?) = true
                    }
                }
            },
            update = { w ->
                if (w.tag != html) { w.tag = html; w.loadDataWithBaseURL(null, html, "text/html", "utf-8", null) }
            },
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)),
        )
    }
}

@Composable
private fun Pill(text: String, on: Boolean, onClick: () -> Unit) {
    Text(
        text, color = if (on) Ink else Cyan, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 2.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Cyan else Glass)
            .border(1.dp, Cyan.copy(alpha = .7f), RoundedCornerShape(50)).clickable { onClick() }.padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

@Composable
private fun TileView(t: Tile, hot: Boolean, progress: Float, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.size(width = 132.dp, height = 86.dp).clip(RoundedCornerShape(14.dp))
            .background(if (hot) Cyan.copy(alpha = .16f) else Color(0x331B3A4D))
            .border(1.dp, if (hot) Cyan else Cyan.copy(alpha = .3f), RoundedCornerShape(14.dp))
            .clickable { onClick() }.padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(t.title, color = Soft, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 2.sp)
            Text(t.hint, color = Dim, fontSize = 11.sp)
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0x221B3A4D))) {
            Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(3.dp).background(Cyan))
        }
    }
}

@Composable
private fun Reticle(p: Offset, progress: Float) {
    Canvas(Modifier.fillMaxSize()) {
        drawCircle(Cyan.copy(alpha = .9f), radius = 16f, center = p, style = Stroke(3f))
        drawCircle(Cyan, radius = 4f, center = p)
        if (progress > 0f) drawArc(Amber, -90f, 360f * progress, false, topLeft = Offset(p.x - 28f, p.y - 28f), size = androidx.compose.ui.geometry.Size(56f, 56f), style = Stroke(5f))
    }
}

/** A small live view of what the camera understands: the hand skeleton and any faces. */
@Composable
private fun CameraHud(engine: GestureEngine) {
    val hand = engine.hand.value
    val faces = engine.faces.value
    Column(horizontalAlignment = Alignment.End) {
        Box(Modifier.size(width = 104.dp, height = 132.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x66081420)).border(1.dp, Cyan.copy(alpha = .4f), RoundedCornerShape(12.dp))) {
            Canvas(Modifier.fillMaxSize()) {
                faces.forEach { f ->
                    drawRect(Amber.copy(alpha = .9f), topLeft = Offset(f.l * size.width, f.t * size.height), size = androidx.compose.ui.geometry.Size((f.r - f.l) * size.width, (f.b - f.t) * size.height), style = Stroke(2f))
                }
                if (hand != null) {
                    HAND_LINES.forEach { (a, b) ->
                        drawLine(Cyan, Offset(hand.pts[a].first * size.width, hand.pts[a].second * size.height), Offset(hand.pts[b].first * size.width, hand.pts[b].second * size.height), strokeWidth = 2f)
                    }
                    hand.pts.forEach { drawCircle(Soft, 3f, Offset(it.first * size.width, it.second * size.height)) }
                }
            }
        }
        val line = when {
            engine.error.value.isNotBlank() -> engine.error.value
            !engine.running.value -> "starting camera"
            hand != null -> "hand: " + hand.sign.lowercase().replace('_', ' ')
            else -> "show your hand"
        }
        Text(line, color = Dim, fontFamily = Mono, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Dashboard(vm: ArinaEngine, id: String, engine: GestureEngine, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color(0xF2050A12)).statusBarsPadding().navigationBarsPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(id.uppercase(), color = Cyan, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 5.sp)
            Pill("BACK", false) { onClose() }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (id) {
                "voice" -> {
                    Line("Status", when (vm.status.value) { Status.Listening -> "Listening"; Status.Thinking -> "Thinking"; Status.Speaking -> "Speaking"; else -> "Ready" })
                    val recent = vm.messages.takeLast(8)
                    if (recent.isEmpty()) Text("Nothing said yet. Tap the orb and talk.", color = Dim, fontSize = 15.sp)
                    recent.forEach { m ->
                        Text((if (m.fromUser) "You  " else "Entrix  ") + m.text, color = if (m.fromUser) Soft else Cyan, fontSize = 15.sp, lineHeight = 21.sp)
                    }
                }
                "memory" -> {
                    Line("Remembered facts", vm.facts.size.toString())
                    if (vm.facts.isEmpty()) Text("Nothing remembered yet. It learns as you talk.", color = Dim, fontSize = 15.sp)
                    vm.facts.take(30).forEach { Text(it.text, color = Soft, fontSize = 15.sp, lineHeight = 21.sp) }
                }
                "device" -> {
                    val s = vm.deviceStats.value
                    if (s == null) Text("Reading the phone...", color = Dim, fontSize = 15.sp) else {
                        Line("Battery", "${s.battery}%")
                        Line("Memory free", "${s.ramFreeMb} MB of ${s.ramTotalMb} MB")
                        Line("Storage free", "%.1f GB of %.1f GB".format(s.storageFreeGb, s.storageTotalGb))
                    }
                }
                else -> {
                    Line("Camera", if (engine.running.value) "on" else "off")
                    Line("Faces", engine.faces.value.size.toString())
                    Line("Hand sign", engine.hand.value?.sign?.lowercase()?.replace('_', ' ') ?: "none")
                    Line("Speed", "${engine.fps.intValue} frames a second")
                    Text("GESTURES", color = Amber, fontFamily = Mono, fontSize = 12.sp, letterSpacing = 3.sp, modifier = Modifier.padding(top = 10.dp))
                    listOf(
                        "Push your open hand toward the phone" to "open the panel",
                        "Pull it back" to "close it",
                        "Turn your open hand" to "spin the orb",
                        "Point with one finger and hold" to "select",
                        "Thumb up" to "voice",
                        "Two fingers (victory)" to "memory",
                        "Love sign" to "device",
                        "Thumb down" to "vision",
                        "Closed fist" to "close everything",
                    ).forEach { (a, b) -> Text("$a: $b", color = Soft, fontSize = 14.sp, lineHeight = 20.sp) }
                }
            }
        }
    }
}

@Composable
private fun Line(k: String, v: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(k, color = Dim, fontFamily = Mono, fontSize = 13.sp)
        Text(v, color = Soft, fontFamily = Mono, fontSize = 13.sp)
    }
}

@Composable
private fun Backdrop() {
    Canvas(Modifier.fillMaxSize()) {
        val c = Offset(size.width / 2f, size.height * .45f)
        drawCircle(Brush.radialGradient(listOf(Color(0x3322D3EE), Color.Transparent), center = c, radius = size.minDimension * .8f), radius = size.minDimension * .8f, center = c)
        for (i in 1..5) drawCircle(Cyan.copy(alpha = .05f), radius = size.minDimension * .18f * i, center = c, style = Stroke(1f))
    }
}

/** A rotating wireframe sphere with a ring of ticks; the whole thing breathes with the assistant's state. */
@Composable
private fun WireOrb(yaw: Float, pitch: Float, energy: Float, modifier: Modifier, shiftX: Float, shiftY: Float) {
    val t by rememberInfiniteTransition(label = "orb").animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    Canvas(modifier) {
        val c = Offset(size.width / 2f + shiftX, size.height * .45f + shiftY)
        val r = size.minDimension * .27f * (1f + .05f * energy * sin(t * 12f))
        drawCircle(Brush.radialGradient(listOf(Cyan.copy(alpha = .18f + .2f * energy), Color.Transparent), center = c, radius = r * 1.9f), radius = r * 1.9f, center = c)
        val a = yaw + t * (.25f + energy * .5f)
        orbLines(c, r, a, pitch)
        // Tick ring.
        val ringR = r * 1.5f
        for (i in 0 until 72) {
            val ang = i * (2 * PI.toFloat() / 72) - t * .6f
            val len = if (i % 6 == 0) 16f else 7f
            val p1 = Offset(c.x + cos(ang) * ringR, c.y + sin(ang) * ringR)
            val p2 = Offset(c.x + cos(ang) * (ringR + len), c.y + sin(ang) * (ringR + len))
            drawLine(if (i % 6 == 0) Amber.copy(alpha = .8f) else Cyan.copy(alpha = .35f), p1, p2, strokeWidth = 2f)
        }
    }
}

private fun DrawScope.orbLines(c: Offset, r: Float, yaw: Float, pitch: Float) {
    val cy = cos(yaw); val sy = sin(yaw); val cp = cos(pitch); val sp = sin(pitch)
    fun pt(x: Float, y: Float, z: Float): Triple<Float, Float, Float> {
        val x1 = x * cy + z * sy
        val z1 = -x * sy + z * cy
        val y2 = y * cp - z1 * sp
        val z2 = y * sp + z1 * cp
        return Triple(x1, y2, z2)
    }
    fun seg(a: Triple<Float, Float, Float>, b: Triple<Float, Float, Float>) {
        val z = (a.third + b.third) / 2f
        val al = .12f + .6f * ((z + 1f) / 2f)
        val sa = 1f + .16f * a.third
        val sb = 1f + .16f * b.third
        drawLine(Cyan.copy(alpha = al), Offset(c.x + a.first * r * sa, c.y + a.second * r * sa), Offset(c.x + b.first * r * sb, c.y + b.second * r * sb), strokeWidth = if (z > 0) 2.2f else 1.2f)
    }
    val steps = 32
    val pi = PI.toFloat()
    for (i in 1..8) {
        val phi = -pi / 2f + i * pi / 9f
        var prev = pt(cos(phi), sin(phi), 0f)
        for (k in 1..steps) {
            val th = k * 2f * pi / steps
            val cur = pt(cos(phi) * cos(th), sin(phi), cos(phi) * sin(th))
            seg(prev, cur)
            prev = cur
        }
    }
    for (j in 0 until 12) {
        val th = j * pi / 6f
        var prev = pt(0f, -1f, 0f)
        for (k in 1..24) {
            val phi = -pi / 2f + k * pi / 24f
            val cur = pt(cos(phi) * cos(th), sin(phi), cos(phi) * sin(th))
            seg(prev, cur)
            prev = cur
        }
    }
}

/** A soft blue glow around the edges of the screen while Entrix is awake. */
@Composable
private fun ActiveGlow(on: Boolean) {
    val a by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, tween(500), label = "glow")
    if (a <= 0.01f) return
    val pulse by androidx.compose.animation.core.rememberInfiniteTransition(label = "p").animateFloat(
        .55f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(1600, easing = LinearEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "pp",
    )
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val c = Color(0xFF2F8CFF).copy(alpha = .55f * a * pulse)
        val t = 90.dp.toPx()
        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(c, Color.Transparent), endY = t))
        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, c), startY = size.height - t))
        drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(c, Color.Transparent), endX = t))
        drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Transparent, c), startX = size.width - t))
    }
}
