package com.unloop.app

import com.unloop.app.data.AppRule
import com.unloop.app.data.UnloopSettings
import com.unloop.app.data.formatDurationCompact
import com.unloop.app.data.formatTimerClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UnloopModelsTest {

    @Test
    fun effectiveRule_inheritsGlobalDefaults_whenCustomDisabled() {
        val settings = UnloopSettings(
            defaultUsageLimitSeconds = 600,
            defaultFreezeDurationSeconds = 300,
            defaultIdleResetSeconds = 180,
            rules = mapOf(
                "com.facebook.katana" to AppRule(
                    packageName = "com.facebook.katana",
                    enabled = true,
                    useCustomTimings = false,
                    usageLimitSeconds = 120,
                    freezeDurationSeconds = 60,
                    idleResetSeconds = 30
                )
            )
        )

        val effective = settings.effectiveRuleFor("com.facebook.katana")
        assertNotNull(effective)
        assertEquals(600, effective!!.usageLimitSeconds)
        assertEquals(300, effective.freezeDurationSeconds)
        assertEquals(180, effective.idleResetSeconds)
    }

    @Test
    fun effectiveRule_usesCustomTimings_whenCustomEnabled() {
        val settings = UnloopSettings(
            defaultUsageLimitSeconds = 600,
            defaultFreezeDurationSeconds = 300,
            defaultIdleResetSeconds = 180,
            rules = mapOf(
                "com.instagram.android" to AppRule(
                    packageName = "com.instagram.android",
                    enabled = true,
                    useCustomTimings = true,
                    usageLimitSeconds = 900,
                    freezeDurationSeconds = 600,
                    idleResetSeconds = 120
                )
            )
        )

        val effective = settings.effectiveRuleFor("com.instagram.android")
        assertNotNull(effective)
        assertEquals(900, effective!!.usageLimitSeconds)
        assertEquals(600, effective.freezeDurationSeconds)
        assertEquals(120, effective.idleResetSeconds)
    }

    @Test
    fun effectiveRule_returnsNull_whenDisabled() {
        val settings = UnloopSettings(
            rules = mapOf(
                "com.example.app" to AppRule(packageName = "com.example.app", enabled = false)
            )
        )
        assertNull(settings.effectiveRuleFor("com.example.app"))
    }

    @Test
    fun formatHelpers_produceCleanStrings() {
        assertEquals("10m", formatDurationCompact(600))
        assertEquals("2m 30s", formatDurationCompact(150))
        assertEquals("15s", formatDurationCompact(15))
        assertEquals("05:00", formatTimerClock(300))
        assertEquals("1:05:09", formatTimerClock(3909))
    }
}
