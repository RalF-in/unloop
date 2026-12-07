package com.unloop.app.ui.overlay

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.unloop.app.UnloopApplication
import com.unloop.app.data.formatTimerClock
import com.unloop.app.service.UnloopAccessibilityService

class GlassPillController(private val appContext: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentView: View? = null
    private var currentWm: WindowManager? = null
    private var tickRunnable: Runnable? = null
    private val dismissRunnable = Runnable { dismissInternal() }

    private fun resolveOverlayHost(): Pair<WindowManager, Int>? {
        // Priority 1: TYPE_ACCESSIBILITY_OVERLAY via running AccessibilityService.
        // Works on Android 8-15 with ZERO extra SYSTEM_ALERT_WINDOW permission and ZERO BAL blocks!
        val accService = UnloopAccessibilityService.getServiceInstance()
        if (accService != null) {
            val wm = accService.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            return wm to WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        }

        // Priority 2: TYPE_APPLICATION_OVERLAY if user granted Display Over Other Apps
        if (Settings.canDrawOverlays(appContext)) {
            val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            return wm to type
        }

        return null
    }

    private fun resolveAccentColor(): Int {
        val idx = runCatching {
            UnloopApplication.instance.repository.settings.value.uiConfig.accentIndex
        }.getOrDefault(0)
        return when (idx) {
            1 -> Color.rgb(52, 211, 153)   // Emerald
            2 -> Color.rgb(167, 139, 250)  // Nebula
            3 -> Color.rgb(226, 232, 240)  // Monochrome
            4 -> Color.rgb(251, 191, 36)   // Amber
            else -> Color.rgb(56, 189, 248) // Ice Cyan
        }
    }

    fun showFreezePill(
        packageName: String?,
        appLabel: String,
        remainingSeconds: Int,
        isPreview: Boolean = false
    ) {
        mainHandler.post {
            dismissInternal()
            val host = resolveOverlayHost()
            if (host == null) {
                // Graceful fallback if neither Accessibility nor Overlay permission is active
                Toast.makeText(
                    appContext,
                    "$appLabel paused • ${formatTimerClock(remainingSeconds)}",
                    Toast.LENGTH_SHORT
                ).show()
                return@post
            }

            val (wm, layoutType) = host
            val density = appContext.resources.displayMetrics.density
            val dp = { value: Int -> (value * density).toInt() }
            val accent = resolveAccentColor()

            val bg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(28).toFloat()
                setColor(Color.argb(218, 10, 16, 28))
                setStroke(dp(1), Color.argb(120, Color.red(accent), Color.green(accent), Color.blue(accent)))
            }

            val container = LinearLayout(appContext).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = bg
                setPadding(dp(16), dp(11), dp(18), dp(11))
                elevation = dp(12).toFloat()
                alpha = 0f
                translationY = -dp(20).toFloat()
            }

            val dot = View(appContext).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(accent)
                }
                layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                    marginEnd = dp(10)
                }
            }

            var liveRemaining = remainingSeconds.coerceAtLeast(1)
            val text = TextView(appContext).apply {
                this.text = "$appLabel paused • ${formatTimerClock(liveRemaining)}"
                setTextColor(Color.argb(248, 248, 250, 252))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }

            container.addView(dot)
            container.addView(text)

            val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) WindowManager.LayoutParams.FLAG_BLUR_BEHIND else 0)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutType,
                flags,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(56)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    blurBehindRadius = 24
                }
            }

            val added = addOverlayView(wm, container, params)
            if (!added) {
                Toast.makeText(
                    appContext,
                    "$appLabel paused • ${formatTimerClock(remainingSeconds)}",
                    Toast.LENGTH_SHORT
                ).show()
                return@post
            }

            container.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(220L)
                .start()

            // Live tick text while pill is visible
            val pillTick = object : Runnable {
                override fun run() {
                    if (currentView !== container) return
                    val updatedRem = if (!isPreview && packageName != null) {
                        UnloopApplication.instance.focusEngine
                            .getSnapshotFor(packageName)?.freezeRemainingSeconds
                            ?: (liveRemaining - 1)
                    } else {
                        liveRemaining - 1
                    }
                    liveRemaining = updatedRem.coerceAtLeast(0)
                    text.text = "$appLabel paused • ${formatTimerClock(liveRemaining)}"
                    if (liveRemaining > 0) {
                        mainHandler.postDelayed(this, 1000L)
                    }
                }
            }
            tickRunnable = pillTick
            mainHandler.postDelayed(pillTick, 1000L)

            mainHandler.removeCallbacks(dismissRunnable)
            mainHandler.postDelayed(dismissRunnable, 3200L)
        }
    }

    fun showFrostedOverlay(
        packageName: String?,
        appLabel: String,
        remainingSeconds: Int,
        totalSeconds: Int,
        isPreview: Boolean = false
    ) {
        mainHandler.post {
            dismissInternal()
            val host = resolveOverlayHost()
            if (host == null) {
                // Fallback to translucent Activity if no overlay host is available
                val intent = Intent(appContext, FreezeOverlayActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                    )
                    putExtra(FreezeOverlayActivity.EXTRA_PACKAGE_NAME, packageName.orEmpty())
                    putExtra(FreezeOverlayActivity.EXTRA_APP_LABEL, appLabel)
                    putExtra(FreezeOverlayActivity.EXTRA_FREEZE_REMAINING, remainingSeconds)
                    putExtra(FreezeOverlayActivity.EXTRA_FREEZE_TOTAL, totalSeconds)
                }
                runCatching { appContext.startActivity(intent) }
                return@post
            }

            val (wm, layoutType) = host
            val density = appContext.resources.displayMetrics.density
            val dp = { value: Int -> (value * density).toInt() }
            val accent = resolveAccentColor()

            // Full-screen translucent frosted backdrop
            val root = FrameLayout(appContext).apply {
                setBackgroundColor(Color.argb(176, 5, 9, 18))
                isFocusableInTouchMode = true
                alpha = 0f
                setOnClickListener { dismissInternal() }
                setOnKeyListener { _, keyCode, event ->
                    if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                        dismissInternal()
                        true
                    } else {
                        false
                    }
                }
            }

            // Center frosted glass card
            val cardBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(28).toFloat()
                setColor(Color.argb(214, 14, 21, 37))
                setStroke(dp(1), Color.argb(115, Color.red(accent), Color.green(accent), Color.blue(accent)))
            }

            val card = LinearLayout(appContext).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                background = cardBg
                setPadding(dp(26), dp(28), dp(26), dp(24))
                elevation = dp(16).toFloat()
                // Absorb taps inside card so only outside tap / button dismisses
                setOnClickListener { /* no-op */ }
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.CENTER
                    marginStart = dp(28)
                    marginEnd = dp(28)
                }
            }

            val tagText = TextView(appContext).apply {
                text = if (isPreview) "PREVIEW • FOCUS COOLDOWN" else "FOCUS COOLDOWN"
                setTextColor(accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                letterSpacing = 0.14f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            }
            card.addView(tagText)

            // App icon + name row
            val titleRow = LinearLayout(appContext).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(10)
                }
            }

            val appDrawable = if (!packageName.isNullOrBlank()) {
                runCatching { appContext.packageManager.getApplicationIcon(packageName) }.getOrNull()
            } else null

            if (appDrawable != null) {
                val iconView = ImageView(appContext).apply {
                    setImageDrawable(appDrawable)
                    layoutParams = LinearLayout.LayoutParams(dp(28), dp(28)).apply {
                        marginEnd = dp(10)
                    }
                }
                titleRow.addView(iconView)
            }

            val appTitle = TextView(appContext).apply {
                text = appLabel
                setTextColor(Color.rgb(248, 250, 252))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
            }
            titleRow.addView(appTitle)
            card.addView(titleRow)

            // Circular countdown ring + timer text
            val safeTotal = totalSeconds.coerceAtLeast(1)
            var liveRemaining = remainingSeconds.coerceAtLeast(1)

            val ringBox = FrameLayout(appContext).apply {
                layoutParams = LinearLayout.LayoutParams(dp(168), dp(168)).apply {
                    topMargin = dp(24)
                    bottomMargin = dp(22)
                }
            }

            val ringView = CountdownRingView(appContext, accent).apply {
                progress = (liveRemaining.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val timerColumn = LinearLayout(appContext).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            }

            val timerText = TextView(appContext).apply {
                text = formatTimerClock(liveRemaining)
                setTextColor(Color.rgb(248, 250, 252))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 38f)
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            }

            val subLabel = TextView(appContext).apply {
                text = "remaining"
                setTextColor(Color.argb(175, 148, 163, 184))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            }

            timerColumn.addView(timerText)
            timerColumn.addView(subLabel)
            ringBox.addView(ringView)
            ringBox.addView(timerColumn)
            card.addView(ringBox)

            val hintText = TextView(appContext).apply {
                text = "Take a short breather. Access unlocks automatically when the timer ends."
                setTextColor(Color.argb(200, 203, 213, 225))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(22)
                }
            }
            card.addView(hintText)

            // Return Home glass button
            val btnBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16).toFloat()
                setColor(Color.argb(60, Color.red(accent), Color.green(accent), Color.blue(accent)))
                setStroke(dp(1), Color.argb(150, Color.red(accent), Color.green(accent), Color.blue(accent)))
            }

            val homeBtn = TextView(appContext).apply {
                text = if (isPreview) "Close Preview" else "Return Home"
                setTextColor(Color.rgb(248, 250, 252))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                background = btnBg
                setPadding(dp(16), dp(14), dp(16), dp(14))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener {
                    dismissInternal()
                    if (!isPreview) {
                        UnloopAccessibilityService.performHomeBounce(appContext)
                    }
                }
            }
            card.addView(homeBtn)
            root.addView(card)

            val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) WindowManager.LayoutParams.FLAG_BLUR_BEHIND else 0)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                layoutType,
                flags,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    blurBehindRadius = 56
                }
            }

            val added = addOverlayView(wm, root, params)
            if (!added) return@post

            root.requestFocus()
            root.animate().alpha(1f).setDuration(200L).start()

            // Live 1-second countdown sync
            val overlayTick = object : Runnable {
                override fun run() {
                    if (currentView !== root) return
                    val nextRem: Int
                    val nextTotal: Int
                    if (!isPreview && packageName != null) {
                        val settings = UnloopApplication.instance.repository.settings.value
                        val snap = UnloopApplication.instance.focusEngine.getSnapshotFor(packageName)
                        if (!settings.focusModeActive || (snap != null && !snap.isFrozen)) {
                            dismissInternal()
                            return
                        }
                        nextRem = snap?.freezeRemainingSeconds ?: (liveRemaining - 1)
                        nextTotal = (snap?.freezeTotalSeconds ?: safeTotal).coerceAtLeast(1)
                    } else {
                        nextRem = liveRemaining - 1
                        nextTotal = safeTotal
                    }

                    liveRemaining = nextRem.coerceAtLeast(0)
                    timerText.text = formatTimerClock(liveRemaining)
                    ringView.progress = (liveRemaining.toFloat() / nextTotal.toFloat()).coerceIn(0f, 1f)

                    if (liveRemaining <= 0) {
                        dismissInternal()
                    } else {
                        mainHandler.postDelayed(this, 1000L)
                    }
                }
            }
            tickRunnable = overlayTick
            mainHandler.postDelayed(overlayTick, 1000L)
        }
    }

    fun dismiss() {
        mainHandler.post { dismissInternal() }
    }

    private fun addOverlayView(
        wm: WindowManager,
        view: View,
        params: WindowManager.LayoutParams
    ): Boolean {
        return runCatching {
            wm.addView(view, params)
            currentView = view
            currentWm = wm
            true
        }.getOrElse {
            // If Accessibility overlay threw for any OEM-specific reason, try Application overlay fallback
            if (params.type == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY &&
                Settings.canDrawOverlays(appContext)
            ) {
                val appWm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                params.type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }
                runCatching {
                    appWm.addView(view, params)
                    currentView = view
                    currentWm = appWm
                    true
                }.getOrDefault(false)
            } else {
                false
            }
        }
    }

    private fun dismissInternal() {
        mainHandler.removeCallbacks(dismissRunnable)
        tickRunnable?.let { mainHandler.removeCallbacks(it) }
        tickRunnable = null

        val view = currentView ?: return
        val wm = currentWm
        currentView = null
        currentWm = null
        if (wm != null) {
            runCatching { wm.removeViewImmediate(view) }
        }
    }

    private class CountdownRingView(context: Context, accentColor: Int) : View(context) {
        var progress: Float = 1f
            set(value) {
                field = value.coerceIn(0f, 1f)
                invalidate()
            }

        private val strokePx = 6f * context.resources.displayMetrics.density
        private val rect = RectF()

        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            color = Color.argb(34, 255, 255, 255)
        }

        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            strokeCap = Paint.Cap.ROUND
            color = accentColor
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val pad = strokePx / 2f + 4f
            rect.set(pad, pad, width - pad, height - pad)
            canvas.drawArc(rect, 0f, 360f, false, trackPaint)
            canvas.drawArc(rect, -90f, 360f * progress, false, arcPaint)
        }
    }
}
