package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.VoiceAudioEngine
import com.example.data.SocialPlatform
import com.example.data.SocialShareHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

class VoiceEngineService : Service() {

    companion object {
        const val ACTION_START_SERVICE = "com.example.action.START_SERVICE"
        const val ACTION_SHOW_BUBBLE = "com.example.action.SHOW_BUBBLE"
        const val ACTION_HIDE_BUBBLE = "com.example.action.HIDE_BUBBLE"
        const val ACTION_STOP_ALL = "com.example.action.STOP_ALL"

        private const val CHANNEL_ID = "voxlive_engine_channel"
        private const val NOTIFICATION_ID = 4102

        fun startForegroundEngine(context: Context, showBubble: Boolean = false) {
            val intent = Intent(context, VoiceEngineService::class.java).apply {
                action = if (showBubble) ACTION_SHOW_BUBBLE else ACTION_START_SERVICE
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun hideBubble(context: Context) {
            val intent = Intent(context, VoiceEngineService::class.java).apply {
                action = ACTION_HIDE_BUBBLE
            }
            context.startService(intent)
        }

        fun stopAll(context: Context) {
            val intent = Intent(context, VoiceEngineService::class.java).apply {
                action = ACTION_STOP_ALL
            }
            context.startService(intent)
        }
    }

    private lateinit var engine: VoiceAudioEngine
    private lateinit var windowManager: WindowManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null

    private var overlayRoot: View? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var isExpanded = false

    private var bubbleOrbView: TextView? = null
    private var expandedPanel: LinearLayout? = null
    private var presetPillView: TextView? = null
    private var monitorBtnView: TextView? = null
    private var recordBtnView: TextView? = null
    private var shareRowView: LinearLayout? = null
    private var statusLabelView: TextView? = null

    override fun onCreate() {
        super.onCreate()
        engine = VoiceAudioEngine.getInstance(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        observeEngineState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        promoteToForeground()

        when (intent?.action) {
            ACTION_SHOW_BUBBLE -> {
                if (Settings.canDrawOverlays(this)) {
                    showOverlayBubble()
                    engine.setBubbleActive(true)
                }
            }

            ACTION_HIDE_BUBBLE -> {
                removeOverlayBubble()
                engine.setBubbleActive(false)
                if (!engine.state.value.isMonitoring && !engine.state.value.isRecording) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }

            ACTION_STOP_ALL -> {
                engine.stopAll()
                removeOverlayBubble()
                engine.setBubbleActive(false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }

            ACTION_START_SERVICE, null -> Unit
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stateObserverJob?.cancel()
        serviceScope.cancel()
        removeOverlayBubble()
        engine.setBubbleActive(false)
        super.onDestroy()
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    private fun observeEngineState() {
        stateObserverJob?.cancel()
        stateObserverJob = serviceScope.launch {
            engine.state.collect { st ->
                updateNotification(st.isMonitoring, st.isRecording, st.isBubbleActive)
                refreshOverlayViews()
            }
        }
    }

    private fun promoteToForeground() {
        val st = engine.state.value
        val notification = buildNotification(st.isMonitoring, st.isRecording, st.isBubbleActive)
        val micGranted = hasMicPermission()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val fgsType = if (micGranted) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            }
            startForeground(NOTIFICATION_ID, notification, fgsType)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fgsType = if (micGranted) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            }
            startForeground(NOTIFICATION_ID, notification, fgsType)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(monitoring: Boolean, recording: Boolean, bubble: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(monitoring, recording, bubble))
    }

    private fun buildNotification(monitoring: Boolean, recording: Boolean, bubble: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, VoiceEngineService::class.java).apply {
            action = ACTION_STOP_ALL
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusParts = buildList {
            if (recording) add("Recording")
            if (monitoring) add("Live Monitor On")
            if (bubble) add("Floating Bubble")
        }
        val text = if (statusParts.isEmpty()) {
            "Ready for live voice processing"
        } else {
            statusParts.joinToString(" • ")
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title_active))
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(0, getString(R.string.notification_action_stop), stopPending)
            .build()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOverlayBubble() {
        if (overlayRoot != null) {
            refreshOverlayViews()
            return
        }

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(160)
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }

        val orb = TextView(this).apply {
            text = "VOX"
            setTextColor(Color.parseColor("#29E3E3"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            val size = dp(56)
            layoutParams = LinearLayout.LayoutParams(size, size)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E6131826"))
                setStroke(dp(2), Color.parseColor("#29E3E3"))
            }
            elevation = dp(8).toFloat()
        }

        val panel = buildExpandedPanel()
        panel.visibility = View.GONE

        orb.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var moved = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                val metrics = resources.displayMetrics
                val maxX = (metrics.widthPixels - dp(64)).coerceAtLeast(0)
                val maxY = (metrics.heightPixels - dp(96)).coerceAtLeast(0)

                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        moved = false
                        return true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - touchX).toInt()
                        val dy = (event.rawY - touchY).toInt()
                        if (abs(dx) > dp(4) || abs(dy) > dp(4)) {
                            moved = true
                        }
                        params.x = (startX + dx).coerceIn(0, maxX)
                        params.y = (startY + dy).coerceIn(0, maxY)
                        runCatching { windowManager.updateViewLayout(container, params) }
                        return true
                    }

                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            isExpanded = !isExpanded
                            panel.visibility = if (isExpanded) View.VISIBLE else View.GONE
                            refreshOverlayViews()
                        }
                        return true
                    }
                }
                return false
            }
        })

        container.addView(orb)
        container.addView(panel)

        overlayParams = params
        overlayRoot = container
        bubbleOrbView = orb
        expandedPanel = panel

        runCatching {
            windowManager.addView(container, params)
            refreshOverlayViews()
        }
    }

    private fun buildExpandedPanel(): LinearLayout {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(dp(236), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#F2131826"))
                setStroke(dp(1), Color.parseColor("#2F3A56"))
            }
            elevation = dp(10).toFloat()
        }

        val title = TextView(this).apply {
            text = "VoxLive Quick Deck"
            setTextColor(Color.parseColor("#F2F5FA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
        }

        val status = TextView(this).apply {
            text = "Ready"
            setTextColor(Color.parseColor("#9BA6BF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, dp(2), 0, dp(8))
        }
        statusLabelView = status

        val presetBtn = createDeckButton("Preset: Natural Studio", "#1B2236", "#29E3E3").apply {
            setOnClickListener {
                engine.cyclePreset()
                refreshOverlayViews()
            }
        }
        presetPillView = presetBtn

        val monitorBtn = createDeckButton("Live Monitor: OFF", "#1B2236", "#F2F5FA").apply {
            setOnClickListener {
                if (!hasMicPermission()) {
                    statusLabelView?.text = "Grant mic permission in VoxLive"
                    return@setOnClickListener
                }
                promoteToForeground()
                engine.toggleMonitoring()
                refreshOverlayViews()
            }
        }
        monitorBtnView = monitorBtn

        val recordBtn = createDeckButton("Record Clip", "#471C19", "#FF6B57").apply {
            setOnClickListener {
                if (!hasMicPermission()) {
                    statusLabelView?.text = "Grant mic permission in VoxLive"
                    return@setOnClickListener
                }
                promoteToForeground()
                engine.toggleRecording()
                refreshOverlayViews()
            }
        }
        recordBtnView = recordBtn

        val shareRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
        }

        val waShareBtn = createDeckButton("WhatsApp", "#0D3828", "#38E8A2").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
                bottomMargin = dp(6)
            }
            setOnClickListener {
                val clip = engine.state.value.lastSavedRecording
                if (clip != null) {
                    SocialShareHelper.shareRecording(this@VoiceEngineService, clip, SocialPlatform.WHATSAPP)
                }
            }
        }

        val allShareBtn = createDeckButton("Share", "#0B3A42", "#29E3E3").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                bottomMargin = dp(6)
            }
            setOnClickListener {
                val clip = engine.state.value.lastSavedRecording
                if (clip != null) {
                    SocialShareHelper.shareRecording(this@VoiceEngineService, clip, SocialPlatform.SYSTEM)
                }
            }
        }
        shareRow.addView(waShareBtn)
        shareRow.addView(allShareBtn)
        shareRowView = shareRow

        val footerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, 0)
        }

        val openBtn = createDeckButton("Open App", "#242D45", "#F2F5FA").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener {
                val launch = Intent(this@VoiceEngineService, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                startActivity(launch)
            }
        }

        val hideBtn = createDeckButton("Hide", "#242D45", "#9BA6BF").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                isExpanded = false
                removeOverlayBubble()
                engine.setBubbleActive(false)
                if (!engine.state.value.isMonitoring && !engine.state.value.isRecording) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }

        footerRow.addView(openBtn)
        footerRow.addView(hideBtn)

        panel.addView(title)
        panel.addView(status)
        panel.addView(presetBtn)
        panel.addView(monitorBtn)
        panel.addView(recordBtn)
        panel.addView(shareRow)
        panel.addView(footerRow)
        return panel
    }

    private fun createDeckButton(label: String, bgHex: String, fgHex: String): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.parseColor(fgHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor(bgHex))
            }
        }
    }

    private fun refreshOverlayViews() {
        val st = engine.state.value
        val orb = bubbleOrbView ?: return

        val orbBg = orb.background as? GradientDrawable
        when {
            st.isRecording -> {
                orb.text = "REC"
                orb.setTextColor(Color.parseColor("#FF6B57"))
                orbBg?.setStroke(dp(2), Color.parseColor("#FF6B57"))
            }
            st.isMonitoring -> {
                orb.text = "LIVE"
                orb.setTextColor(Color.parseColor("#38E8A2"))
                orbBg?.setStroke(dp(2), Color.parseColor("#38E8A2"))
            }
            else -> {
                orb.text = "VOX"
                orb.setTextColor(Color.parseColor("#29E3E3"))
                orbBg?.setStroke(dp(2), Color.parseColor("#29E3E3"))
            }
        }

        presetPillView?.text = "Preset: ${st.activeParams.presetName} (Tap)"
        monitorBtnView?.text = if (st.isMonitoring) "Live Monitor: ON" else "Live Monitor: OFF"
        recordBtnView?.text = if (st.isRecording) {
            val sec = st.recordingDurationMs / 1000
            "Stop Rec (${sec}s)"
        } else {
            "Record Clip"
        }

        statusLabelView?.text = when {
            st.errorMessage != null -> st.errorMessage
            st.isRecording && st.isMonitoring -> "Live + Recording • ~${st.estimatedLatencyMs} ms"
            st.isRecording -> "Recording processed clip..."
            st.isMonitoring -> "Live Monitor Active • ~${st.estimatedLatencyMs} ms"
            else -> "Tap Record or Live Monitor"
        }

        val hasClip = st.lastSavedRecording != null && !st.isRecording
        shareRowView?.visibility = if (hasClip) View.VISIBLE else View.GONE
    }

    private fun removeOverlayBubble() {
        val root = overlayRoot ?: return
        runCatching { windowManager.removeView(root) }
        overlayRoot = null
        overlayParams = null
        bubbleOrbView = null
        expandedPanel = null
        presetPillView = null
        monitorBtnView = null
        recordBtnView = null
        shareRowView = null
        statusLabelView = null
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }
}
