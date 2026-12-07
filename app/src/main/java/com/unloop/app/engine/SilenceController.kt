package com.unloop.app.engine

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.unloop.app.data.SilenceConfig
import com.unloop.app.data.UnloopRepository

class SilenceController(
    private val context: Context,
    private val repository: UnloopRepository
) {
    private val notificationManager: NotificationManager
        get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun applyFocusSilence(config: SilenceConfig) {
        val nm = notificationManager
        if (!nm.isNotificationPolicyAccessGranted) return
        if (!config.enableDnd) {
            restoreUserSilence()
            return
        }

        // Save user's original DND policy once before modifying
        if (!repository.hasDndBackup()) {
            val currentFilter = nm.currentInterruptionFilter
            val currentPolicy = nm.notificationPolicy
            repository.saveDndBackup(
                interruptionFilter = currentFilter,
                priorityCategories = currentPolicy.priorityCategories,
                priorityCallSenders = currentPolicy.priorityCallSenders,
                priorityMessageSenders = currentPolicy.priorityMessageSenders,
                suppressedVisualEffects = currentPolicy.suppressedVisualEffects
            )
        }

        // If literally everything (calls, messages, alarms, media) is blocked -> Total Silence
        if (config.blockCallsAndMessages && config.blockAlarms && !config.allowMediaAudio) {
            val suppressedEffects = buildSuppressedVisualEffects(config.hideAllNotifications)
            val strictPolicy = NotificationManager.Policy(
                0,
                NotificationManager.Policy.PRIORITY_SENDERS_STARRED,
                NotificationManager.Policy.PRIORITY_SENDERS_STARRED,
                suppressedEffects
            )
            runCatching {
                nm.setNotificationPolicy(strictPolicy)
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
            }
            return
        }

        // Otherwise build a strict Priority Policy allowing ONLY what user opted in to (e.g. Media)
        var priorityCategories = 0
        if (!config.blockCallsAndMessages) {
            priorityCategories = priorityCategories or
                NotificationManager.Policy.PRIORITY_CATEGORY_CALLS or
                NotificationManager.Policy.PRIORITY_CATEGORY_MESSAGES
        }
        if (!config.blockAlarms && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            priorityCategories = priorityCategories or NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS
        }
        if (config.allowMediaAudio && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            priorityCategories = priorityCategories or NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA
        }

        val suppressedEffects = buildSuppressedVisualEffects(config.hideAllNotifications)

        val policy = NotificationManager.Policy(
            priorityCategories,
            NotificationManager.Policy.PRIORITY_SENDERS_STARRED,
            NotificationManager.Policy.PRIORITY_SENDERS_STARRED,
            suppressedEffects
        )

        runCatching {
            nm.setNotificationPolicy(policy)
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        }
    }

    fun restoreUserSilence() {
        val nm = notificationManager
        if (!nm.isNotificationPolicyAccessGranted) return
        val backup = repository.consumeDndBackup() ?: return

        runCatching {
            val restoredPolicy = NotificationManager.Policy(
                backup.priorityCategories,
                backup.priorityCallSenders,
                backup.priorityMessageSenders,
                backup.suppressedVisualEffects
            )
            nm.setNotificationPolicy(restoredPolicy)
            nm.setInterruptionFilter(backup.interruptionFilter)
        }
    }

    private fun buildSuppressedVisualEffects(hideAll: Boolean): Int {
        if (!hideAll) return 0
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            NotificationManager.Policy.SUPPRESSED_EFFECT_FULL_SCREEN_INTENT or
                NotificationManager.Policy.SUPPRESSED_EFFECT_LIGHTS or
                NotificationManager.Policy.SUPPRESSED_EFFECT_PEEK or
                NotificationManager.Policy.SUPPRESSED_EFFECT_STATUS_BAR or
                NotificationManager.Policy.SUPPRESSED_EFFECT_BADGE or
                NotificationManager.Policy.SUPPRESSED_EFFECT_AMBIENT or
                NotificationManager.Policy.SUPPRESSED_EFFECT_NOTIFICATION_LIST
        } else {
            @Suppress("DEPRECATION")
            (NotificationManager.Policy.SUPPRESSED_EFFECT_SCREEN_OFF or
                NotificationManager.Policy.SUPPRESSED_EFFECT_SCREEN_ON)
        }
    }
}
