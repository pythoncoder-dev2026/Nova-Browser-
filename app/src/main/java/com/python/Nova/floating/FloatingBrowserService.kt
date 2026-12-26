package com.python.Nova.floating

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.python.Nova.R
import com.python.Nova.browser.UrlUtils
import com.python.Nova.model.NOVA_HOME_URL

/**
 * Floating overlay browser window using SYSTEM_ALERT_WINDOW.
 * Supports drag, corner resize, minimise-to-bubble, maximise/restore, URL entry, and close.
 */
class FloatingBrowserService : Service() {

    private var windowManager: WindowManager? = null
    private var rootContainer: FrameLayout? = null
    private var panelView: LinearLayout? = null
    private var bubbleView: FrameLayout? = null
    private var webView: WebView? = null
    private var urlBarText: TextView? = null
    private var params: WindowManager.LayoutParams? = null

    private var isMinimized = false
    private var isMaximized = false
    private var savedWidth = 0
    private var savedHeight = 0
    private var savedX = 0
    private var savedY = 0
    private var initialUrl: String = "https://www.google.com"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CLOSE) {
            stopSelf()
            return START_NOT_STICKY
        }
        val passed = intent?.getStringExtra(EXTRA_URL).orEmpty()
        val resolvedUrl = if (passed.isBlank() || passed == NOVA_HOME_URL || !UrlUtils.isSafeNavigableUrl(passed)) {
            "https://www.google.com"
        } else {
            passed
        }
        initialUrl = resolvedUrl

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundCompat()

        if (rootContainer == null) {
            createOverlayWindow(resolvedUrl)
        } else {
            if (isMinimized) restoreFromBubble()
            webView?.loadUrl(resolvedUrl)
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Floating Browser Window",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
        val closeIntent = Intent(this, FloatingBrowserService::class.java).apply { action = ACTION_CLOSE }
        val closePending = PendingIntent.getService(
            this,
            901,
            closeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Nova Floating Window")
            .setContentText("Tap Close to dismiss the floating browser.")
            .setOngoing(true)
            .addAction(0, "Close", closePending)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun createOverlayWindow(startUrl: String) {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val metrics = resources.displayMetrics
        val defaultWidth = (metrics.widthPixels * 0.86f).toInt().coerceIn(dp(260), dp(520))
        val defaultHeight = (metrics.heightPixels * 0.56f).toInt().coerceIn(dp(280), dp(720))
        savedWidth = defaultWidth
        savedHeight = defaultHeight
        savedX = ((metrics.widthPixels - defaultWidth) / 2).coerceAtLeast(0)
        savedY = (metrics.heightPixels * 0.14f).toInt().coerceAtLeast(dp(32))

        val lp = WindowManager.LayoutParams(
            defaultWidth,
            defaultHeight,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = savedX
            y = savedY
        }
        params = lp

        val root = FrameLayout(this)

        // Expanded floating browser panel
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            elevation = dp(10).toFloat()
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF141822"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#FF2E384D"))
            }
            clipToOutline = true
        }

        // Draggable header bar
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#FF1C2230"))
            setPadding(dp(8), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(44)
            )
        }

        val dragLabel = TextView(this).apply {
            text = UrlUtils.displayHost(startUrl).ifBlank { "Nova" }
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(4)
            }
        }
        urlBarText = dragLabel

        fun makeHeaderBtn(label: String, desc: String, onClick: () -> Unit): TextView =
            TextView(this).apply {
                text = label
                contentDescription = desc
                setTextColor(Color.WHITE)
                textSize = 15f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#22FFFFFF"))
                }
                setOnClickListener { onClick() }
            }

        val btnBack = makeHeaderBtn("‹", "Back") {
            if (webView?.canGoBack() == true) webView?.goBack()
        }
        val btnReload = makeHeaderBtn("↻", "Reload") {
            webView?.reload()
        }
        val btnMin = makeHeaderBtn("—", "Minimise") {
            minimizeToBubble()
        }
        val btnMax = makeHeaderBtn("□", "Maximise or restore") {
            toggleMaximize()
        }
        val btnClose = makeHeaderBtn("✕", "Close") {
            stopSelf()
        }

        header.addView(dragLabel)
        header.addView(btnBack)
        header.addView(btnReload)
        header.addView(btnMin)
        header.addView(btnMax)
        header.addView(btnClose)

        // Drag support on header
        var dragStartX = 0
        var dragStartY = 0
        var touchStartX = 0f
        var touchStartY = 0f
        header.setOnTouchListener { _, event ->
            val p = params ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartX = p.x
                    dragStartY = p.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!isMaximized) {
                        p.x = (dragStartX + (event.rawX - touchStartX).toInt()).coerceAtLeast(0)
                        p.y = (dragStartY + (event.rawY - touchStartY).toInt()).coerceAtLeast(0)
                        runCatching { wm.updateViewLayout(root, p) }
                    }
                    true
                }
                else -> false
            }
        }

        // Quick URL bar inside floating panel
        val urlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#FF181D29"))
            setPadding(dp(8), dp(4), dp(8), dp(6))
        }
        val urlInput = EditText(this).apply {
            setText(startUrl)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#88A0B2C8"))
            hint = "Enter URL or search"
            textSize = 12f
            isSingleLine = true
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF0F131C"))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f)
        }
        val goBtn = TextView(this).apply {
            text = "Go"
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF3B82F6"))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34)).apply {
                marginStart = dp(6)
            }
            setOnClickListener {
                val target = UrlUtils.resolveInput(urlInput.text.toString(), com.python.Nova.model.SearchEngine.GOOGLE)
                if (UrlUtils.isSafeNavigableUrl(target)) {
                    webView?.loadUrl(target)
                }
            }
        }
        urlRow.addView(urlInput)
        urlRow.addView(goBtn)

        // WebView container + bottom-right resize handle
        val contentFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val wv = WebView(this).apply {
            setLayerType(View.LAYER_TYPE_NONE, null)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.loadsImagesAutomatically = true
            settings.blockNetworkImage = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            CookieManager.getInstance().setAcceptCookie(true)
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    val safe = url.orEmpty()
                    if (safe.isNotBlank()) {
                        urlBarText?.text = UrlUtils.displayHost(safe).ifBlank { "Nova" }
                        urlInput.setText(safe)
                    }
                }
            }
            loadUrl(startUrl)
        }
        webView = wv

        val resizeHandle = TextView(this).apply {
            text = "◢"
            contentDescription = "Resize floating window"
            setTextColor(Color.parseColor("#CCFFFFFF"))
            textSize = 14f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#66000000"))
                cornerRadius = dp(8).toFloat()
            }
            layoutParams = FrameLayout.LayoutParams(dp(32), dp(32), Gravity.BOTTOM or Gravity.END).apply {
                setMargins(0, 0, dp(4), dp(4))
            }
        }
        var resizeStartW = 0
        var resizeStartH = 0
        var resizeTouchX = 0f
        var resizeTouchY = 0f
        resizeHandle.setOnTouchListener { _, event ->
            val p = params ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    isMaximized = false
                    resizeStartW = p.width
                    resizeStartH = p.height
                    resizeTouchX = event.rawX
                    resizeTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val maxW = resources.displayMetrics.widthPixels
                    val maxH = resources.displayMetrics.heightPixels
                    p.width = (resizeStartW + (event.rawX - resizeTouchX).toInt()).coerceIn(dp(220), maxW)
                    p.height = (resizeStartH + (event.rawY - resizeTouchY).toInt()).coerceIn(dp(220), maxH)
                    savedWidth = p.width
                    savedHeight = p.height
                    runCatching { wm.updateViewLayout(root, p) }
                    true
                }
                else -> false
            }
        }

        contentFrame.addView(
            wv,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        contentFrame.addView(resizeHandle)

        panel.addView(header)
        panel.addView(urlRow)
        panel.addView(contentFrame)

        // Minimised floating bubble
        val bubble = FrameLayout(this).apply {
            visibility = View.GONE
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FF1C2230"))
                setStroke(dp(2), Color.parseColor("#FF3B82F6"))
            }
            val icon = ImageView(this@FloatingBrowserService).apply {
                setImageResource(R.mipmap.ic_launcher)
                layoutParams = FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER)
                contentDescription = "Restore floating window"
            }
            addView(icon)
        }

        var bubbleMoved = false
        var bubbleStartX = 0
        var bubbleStartY = 0
        var bubbleTouchX = 0f
        var bubbleTouchY = 0f
        bubble.setOnTouchListener { _, event ->
            val p = params ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    bubbleMoved = false
                    bubbleStartX = p.x
                    bubbleStartY = p.y
                    bubbleTouchX = event.rawX
                    bubbleTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - bubbleTouchX).toInt()
                    val dy = (event.rawY - bubbleTouchY).toInt()
                    if (kotlin.math.abs(dx) > dp(6) || kotlin.math.abs(dy) > dp(6)) {
                        bubbleMoved = true
                    }
                    p.x = (bubbleStartX + dx).coerceAtLeast(0)
                    p.y = (bubbleStartY + dy).coerceAtLeast(0)
                    runCatching { wm.updateViewLayout(root, p) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!bubbleMoved) restoreFromBubble()
                    true
                }
                else -> false
            }
        }

        root.addView(panel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        root.addView(bubble, FrameLayout.LayoutParams(dp(56), dp(56)))

        rootContainer = root
        panelView = panel
        bubbleView = bubble

        runCatching { wm.addView(root, lp) }
    }

    private fun minimizeToBubble() {
        val p = params ?: return
        val wm = windowManager ?: return
        val root = rootContainer ?: return
        if (!isMaximized) {
            savedWidth = p.width
            savedHeight = p.height
            savedX = p.x
            savedY = p.y
        }
        isMinimized = true
        panelView?.visibility = View.GONE
        bubbleView?.visibility = View.VISIBLE
        p.width = dp(56)
        p.height = dp(56)
        p.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        runCatching { wm.updateViewLayout(root, p) }
    }

    private fun restoreFromBubble() {
        val p = params ?: return
        val wm = windowManager ?: return
        val root = rootContainer ?: return
        isMinimized = false
        bubbleView?.visibility = View.GONE
        panelView?.visibility = View.VISIBLE
        if (isMaximized) {
            val dm = resources.displayMetrics
            p.width = dm.widthPixels - dp(8)
            p.height = (dm.heightPixels * 0.88f).toInt()
            p.x = dp(4)
            p.y = dp(24)
        } else {
            p.width = savedWidth
            p.height = savedHeight
            p.x = savedX
            p.y = savedY
        }
        p.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        runCatching { wm.updateViewLayout(root, p) }
    }

    private fun toggleMaximize() {
        val p = params ?: return
        val wm = windowManager ?: return
        val root = rootContainer ?: return
        if (isMinimized) restoreFromBubble()
        if (!isMaximized) {
            savedWidth = p.width
            savedHeight = p.height
            savedX = p.x
            savedY = p.y
            isMaximized = true
            val dm = resources.displayMetrics
            p.width = dm.widthPixels - dp(8)
            p.height = (dm.heightPixels * 0.88f).toInt()
            p.x = dp(4)
            p.y = dp(24)
        } else {
            isMaximized = false
            p.width = savedWidth
            p.height = savedHeight
            p.x = savedX
            p.y = savedY
        }
        runCatching { wm.updateViewLayout(root, p) }
    }

    override fun onDestroy() {
        runCatching {
            webView?.stopLoading()
            webView?.destroy()
        }
        webView = null
        rootContainer?.let { runCatching { windowManager?.removeView(it) } }
        rootContainer = null
        panelView = null
        bubbleView = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "nova_floating_window"
        private const val NOTIF_ID = 4421
        const val EXTRA_URL = "extra_url"
        const val ACTION_CLOSE = "com.python.Nova.FLOATING_CLOSE"

        fun start(context: Context, url: String) {
            val intent = Intent(context, FloatingBrowserService::class.java).apply {
                putExtra(EXTRA_URL, url)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
