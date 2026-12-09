package com.floatingfriends.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Choreographer
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.floatingfriends.FloatingFriendsApp
import com.floatingfriends.R
import com.floatingfriends.animation.AnimationPlayer
import com.floatingfriends.data.Character
import com.floatingfriends.data.CharacterRepository
import com.floatingfriends.overlay.CharacterView
import com.floatingfriends.overlay.MovementEngine
import com.floatingfriends.settings.AppSettings
import com.floatingfriends.ui.CharacterDetailActivity
import com.floatingfriends.ui.LibraryActivity
import com.floatingfriends.ui.MainActivity
import java.util.concurrent.Executors

/** Foreground service that owns the floating overlay window. */
class FloatingService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var settings: AppSettings
    private lateinit var repository: CharacterRepository
    private val decoder = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())

    private var view: CharacterView? = null
    private var params: WindowManager.LayoutParams? = null
    private var movement: MovementEngine? = null
    private var player: AnimationPlayer? = null
    private var character: Character? = null
    private var popup: PopupWindow? = null
    private var screenReceiver: BroadcastReceiver? = null

    private var isTicking = false
    private var isDragging = false
    private var screenOn = true
    private var lastFrameNanos = 0L
    private var sizePx = 0

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isTicking) return
            val previous = lastFrameNanos
            lastFrameNanos = frameTimeNanos
            val now = SystemClock.elapsedRealtime()
            if (previous != 0L && !isDragging) {
                val engine = movement
                val p = params
                val v = view
                if (engine != null && p != null && v != null) {
                    engine.update((frameTimeNanos - previous) / 1_000_000L, now)
                    val (cx, cy) = engine.currentPosition()
                    p.x = (cx - sizePx / 2f).toInt()
                    p.y = (cy - sizePx / 2f).toInt()
                    runCatching { windowManager.updateViewLayout(v, p) }
                    v.facingLeft = engine.facingLeft
                    v.invalidate()
                }
            }
            if (isTicking) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        settings = AppSettings(this)
        repository = (application as FloatingFriendsApp).repository
        createChannel()
        registerScreenReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopEverything()
                return START_NOT_STICKY
            }
            ACTION_REFRESH -> {
                startForegroundSafely(character?.name ?: "Floating friend")
                rebuildOverlay()
                return START_STICKY
            }
            else -> {
                if (!Settings.canDrawOverlays(this)) {
                    settings.overlayRequested = false
                    ServiceState.running = false
                    stopSelf()
                    return START_NOT_STICKY
                }
                settings.overlayRequested = true
                startForegroundSafely(character?.name ?: "Floating friend")
                if (view == null) showOverlay() else rebuildOverlay()
                return START_STICKY
            }
        }
    }

    private fun startForegroundSafely(title: String) {
        runCatching { startForeground(NOTIFICATION_ID, buildNotification(title)) }
            .onFailure { Log.w(TAG, "startForeground failed", it) }
    }

    private fun showOverlay() {
        val active = repository.active() ?: run {
            ServiceState.lastError = "No friends available. Install a character pack first."
            stopEverything()
            return
        }
        character = active
        sizePx = dp(active.sizeDp * settings.sizeScale)
        val v = CharacterView(this)
        v.effect = settings.effect
        v.tintColor = settings.tintColor
        val engine = MovementEngine(active.movement, active.speed * settings.speedScale)

        val metrics = windowManager.currentWindowMetrics
        val bounds = metrics.bounds
        engine.setViewport(bounds.width(), bounds.height(), sizePx.toFloat())
        val savedX = settings.lastX
        val savedY = settings.lastY
        if (savedX >= 0 && savedY >= 0) {
            engine.placeAt(savedX + sizePx / 2f, savedY + sizePx / 2f)
        } else {
            engine.placeAt(bounds.width() * 0.7f, bounds.height() * 0.55f)
        }

        val layoutParams = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val (cx, cy) = engine.currentPosition()
            x = (cx - sizePx / 2f).toInt()
            y = (cy - sizePx / 2f).toInt()
        }

        attachGestures(v, engine, layoutParams)
        v.contentDescription = "Floating friend ${active.name}"
        runCatching {
            windowManager.addView(v, layoutParams)
            view = v
            params = layoutParams
            movement = engine
            ServiceState.running = true
            ServiceState.lastError = null
            startTicker()
            loadAnimation(active)
        }.onFailure {
            Log.e(TAG, "Could not add overlay", it)
            ServiceState.lastError = "Overlay could not be displayed. Check overlay permission."
            stopEverything()
        }
    }

    private fun rebuildOverlay() {
        val active = repository.active()
        if (active == null) {
            stopEverything()
            return
        }
        if (active.id != character?.id) {
            removeOverlay()
            showOverlay()
            return
        }
        sizePx = dp(active.sizeDp * settings.sizeScale)
        val v = view ?: return
        val p = params ?: return
        p.width = sizePx
        p.height = sizePx
        val metrics = windowManager.currentWindowMetrics.bounds
        movement?.setViewport(metrics.width(), metrics.height(), sizePx.toFloat())
        v.effect = settings.effect
        v.tintColor = settings.tintColor
        runCatching { windowManager.updateViewLayout(v, p) }
        v.requestLayout()
        v.invalidate()
    }

    private fun loadAnimation(active: Character) {
        decoder.execute {
            val loaded = (application as FloatingFriendsApp).animationFactory.create(active)
            handler.post {
                if (character?.id != active.id) {
                    loaded?.recycle()
                    return@post
                }
                player = loaded
                view?.player = loaded
                if (loaded == null) {
                    ServiceState.lastError = "Could not load ${active.name}'s animation."
                }
            }
        }
    }

    private fun attachGestures(v: CharacterView, engine: MovementEngine, p: WindowManager.LayoutParams) {
        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean {
                isDragging = false
                dismissPopup()
                return true
            }

            override fun onScroll(
                e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float
            ): Boolean {
                isDragging = true
                val metrics = windowManager.currentWindowMetrics.bounds
                p.x = (p.x - distanceX).toInt().coerceIn(0, (metrics.width() - sizePx).coerceAtLeast(0))
                p.y = (p.y - distanceY).toInt().coerceIn(0, (metrics.height() - sizePx).coerceAtLeast(0))
                runCatching { windowManager.updateViewLayout(v, p) }
                return true
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                engine.hop()
                v.restartAnimation()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                engine.spin()
                v.restartAnimation()
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                showQuickMenu(v)
            }
        })

        v.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                if (isDragging) {
                    savePosition(p)
                }
                isDragging = false
                movement?.placeAt(p.x + sizePx / 2f, p.y + sizePx / 2f)
                lastFrameNanos = 0L
            }
            detector.onTouchEvent(event)
            true
        }
    }

    private fun savePosition(p: WindowManager.LayoutParams) {
        settings.lastX = p.x
        settings.lastY = p.y
    }

    private fun showQuickMenu(anchor: View) {
        dismissPopup()
        val density = resources.displayMetrics.density
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = 22f * density
                setColor(if (isNight()) 0xFF241B3A.toInt() else Color.WHITE)
                setStroke(dp(1), 0x337C5CFF)
            }
            elevation = dp(10).toFloat()
        }
        fun item(label: String, onClick: () -> Unit) {
            val row = TextView(this).apply {
                text = label
                textSize = 15f
                setTextColor(if (isNight()) 0xFFF3EEFF.toInt() else 0xFF241B3A.toInt())
                setPadding(dp(16), dp(12), dp(16), dp(12))
                isClickable = true
                setOnClickListener {
                    onClick()
                    dismissPopup()
                }
            }
            panel.addView(row)
        }
        item("Customize friend") {
            startActivity(Intent(this, CharacterDetailActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(CharacterDetailActivity.EXTRA_ID, character?.id))
        }
        item("Change friend") {
            startActivity(Intent(this, LibraryActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        item("Open app") {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        item("Stop floating") { stopEverything() }

        val popup = PopupWindow(
            panel,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(GradientDrawable().apply { setColor(Color.TRANSPARENT) })
            elevation = dp(12).toFloat()
        }
        runCatching { popup.showAsDropDown(anchor, dp(8), -dp(24)) }
        this.popup = popup
    }

    private fun dismissPopup() {
        runCatching { popup?.dismiss() }
        popup = null
    }

    private fun startTicker() {
        if (isTicking) return
        isTicking = true
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun stopTicker() {
        isTicking = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    private fun registerScreenReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        screenOn = false
                        stopTicker()
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        screenOn = true
                        if (view != null) startTicker()
                    }
                }
            }
        }
        screenReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun buildNotification(title: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, FloatingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText("Tap to open Floating Friends")
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.notification_stop), stop)
            .build()
    }

    private fun createChannel() {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel_name), NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                    description = "Keeps your floating friend running"
                }
            )
        }
    }

    private fun removeOverlay() {
        stopTicker()
        view?.let { v ->
            runCatching { windowManager.removeView(v) }
            v.player = null
        }
        view = null
        params = null
        movement = null
        player?.recycle()
        player = null
        ServiceState.running = false
    }

    private fun stopEverything() {
        settings.overlayRequested = false
        params?.let { savePosition(it) }
        removeOverlay()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        removeOverlay()
        dismissPopup()
        screenReceiver?.let { runCatching { unregisterReceiver(it) } }
        screenReceiver = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        ServiceState.running = false
        super.onDestroy()
    }

    private fun isNight(): Boolean =
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val TAG = "FloatingService"
        private const val CHANNEL_ID = "floating_friend"
        private const val NOTIFICATION_ID = 42
        const val ACTION_START = "com.floatingfriends.action.START"
        const val ACTION_STOP = "com.floatingfriends.action.STOP"
        const val ACTION_REFRESH = "com.floatingfriends.action.REFRESH"

        fun start(context: Context) {
            val intent = Intent(context, FloatingService::class.java).setAction(ACTION_START)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, FloatingService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }

        fun refresh(context: Context) {
            if (!ServiceState.running) return
            val intent = Intent(context, FloatingService::class.java).setAction(ACTION_REFRESH)
            runCatching { context.startService(intent) }
        }
    }
}
