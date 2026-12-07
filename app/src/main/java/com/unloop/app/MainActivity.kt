package com.unloop.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.unloop.app.ui.components.GlassBackdrop
import com.unloop.app.ui.screens.AppsScreen
import com.unloop.app.ui.screens.FocusScreen
import com.unloop.app.ui.screens.SettingsScreen
import com.unloop.app.ui.theme.LocalGlassTokens
import com.unloop.app.ui.theme.UnloopTheme
import com.unloop.app.util.PermissionHelper

private enum class UnloopTab(val label: String, val icon: ImageVector) {
    FOCUS("Focus", Icons.Rounded.RadioButtonChecked),
    APPS("Apps", Icons.Rounded.Apps),
    SETTINGS("Customize", Icons.Rounded.Tune)
}

class MainActivity : ComponentActivity() {

    private var onPermissionRefresh: (() -> Unit)? = null

    private val notificationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        onPermissionRefresh?.invoke()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        applyGlassWindowAttributes(transparentWallpaper = true)

        val app = UnloopApplication.instance

        setContent {
            val settings by app.repository.settings.collectAsState()
            val snapshots by app.focusEngine.snapshots.collectAsState()
            var selectedTab by remember { mutableStateOf(UnloopTab.FOCUS) }
            var permissions by remember { mutableStateOf(PermissionHelper.checkAll(this)) }

            val refreshPermissions = remember {
                { permissions = PermissionHelper.checkAll(this@MainActivity) }
            }

            DisposableEffect(Unit) {
                onPermissionRefresh = refreshPermissions
                onDispose { onPermissionRefresh = null }
            }

            // Refresh permission status whenever user returns from Android Settings
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        refreshPermissions()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            // Live update window transparency/blur when user toggles Transparent Wallpaper mode
            LaunchedEffect(settings.uiConfig.transparentWallpaperMode) {
                applyGlassWindowAttributes(settings.uiConfig.transparentWallpaperMode)
            }

            UnloopTheme(uiConfig = settings.uiConfig) {
                GlassBackdrop(focusActive = settings.focusModeActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.statusBars)
                    ) {
                        when (selectedTab) {
                            UnloopTab.FOCUS -> FocusScreen(
                                settings = settings,
                                snapshots = snapshots,
                                permissions = permissions,
                                onStartFocus = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !permissions.postNotificationsGranted
                                    ) {
                                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    app.focusEngine.startFocusMode()
                                },
                                onStopFocus = { app.focusEngine.stopFocusMode() },
                                onNavigateToApps = { selectedTab = UnloopTab.APPS },
                                resolveAppLabel = { pkg -> app.focusEngine.resolveAppLabel(pkg) }
                            )

                            UnloopTab.APPS -> AppsScreen(
                                settings = settings,
                                onToggleApp = { pkg, enabled ->
                                    app.repository.setAppEnabled(pkg, enabled)
                                },
                                onSaveRule = { rule ->
                                    app.repository.upsertRule(rule)
                                }
                            )

                            UnloopTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                permissions = permissions,
                                onUpdateSettings = { transform ->
                                    app.repository.updateSettings(transform)
                                },
                                onSilenceChanged = {
                                    app.focusEngine.reapplySilenceIfActive()
                                },
                                onPreviewKickOut = { mode ->
                                    app.focusEngine.previewKickOutMode(mode)
                                },
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                            )
                        }

                        // Floating Transparent Glass Bottom Dock
                        FloatingGlassDock(
                            selectedTab = selectedTab,
                            onSelect = { selectedTab = it },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = 16.dp, start = 24.dp, end = 24.dp)
                        )
                    }
                }
            }
        }
    }

    private fun applyGlassWindowAttributes(transparentWallpaper: Boolean) {
        if (transparentWallpaper) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply {
                    blurBehindRadius = 36
                }
            }
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply {
                    blurBehindRadius = 0
                }
            }
        }
    }
}

@Composable
private fun FloatingGlassDock(
    selectedTab: UnloopTab,
    onSelect: (UnloopTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val shape = RoundedCornerShape(30.dp)

    Row(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF0A1120).copy(alpha = 0.72f))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))
                ),
                shape = shape
            )
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UnloopTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            val itemShape = RoundedCornerShape(24.dp)
            Row(
                modifier = Modifier
                    .clip(itemShape)
                    .background(
                        if (selected) tokens.accent.primary.copy(alpha = 0.22f)
                        else Color.Transparent
                    )
                    .border(
                        width = if (selected) 1.dp else 0.dp,
                        color = if (selected) tokens.accent.primary.copy(alpha = 0.55f) else Color.Transparent,
                        shape = itemShape
                    )
                    .clickable { onSelect(tab) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = if (selected) tokens.accent.glow else tokens.textMuted,
                    modifier = Modifier.size(19.dp)
                )
                if (selected) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textPrimary
                    )
                }
            }
        }
    }
}
