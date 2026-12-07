package com.unloop.app.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.unloop.app.data.AppRuntimeSnapshot
import com.unloop.app.data.LockMode
import com.unloop.app.data.UnloopSettings
import com.unloop.app.data.formatDurationCompact
import com.unloop.app.data.formatTimerClock
import com.unloop.app.ui.components.GlassCard
import com.unloop.app.ui.components.SectionHeader
import com.unloop.app.ui.theme.LocalGlassTokens
import com.unloop.app.util.AppCatalogHelper
import com.unloop.app.util.PermissionHelper
import com.unloop.app.util.PermissionStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusScreen(
    settings: UnloopSettings,
    snapshots: Map<String, AppRuntimeSnapshot>,
    permissions: PermissionStatus,
    onStartFocus: () -> Unit,
    onStopFocus: () -> Unit,
    onNavigateToApps: () -> Unit,
    resolveAppLabel: (String) -> String
) {
    val tokens = LocalGlassTokens.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Live 1s clock for elapsed session and timed lock countdown
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(settings.focusModeActive) {
        while (settings.focusModeActive) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val elapsedFocusSec = if (settings.focusModeActive && settings.focusStartedAtMillis > 0L) {
        ((nowMillis - settings.focusStartedAtMillis) / 1000L).toInt().coerceAtLeast(0)
    } else 0

    val timedLockRemSec = if (settings.focusModeActive &&
        settings.lockMode == LockMode.TIMED &&
        settings.focusLockedUntilMillis > nowMillis
    ) {
        ((settings.focusLockedUntilMillis - nowMillis) / 1000L).toInt().coerceAtLeast(1)
    } else 0

    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }

    var holdProgress by remember { mutableFloatStateOf(0f) }
    var holdJob by remember { mutableStateOf<Job?>(null) }
    var holdUnlockedThisGesture by remember { mutableStateOf(false) }

    val enabledRules = remember(settings.rules) {
        settings.rules.values.filter { it.enabled }.sortedBy { resolveAppLabel(it.packageName).lowercase() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 12.dp,
            bottom = 112.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "UNLOOP",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = tokens.textPrimary
                    )
                    Text(
                        text = if (settings.focusModeActive) "Focus Loop Running" else "Ready when you are",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (settings.focusModeActive) tokens.accent.glow else tokens.textMuted
                    )
                }

                // Minimal live status pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (settings.focusModeActive) tokens.accent.primary.copy(alpha = 0.16f)
                            else Color.White.copy(alpha = 0.06f)
                        )
                        .border(
                            1.dp,
                            if (settings.focusModeActive) tokens.accent.primary.copy(alpha = 0.50f)
                            else Color.White.copy(alpha = 0.14f),
                            RoundedCornerShape(50)
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (settings.focusModeActive) tokens.accent.primary else tokens.textMuted
                            )
                    )
                    Text(
                        text = if (settings.focusModeActive) formatTimerClock(elapsedFocusSec) else "Standby",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textPrimary
                    )
                }
            }
        }

        // Core Permission Warning Banner (auto-hidden when ready)
        if (!permissions.coreReady) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    elevated = true,
                    accentBorder = true
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = tokens.accent.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Quick Setup Needed",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                        }
                        Text(
                            text = "Grant these two Android permissions so Unloop can instantly kick you out of timed apps and silence all alerts during Focus Mode.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!permissions.accessibilityEnabled) {
                                PermissionActionPill(
                                    label = "Enable Guard",
                                    modifier = Modifier.weight(1f),
                                    onClick = { PermissionHelper.openAccessibilitySettings(context) }
                                )
                            }
                            if (!permissions.dndAccessGranted) {
                                PermissionActionPill(
                                    label = "Allow Silence",
                                    modifier = Modifier.weight(1f),
                                    onClick = { PermissionHelper.openDndSettings(context) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Hero Glass Focus Orb
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentBorder = settings.focusModeActive,
                contentPadding = PaddingValues(vertical = 26.dp, horizontal = 20.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    FocusOrbButton(
                        active = settings.focusModeActive,
                        holdProgress = holdProgress,
                        isLocked = settings.focusModeActive && (
                            timedLockRemSec > 0 ||
                                settings.lockMode == LockMode.PIN ||
                                settings.lockMode == LockMode.HOLD_TO_UNLOCK
                            ),
                        subtitle = when {
                            !settings.focusModeActive -> "Tap to Activate"
                            timedLockRemSec > 0 -> "Locked ${formatTimerClock(timedLockRemSec)}"
                            settings.lockMode == LockMode.HOLD_TO_UNLOCK -> "Hold ${settings.holdUnlockSeconds}s to Stop"
                            settings.lockMode == LockMode.PIN -> "PIN to Stop"
                            else -> "Tap to End"
                        },
                        onTap = {
                            if (holdUnlockedThisGesture) {
                                holdUnlockedThisGesture = false
                            } else if (!settings.focusModeActive) {
                                onStartFocus()
                            } else {
                                when {
                                    timedLockRemSec > 0 -> { /* locked until timer expires */ }
                                    settings.lockMode == LockMode.PIN && settings.pinCode.isNotEmpty() -> {
                                        pinInput = ""
                                        pinError = false
                                        showPinDialog = true
                                    }
                                    settings.lockMode == LockMode.HOLD_TO_UNLOCK -> {
                                        // Handled via press-and-hold
                                    }
                                    else -> onStopFocus()
                                }
                            }
                        },
                        onPressStart = {
                            holdUnlockedThisGesture = false
                            if (settings.focusModeActive &&
                                settings.lockMode == LockMode.HOLD_TO_UNLOCK &&
                                timedLockRemSec == 0
                            ) {
                                holdJob?.cancel()
                                val totalMs = (settings.holdUnlockSeconds.coerceAtLeast(2) * 1000L)
                                holdJob = scope.launch {
                                    val start = System.currentTimeMillis()
                                    while (isActive) {
                                        val p = ((System.currentTimeMillis() - start).toFloat() / totalMs)
                                            .coerceIn(0f, 1f)
                                        holdProgress = p
                                        if (p >= 1f) {
                                            holdProgress = 0f
                                            holdUnlockedThisGesture = true
                                            onStopFocus()
                                            break
                                        }
                                        delay(32L)
                                    }
                                }
                            }
                        },
                        onPressEnd = {
                            holdJob?.cancel()
                            holdJob = null
                            holdProgress = 0f
                        }
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    // Active capability badges
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StatusMiniChip(
                            icon = Icons.Rounded.Apps,
                            text = "${settings.enabledAppCount} apps"
                        )
                        StatusMiniChip(
                            icon = Icons.Rounded.Timer,
                            text = "${formatDurationCompact(settings.defaultUsageLimitSeconds)} / ${
                                formatDurationCompact(settings.defaultFreezeDurationSeconds)
                            }"
                        )
                        if (settings.silenceConfig.enableDnd) {
                            StatusMiniChip(
                                icon = Icons.Rounded.DoNotDisturbOn,
                                text = if (settings.silenceConfig.blockAlarms) "Calls & Alarms Off" else "Calls Off"
                            )
                            StatusMiniChip(
                                icon = if (settings.silenceConfig.allowMediaAudio) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.NotificationsOff,
                                text = if (settings.silenceConfig.allowMediaAudio) "Media On" else "Total Silence"
                            )
                        }
                    }
                }
            }
        }

        // Tracked Apps Live Loop Section
        item {
            SectionHeader(title = if (settings.focusModeActive) "Live App Loops" else "Programmed Apps")
        }

        if (enabledRules.isEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onNavigateToApps
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No apps programmed yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap here to pick apps (e.g. Facebook, Instagram, YouTube) and set their loop timers.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(enabledRules, key = { it.packageName }) { rule ->
                val effective = settings.effectiveRuleFor(rule.packageName) ?: return@items
                val snapshot = snapshots[rule.packageName]
                LiveAppLoopCard(
                    packageName = rule.packageName,
                    appLabel = resolveAppLabel(rule.packageName),
                    usageLimitSec = effective.usageLimitSeconds,
                    freezeDurationSec = effective.freezeDurationSeconds,
                    idleResetSec = effective.idleResetSeconds,
                    focusActive = settings.focusModeActive,
                    snapshot = snapshot
                )
            }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            containerColor = Color(0xEE101829),
            title = {
                Text("Enter PIN to Exit Focus", color = tokens.textPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = {
                            if (it.length <= 6 && it.all { ch -> ch.isDigit() }) {
                                pinInput = it
                                pinError = false
                            }
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        placeholder = { Text("PIN code", color = tokens.textMuted) },
                        isError = pinError,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = tokens.textPrimary,
                            unfocusedTextColor = tokens.textPrimary,
                            focusedBorderColor = tokens.accent.primary,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
                        )
                    )
                    if (pinError) {
                        Text(
                            text = "Incorrect PIN",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.accent.danger
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (pinInput == settings.pinCode) {
                            showPinDialog = false
                            onStopFocus()
                        } else {
                            pinError = true
                        }
                    }
                ) {
                    Text("Unlock", color = tokens.accent.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) {
                    Text("Cancel", color = tokens.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun FocusOrbButton(
    active: Boolean,
    holdProgress: Float,
    isLocked: Boolean,
    subtitle: String,
    onTap: () -> Unit,
    onPressStart: () -> Unit,
    onPressEnd: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val infinite = rememberInfiniteTransition(label = "orbPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val accent = tokens.accent.primary

    Box(
        modifier = Modifier
            .size(196.dp)
            .pointerInput(active, isLocked) {
                detectTapGestures(
                    onPress = {
                        onPressStart()
                        val released = tryAwaitRelease()
                        onPressEnd()
                        if (released) {
                            onTap()
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Outer breathing ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseRadius = size.minDimension / 2f
            if (active) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.26f),
                            accent.copy(alpha = 0.04f),
                            Color.Transparent
                        )
                    ),
                    radius = baseRadius * pulse
                )
            }
            drawCircle(
                color = if (active) accent.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.14f),
                radius = baseRadius - 8.dp.toPx(),
                style = Stroke(width = 1.5.dp.toPx())
            )
            if (holdProgress > 0f) {
                drawArc(
                    color = tokens.accent.danger,
                    startAngle = -90f,
                    sweepAngle = 360f * holdProgress,
                    useCenter = false,
                    style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        // Inner frosted glass core
        Box(
            modifier = Modifier
                .size(154.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = if (active) {
                            listOf(
                                accent.copy(alpha = 0.28f),
                                Color(0xFF0A1324).copy(alpha = 0.72f)
                            )
                        } else {
                            listOf(
                                Color.White.copy(alpha = 0.11f),
                                Color(0xFF0A1220).copy(alpha = 0.56f)
                            )
                        }
                    )
                )
                .border(
                    width = 1.2.dp,
                    brush = Brush.linearGradient(
                        colors = if (active) {
                            listOf(accent.copy(alpha = 0.85f), accent.copy(alpha = 0.20f))
                        } else {
                            listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.06f))
                        }
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (active && isLocked) Icons.Rounded.Lock else Icons.Rounded.PowerSettingsNew,
                    contentDescription = null,
                    tint = if (active) tokens.accent.glow else tokens.textPrimary,
                    modifier = Modifier.size(34.dp)
                )
                Text(
                    text = if (active) "FOCUS ON" else "FOCUS OFF",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) tokens.accent.glow else tokens.textSecondary
                )
            }
        }
    }
}

@Composable
private fun LiveAppLoopCard(
    packageName: String,
    appLabel: String,
    usageLimitSec: Int,
    freezeDurationSec: Int,
    idleResetSec: Int,
    focusActive: Boolean,
    snapshot: AppRuntimeSnapshot?
) {
    val tokens = LocalGlassTokens.current
    val context = LocalContext.current
    var iconBitmap by remember(packageName) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(packageName) {
        iconBitmap = AppCatalogHelper.loadAppIcon(context, packageName)
    }

    val isFrozen = focusActive && snapshot?.isFrozen == true
    val activeSec = if (focusActive) snapshot?.accumulatedActiveSeconds ?: 0 else 0
    val idleRemSec = if (focusActive) snapshot?.idleRemainingBeforeResetSeconds ?: 0 else 0
    val kickOuts = if (focusActive) snapshot?.totalKickOutsSession ?: 0 else 0

    val statusText = when {
        !focusActive -> "Use ${formatDurationCompact(usageLimitSec)} • Freeze ${formatDurationCompact(freezeDurationSec)} • Reset ${formatDurationCompact(idleResetSec)}"
        isFrozen -> "Frozen • ${formatTimerClock(snapshot?.freezeRemainingSeconds ?: 0)} left"
        snapshot?.isCurrentlyForeground == true -> "Active • ${formatTimerClock(activeSec)} / ${formatTimerClock(usageLimitSec)}"
        activeSec > 0 && idleRemSec > 0 -> "Paused at ${formatTimerClock(activeSec)} • resets in ${formatTimerClock(idleRemSec)}"
        else -> "Ready • ${formatDurationCompact(usageLimitSec)} limit"
    }

    val progress = when {
        !focusActive -> 0f
        isFrozen -> {
            val total = (snapshot?.freezeTotalSeconds ?: freezeDurationSec).coerceAtLeast(1)
            (snapshot?.freezeRemainingSeconds ?: 0).toFloat() / total.toFloat()
        }
        else -> (activeSec.toFloat() / usageLimitSec.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentBorder = isFrozen || snapshot?.isCurrentlyForeground == true,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap!!,
                        contentDescription = appLabel,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = appLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        if (kickOuts > 0) {
                            Text(
                                text = "${kickOuts}x paused",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accent.glow
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isFrozen) tokens.accent.danger else tokens.textSecondary
                    )
                }
            }

            if (focusActive && (isFrozen || activeSec > 0)) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(50)),
                    color = if (isFrozen) tokens.accent.danger else tokens.accent.primary,
                    trackColor = Color.White.copy(alpha = 0.10f)
                )
            }
        }
    }
}

@Composable
private fun StatusMiniChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    val tokens = LocalGlassTokens.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tokens.accent.glow,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary
        )
    }
}

@Composable
private fun PermissionActionPill(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.accent.primary.copy(alpha = 0.22f))
            .border(1.dp, tokens.accent.primary.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = tokens.textPrimary
        )
    }
}
