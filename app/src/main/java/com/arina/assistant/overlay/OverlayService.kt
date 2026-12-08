package com.arina.assistant.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.arina.assistant.MainActivity
import com.arina.assistant.ui.ArinaEngine
import com.arina.assistant.R
import com.arina.assistant.ui.ArinaTheme
import com.arina.assistant.companion.Buddy
import com.arina.assistant.ui.Stage
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.hypot

/** Keeps Entrion alive in the background and shows the floating 1:1 avatar over other apps. */
class OverlayService : Service() {

    companion object {
        const val ACTION_STOP = "com.arina.assistant.action.STOP"
        private const val CHANNEL = "arina_running"
        private const val NOTIFICATION_ID = 1

        fun start(context: Context) {
            context.startForegroundService(Intent(context, OverlayService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }

    private val owner = OverlayOwner()
    private var orbView: ComposeView? = null
    private var container: ComposeView? = null
    private var windowManager: WindowManager? = null
    private var stageView: ComposeView? = null
    private var lineView: ComposeView? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val engine = ArinaEngine.get(this)
        if (!Settings.canDrawOverlays(this)) {
            engine.notice.value = "Allow 'Display over other apps' for Entrion first."
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            promoteToForeground()
        } catch (e: Exception) {
            engine.notice.value = "Could not start in background: ${e.message}"
            stopSelf()
            return START_NOT_STICKY
        }
        if (container == null) {
            addOverlay(engine)
            watchStage(engine)
            val buddy = Buddy(this, engine)
            scope.launch {
                while (true) {
                    delay(30_000)
                    runCatching { buddy.tick() }
                }
            }
        }
        engine.overlayOn.value = true
        engine.glow.intValue++
        return START_NOT_STICKY
    }

    private fun promoteToForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Entrion is running", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_FROM_OVERLAY, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val off = PendingIntent.getService(
            this, 1,
            Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        @Suppress("DEPRECATION")
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_mono)
            .setContentTitle("Entrion is on")
            .setContentText("Ready when you are.")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(0, "Turn off", off).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            // Camera type only when the camera is allowed, or Android refuses to start the service.
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (Build.VERSION.SDK_INT >= 30 && checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED)
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun addOverlay(engine: ArinaEngine) {
        val wm = getSystemService(WindowManager::class.java)
        windowManager = wm
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 0
        }
        owner.create()
        // The picture: orb and edge light across the whole screen. It never takes touches.
        val fullLp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        val picture = composeView { com.arina.assistant.ui.AgentOverlay(engine) }
        wm.addView(picture, fullLp)
        lineView = picture

        // The small window that takes touches at the bottom centre.
        val touchLp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 0
        }
        val touch = composeView {
            com.arina.assistant.ui.OrbTouch(
                engine = engine,
                onOpenApp = {
                    startActivity(
                        Intent(this@OverlayService, MainActivity::class.java)
                            .putExtra(MainActivity.EXTRA_FROM_OVERLAY, true)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    )
                }
            )
        }
        wm.addView(touch, touchLp)
        orbView = touch
        container = touch
    }

    private fun composeView(content: @androidx.compose.runtime.Composable () -> Unit): ComposeView =
        ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent { ArinaTheme { content() } }
        }

    /** Shows the permission / picture / phone-control popups in their own window, and the edge glow on demand. */
    private var glowView: android.view.View? = null

    private fun watchStage(engine: ArinaEngine) {
        val wm = windowManager ?: return
        if (com.arina.assistant.BuildConfig.ENTRIX) {
            // Entrix awake: a blue glow around the whole screen, over every app, never blocking touches.
            scope.launch {
                snapshotFlow { engine.status.value != com.arina.assistant.ui.Status.Idle }.collect { awake ->
                    if (awake && glowView == null) {
                        val lp = WindowManager.LayoutParams(
                            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                            PixelFormat.TRANSLUCENT
                        )
                        val v = composeView { EdgeGlow() }
                        runCatching { wm.addView(v, lp); glowView = v }
                    } else if (!awake) {
                        glowView?.let { runCatching { wm.removeView(it) } }
                        glowView = null
                    }
                }
            }
        }
        val width = (resources.displayMetrics.widthPixels * 0.94f).toInt()

        scope.launch {
            snapshotFlow { engine.approval.value != null || engine.card.value != null || engine.permAsk.value != null || engine.agentActive.value }
                .collect { visible ->
                    if (visible && stageView == null) {
                        val lp = WindowManager.LayoutParams(
                            width, WindowManager.LayoutParams.WRAP_CONTENT,
                            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                            PixelFormat.TRANSLUCENT
                        ).apply { gravity = Gravity.CENTER }
                        val v = composeView { Stage(engine) }
                        runCatching { wm.addView(v, lp); stageView = v }
                    } else if (!visible) {
                        stageView?.let { runCatching { wm.removeView(it) } }
                        stageView = null
                    }
                }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        glowView?.let { runCatching { windowManager?.removeView(it) } }
        glowView = null
        stageView?.let { runCatching { windowManager?.removeView(it) } }
        stageView = null
        lineView?.let { runCatching { windowManager?.removeView(it) } }
        lineView = null
        container?.let { runCatching { windowManager?.removeView(it) } }
        container = null
        owner.destroy()
        val engine = ArinaEngine.get(this)
        engine.overlayOn.value = false
        engine.orbVisible.value = false
        engine.stopAll()
        super.onDestroy()
    }
}

/** Lets a plain Android window host Compose (it needs a lifecycle, saved-state and view-model owner). */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val viewModelStore = ViewModelStore()
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    fun create() {
        savedState.performAttach()
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}
