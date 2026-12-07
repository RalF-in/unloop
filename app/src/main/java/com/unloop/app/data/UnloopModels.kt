package com.unloop.app.data

enum class KickOutMode(val label: String, val description: String) {
    SILENT_BOUNCE(
        "Silent Bounce",
        "Instantly sends you to the Home screen with zero popup or visual changes."
    ),
    GLASS_PILL(
        "Minimal Glass Pill",
        "Sends you Home and flashes a tiny translucent countdown pill for 2.5s."
    ),
    FROSTED_OVERLAY(
        "Frosted Glass Screen",
        "Shows a translucent glass pause screen with a live cooldown timer."
    )
}

enum class LockMode(val label: String, val description: String) {
    NONE("Free Toggle", "Turn Focus Mode on or off anytime with a single tap."),
    HOLD_TO_UNLOCK("Hold to Unlock", "Hold the orb continuously to exit Focus Mode."),
    PIN("PIN Lock", "Require your PIN code to disable Focus Mode."),
    TIMED("Timed Lock", "Stay locked in Focus Mode until your chosen timer finishes.")
}

data class AppRule(
    val packageName: String,
    val enabled: Boolean = true,
    val useCustomTimings: Boolean = false,
    val usageLimitSeconds: Int = 600,     // 10 min
    val freezeDurationSeconds: Int = 300, // 5 min
    val idleResetSeconds: Int = 180       // 3 min away resets counter; returning sooner resumes it
)

data class EffectiveRule(
    val packageName: String,
    val usageLimitSeconds: Int,
    val freezeDurationSeconds: Int,
    val idleResetSeconds: Int
)

data class SilenceConfig(
    val enableDnd: Boolean = true,
    val blockCallsAndMessages: Boolean = true,
    val blockAlarms: Boolean = true,
    val allowMediaAudio: Boolean = true,
    val hideAllNotifications: Boolean = true,
    val dismissIncomingNotifications: Boolean = false,
    val showMinimalDot: Boolean = true
)

data class UiConfig(
    val transparentWallpaperMode: Boolean = true,
    val glassOpacity: Float = 0.20f,
    val backdropDim: Float = 0.48f,
    val accentIndex: Int = 0
)

data class UnloopSettings(
    val focusModeActive: Boolean = false,
    val focusStartedAtMillis: Long = 0L,
    val focusLockedUntilMillis: Long = 0L,
    val defaultUsageLimitSeconds: Int = 600,
    val defaultFreezeDurationSeconds: Int = 300,
    val defaultIdleResetSeconds: Int = 180,
    val kickOutMode: KickOutMode = KickOutMode.SILENT_BOUNCE,
    val lockMode: LockMode = LockMode.NONE,
    val holdUnlockSeconds: Int = 8,
    val pinCode: String = "",
    val timedLockMinutes: Int = 60,
    val silenceConfig: SilenceConfig = SilenceConfig(),
    val uiConfig: UiConfig = UiConfig(),
    val autoRestoreOnBoot: Boolean = true,
    val rules: Map<String, AppRule> = emptyMap()
) {
    fun effectiveRuleFor(packageName: String): EffectiveRule? {
        val rule = rules[packageName] ?: return null
        if (!rule.enabled) return null
        return if (rule.useCustomTimings) {
            EffectiveRule(
                packageName = packageName,
                usageLimitSeconds = rule.usageLimitSeconds.coerceAtLeast(5),
                freezeDurationSeconds = rule.freezeDurationSeconds.coerceAtLeast(5),
                idleResetSeconds = rule.idleResetSeconds.coerceAtLeast(0)
            )
        } else {
            EffectiveRule(
                packageName = packageName,
                usageLimitSeconds = defaultUsageLimitSeconds.coerceAtLeast(5),
                freezeDurationSeconds = defaultFreezeDurationSeconds.coerceAtLeast(5),
                idleResetSeconds = defaultIdleResetSeconds.coerceAtLeast(0)
            )
        }
    }

    val enabledAppCount: Int
        get() = rules.values.count { it.enabled }
}

data class AppRuntimeSnapshot(
    val packageName: String,
    val accumulatedActiveSeconds: Int = 0,
    val usageLimitSeconds: Int = 600,
    val freezeRemainingSeconds: Int = 0,
    val freezeTotalSeconds: Int = 300,
    val idleRemainingBeforeResetSeconds: Int = 0,
    val isCurrentlyForeground: Boolean = false,
    val isFrozen: Boolean = false,
    val totalKickOutsSession: Int = 0
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String
)

fun formatDurationCompact(totalSeconds: Int): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val rem = s % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        m > 0 && rem > 0 -> "${m}m ${rem}s"
        m > 0 -> "${m}m"
        else -> "${rem}s"
    }
}

fun formatTimerClock(totalSeconds: Int): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val rem = s % 60
    return if (h > 0) {
        String.format("%d:%02d:%02d", h, m, rem)
    } else {
        String.format("%02d:%02d", m, rem)
    }
}
