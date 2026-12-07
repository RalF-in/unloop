package com.unloop.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.unloop.app.data.AppRule
import com.unloop.app.data.InstalledAppInfo
import com.unloop.app.data.UnloopSettings
import com.unloop.app.data.formatDurationCompact
import com.unloop.app.ui.components.DurationEditorSection
import com.unloop.app.ui.components.GlassCard
import com.unloop.app.ui.components.GlassChip
import com.unloop.app.ui.components.GlassSwitchRow
import com.unloop.app.ui.theme.LocalGlassTokens
import com.unloop.app.util.AppCatalogHelper

private enum class AppFilter(val label: String) {
    ALL("All Apps"),
    TRACKED("In Focus"),
    CUSTOM("Custom Timers")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(
    settings: UnloopSettings,
    onToggleApp: (String, Boolean) -> Unit,
    onSaveRule: (AppRule) -> Unit
) {
    val tokens = LocalGlassTokens.current
    val context = LocalContext.current

    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AppFilter.ALL) }
    var editingApp by remember { mutableStateOf<InstalledAppInfo?>(null) }

    LaunchedEffect(Unit) {
        installedApps = AppCatalogHelper.loadLaunchableApps(context)
        isLoading = false
    }

    val filteredApps = remember(installedApps, searchQuery, filter, settings.rules) {
        installedApps
            .filter { app ->
                val matchesSearch = searchQuery.isBlank() ||
                    app.label.contains(searchQuery, ignoreCase = true) ||
                    app.packageName.contains(searchQuery, ignoreCase = true)
                val rule = settings.rules[app.packageName]
                val matchesFilter = when (filter) {
                    AppFilter.ALL -> true
                    AppFilter.TRACKED -> rule?.enabled == true
                    AppFilter.CUSTOM -> rule?.enabled == true && rule.useCustomTimings
                }
                matchesSearch && matchesFilter
            }
            .sortedWith(
                compareByDescending<InstalledAppInfo> { settings.rules[it.packageName]?.enabled == true }
                    .thenBy { it.label.lowercase() }
            )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        // Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Apps & Loops",
                    style = MaterialTheme.typography.headlineMedium,
                    color = tokens.textPrimary
                )
                Text(
                    text = "Tap any app to customize its own limit, freeze & reset window",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Global Defaults banner
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = "Global Default: Use ${formatDurationCompact(settings.defaultUsageLimitSeconds)}  •  Freeze ${
                    formatDurationCompact(settings.defaultFreezeDurationSeconds)
                }  •  Reset after ${formatDurationCompact(settings.defaultIdleResetSeconds)} away",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.accent.glow
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Frosted Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = tokens.textSecondary
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = tokens.textSecondary
                        )
                    }
                }
            },
            placeholder = {
                Text("Search installed apps...", color = tokens.textMuted)
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = tokens.surfaceColor,
                unfocusedContainerColor = tokens.surfaceColor,
                focusedBorderColor = tokens.accent.primary.copy(alpha = 0.65f),
                unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                focusedTextColor = tokens.textPrimary,
                unfocusedTextColor = tokens.textPrimary
            )
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Filter Chips
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            AppFilter.entries.forEach { item ->
                val countSuffix = when (item) {
                    AppFilter.TRACKED -> " (${settings.enabledAppCount})"
                    else -> ""
                }
                GlassChip(
                    text = item.label + countSuffix,
                    selected = filter == item,
                    onClick = { filter = item }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = tokens.accent.primary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredApps, key = { it.packageName }) { app ->
                    val rule = settings.rules[app.packageName]
                    val isEnabled = rule?.enabled == true
                    AppRuleRow(
                        app = app,
                        rule = rule,
                        settings = settings,
                        onToggle = { checked -> onToggleApp(app.packageName, checked) },
                        onCustomize = { editingApp = app }
                    )
                }
            }
        }
    }

    // Per-App Customizer Bottom Sheet
    val target = editingApp
    if (target != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { editingApp = null },
            sheetState = sheetState,
            containerColor = Color(0xF00B1120),
            contentColor = tokens.textPrimary
        ) {
            AppRuleCustomizerSheet(
                app = target,
                existingRule = settings.rules[target.packageName],
                settings = settings,
                onSave = { updated ->
                    onSaveRule(updated)
                    editingApp = null
                },
                onDismiss = { editingApp = null }
            )
        }
    }
}

@Composable
private fun AppRuleRow(
    app: InstalledAppInfo,
    rule: AppRule?,
    settings: UnloopSettings,
    onToggle: (Boolean) -> Unit,
    onCustomize: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val context = LocalContext.current
    var iconBitmap by remember(app.packageName) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(app.packageName) {
        iconBitmap = AppCatalogHelper.loadAppIcon(context, app.packageName)
    }

    val isEnabled = rule?.enabled == true
    val subtitle = when {
        !isEnabled -> "Not tracked"
        rule?.useCustomTimings == true -> "Custom • ${formatDurationCompact(rule.usageLimitSeconds)} / ${
            formatDurationCompact(rule.freezeDurationSeconds)
        } / reset ${formatDurationCompact(rule.idleResetSeconds)}"
        else -> "Using global defaults (${formatDurationCompact(settings.defaultUsageLimitSeconds)} / ${
            formatDurationCompact(settings.defaultFreezeDurationSeconds)
        })"
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentBorder = isEnabled,
        onClick = onCustomize,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap!!,
                    contentDescription = app.label,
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
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isEnabled) tokens.accent.glow else tokens.textMuted
                )
            }

            IconButton(onClick = onCustomize) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Customize",
                    tint = if (rule?.useCustomTimings == true) tokens.accent.primary else tokens.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Switch(
                checked = isEnabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF06101B),
                    checkedTrackColor = tokens.accent.primary,
                    uncheckedThumbColor = tokens.textSecondary,
                    uncheckedTrackColor = Color.White.copy(alpha = 0.12f),
                    uncheckedBorderColor = Color.White.copy(alpha = 0.22f)
                )
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppRuleCustomizerSheet(
    app: InstalledAppInfo,
    existingRule: AppRule?,
    settings: UnloopSettings,
    onSave: (AppRule) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalGlassTokens.current

    var enabled by remember { mutableStateOf(existingRule?.enabled ?: true) }
    var useCustom by remember { mutableStateOf(existingRule?.useCustomTimings ?: false) }
    var usageSec by remember {
        mutableIntStateOf(existingRule?.usageLimitSeconds ?: settings.defaultUsageLimitSeconds)
    }
    var freezeSec by remember {
        mutableIntStateOf(existingRule?.freezeDurationSeconds ?: settings.defaultFreezeDurationSeconds)
    }
    var idleResetSec by remember {
        mutableIntStateOf(existingRule?.idleResetSeconds ?: settings.defaultIdleResetSeconds)
    }

    val effUsage = if (useCustom) usageSec else settings.defaultUsageLimitSeconds
    val effFreeze = if (useCustom) freezeSec else settings.defaultFreezeDurationSeconds
    val effReset = if (useCustom) idleResetSec else settings.defaultIdleResetSeconds

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = app.label,
            style = MaterialTheme.typography.headlineMedium,
            color = tokens.textPrimary
        )

        GlassSwitchRow(
            title = "Include in Focus Mode",
            subtitle = "Enforce loop limits while Focus Mode is active",
            checked = enabled,
            onCheckedChange = { enabled = it }
        )

        GlassSwitchRow(
            title = "Custom Timings for ${app.label}",
            subtitle = "Override global defaults for this app only",
            checked = useCustom,
            onCheckedChange = { useCustom = it }
        )

        if (useCustom) {
            // Quick presets
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassChip(
                    text = "Quick Test (15s / 15s)",
                    selected = usageSec == 15 && freezeSec == 15,
                    onClick = { usageSec = 15; freezeSec = 15; idleResetSec = 10 }
                )
                GlassChip(
                    text = "Strict (5m / 10m)",
                    selected = usageSec == 300 && freezeSec == 600,
                    onClick = { usageSec = 300; freezeSec = 600; idleResetSec = 300 }
                )
                GlassChip(
                    text = "Classic (10m / 5m)",
                    selected = usageSec == 600 && freezeSec == 300,
                    onClick = { usageSec = 600; freezeSec = 300; idleResetSec = 180 }
                )
                GlassChip(
                    text = "Relaxed (20m / 5m)",
                    selected = usageSec == 1200 && freezeSec == 300,
                    onClick = { usageSec = 1200; freezeSec = 300; idleResetSec = 300 }
                )
            }

            DurationEditorSection(
                title = "Active Usage Limit",
                subtitle = "How long you can use this app before kick-out",
                valueSeconds = usageSec,
                onValueChange = { usageSec = it },
                presetsSeconds = listOf(15, 60, 300, 600, 900, 1200, 1800)
            )

            DurationEditorSection(
                title = "Freeze Cooldown",
                subtitle = "How long the app stays blocked after limit",
                valueSeconds = freezeSec,
                onValueChange = { freezeSec = it },
                presetsSeconds = listOf(15, 60, 180, 300, 600, 900)
            )

            DurationEditorSection(
                title = "Away Reset Window",
                subtitle = "Leave for this long to reset timer; return sooner to resume",
                valueSeconds = idleResetSec,
                onValueChange = { idleResetSec = it },
                presetsSeconds = listOf(10, 60, 120, 180, 300, 600),
                minSeconds = 5
            )
        }

        // Plain-English live loop summary
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(14.dp)
        ) {
            Text(
                text = "Loop preview: Use ${app.label} for ${formatDurationCompact(effUsage)} -> kicked out & frozen for ${
                    formatDurationCompact(effFreeze)
                }. If you leave early and come back within ${formatDurationCompact(effReset)}, your timer resumes. Stay away ${
                    formatDurationCompact(effReset)
                }+ and it resets to 0.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                    .clickable(onClick = onDismiss)
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Cancel", style = MaterialTheme.typography.titleMedium, color = tokens.textSecondary)
            }

            Box(
                modifier = Modifier
                    .weight(1.4f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(tokens.accent.primary.copy(alpha = 0.24f))
                    .border(1.dp, tokens.accent.primary.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                    .clickable {
                        onSave(
                            AppRule(
                                packageName = app.packageName,
                                enabled = enabled,
                                useCustomTimings = useCustom,
                                usageLimitSeconds = usageSec,
                                freezeDurationSeconds = freezeSec,
                                idleResetSeconds = idleResetSec
                            )
                        )
                    }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Save Rule",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textPrimary
                )
            }
        }
    }
}
