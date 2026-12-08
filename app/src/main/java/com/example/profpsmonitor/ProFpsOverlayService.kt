package com.example.profpsmonitor

import android.app.*
import android.content.*
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.*
import android.view.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class ProFpsOverlayService : Service(), Choreographer.FrameCallback {

    companion object {
        const val ACTION_TOGGLE_LOCK = "com.example.profpsmonitor.TOGGLE_LOCK"
        const val ACTION_STOP_SERVICE = "com.example.profpsmonitor.STOP_SERVICE"
        const val ACTION_UPDATE_CONFIG = "com.example.profpsmonitor.UPDATE_CONFIG"
        var isServiceRunning = false
    }

    private lateinit var windowManager: WindowManager
    private lateinit var displayManager: DisplayManager
    private lateinit var activityManager: ActivityManager
    private lateinit var hudView: HudOverlayView
    private lateinit var layoutParams: WindowManager.LayoutParams
    private lateinit var prefs: SharedPreferences

    private var isRunning = false
    private var isTouchLocked = false

    private var lastFrameNanos = 0L
    private var lastUpdateNanos = 0L
    private val frameIntervalsMs = ArrayList<Float>(240)
    private var jankCounter = 0
    private var updateIntervalNanos = 500_000_000L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        prefs = getSharedPreferences("fps_prefs", Context.MODE_PRIVATE)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

        setupOverlay()
        loadConfig()
        startForegroundNotification()
        startMonitoring()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_LOCK -> toggleTouchLock()
            ACTION_STOP_SERVICE -> stopSelf()
            ACTION_UPDATE_CONFIG -> loadConfig()
        }
        return START_STICKY
    }

    private fun loadConfig() {
        val intervalMs = prefs.getInt("update_interval_ms", 500)
        updateIntervalNanos = intervalMs * 1_000_000L
        hudView.textScale = prefs.getFloat("text_scale", 1.0f)
        hudView.bgAlpha = prefs.getInt("bg_alpha", 200)
        hudView.isExpanded = prefs.getBoolean("is_expanded", true)
        hudView.requestLayout()
        if (hudView.isAttachedToWindow) {
            windowManager.updateViewLayout(hudView, layoutParams)
        }
    }

    private fun setupOverlay() {
        hudView = HudOverlayView(this)

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt("pos_x", 40)
            y = prefs.getInt("pos_y", 120)
        }

        hudView.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var isDragging = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                if (isTouchLocked) return false
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = layoutParams.x
                        startY = layoutParams.y
                        touchX = event.rawX
                        touchY = event.rawY
                        isDragging = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - touchX).toInt()
                        val dy = (event.rawY - touchY).toInt()
                        if (abs(dx) > 10 || abs(dy) > 10) isDragging = true
                        layoutParams.x = startX + dx
                        layoutParams.y = startY + dy
                        windowManager.updateViewLayout(hudView, layoutParams)
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!isDragging) {
                            hudView.isExpanded = !hudView.isExpanded
                            prefs.edit().putBoolean("is_expanded", hudView.isExpanded).apply()
                            hudView.requestLayout()
                            windowManager.updateViewLayout(hudView, layoutParams)
                        } else {
                            prefs.edit()
                                .putInt("pos_x", layoutParams.x)
                                .putInt("pos_y", layoutParams.y)
                                .apply()
                        }
                        return true
                    }
                }
                return false
            }
        })

        windowManager.addView(hudView, layoutParams)
    }

    private fun toggleTouchLock() {
        isTouchLocked = !isTouchLocked
        layoutParams.flags = if (isTouchLocked) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        windowManager.updateViewLayout(hudView, layoutParams)
        startForegroundNotification()
    }

    private fun startMonitoring() {
        isRunning = true
        val now = System.nanoTime()
        lastFrameNanos = now
        lastUpdateNanos = now
        updateSystemMetrics()
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!isRunning) return

        val deltaNanos = frameTimeNanos - lastFrameNanos
        lastFrameNanos = frameTimeNanos

        if (deltaNanos > 0) {
            val frameMs = deltaNanos / 1_000_000f
            frameIntervalsMs.add(frameMs)

            val expectedMs = 1000f / max(hudView.refreshRateHz, 60)
            if (frameMs > expectedMs * 1.6f) {
                jankCounter++
            }
        }

        val elapsedSinceUpdate = frameTimeNanos - lastUpdateNanos
        if (elapsedSinceUpdate >= updateIntervalNanos && frameIntervalsMs.isNotEmpty()) {
            val count = frameIntervalsMs.size
            val avgFps = (count * 1_000_000_000L / elapsedSinceUpdate.toFloat()).roundToInt()
            val avgFrameMs = frameIntervalsMs.average().toFloat()

            frameIntervalsMs.sortDescending()
            val worstIndex = max(0, (count * 0.01f).toInt())
            val worstFrameMs = frameIntervalsMs[worstIndex]
            val onePercentLow = if (worstFrameMs > 0) (1000f / worstFrameMs).roundToInt() else avgFps

            hudView.currentFps = avgFps
            hudView.frameTimeMs = avgFrameMs
            hudView.onePercentLowFps = onePercentLow
            hudView.jankCount = jankCounter
            updateSystemMetrics()
            hudView.addFrameTimeSample(avgFrameMs)

            frameIntervalsMs.clear()
            lastUpdateNanos = frameTimeNanos
        }

        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun updateSystemMetrics() {
        val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY)
        hudView.refreshRateHz = display?.refreshRate?.roundToInt() ?: 60

        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        hudView.ramTotalMb = memInfo.totalMem / (1024 * 1024)
        hudView.ramUsedMb = (memInfo.totalMem - memInfo.availMem) / (1024 * 1024)

        val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        hudView.batteryTempC = tempTenths / 10f
    }

    private fun startForegroundNotification() {
        val channelId = "pro_fps_hud_channel"
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Pro FPS Telemetry Service",
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }

        val lockIntent = PendingIntent.getService(
            this, 1,
            Intent(this, ProFpsOverlayService::class.java).apply { action = ACTION_TOGGLE_LOCK },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this, 2,
            Intent(this, ProFpsOverlayService::class.java).apply { action = ACTION_STOP_SERVICE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val lockLabel = if (isTouchLocked) "Unlock Touch" else "Lock Touch (Click-Through)"

        val notification = Notification.Builder(this, channelId)
            .setContentTitle("Pro FPS HUD Active")
            .setContentText(if (isTouchLocked) "Touch locked (Click-through enabled)" else "Tap HUD to toggle graph, drag to move")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .addAction(Notification.Action.Builder(null, lockLabel, lockIntent).build())
            .addAction(Notification.Action.Builder(null, "Stop", stopIntent).build())
            .setOngoing(true)
            .build()

        startForeground(101, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        isServiceRunning = false
        Choreographer.getInstance().removeFrameCallback(this)
        if (::hudView.isInitialized && hudView.isAttachedToWindow) {
            windowManager.removeView(hudView)
        }
    }
}
