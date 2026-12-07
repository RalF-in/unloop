package com.unloop.app.ui.overlay

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.unloop.app.UnloopApplication
import com.unloop.app.data.formatTimerClock
import com.unloop.app.ui.components.GlassBackdrop
import com.unloop.app.ui.components.GlassCard
import com.unloop.app.ui.theme.LocalGlassTokens
import com.unloop.app.ui.theme.UnloopTheme

class FreezeOverlayActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureGlassWindow()

        val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        val label = intent.getStringExtra(EXTRA_APP_LABEL).orEmpty().ifBlank { "App" }
        val initialRemaining = intent.getIntExtra(EXTRA_FREEZE_REMAINING, 60)
        val initialTotal = intent.getIntExtra(EXTRA_FREEZE_TOTAL, 300).coerceAtLeast(1)

        val app = UnloopApplication.instance

        setContent {
            val settings by app.repository.settings.collectAsState()
            val snapshots by app.focusEngine.snapshots.collectAsState()
            val snap = snapshots[pkg]

            val remaining = snap?.freezeRemainingSeconds ?: initialRemaining
            val total = (snap?.freezeTotalSeconds ?: initialTotal).coerceAtLeast(1)
            val isStillFrozen = (snap == null && remaining > 0) || (snap?.isFrozen == true)

            LaunchedEffect(isStillFrozen, settings.focusModeActive) {
                if (!settings.focusModeActive || (snap != null && !snap.isFrozen)) {
                    finish()
                }
            }

            UnloopTheme(uiConfig = settings.uiConfig) {
                FreezeOverlayContent(
                    appLabel = label,
                    remainingSeconds = remaining,
                    totalSeconds = total,
                    onGoHome = {
                        val home = Intent(Intent.ACTION_MAIN).apply {
                            addCategory(Intent.CATEGORY_HOME)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { startActivity(home) }
                        finish()
                    }
                )
            }
        }
    }

    private fun configureGlassWindow() {
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply {
                blurBehindRadius = 48
            }
        }
    }

    companion object {
        const val EXTRA_PACKAGE_NAME = "extra_pkg"
        const val EXTRA_APP_LABEL = "extra_label"
        const val EXTRA_FREEZE_REMAINING = "extra_remaining"
        const val EXTRA_FREEZE_TOTAL = "extra_total"
    }
}

@Composable
private fun FreezeOverlayContent(
    appLabel: String,
    remainingSeconds: Int,
    totalSeconds: Int,
    onGoHome: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val progress = (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)

    GlassBackdrop(focusActive = true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                elevated = true,
                accentBorder = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp, horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "FOCUS COOLDOWN",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accent.glow
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = appLabel,
                        style = MaterialTheme.typography.headlineMedium,
                        color = tokens.textPrimary
                    )
                    Spacer(modifier = Modifier.height(26.dp))

                    Box(
                        modifier = Modifier.size(164.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                            drawArc(
                                color = Color.White.copy(alpha = 0.12f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = stroke
                            )
                            drawArc(
                                color = tokens.accent.primary,
                                startAngle = -90f,
                                sweepAngle = 360f * progress,
                                useCenter = false,
                                style = stroke
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = formatTimerClock(remainingSeconds),
                                style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Light),
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "remaining",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(26.dp))
                    Text(
                        text = "Take a short breather. Access unlocks automatically when the timer ends.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(tokens.accent.primary.copy(alpha = 0.20f))
                            .border(
                                1.dp,
                                tokens.accent.primary.copy(alpha = 0.55f),
                                RoundedCornerShape(16.dp)
                            )
                            .clickable(onClick = onGoHome)
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Return Home",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                    }
                }
            }
        }
    }
}
