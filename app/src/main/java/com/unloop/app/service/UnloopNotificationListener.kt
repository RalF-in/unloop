package com.unloop.app.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.unloop.app.UnloopApplication
import java.lang.ref.WeakReference

class UnloopNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instanceRef = WeakReference(this)
        val settings = UnloopApplication.instance.repository.settings.value
        if (settings.focusModeActive && settings.silenceConfig.hideAllNotifications &&
            settings.silenceConfig.dismissIncomingNotifications
        ) {
            clearActiveNonEssentialNotifications()
        }
    }

    override fun onListenerDisconnected() {
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val settings = UnloopApplication.instance.repository.settings.value
        if (!settings.focusModeActive) return
        if (!settings.silenceConfig.hideAllNotifications) return
        if (sbn.packageName == packageName) return

        // If user enabled active dismissal, cancel non-ongoing incoming notifications immediately
        if (settings.silenceConfig.dismissIncomingNotifications && !sbn.isOngoing) {
            runCatching { cancelNotification(sbn.key) }
        }
    }

    private fun clearActiveNonEssentialNotifications() {
        runCatching {
            activeNotifications?.forEach { sbn ->
                if (sbn.packageName != packageName && !sbn.isOngoing) {
                    cancelNotification(sbn.key)
                }
            }
        }
    }

    companion object {
        @Volatile
        private var instanceRef: WeakReference<UnloopNotificationListener>? = null

        fun onFocusModeChanged(active: Boolean) {
            if (!active) return
            val service = instanceRef?.get() ?: return
            val settings = UnloopApplication.instance.repository.settings.value
            if (settings.silenceConfig.hideAllNotifications &&
                settings.silenceConfig.dismissIncomingNotifications
            ) {
                service.clearActiveNonEssentialNotifications()
            }
        }
    }
}
