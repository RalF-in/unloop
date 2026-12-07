package com.unloop.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.unloop.app.data.formatDurationCompact
import com.unloop.app.ui.theme.LocalGlassTokens

@Composable
fun GlassBackdrop(
    focusActive: Boolean,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalGlassTokens.current
    val accent = tokens.accent.primary

    Box(modifier = Modifier.fillMaxSize()) {
        if (tokens.transparentWallpaper) {
            // Transparent tint over user's live phone wallpaper
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF050811).copy(alpha = (tokens.backdropDim + 0.08f).coerceAtMost(0.92f)),
                                Color(0xFF070B16).copy(alpha = tokens.backdropDim.coerceIn(0.12f, 0.88f)),
                                Color(0xFF04070E).copy(alpha = (tokens.backdropDim + 0.14f).coerceAtMost(0.94f))
                            )
                        )
                    )
            )
        } else {
            // Deep Obsidian Glass canvas
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF060913),
                                Color(0xFF0B1120),
                                Color(0xFF070A12)
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(900f, 1800f)
                        )
                    )
            )
        }

        // Ambient radial accent glow
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = if (focusActive) 0.18f else 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(540f, 340f),
                        radius = 850f
                    )
                )
        )

        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    elevated: Boolean = false,
    accentBorder: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalGlassTokens.current
    val fillColor = if (elevated) tokens.elevatedSurfaceColor else tokens.surfaceColor
    val borderBrush = if (accentBorder) {
        Brush.linearGradient(
            colors = listOf(
                tokens.accent.primary.copy(alpha = 0.60f),
                tokens.accent.glow.copy(alpha = 0.16f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(tokens.borderTop, tokens.borderBottom)
        )
    }

    val clickableModifier = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(fillColor)
            .border(width = 1.dp, brush = borderBrush, shape = shape)
            .then(clickableModifier)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun GlassChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val shape = RoundedCornerShape(50)
    val bg = if (selected) {
        tokens.accent.primary.copy(alpha = 0.22f)
    } else {
        Color.White.copy(alpha = 0.06f)
    }
    val border = if (selected) {
        tokens.accent.primary.copy(alpha = 0.65f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }

    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) tokens.textPrimary else tokens.textSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
fun GlassSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    val tokens = LocalGlassTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = if (enabled) tokens.textPrimary else tokens.textMuted
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary.copy(alpha = if (enabled) 0.78f else 0.45f)
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DurationEditorSection(
    title: String,
    subtitle: String,
    valueSeconds: Int,
    onValueChange: (Int) -> Unit,
    presetsSeconds: List<Int>,
    minSeconds: Int = 5,
    maxSeconds: Int = 14400
) {
    val tokens = LocalGlassTokens.current
    val step = when {
        valueSeconds < 60 -> 5
        valueSeconds < 600 -> 30
        else -> 60
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textSecondary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SmallCircleButton(
                    icon = Icons.Rounded.Remove,
                    onClick = {
                        val next = (valueSeconds - step).coerceAtLeast(minSeconds)
                        onValueChange(next)
                    }
                )
                Text(
                    text = formatDurationCompact(valueSeconds),
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.accent.glow,
                    modifier = Modifier.width(64.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                SmallCircleButton(
                    icon = Icons.Rounded.Add,
                    onClick = {
                        val next = (valueSeconds + step).coerceAtMost(maxSeconds)
                        onValueChange(next)
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presetsSeconds.forEach { preset ->
                GlassChip(
                    text = formatDurationCompact(preset),
                    selected = valueSeconds == preset,
                    onClick = { onValueChange(preset) }
                )
            }
        }
    }
}

@Composable
private fun SmallCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    size: Dp = 32.dp
) {
    val tokens = LocalGlassTokens.current
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tokens.textPrimary,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    val tokens = LocalGlassTokens.current
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textMuted,
        modifier = modifier.padding(start = 6.dp, bottom = 8.dp, top = 6.dp)
    )
}
