package com.unloop.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.unloop.app.MainActivity
import com.unloop.app.R
import com.unloop.app.UnloopApplication
import com.unloop.app.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FocusMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickJob: Job? = null
    private var screenReceiverRegistered = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val engine = UnloopApplication.instance.focusEngine
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> engine.onScreenInteractiveChanged(false)
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> engine.onScreenInteractiveChanged(true)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        registerScreenReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopLoopAndSelf()
                return START_NOT_STICKY
            }
            else -> {
                val app = UnloopApplication.instance
                val settings = app.repository.settings.value
                if (!settings.focusModeActive) {
                    stopLoopAndSelf()
                    return START_NOT_STICKY
                }

                startAsForeground(showDot = settings.silenceConfig.showMinimalDot)
                app.silenceController.applyFocusSilence(settings.silenceConfig)
                startTicker()
                return START_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        tickJob?.cancel()
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startAsForeground(showDot: Boolean) {
        val channelId = if (showDot) CHANNEL_DOT else CHANNEL_STEALTH
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_focus_dot)
            .setContentTitle("Focus Mode")
            .setContentText("Active")
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setPriority(if (showDot) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MIN)
            .setContentIntent(pendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startTicker() {
        if (tickJob?.isActive == true) return
        tickJob = serviceScope.launch {
            while (isActive) {
                val app = UnloopApplication.instance
                if (!app.repository.settings.value.focusModeActive) {
                    stopLoopAndSelf()
                    break
                }
                val fallbackPkg = if (!UnloopAccessibilityService.isRunning() &&
                    PermissionHelper.isUsageStatsGranted(this@FocusMonitorService)
                ) {
                    queryRecentForegroundPackage()
                } else {
                    null
                }
                app.focusEngine.onTick(fallbackPkg)
                delay(1000L)
            }
        }
    }

    private fun queryRecentForegroundPackage(): String? {
        return runCatching {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val end = System.currentTimeMillis()
            val begin = end - 15_000L
            val events = usm.queryEvents(begin, end)
            val event = UsageEvents.Event()
            var lastPkg: String? = null
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    lastPkg = event.packageName
                }
            }
            lastPkg
        }.getOrNull()
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }
        screenReceiverRegistered = true
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val dotChannel = NotificationChannel(
            CHANNEL_DOT,
            "Focus Mode Indicator",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Minimal status bar dot while Focus Mode is active"
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }

        val stealthChannel = NotificationChannel(
            CHANNEL_STEALTH,
            "Focus Mode Silent",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Hidden minimal indicator while Focus Mode is active"
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }

        nm.createNotificationChannel(dotChannel)
        nm.createNotificationChannel(stealthChannel)
    }

    private fun stopLoopAndSelf() {
        tickJob?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        const val ACTION_START = "com.unloop.app.action.START_FOCUS"
        const val ACTION_STOP = "com.unloop.app.action.STOP_FOCUS"
        private const val CHANNEL_DOT = "unloop_focus_dot"
        private const val CHANNEL_STEALTH = "unloop_focus_stealth"
        private const val NOTIFICATION_ID = 7001
    }
}
