package com.unloop.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.unloop.app.data.KickOutMode
import com.unloop.app.data.LockMode
import com.unloop.app.data.UnloopSettings
import com.unloop.app.ui.components.DurationEditorSection
import com.unloop.app.ui.components.GlassCard
import com.unloop.app.ui.components.GlassChip
import com.unloop.app.ui.components.GlassSwitchRow
import com.unloop.app.ui.components.SectionHeader
import com.unloop.app.ui.theme.LocalGlassTokens
import com.unloop.app.ui.theme.UnloopAccents
import com.unloop.app.util.PermissionHelper
import com.unloop.app.util.PermissionStatus
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: UnloopSettings,
    permissions: PermissionStatus,
    onUpdateSettings: ((UnloopSettings) -> UnloopSettings) -> Unit,
    onSilenceChanged: () -> Unit,
    onPreviewKickOut: (KickOutMode) -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val context = LocalContext.current

    var showPinSetupDialog by remember { mutableStateOf(false) }
    var draftPin by remember { mutableStateOf(settings.pinCode) }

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
        item {
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = "Customize",
                    style = MaterialTheme.typography.headlineMedium,
                    color = tokens.textPrimary
                )
                Text(
                    text = "Full control over loops, silence, lock friction & transparent UI",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textSecondary
                )
            }
        }

        // 1. Default Loop Timings
        item {
            SectionHeader("Default Loop Timings")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    DurationEditorSection(
                        title = "Default Usage Limit",
                        subtitle = "Active use before instant kick-out",
                        valueSeconds = settings.defaultUsageLimitSeconds,
                        onValueChange = { sec ->
                            onUpdateSettings { it.copy(defaultUsageLimitSeconds = sec) }
                        },
                        presetsSeconds = listOf(15, 60, 300, 600, 900, 1200)
                    )
                    GlassDivider()
                    DurationEditorSection(
                        title = "Default Freeze Duration",
                        subtitle = "Cooldown time before app unlocks again",
                        valueSeconds = settings.defaultFreezeDurationSeconds,
                        onValueChange = { sec ->
                            onUpdateSettings { it.copy(defaultFreezeDurationSeconds = sec) }
                        },
                        presetsSeconds = listOf(15, 60, 180, 300, 600, 900)
                    )
                    GlassDivider()
                    DurationEditorSection(
                        title = "Default Away Reset Window",
                        subtitle = "Return sooner to keep counting; stay away longer to reset to 0",
                        valueSeconds = settings.defaultIdleResetSeconds,
                        onValueChange = { sec ->
                            onUpdateSettings { it.copy(defaultIdleResetSeconds = sec) }
                        },
                        presetsSeconds = listOf(10, 60, 120, 180, 300, 600),
                        minSeconds = 5
                    )
                }
            }
        }

        // 2. Kick-Out Behavior
        item {
            SectionHeader("Kick-Out Behavior")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    KickOutMode.entries.forEachIndexed { idx, mode ->
                        if (idx > 0) GlassDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateSettings { it.copy(kickOutMode = mode) }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.kickOutMode == mode,
                                onClick = {
                                    onUpdateSettings { it.copy(kickOutMode = mode) }
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = tokens.accent.primary,
                                    unselectedColor = tokens.textMuted
                                )
                            )
                            Column(modifier = Modifier.weight(1f).padding(start = 6.dp, end = 8.dp)) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textSecondary
                                )
                            }
                            if (mode != KickOutMode.SILENT_BOUNCE) {
                                GlassChip(
                                    text = "Preview",
                                    selected = settings.kickOutMode == mode,
                                    onClick = {
                                        onUpdateSettings { it.copy(kickOutMode = mode) }
                                        onPreviewKickOut(mode)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Focus Silence & Stealth
        item {
            SectionHeader("Focus Mode Silence & Stealth")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                val sc = settings.silenceConfig
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GlassSwitchRow(
                        title = "Enable Focus Silence (DND)",
                        subtitle = "Automatically silence distractions when Focus Mode turns on and restore when off",
                        checked = sc.enableDnd,
                        onCheckedChange = { v ->
                            onUpdateSettings { it.copy(silenceConfig = it.silenceConfig.copy(enableDnd = v)) }
                            onSilenceChanged()
                        }
                    )
                    GlassDivider()
                    GlassSwitchRow(
                        title = "Block Calls & Messages",
                        subtitle = "No ringing, vibration, or pop-up incoming calls or texts",
                        checked = sc.blockCallsAndMessages,
                        enabled = sc.enableDnd,
                        onCheckedChange = { v ->
                            onUpdateSettings {
                                it.copy(silenceConfig = it.silenceConfig.copy(blockCallsAndMessages = v))
                            }
                            onSilenceChanged()
                        }
                    )
                    GlassDivider()
                    GlassSwitchRow(
                        title = "Block Alarms",
                        subtitle = "Suppress alarms from triggering during Focus Mode",
                        checked = sc.blockAlarms,
                        enabled = sc.enableDnd,
                        onCheckedChange = { v ->
                            onUpdateSettings {
                                it.copy(silenceConfig = it.silenceConfig.copy(blockAlarms = v))
                            }
                            onSilenceChanged()
                        }
                    )
                    GlassDivider()
                    GlassSwitchRow(
                        title = "Allow Media Audio",
                        subtitle = "Keep videos & music audible during your allowed app windows",
                        checked = sc.allowMediaAudio,
                        enabled = sc.enableDnd,
                        onCheckedChange = { v ->
                            onUpdateSettings {
                                it.copy(silenceConfig = it.silenceConfig.copy(allowMediaAudio = v))
                            }
                            onSilenceChanged()
                        }
                    )
                    GlassDivider()
                    GlassSwitchRow(
                        title = "Hide All Notifications",
                        subtitle = "Hide notification icons, pop-ups, badges & lockscreen alerts via DND",
                        checked = sc.hideAllNotifications,
                        enabled = sc.enableDnd,
                        onCheckedChange = { v ->
                            onUpdateSettings {
                                it.copy(silenceConfig = it.silenceConfig.copy(hideAllNotifications = v))
                            }
                            onSilenceChanged()
                        }
                    )
                    GlassDivider()
                    GlassSwitchRow(
                        title = "Actively Clear Incoming Alerts",
                        subtitle = "Also dismiss incoming alerts via Notification Shield (for aggressive OEM skins)",
                        checked = sc.dismissIncomingNotifications,
                        enabled = sc.enableDnd && sc.hideAllNotifications,
                        onCheckedChange = { v ->
                            onUpdateSettings {
                                it.copy(
                                    silenceConfig = it.silenceConfig.copy(
                                        dismissIncomingNotifications = v
                                    )
                                )
                            }
                            if (v && !permissions.notificationListenerGranted) {
                                PermissionHelper.openNotificationListenerSettings(context)
                            }
                            onSilenceChanged()
                        }
                    )
                    GlassDivider()
                    GlassSwitchRow(
                        title = "Tiny Status Bar Dot",
                        subtitle = "Show only a minimal dot in the status bar while Focus Mode is active",
                        checked = sc.showMinimalDot,
                        onCheckedChange = { v ->
                            onUpdateSettings {
                                it.copy(silenceConfig = it.silenceConfig.copy(showMinimalDot = v))
                            }
                            onSilenceChanged()
                        }
                    )
                }
            }
        }

        // 4. Focus Lock (Optional)
        item {
            SectionHeader("Focus Exit Lock (Optional)")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LockMode.entries.forEachIndexed { idx, mode ->
                        if (idx > 0) GlassDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateSettings { it.copy(lockMode = mode) }
                                    if (mode == LockMode.PIN && settings.pinCode.isEmpty()) {
                                        draftPin = ""
                                        showPinSetupDialog = true
                                    }
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.lockMode == mode,
                                onClick = {
                                    onUpdateSettings { it.copy(lockMode = mode) }
                                    if (mode == LockMode.PIN && settings.pinCode.isEmpty()) {
                                        draftPin = ""
                                        showPinSetupDialog = true
                                    }
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = tokens.accent.primary,
                                    unselectedColor = tokens.textMuted
                                )
                            )
                            Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textSecondary
                                )
                            }
                        }
                    }

                    if (settings.lockMode == LockMode.HOLD_TO_UNLOCK) {
                        GlassDivider()
                        Column(modifier = Modifier.padding(top = 4.dp)) {
                            Text(
                                text = "Hold duration: ${settings.holdUnlockSeconds} seconds",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.accent.glow
                            )
                            Slider(
                                value = settings.holdUnlockSeconds.toFloat(),
                                onValueChange = { v ->
                                    onUpdateSettings { it.copy(holdUnlockSeconds = v.roundToInt()) }
                                },
                                valueRange = 3f..30f,
                                colors = SliderDefaults.colors(
                                    thumbColor = tokens.accent.primary,
                                    activeTrackColor = tokens.accent.primary
                                )
                            )
                        }
                    }

                    if (settings.lockMode == LockMode.PIN) {
                        GlassDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    draftPin = settings.pinCode
                                    showPinSetupDialog = true
                                }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (settings.pinCode.isEmpty()) "Set PIN Code" else "Change PIN Code (••••)",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.accent.glow
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = tokens.textSecondary
                            )
                        }
                    }

                    if (settings.lockMode == LockMode.TIMED) {
                        GlassDivider()
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Lock Duration: ${settings.timedLockMinutes} minutes",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.accent.glow
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(15, 30, 60, 120, 240).forEach { mins ->
                                    GlassChip(
                                        text = if (mins >= 60) "${mins / 60}h" else "${mins}m",
                                        selected = settings.timedLockMinutes == mins,
                                        onClick = {
                                            onUpdateSettings { it.copy(timedLockMinutes = mins) }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Transparent UI & Appearance
        item {
            SectionHeader("Transparent Glass UI")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                val ui = settings.uiConfig
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassSwitchRow(
                        title = "Transparent over Wallpaper",
                        subtitle = "Float glass panels directly over your phone's live wallpaper",
                        checked = ui.transparentWallpaperMode,
                        onCheckedChange = { v ->
                            onUpdateSettings {
                                it.copy(uiConfig = it.uiConfig.copy(transparentWallpaperMode = v))
                            }
                        }
                    )
                    GlassDivider()
                    Column {
                        Text(
                            text = "Glass Card Opacity (${(ui.glassOpacity * 100).roundToInt()}%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary
                        )
                        Slider(
                            value = ui.glassOpacity,
                            onValueChange = { v ->
                                onUpdateSettings { it.copy(uiConfig = it.uiConfig.copy(glassOpacity = v)) }
                            },
                            valueRange = 0.08f..0.60f,
                            colors = SliderDefaults.colors(
                                thumbColor = tokens.accent.primary,
                                activeTrackColor = tokens.accent.primary
                            )
                        )
                    }
                    if (ui.transparentWallpaperMode) {
                        Column {
                            Text(
                                text = "Wallpaper Backdrop Tint (${(ui.backdropDim * 100).roundToInt()}%)",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textSecondary
                            )
                            Slider(
                                value = ui.backdropDim,
                                onValueChange = { v ->
                                    onUpdateSettings { it.copy(uiConfig = it.uiConfig.copy(backdropDim = v)) }
                                },
                                valueRange = 0.15f..0.85f,
                                colors = SliderDefaults.colors(
                                    thumbColor = tokens.accent.primary,
                                    activeTrackColor = tokens.accent.primary
                                )
                            )
                        }
                    }
                    GlassDivider()
                    Text(
                        text = "Accent Glow",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        UnloopAccents.forEachIndexed { idx, palette ->
                            val selected = ui.accentIndex == idx
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(palette.primary.copy(alpha = 0.85f))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        onUpdateSettings {
                                            it.copy(uiConfig = it.uiConfig.copy(accentIndex = idx))
                                        }
                                    }
                            )
                        }
                    }
                }
            }
        }

        // 6. Permissions & System Reliability
        item {
            SectionHeader("Permissions & Reliability")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PermissionRow(
                        title = "Accessibility Guard",
                        subtitle = "Required for instant app detection & kick-out",
                        granted = permissions.accessibilityEnabled,
                        onClick = { PermissionHelper.openAccessibilitySettings(context) }
                    )
                    GlassDivider()
                    PermissionRow(
                        title = "Do Not Disturb Access",
                        subtitle = "Required to silence calls, messages, alarms & hide alerts",
                        granted = permissions.dndAccessGranted,
                        onClick = { PermissionHelper.openDndSettings(context) }
                    )
                    GlassDivider()
                    PermissionRow(
                        title = "Status Bar Dot Permission",
                        subtitle = "Allows the minimal dot indicator on Android 13+",
                        granted = permissions.postNotificationsGranted,
                        onClick = onRequestNotificationPermission
                    )
                    GlassDivider()
                    PermissionRow(
                        title = "Display Over Other Apps",
                        subtitle = "Optional — used for the Minimal Glass Pill kick-out mode",
                        granted = permissions.overlayGranted,
                        onClick = { PermissionHelper.openOverlaySettings(context) }
                    )
                    GlassDivider()
                    PermissionRow(
                        title = "Notification Shield",
                        subtitle = "Optional — actively clears alerts on custom OEM skins",
                        granted = permissions.notificationListenerGranted,
                        onClick = { PermissionHelper.openNotificationListenerSettings(context) }
                    )
                    GlassDivider()
                    PermissionRow(
                        title = "Usage Access (Backup)",
                        subtitle = "Optional fallback tracker for foreground apps",
                        granted = permissions.usageStatsGranted,
                        onClick = { PermissionHelper.openUsageAccessSettings(context) }
                    )
                    GlassDivider()
                    PermissionRow(
                        title = "Unrestricted Battery",
                        subtitle = "Prevents Android from killing the background loop timer",
                        granted = permissions.batteryOptimizationIgnored,
                        onClick = { PermissionHelper.openBatteryOptimizationSettings(context) }
                    )
                    GlassDivider()
                    GlassSwitchRow(
                        title = "Resume Focus After Reboot",
                        subtitle = "Re-enable Focus Mode automatically if phone restarts while active",
                        checked = settings.autoRestoreOnBoot,
                        onCheckedChange = { v ->
                            onUpdateSettings { it.copy(autoRestoreOnBoot = v) }
                        }
                    )
                }
            }
        }
    }

    if (showPinSetupDialog) {
        AlertDialog(
            onDismissRequest = { showPinSetupDialog = false },
            containerColor = Color(0xEE101829),
            title = { Text("Configure Unlock PIN", color = tokens.textPrimary) },
            text = {
                OutlinedTextField(
                    value = draftPin,
                    onValueChange = {
                        if (it.length <= 6 && it.all { ch -> ch.isDigit() }) {
                            draftPin = it
                        }
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    placeholder = { Text("4-6 digit PIN", color = tokens.textMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary,
                        focusedBorderColor = tokens.accent.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (draftPin.length >= 4) {
                            onUpdateSettings { it.copy(pinCode = draftPin, lockMode = LockMode.PIN) }
                            showPinSetupDialog = false
                        }
                    }
                ) {
                    Text("Save PIN", color = tokens.accent.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinSetupDialog = false }) {
                    Text("Cancel", color = tokens.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (granted) tokens.accent.success else tokens.accent.danger,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = tokens.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )
        }
        Text(
            text = if (granted) "Ready" else "Setup",
            style = MaterialTheme.typography.labelMedium,
            color = if (granted) tokens.accent.success else tokens.accent.glow
        )
    }
}

@Composable
private fun GlassDivider() {
    HorizontalDivider(
        color = Color.White.copy(alpha = 0.08f),
        thickness = 0.8.dp
    )
}
