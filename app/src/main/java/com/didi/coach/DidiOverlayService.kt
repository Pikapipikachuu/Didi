package com.didi.coach

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class DidiOverlayService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var windowManager: WindowManager
    private var hudWebView: WebView? = null
    private var hudReady = false
    private var voiceEnabled = true

    private var bubbleView: TextView? = null
    private var overlayView: HighlightOverlayView? = null
    private var captureManager: ScreenCaptureManager? = null
    private var mentorClient: GeminiMentorClient? = null
    private var watchJob: Job? = null
    private var goal: String = "Pika Edit me code run aur edit karna"

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startForegroundNotification()
        mountOverlay()
        mountCozyHud()
        mountBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val apiKey = intent?.getStringExtra("api_key").orEmpty()
        goal = intent?.getStringExtra("goal") ?: goal
        val resultCode = intent?.getIntExtra("result_code", 0) ?: 0
        val data = intent?.getParcelableExtra<Intent>("data")

        if (apiKey.isNotBlank()) {
            mentorClient = GeminiMentorClient(apiKey)
        }
        if (resultCode != 0 && data != null) {
            captureManager?.stop()
            captureManager = ScreenCaptureManager(this, resultCode, data).also { it.start() }
            startWatchLoop()
        }
        return START_STICKY
    }

    private fun startWatchLoop() {
        watchJob?.cancel()
        watchJob = scope.launch {
            while (isActive) {
                delay(1400L)
                val client = mentorClient ?: continue
                val cap = captureManager ?: continue
                val b64 = withContext(Dispatchers.IO) { cap.captureJpegBase64IfChanged() } ?: continue
                val advice = runCatching {
                    withContext(Dispatchers.IO) { client.askNextStep(b64, goal) }
                }.getOrNull() ?: continue

                overlayView?.flash(advice.x, advice.y, advice.say, advice.mistake)
                pushGuidanceToHud(advice)
            }
        }
    }

    private fun mountOverlay() {
        val view = HighlightOverlayView(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        windowManager.addView(view, params)
        overlayView = view
    }

    private fun mountBubble() {
        val bubble = TextView(this).apply {
            text = "Didi"
            setPadding(36, 22, 36, 22)
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFFE06D9F.toInt())
            setOnClickListener {
                watchJob?.cancel()
                startWatchLoop()
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            y = 320
        }
        windowManager.addView(bubble, params)
        bubbleView = bubble
    }

    private fun startForegroundNotification() {
        val channelId = "didi_watch_channel"
        val mgr = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        mgr.createNotificationChannel(
            NotificationChannel(channelId, "Didi Screen Watch", NotificationManager.IMPORTANCE_LOW)
        )
        val notif = Notification.Builder(this, channelId)
            .setContentTitle("Didi saath baithi hai")
            .setContentText("Screen watch active")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        startForeground(101, notif)
    }

    private fun mountCozyHud() {
        val wv = WebView(this).apply {
            setBackgroundColor(0x00000000)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            addJavascriptInterface(object {
                @JavascriptInterface
                fun setVoice(enabled: Boolean) {
                    voiceEnabled = enabled
                }
            }, "DidiBridge")
            loadUrl("file:///android_asset/didi_cozy.html")
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 24
        }

        windowManager.addView(wv, params)
        hudWebView = wv
        hudReady = true
    }

    private fun pushGuidanceToHud(advice: DidiAdvice) {
        if (!hudReady) return
        val payload = org.json.JSONObject()
            .put("say", advice.say)
            .put("mistake", advice.mistake)
            .put("goal", goal)
        if (advice.x != null) payload.put("x", advice.x.toDouble())
        if (advice.y != null) payload.put("y", advice.y.toDouble())

        hudWebView?.post {
            hudWebView?.evaluateJavascript(
                "window.renderDidiGuidance && window.renderDidiGuidance(${payload});",
                null
            )
        }
    }

    override fun onDestroy() {
        watchJob?.cancel()
        captureManager?.stop()
        bubbleView?.let { windowManager.removeView(it) }
        hudWebView?.let {
            it.stopLoading()
            it.destroy()
            windowManager.removeView(it)
        }
        overlayView?.let { windowManager.removeView(it) }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
