package com.itus.bountyjoin

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import org.opencv.android.OpenCVLoader

/**
 * Shows the small panel over the game (tier checklist, Start/Stop, status) and runs the screen reader.
 */
class OverlayService : Service() {

    companion object {
        @Volatile
        var running = false
    }

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: Prefs
    private val ui = Handler(Looper.getMainLooper())

    private var projection: MediaProjection? = null
    private var capturer: Capturer? = null
    private var templates: Templates? = null

    private var scanThread: Thread? = null
    @Volatile
    private var stopFlag = false
    @Volatile
    private var working = false

    private lateinit var panel: LinearLayout
    private lateinit var panelParams: WindowManager.LayoutParams
    private lateinit var bubble: TextView
    private lateinit var bubbleParams: WindowManager.LayoutParams
    private lateinit var status: TextView
    private lateinit var startButton: TextView
    private val boxes = HashMap<String, CheckBox>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (running) return START_NOT_STICKY
        val code = intent?.getIntExtra("code", 0) ?: 0
        @Suppress("DEPRECATION")
        val data = intent?.getParcelableExtra<Intent>("data")
        if (data == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, notification())
        }

        if (!OpenCVLoader.initLocal()) {
            stopSelf()
            return START_NOT_STICKY
        }

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = Prefs(this)

        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mediaProjection = manager.getMediaProjection(code, data)
        mediaProjection.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    ui.post {
                        setStatus("Screen capture ended. Start again to scan.", Palette.BAD)
                        stopScan()
                    }
                }
            },
            ui,
        )
        projection = mediaProjection
        capturer = Capturer(this, mediaProjection)

        val loaded = Templates(this)
        loaded.load()
        templates = loaded

        buildPanel()
        running = true
        if (loaded.available().isEmpty() || loaded.join() == null) {
            setStatus("Template images are missing in assets/templates.", Palette.BAD)
        } else {
            setStatus("Open Team Recruitment, then press Start.", Palette.MUTED)
        }
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel("bounty", "Bounty Join", NotificationManager.IMPORTANCE_LOW),
        )
        return Notification.Builder(this, "bounty")
            .setContentTitle("Bounty Join")
            .setContentText("Watching the bounty list.")
            .setSmallIcon(R.mipmap.ic_launcher)
            .build()
    }

    // ------------------------------------------------------------------ panel

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun windowParams(): WindowManager.LayoutParams = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = dp(8)
        y = dp(8)
    }

    private fun pill(label: String, size: Float, color: Int, onTap: () -> Unit): TextView =
        text(label, size, color, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(5), dp(8), dp(5))
            background = box(Palette.EDGE, 6)
            setOnClickListener { onTap() }
        }

    private fun buildPanel() {
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = box(Palette.BG, 12).apply { setStroke(dp(2), Palette.EDGE) }
            setPadding(dp(10), dp(8), dp(10), dp(10))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(
            text("Bounty Join", 14f, Palette.TEXT, true),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        header.addView(pill("–", 13f, Palette.MUTED) { showPanel(false) })
        header.addView(
            pill("✕", 13f, Palette.MUTED) { shutdown() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { marginStart = dp(4) },
        )
        panel.addView(header, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        panel.addView(
            text("Grab these bounties", 11f, Palette.MUTED).apply { setPadding(0, dp(6), 0, dp(2)) },
        )

        // two columns, so all 12 tiers fit in a short panel
        val grid = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val available = templates?.available() ?: emptySet()
        Tiers.all.forEachIndexed { index, tier ->
            val ready = tier.id in available
            val box = CheckBox(this).apply {
                text = if (ready) tier.label else tier.label + " (no image yet)"
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 10f)
                setTextColor(if (ready) Palette.TEXT else Palette.MUTED)
                buttonTintList = ColorStateList.valueOf(Palette.ACCENT)
                isChecked = prefs.isOn(tier.id) && ready
                isEnabled = ready
                setPadding(0, 0, 0, 0)
                setOnCheckedChangeListener { _, checked -> prefs.setOn(tier.id, checked) }
            }
            boxes[tier.id] = box
            (if (index % 2 == 0) left else right).addView(box)
        }
        grid.addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        grid.addView(right, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(grid)

        startButton = text("Start", 14f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(9), dp(8), dp(9))
            background = box(Palette.ACCENT, 8)
            setOnClickListener { toggleScan() }
        }
        panel.addView(
            startButton,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(8) },
        )

        status = text("", 11f, Palette.MUTED).apply {
            setPadding(0, dp(6), 0, 0)
            maxLines = 3
        }
        panel.addView(status)

        panelParams = windowParams().apply { width = dp(290) }
        makeDraggable(header, panelParams, panel)

        bubble = text("BJ", 13f, Palette.TEXT, true).apply {
            gravity = Gravity.CENTER
            background = box(Palette.BG, 12).apply { setStroke(dp(2), Palette.ACCENT) }
            setOnClickListener { showPanel(true) }
        }
        bubbleParams = windowParams().apply {
            width = dp(44)
            height = dp(44)
        }

        windowManager.addView(panel, panelParams)
    }

    /** Drag the panel by its title bar. */
    private fun makeDraggable(handle: View, params: WindowManager.LayoutParams, target: View) {
        var startX = 0f
        var startY = 0f
        var originX = 0
        var originY = 0
        handle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    originX = params.x
                    originY = params.y
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    params.x = originX + (event.rawX - startX).toInt()
                    params.y = originY + (event.rawY - startY).toInt()
                    windowManager.updateViewLayout(target, params)
                    true
                }

                else -> false
            }
        }
    }

    private fun showPanel(show: Boolean) {
        if (show) {
            if (bubble.parent != null) windowManager.removeView(bubble)
            if (panel.parent == null) windowManager.addView(panel, panelParams)
        } else {
            if (panel.parent != null) windowManager.removeView(panel)
            if (bubble.parent == null) windowManager.addView(bubble, bubbleParams)
        }
    }

    private fun setStatus(message: String, color: Int) {
        if (::status.isInitialized) {
            status.text = message
            status.setTextColor(color)
        }
    }

    private fun setRunningUi(on: Boolean) {
        startButton.text = if (on) "Stop" else "Start"
        startButton.background = box(if (on) Palette.STOP else Palette.ACCENT, 8)
    }

    // ------------------------------------------------------------------ scanning

    private fun toggleScan() {
        if (working) {
            stopScan()
            return
        }
        val tapService = TapService.instance
        if (tapService == null) {
            setStatus("Turn on the tap service in Android settings first.", Palette.BAD)
            return
        }
        val reader = capturer ?: run {
            setStatus("Screen capture is not running. Start again.", Palette.BAD)
            return
        }
        val images = templates ?: run {
            setStatus("Template images did not load.", Palette.BAD)
            return
        }
        if (prefs.enabledTiers(this).isEmpty()) {
            setStatus("Tick at least one bounty.", Palette.BAD)
            return
        }
        if (images.join() == null) {
            setStatus("Join button image is missing in assets/templates.", Palette.BAD)
            return
        }

        working = true
        stopFlag = false
        setRunningUi(true)
        setStatus("Starting...", Palette.TEXT)

        val scanner = Scanner(
            this,
            reader,
            images,
            prefs,
            { x, y -> TapService.instance?.tap(x, y) ?: false },
            { message, good -> ui.post { setStatus(message, if (good) Palette.OK else Palette.MUTED) } },
            { stopFlag },
        )

        scanThread = Thread {
            var color = Palette.OK
            var message = "Stopped."
            try {
                scanner.run()
            } catch (e: Stop) {
                message = e.message ?: "Stopped."
                color = Palette.MUTED
            } catch (e: Exception) {
                message = "Stopped by an error: " + e.javaClass.simpleName + " " + (e.message ?: "")
                color = Palette.BAD
            } finally {
                working = false
                ui.post {
                    setRunningUi(false)
                    setStatus(message, color)
                }
            }
        }.also {
            it.isDaemon = true
            it.start()
        }
    }

    private fun stopScan() {
        stopFlag = true
        working = false
        setRunningUi(false)
    }

    private fun shutdown() {
        stopFlag = true
        working = false
        running = false
        try {
            if (panel.parent != null) windowManager.removeView(panel)
        } catch (e: Exception) {
        }
        try {
            if (bubble.parent != null) windowManager.removeView(bubble)
        } catch (e: Exception) {
        }
        capturer?.release()
        templates?.release()
        capturer = null
        templates = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopFlag = true
        working = false
        running = false
        super.onDestroy()
    }
}
