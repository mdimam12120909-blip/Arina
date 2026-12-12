package com.arina.assistant.entrix

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facedetector.FaceDetector
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** One tracked hand: 21 points in mirrored 0..1 screen space, the recognised sign, and finger state. */
class Hand(val pts: List<Pair<Float, Float>>, val sign: String, val pointing: Boolean, val open: Boolean, val label: String = "")

/** A detected face as a mirrored 0..1 box. */
class Face(val l: Float, val t: Float, val r: Float, val b: Float, val kp: List<Pair<Float, Float>> = emptyList())

interface GestureListener {
    fun onPush()
    fun onPull()
    fun onRotate(rad: Float)
    fun onSign(name: String)
    fun onPoint(x: Float, y: Float)
    fun onPointEnd()
}

/**
 * Watches the front camera and turns what it sees into gestures. Nothing leaves the phone:
 * frames are analysed on the device and thrown away.
 */
class GestureEngine(private val ctx: Context, private val listener: GestureListener) {
    val running = mutableStateOf(false)
    val hand = mutableStateOf<Hand?>(null)
    val faces = mutableStateOf<List<Face>>(emptyList())
    val fps = mutableIntStateOf(0)
    val error = mutableStateOf("")
    /** Every hand in view (up to two), used by the camera studio. [hand] stays the first one for gestures. */
    val all = mutableStateOf<List<Hand>>(emptyList())
    /** The sign being held right now and how close it is to firing (0..1), for the live hint. */
    val signNow = mutableStateOf("")
    val signProg = mutableFloatStateOf(0f)
    /** Back camera instead of front. Takes effect on the next start(). */
    @Volatile var back = false
    /** Run face detection on every analysed frame (the studio needs smooth eyes). */
    @Volatile var fast = false
    @Volatile var imgW = 480
    @Volatile var imgH = 640
    @Volatile private var lastBmp: Bitmap? = null
    private var camera: Camera? = null

    private val main = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor()
    private var recognizer: GestureRecognizer? = null
    private var detector: FaceDetector? = null
    private var provider: ProcessCameraProvider? = null
    private var frame = 0
    private var fpsCount = 0
    private var fpsAt = 0L

    private val hist = ArrayDeque<Pair<Long, Float>>()
    private var lastEvent = 0L
    private var lastAngle: Float? = null
    private var signName = "None"
    private var signSince = 0L
    private var signFired = false
    private var pointing = false
    private val twoPi = (2 * PI).toFloat()

    /** When set before start(), the camera also feeds this live preview (the camera window). */
    @Volatile var surface: androidx.camera.core.Preview.SurfaceProvider? = null

    init {
        com.arina.assistant.ai.CamStudio.snapshot = {
            lastBmp?.let { b ->
                val o = java.io.ByteArrayOutputStream()
                b.compress(Bitmap.CompressFormat.JPEG, 85, o)
                o.toByteArray()
            }
        }
    }

    /** Zoom and torch from the camera studio. Safe to call any time. */
    fun applyControls(zoom: Float, torch: Boolean) {
        val c = camera ?: return
        runCatching {
            val zs = c.cameraInfo.zoomState.value
            if (zs != null) com.arina.assistant.ai.CamStudio.maxZoom = zs.maxZoomRatio
            c.cameraControl.setZoomRatio(zoom.coerceIn(zs?.minZoomRatio ?: 1f, zs?.maxZoomRatio ?: zoom))
        }
        runCatching { c.cameraControl.enableTorch(torch && back) }
    }

    fun start(owner: LifecycleOwner) {
        if (running.value) return
        error.value = ""
        exec.execute {
            try {
                if (recognizer == null) recognizer = makeRecognizer()
                if (detector == null) detector = makeDetector()
            } catch (e: Throwable) {
                main.post { error.value = "The gesture engine could not start." }
                return@execute
            }
            main.post {
                val future = ProcessCameraProvider.getInstance(ctx)
                future.addListener({
                    try {
                        val p = future.get()
                        provider = p
                        @Suppress("DEPRECATION")
                        val analysis = ImageAnalysis.Builder()
                            .setTargetResolution(Size(640, 480))
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                            .build()
                        analysis.setAnalyzer(exec) { proxy -> analyze(proxy) }
                        p.unbindAll()
                        val sp = surface
                        val sel = if (back) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                        camera = if (sp != null) {
                            val pv = androidx.camera.core.Preview.Builder().build()
                            pv.setSurfaceProvider(sp)
                            p.bindToLifecycle(owner, sel, pv, analysis)
                        } else p.bindToLifecycle(owner, sel, analysis)
                        running.value = true
                    } catch (e: Throwable) {
                        error.value = "The camera could not start."
                    }
                }, ContextCompat.getMainExecutor(ctx))
            }
        }
    }

    fun stop() {
        runCatching { provider?.unbindAll() }
        camera = null
        running.value = false
        hand.value = null
        all.value = emptyList()
        signNow.value = ""
        signProg.floatValue = 0f
        com.arina.assistant.ai.CamStudio.faceCount = 0
        com.arina.assistant.ai.CamStudio.handCount = 0
        faces.value = emptyList()
        hist.clear()
        lastAngle = null
        if (pointing) { pointing = false; listener.onPointEnd() }
    }

    fun close() {
        stop()
        runCatching { recognizer?.close() }
        runCatching { detector?.close() }
        recognizer = null
        detector = null
        com.arina.assistant.ai.CamStudio.snapshot = null
        exec.shutdown()
    }

    private fun analyze(proxy: ImageProxy) {
        try {
            frame++
            if (frame % 2 != 0) return
            var bmp: Bitmap = proxy.toBitmap()
            val rot = proxy.imageInfo.rotationDegrees
            if (rot != 0) {
                val m = Matrix()
                m.postRotate(rot.toFloat())
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            }
            imgW = bmp.width
            imgH = bmp.height
            lastBmp = bmp
            val ts = SystemClock.uptimeMillis()
            recognizer?.recognizeAsync(BitmapImageBuilder(bmp).build(), ts)
            if (fast || frame % 4 == 0) detector?.detectAsync(BitmapImageBuilder(bmp).build(), ts)
        } catch (_: Throwable) {
        } finally {
            proxy.close()
        }
    }

    private fun makeRecognizer(): GestureRecognizer {
        val options = GestureRecognizer.GestureRecognizerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("gesture_recognizer.task").build())
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumHands(2)
            .setResultListener { result, _ ->
                val flipX = !back
                val list = result.landmarks().mapIndexed { i, lm ->
                    val top = result.gestures().getOrNull(i)?.firstOrNull()
                    val sign = if (top != null && top.score() > 0.6f) top.categoryName() else "None"
                    val label = handLabel(result, i)
                    Triple(lm.map { Pair(if (flipX) 1f - it.x() else it.x(), it.y()) }, sign, label)
                }
                main.post { onHands(list) }
            }
            .setErrorListener { _ -> }
            .build()
        return GestureRecognizer.createFromOptions(ctx, options)
    }

    private fun makeDetector(): FaceDetector {
        val options = FaceDetector.FaceDetectorOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("blaze_face_short_range.tflite").build())
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setMinDetectionConfidence(0.5f)
            .setResultListener { result, image ->
                val w = image.width.toFloat()
                val h = image.height.toFloat()
                val flipX = !back
                fun mx(x: Float) = if (flipX) 1f - x else x
                val list = result.detections().map { d ->
                    val b = d.boundingBox()
                    val kp = d.keypoints().orElse(emptyList()).map { Pair(mx(it.x()), it.y()) }
                    val x1 = mx(b.left / w)
                    val x2 = mx(b.right / w)
                    Face(minOf(x1, x2), b.top / h, maxOf(x1, x2), b.bottom / h, kp)
                }
                main.post { faces.value = list; com.arina.assistant.ai.CamStudio.faceCount = list.size }
            }
            .setErrorListener { _ -> }
            .build()
        return FaceDetector.createFromOptions(ctx, options)
    }

    private fun dist(a: Pair<Float, Float>, b: Pair<Float, Float>) = hypot(a.first - b.first, a.second - b.second)

    /** Left or right label of hand [i]; the method name differs between MediaPipe versions, so it is looked up by name. */
    private fun handLabel(result: Any, i: Int): String = try {
        val m = result.javaClass.methods.firstOrNull { it.name == "handednesses" || it.name == "handedness" && it.parameterCount == 0 }
        val lists = m?.invoke(result) as? List<*>
        val first = (lists?.getOrNull(i) as? List<*>)?.firstOrNull()
        first?.javaClass?.getMethod("categoryName")?.invoke(first) as? String ?: ""
    } catch (_: Throwable) { "" }

    private fun fingers(p: List<Pair<Float, Float>>): Pair<Boolean, Boolean> {
        val w = p[0]
        fun ext(tip: Int, pip: Int) = dist(p[tip], w) > dist(p[pip], w) * 1.08f
        val i = ext(8, 6); val m = ext(12, 10); val r = ext(16, 14); val k = ext(20, 18)
        return Pair(i && !m && !r && !k, i && m && r && k)
    }

    private fun onHands(list: List<Triple<List<Pair<Float, Float>>, String, String>>) {
        val valid = list.filter { it.first.size >= 21 }
        all.value = valid.map { (p, s, l) -> val (pt, op) = fingers(p); Hand(p, s, pt, op, l) }
        com.arina.assistant.ai.CamStudio.handCount = valid.size
        com.arina.assistant.ai.CamStudio.handDesc = valid.joinToString(", ") { (_, s, l) -> (if (l.isNotBlank()) l.lowercase() + " hand " else "hand ") + s.lowercase().replace('_', ' ') }
        val first = valid.firstOrNull()
        onHand(first?.first, first?.second ?: "None")
    }

    private fun onHand(p: List<Pair<Float, Float>>?, sign: String) {
        val now = SystemClock.uptimeMillis()
        fpsCount++
        if (now - fpsAt >= 1000) { fps.intValue = fpsCount; fpsCount = 0; fpsAt = now }
        if (p == null || p.size < 21) {
            if (hand.value != null) hand.value = null
            hist.clear()
            lastAngle = null
            signName = "None"
            signFired = false
            signNow.value = ""
            signProg.floatValue = 0f
            if (pointing) { pointing = false; listener.onPointEnd() }
            return
        }
        val w = p[0]
        fun ext(tip: Int, pip: Int) = dist(p[tip], w) > dist(p[pip], w) * 1.08f
        val index = ext(8, 6)
        val middle = ext(12, 10)
        val ring = ext(16, 14)
        val pinky = ext(20, 18)
        val isPointing = index && !middle && !ring && !pinky
        val isOpen = index && middle && ring && pinky
        hand.value = Hand(p, sign, isPointing, isOpen)

        // Push or pull: the hand gets clearly bigger or smaller in the frame within about half a second.
        val size = (dist(p[0], p[9]) + dist(p[5], p[17])) / 2f
        hist.addLast(Pair(now, size))
        while (hist.isNotEmpty() && now - hist.first().first > 600) hist.removeFirst()
        if (!isPointing && hist.size > 3 && now - lastEvent > 900) {
            val first = hist.first()
            if (now - first.first >= 250 && first.second > 0.01f) {
                val ratio = size / first.second
                if (ratio > 1.4f) { lastEvent = now; hist.clear(); listener.onPush() }
                else if (ratio < 0.7f) { lastEvent = now; hist.clear(); listener.onPull() }
            }
        }

        // Turning the open hand turns the orb.
        val ang = atan2(p[9].second - p[0].second, p[9].first - p[0].first)
        val last = lastAngle
        if (isOpen && last != null) {
            var d = ang - last
            while (d > PI) d -= twoPi
            while (d < -PI) d += twoPi
            if (abs(d) in 0.004f..0.5f) listener.onRotate(d)
        }
        lastAngle = if (isOpen) ang else null

        // A held hand sign.
        if (sign != signName) { signName = sign; signSince = now; signFired = false }
        val need = if (sign == "Open_Palm") 1200 else 700
        val tracked = sign != "None" && sign != "Pointing_Up"
        signNow.value = if (tracked) sign else ""
        signProg.floatValue = if (!tracked) 0f else if (signFired) 1f else ((now - signSince).toFloat() / need).coerceIn(0f, 1f)
        if (tracked && !signFired && now - signSince > need) {
            signFired = true
            listener.onSign(sign)
        }

        // Pointing with the index finger.
        if (isPointing) {
            pointing = true
            listener.onPoint(p[8].first, p[8].second)
        } else if (pointing) {
            pointing = false
            listener.onPointEnd()
        }
    }
}
