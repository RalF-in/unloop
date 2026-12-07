package com.unloop.app.engine

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import com.unloop.app.data.AppRuntimeSnapshot
import com.unloop.app.data.KickOutMode
import com.unloop.app.data.LockMode
import com.unloop.app.data.UnloopRepository
import com.unloop.app.service.FocusMonitorService
import com.unloop.app.service.UnloopAccessibilityService
import com.unloop.app.service.UnloopNotificationListener
import com.unloop.app.service.UnloopTileService
import com.unloop.app.ui.overlay.GlassPillController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.ceil

data class KickOutEvent(
    val packageName: String,
    val freezeRemainingSeconds: Int,
    val freezeTotalSeconds: Int,
    val triggeredAtElapsedMs: Long
)

class FocusLoopEngine(
    private val context: Context,
    private val repository: UnloopRepository,
    private val silenceController: SilenceController
) {
    private data class MutableAppState(
        var accumulatedActiveMs: Long = 0L,
        var lastTickElapsedMs: Long = 0L,
        var lastLeftElapsedMs: Long = 0L,
        var freezeUntilElapsedMs: Long = 0L,
        var freezeTotalSeconds: Int = 300,
        var isForeground: Boolean = false,
        var totalKickOutsSession: Int = 0
    )

    private val lock = Any()
    private val states = LinkedHashMap<String, MutableAppState>()

    private var currentForegroundPackage: String? = null
    private var isScreenInteractive: Boolean = true
    private var lastKickOutPackage: String? = null
    private var lastKickOutElapsedMs: Long = 0L

    private val _snapshots = MutableStateFlow<Map<String, AppRuntimeSnapshot>>(emptyMap())
    val snapshots: StateFlow<Map<String, AppRuntimeSnapshot>> = _snapshots.asStateFlow()

    private val _activeForegroundPackage = MutableStateFlow<String?>(null)
    val activeForegroundPackage: StateFlow<String?> = _activeForegroundPackage.asStateFlow()

    private val pillController = GlassPillController(context)

    init {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        isScreenInteractive = pm.isInteractive
    }

    fun startFocusMode() {
        val nowWall = System.currentTimeMillis()
        val settings = repository.settings.value
        val lockedUntil = if (settings.lockMode == LockMode.TIMED) {
            nowWall + settings.timedLockMinutes.coerceAtLeast(1) * 60_000L
        } else {
            0L
        }

        synchronized(lock) {
            states.clear()
            lastKickOutPackage = null
            lastKickOutElapsedMs = 0L
        }

        repository.updateSettings {
            it.copy(
                focusModeActive = true,
                focusStartedAtMillis = nowWall,
                focusLockedUntilMillis = lockedUntil
            )
        }

        silenceController.applyFocusSilence(repository.settings.value.silenceConfig)
        UnloopNotificationListener.onFocusModeChanged(active = true)
        startMonitorService()
        UnloopTileService.requestTileUpdate(context)
        publishSnapshots(SystemClock.elapsedRealtime())
    }

    fun stopFocusMode() {
        synchronized(lock) {
            states.clear()
            currentForegroundPackage = null
            lastKickOutPackage = null
            lastKickOutElapsedMs = 0L
        }

        repository.updateSettings {
            it.copy(
                focusModeActive = false,
                focusStartedAtMillis = 0L,
                focusLockedUntilMillis = 0L
            )
        }

        silenceController.restoreUserSilence()
        UnloopNotificationListener.onFocusModeChanged(active = false)
        pillController.dismiss()
        stopMonitorService()
        UnloopTileService.requestTileUpdate(context)
        _snapshots.value = emptyMap()
    }

    fun reapplySilenceIfActive() {
        val settings = repository.settings.value
        if (settings.focusModeActive) {
            silenceController.applyFocusSilence(settings.silenceConfig)
            startMonitorService()
        }
    }

    fun isTimedLockActive(): Boolean {
        val s = repository.settings.value
        return s.focusModeActive &&
            s.lockMode == LockMode.TIMED &&
            s.focusLockedUntilMillis > System.currentTimeMillis()
    }

    fun remainingTimedLockSeconds(): Int {
        val s = repository.settings.value
        if (!s.focusModeActive || s.lockMode != LockMode.TIMED) return 0
        val diff = s.focusLockedUntilMillis - System.currentTimeMillis()
        return if (diff > 0) ceil(diff / 1000.0).toInt() else 0
    }

    fun onForegroundPackageChanged(newPackage: String?) {
        val now = SystemClock.elapsedRealtime()
        var kickOutEvent: KickOutEvent? = null

        synchronized(lock) {
            val settings = repository.settings.value
            val prevPackage = currentForegroundPackage
            if (newPackage == prevPackage) {
                // Even if package name didn't change (e.g., rapid re-entry from recents),
                // still enforce active freeze immediately.
                if (settings.focusModeActive && isScreenInteractive && newPackage != null) {
                    val existing = states[newPackage]
                    if (existing != null && existing.freezeUntilElapsedMs > now) {
                        val rem = ceil((existing.freezeUntilElapsedMs - now) / 1000.0).toInt().coerceAtLeast(1)
                        kickOutEvent = KickOutEvent(
                            packageName = newPackage,
                            freezeRemainingSeconds = rem,
                            freezeTotalSeconds = existing.freezeTotalSeconds,
                            triggeredAtElapsedMs = now
                        )
                    }
                }
            } else {

                // Flush previous tracked app if it was active
                if (prevPackage != null && settings.focusModeActive) {
                    val prevState = states[prevPackage]
                    if (prevState != null && prevState.isForeground) {
                        if (isScreenInteractive && prevState.lastTickElapsedMs > 0L) {
                            val delta = (now - prevState.lastTickElapsedMs).coerceIn(0L, 5_000L)
                            prevState.accumulatedActiveMs += delta
                        }
                        prevState.isForeground = false
                        prevState.lastTickElapsedMs = 0L
                        prevState.lastLeftElapsedMs = now
                    }
                }

                currentForegroundPackage = newPackage
                _activeForegroundPackage.value = newPackage

                if (!settings.focusModeActive || !isScreenInteractive || newPackage == null) {
                    publishSnapshotsLocked(now)
                    return
                }

                val rule = settings.effectiveRuleFor(newPackage)
                if (rule != null) {
                    val state = states.getOrPut(newPackage) { MutableAppState() }

                    // Check if currently frozen
                    if (state.freezeUntilElapsedMs > now) {
                        val remainingSec = ceil((state.freezeUntilElapsedMs - now) / 1000.0).toInt().coerceAtLeast(1)
                        kickOutEvent = KickOutEvent(
                            packageName = newPackage,
                            freezeRemainingSeconds = remainingSec,
                            freezeTotalSeconds = state.freezeTotalSeconds,
                            triggeredAtElapsedMs = now
                        )
                        state.isForeground = false
                        currentForegroundPackage = null
                    } else {
                        // Freeze expired if it existed
                        if (state.freezeUntilElapsedMs > 0L) {
                            state.freezeUntilElapsedMs = 0L
                            state.accumulatedActiveMs = 0L
                            state.lastLeftElapsedMs = 0L
                        }

                        // Check idle reset window:
                        // If user stayed away >= idleResetSeconds, reset counter to 0.
                        // If user returned BEFORE idleResetSeconds, counter resumes seamlessly!
                        if (state.accumulatedActiveMs > 0L && state.lastLeftElapsedMs > 0L) {
                            val awayMs = now - state.lastLeftElapsedMs
                            val resetWindowMs = rule.idleResetSeconds * 1000L
                            if (awayMs >= resetWindowMs) {
                                state.accumulatedActiveMs = 0L
                            }
                        }

                        state.isForeground = true
                        state.lastTickElapsedMs = now
                        state.lastLeftElapsedMs = 0L
                    }
                }

                publishSnapshotsLocked(now)
            }
        }

        kickOutEvent?.let { executeKickOut(it) }
    }

    fun onScreenInteractiveChanged(interactive: Boolean) {
        val now = SystemClock.elapsedRealtime()
        var kickOutEvent: KickOutEvent? = null

        synchronized(lock) {
            if (isScreenInteractive == interactive) return
            isScreenInteractive = interactive

            val settings = repository.settings.value
            if (!settings.focusModeActive) return

            val pkg = currentForegroundPackage
            if (!interactive) {
                // Screen turned OFF -> pause active app and record leave timestamp
                if (pkg != null) {
                    val state = states[pkg]
                    if (state != null && state.isForeground) {
                        if (state.lastTickElapsedMs > 0L) {
                            val delta = (now - state.lastTickElapsedMs).coerceIn(0L, 5_000L)
                            state.accumulatedActiveMs += delta
                        }
                        state.isForeground = false
                        state.lastTickElapsedMs = 0L
                        state.lastLeftElapsedMs = now
                    }
                }
            } else {
                // Screen turned ON -> re-evaluate current foreground app
                if (pkg != null) {
                    val rule = settings.effectiveRuleFor(pkg)
                    if (rule != null) {
                        val state = states.getOrPut(pkg) { MutableAppState() }
                        if (state.freezeUntilElapsedMs > now) {
                            val remainingSec = ceil((state.freezeUntilElapsedMs - now) / 1000.0).toInt().coerceAtLeast(1)
                            kickOutEvent = KickOutEvent(
                                packageName = pkg,
                                freezeRemainingSeconds = remainingSec,
                                freezeTotalSeconds = state.freezeTotalSeconds,
                                triggeredAtElapsedMs = now
                            )
                        } else {
                            if (state.freezeUntilElapsedMs > 0L) {
                                state.freezeUntilElapsedMs = 0L
                                state.accumulatedActiveMs = 0L
                            }
                            if (state.accumulatedActiveMs > 0L && state.lastLeftElapsedMs > 0L) {
                                val awayMs = now - state.lastLeftElapsedMs
                                if (awayMs >= rule.idleResetSeconds * 1000L) {
                                    state.accumulatedActiveMs = 0L
                                }
                            }
                            state.isForeground = true
                            state.lastTickElapsedMs = now
                            state.lastLeftElapsedMs = 0L
                        }
                    }
                }
            }

            publishSnapshotsLocked(now)
        }

        kickOutEvent?.let { executeKickOut(it) }
    }

    /**
     * Called once every second by FocusMonitorService while Focus Mode is active.
     */
    fun onTick(fallbackForegroundPackage: String? = null) {
        val now = SystemClock.elapsedRealtime()
        var kickOutEvent: KickOutEvent? = null

        synchronized(lock) {
            val settings = repository.settings.value
            if (!settings.focusModeActive) {
                _snapshots.value = emptyMap()
                return
            }

            // If Accessibility isn't feeding foreground changes, allow UsageStats fallback
            if (fallbackForegroundPackage != null &&
                !UnloopAccessibilityService.isRunning() &&
                fallbackForegroundPackage != currentForegroundPackage
            ) {
                // Release lock? No, handle inline cleanly:
                val prev = currentForegroundPackage
                if (prev != null) {
                    states[prev]?.let { ps ->
                        if (ps.isForeground) {
                            ps.isForeground = false
                            ps.lastTickElapsedMs = 0L
                            ps.lastLeftElapsedMs = now
                        }
                    }
                }
                currentForegroundPackage = fallbackForegroundPackage
                _activeForegroundPackage.value = fallbackForegroundPackage
            }

            val activePkg = currentForegroundPackage

            // 1. Update all tracked states (clear expired freezes & expired idle windows)
            for ((pkg, state) in states) {
                val rule = settings.effectiveRuleFor(pkg)
                if (rule == null) {
                    state.isForeground = false
                    state.accumulatedActiveMs = 0L
                    state.freezeUntilElapsedMs = 0L
                    continue
                }

                // Clear expired freeze
                if (state.freezeUntilElapsedMs > 0L && now >= state.freezeUntilElapsedMs) {
                    state.freezeUntilElapsedMs = 0L
                    state.accumulatedActiveMs = 0L
                    state.lastLeftElapsedMs = 0L
                }

                // Check idle reset for backgrounded apps
                if (!state.isForeground && state.accumulatedActiveMs > 0L && state.lastLeftElapsedMs > 0L) {
                    val awayMs = now - state.lastLeftElapsedMs
                    if (awayMs >= rule.idleResetSeconds * 1000L) {
                        state.accumulatedActiveMs = 0L
                        state.lastLeftElapsedMs = 0L
                    }
                }
            }

            // 2. Advance active foreground tracked app
            if (isScreenInteractive && activePkg != null) {
                val rule = settings.effectiveRuleFor(activePkg)
                if (rule != null) {
                    val state = states.getOrPut(activePkg) { MutableAppState() }

                    if (state.freezeUntilElapsedMs > now) {
                        val rem = ceil((state.freezeUntilElapsedMs - now) / 1000.0).toInt().coerceAtLeast(1)
                        kickOutEvent = KickOutEvent(
                            packageName = activePkg,
                            freezeRemainingSeconds = rem,
                            freezeTotalSeconds = state.freezeTotalSeconds,
                            triggeredAtElapsedMs = now
                        )
                        state.isForeground = false
                    } else {
                        if (!state.isForeground) {
                            // Just became tracked while already open
                            if (state.accumulatedActiveMs > 0L && state.lastLeftElapsedMs > 0L) {
                                val awayMs = now - state.lastLeftElapsedMs
                                if (awayMs >= rule.idleResetSeconds * 1000L) {
                                    state.accumulatedActiveMs = 0L
                                }
                            }
                            state.isForeground = true
                            state.lastTickElapsedMs = now
                            state.lastLeftElapsedMs = 0L
                        } else {
                            val delta = if (state.lastTickElapsedMs > 0L) {
                                (now - state.lastTickElapsedMs).coerceIn(0L, 5_000L)
                            } else {
                                1000L
                            }
                            state.accumulatedActiveMs += delta
                            state.lastTickElapsedMs = now
                        }

                        // Did user hit the active usage limit?
                        val limitMs = rule.usageLimitSeconds * 1000L
                        if (state.accumulatedActiveMs >= limitMs) {
                            state.freezeTotalSeconds = rule.freezeDurationSeconds
                            state.freezeUntilElapsedMs = now + rule.freezeDurationSeconds * 1000L
                            state.accumulatedActiveMs = 0L
                            state.lastLeftElapsedMs = 0L
                            state.lastTickElapsedMs = 0L
                            state.isForeground = false
                            state.totalKickOutsSession += 1
                            currentForegroundPackage = null

                            kickOutEvent = KickOutEvent(
                                packageName = activePkg,
                                freezeRemainingSeconds = rule.freezeDurationSeconds,
                                freezeTotalSeconds = rule.freezeDurationSeconds,
                                triggeredAtElapsedMs = now
                            )
                        }
                    }
                }
            }

            publishSnapshotsLocked(now)
        }

        kickOutEvent?.let { executeKickOut(it) }
    }

    fun getSnapshotFor(packageName: String): AppRuntimeSnapshot? = _snapshots.value[packageName]

    private fun publishSnapshots(now: Long) {
        synchronized(lock) {
            publishSnapshotsLocked(now)
        }
    }

    private fun publishSnapshotsLocked(now: Long) {
        val settings = repository.settings.value
        val result = LinkedHashMap<String, AppRuntimeSnapshot>()
        for ((pkg, ruleObj) in settings.rules) {
            if (!ruleObj.enabled) continue
            val rule = settings.effectiveRuleFor(pkg) ?: continue
            val st = states[pkg]
            val isFrozen = st != null && st.freezeUntilElapsedMs > now
            val freezeRem = if (isFrozen) {
                ceil((st!!.freezeUntilElapsedMs - now) / 1000.0).toInt().coerceAtLeast(1)
            } else {
                0
            }
            val activeSec = if (st != null && !isFrozen) {
                (st.accumulatedActiveMs / 1000L).toInt().coerceAtMost(rule.usageLimitSeconds)
            } else {
                0
            }
            val idleRem = if (st != null && !isFrozen && !st.isForeground && st.accumulatedActiveMs > 0L && st.lastLeftElapsedMs > 0L) {
                val elapsedAway = now - st.lastLeftElapsedMs
                val left = rule.idleResetSeconds * 1000L - elapsedAway
                if (left > 0L) ceil(left / 1000.0).toInt() else 0
            } else {
                0
            }

            result[pkg] = AppRuntimeSnapshot(
                packageName = pkg,
                accumulatedActiveSeconds = activeSec,
                usageLimitSeconds = rule.usageLimitSeconds,
                freezeRemainingSeconds = freezeRem,
                freezeTotalSeconds = st?.freezeTotalSeconds ?: rule.freezeDurationSeconds,
                idleRemainingBeforeResetSeconds = idleRem,
                isCurrentlyForeground = st?.isForeground == true && isScreenInteractive,
                isFrozen = isFrozen,
                totalKickOutsSession = st?.totalKickOutsSession ?: 0
            )
        }
        _snapshots.value = result
    }

    private fun executeKickOut(event: KickOutEvent) {
        val now = SystemClock.elapsedRealtime()
        synchronized(lock) {
            // Debounce rapid consecutive kick-outs while home animation settles
            if (lastKickOutPackage == event.packageName && (now - lastKickOutElapsedMs) < 750L) {
                return
            }
            lastKickOutPackage = event.packageName
            lastKickOutElapsedMs = now
        }

        val mode = repository.settings.value.kickOutMode
        val appLabel = resolveAppLabel(event.packageName)

        when (mode) {
            KickOutMode.SILENT_BOUNCE -> {
                pillController.dismiss()
                UnloopAccessibilityService.performHomeBounce(context)
            }
            KickOutMode.GLASS_PILL -> {
                UnloopAccessibilityService.performHomeBounce(context)
                pillController.showFreezePill(
                    packageName = event.packageName,
                    appLabel = appLabel,
                    remainingSeconds = event.freezeRemainingSeconds,
                    isPreview = false
                )
            }
            KickOutMode.FROSTED_OVERLAY -> {
                UnloopAccessibilityService.performHomeBounce(context)
                pillController.showFrostedOverlay(
                    packageName = event.packageName,
                    appLabel = appLabel,
                    remainingSeconds = event.freezeRemainingSeconds,
                    totalSeconds = event.freezeTotalSeconds,
                    isPreview = false
                )
            }
        }
    }

    fun previewKickOutMode(mode: KickOutMode) {
        when (mode) {
            KickOutMode.SILENT_BOUNCE -> {
                pillController.dismiss()
            }
            KickOutMode.GLASS_PILL -> {
                pillController.showFreezePill(
                    packageName = null,
                    appLabel = "Facebook",
                    remainingSeconds = 298,
                    isPreview = true
                )
            }
            KickOutMode.FROSTED_OVERLAY -> {
                pillController.showFrostedOverlay(
                    packageName = null,
                    appLabel = "Facebook",
                    remainingSeconds = 298,
                    totalSeconds = 300,
                    isPreview = true
                )
            }
        }
    }

    fun resolveAppLabel(packageName: String): String {
        return runCatching {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        }.getOrDefault(packageName.substringAfterLast('.'))
    }

    private fun startMonitorService() {
        val intent = Intent(context, FocusMonitorService::class.java).apply {
            action = FocusMonitorService.ACTION_START
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private fun stopMonitorService() {
        val intent = Intent(context, FocusMonitorService::class.java).apply {
            action = FocusMonitorService.ACTION_STOP
        }
        runCatching { context.startService(intent) }
    }
}
