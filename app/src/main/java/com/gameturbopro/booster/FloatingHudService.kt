package com.gameturbopro.booster

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Choreographer
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

class FloatingHudService : Service() {

    companion object {
        const val ACTION_TOGGLE_CROSSHAIR = "com.gameturbopro.booster.TOGGLE_CROSSHAIR"
    }

    private lateinit var windowManager: WindowManager
    private lateinit var hudView: View
    private lateinit var params: WindowManager.LayoutParams

    private var crosshairView: CrosshairView? = null
    private var crosshairActive = false

    private var touchLockView: View? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())

    private var frameCount = 0
    private var lastFpsTimestamp = System.nanoTime()
    private var currentFps = 60
    private var dndEnabled = false

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            frameCount++
            val elapsed = frameTimeNanos - lastFpsTimestamp
            if (elapsed >= 1_000_000_000L) {
                currentFps = ((frameCount * 1_000_000_000L) / elapsed).toInt().coerceIn(1, 144)
                frameCount = 0
                lastFpsTimestamp = frameTimeNanos
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private val telemetryRunnable = object : Runnable {
        override fun run() {
            updateHudStats()
            handler.postDelayed(this, 1500L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        setupOverlayView()
        Choreographer.getInstance().postFrameCallback(frameCallback)
        handler.post(telemetryRunnable)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TOGGLE_CROSSHAIR) {
            toggleCrosshairOverlay()
        }
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "gameturbo_hud_v2"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "GameTurbo Pro V2 HUD",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("GameTurbo Pro V2 نشط")
            .setContentText("شريط الوحش العائم ومؤشر التصويب جاهزان")
            .setSmallIcon(R.drawable.ic_launcher)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(1002, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1002, notification)
        }
    }

    private fun setupOverlayView() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        hudView = LayoutInflater.from(this).inflate(R.layout.layout_floating_hud, null)

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 220
        }

        val orb = hudView.findViewById<LinearLayout>(R.id.hudCollapsedOrb)
        val panel = hudView.findViewById<LinearLayout>(R.id.hudExpandedPanel)
        val btnMinimize = hudView.findViewById<TextView>(R.id.btnMinimizeHud)
        val btnBoost = hudView.findViewById<Button>(R.id.btnHudBoost)
        val btnCrosshair = hudView.findViewById<Button>(R.id.btnHudCrosshair)
        val btnCrosshairStyle = hudView.findViewById<Button>(R.id.btnHudCrosshairStyle)
        val btnTouchLock = hudView.findViewById<Button>(R.id.btnHudTouchLock)
        val btnDnd = hudView.findViewById<Button>(R.id.btnHudDnd)
        val btnClose = hudView.findViewById<Button>(R.id.btnHudClose)

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        orb.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(hudView, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dx = abs(event.rawX - initialTouchX)
                    val dy = abs(event.rawY - initialTouchY)
                    if (dx < 12 && dy < 12) {
                        orb.visibility = View.GONE
                        panel.visibility = View.VISIBLE
                    }
                    true
                }
                else -> false
            }
        }

        btnMinimize.setOnClickListener {
            panel.visibility = View.GONE
            orb.visibility = View.VISIBLE
        }

        btnBoost.setOnClickListener {
            serviceScope.launch {
                val (freed, deepStopped) = withContext(Dispatchers.IO) {
                    SystemBooster.boostRam(this@FloatingHudService)
                }
                val extra = if (deepStopped > 0) " وإغلاق $deepStopped تطبيق" else ""
                Toast.makeText(
                    this@FloatingHudService,
                    "⚡ تم تحرير $freed MB$extra!",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        btnCrosshair.setOnClickListener {
            toggleCrosshairOverlay()
        }

        btnCrosshairStyle.setOnClickListener {
            if (!crosshairActive) {
                toggleCrosshairOverlay()
            } else {
                val label = crosshairView?.cycleStyleAndColor() ?: ""
                Toast.makeText(this, "🎯 نمط المؤشر: $label", Toast.LENGTH_SHORT).show()
            }
        }

        btnTouchLock.setOnClickListener {
            panel.visibility = View.GONE
            orb.visibility = View.VISIBLE
            showTouchLockOverlay()
        }

        btnDnd.setOnClickListener {
            dndEnabled = !dndEnabled
            val ok = SystemBooster.setDoNotDisturb(this, dndEnabled)
            Toast.makeText(
                this,
                if (ok) {
                    if (dndEnabled) "🔕 تم تفعيل عدم الإزعاج" else "🔔 تم إيقاف عدم الإزعاج"
                } else {
                    "يرجى منح صلاحية عدم الإزعاج من التطبيق"
                },
                Toast.LENGTH_SHORT
            ).show()
        }

        btnClose.setOnClickListener {
            stopSelf()
        }

        windowManager.addView(hudView, params)
    }

    private fun toggleCrosshairOverlay() {
        if (crosshairActive) {
            removeCrosshairOverlay()
            Toast.makeText(this, "🎯 تم إخفاء مؤشر التصويب", Toast.LENGTH_SHORT).show()
        } else {
            val view = CrosshairView(this)
            val chParams = WindowManager.LayoutParams(
                140,
                140,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }
            windowManager.addView(view, chParams)
            crosshairView = view
            crosshairActive = true
            Toast.makeText(this, "🎯 تم تفعيل مؤشر التصويب في منتصف الشاشة", Toast.LENGTH_SHORT).show()
        }
    }

    private fun removeCrosshairOverlay() {
        crosshairView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        crosshairView = null
        crosshairActive = false
    }

    private fun showTouchLockOverlay() {
        if (touchLockView != null) return
        val lockView = LayoutInflater.from(this).inflate(R.layout.layout_touch_lock, null)
        val lockParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        val btnUnlock = lockView.findViewById<Button>(R.id.btnUnlockScreen)
        btnUnlock.setOnLongClickListener {
            removeTouchLockOverlay()
            Toast.makeText(this, "🔓 تم فتح قفل اللمس", Toast.LENGTH_SHORT).show()
            true
        }
        btnUnlock.setOnClickListener {
            Toast.makeText(this, "استمر بالضغط على الزر لفتح القفل", Toast.LENGTH_SHORT).show()
        }
        windowManager.addView(lockView, lockParams)
        touchLockView = lockView
    }

    private fun removeTouchLockOverlay() {
        touchLockView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        touchLockView = null
    }

    private fun updateHudStats() {
        val tvOrbFps = hudView.findViewById<TextView>(R.id.tvOrbFps)
        val tvHudFps = hudView.findViewById<TextView>(R.id.tvHudFps)
        val tvHudTemp = hudView.findViewById<TextView>(R.id.tvHudTemp)
        val tvHudRamFree = hudView.findViewById<TextView>(R.id.tvHudRamFree)
        val tvHudPing = hudView.findViewById<TextView>(R.id.tvHudPing)
        val tvHudJitter = hudView.findViewById<TextView>(R.id.tvHudJitter)

        val bat = SystemBooster.getBatteryStats(this)
        val ram = SystemBooster.getRamStats(this)

        tvOrbFps.text = "$currentFps"
        tvHudFps.text = "$currentFps FPS"
        tvHudTemp.text = "${bat.tempCelsius}°C"
        tvHudRamFree.text = String.format("RAM: %.1fG", ram.availableMb / 1024f)

        serviceScope.launch {
            val net = withContext(Dispatchers.IO) { SystemBooster.measureNetworkTelemetry() }
            if (net.pingMs > 0) {
                tvHudPing.text = "${net.pingMs} ms"
                tvHudJitter.text = "J: ${net.jitterMs}ms"
            } else {
                tvHudPing.text = "Offline"
                tvHudJitter.text = "J: --"
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        handler.removeCallbacks(telemetryRunnable)
        serviceScope.cancel()
        removeCrosshairOverlay()
        removeTouchLockOverlay()
        if (::hudView.isInitialized) {
            try {
                windowManager.removeView(hudView)
            } catch (_: Exception) {
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
