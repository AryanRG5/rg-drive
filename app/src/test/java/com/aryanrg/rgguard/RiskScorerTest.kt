package com.aryanrg.rgguard

import com.aryanrg.rgguard.scanner.RiskScorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskScorerTest {

    private fun signals(
        granted: Set<String> = emptySet(),
        requested: Set<String> = emptySet(),
        accessibility: Boolean = false,
        admin: Boolean = false,
        installer: String? = "com.android.vending",
        system: Boolean = false,
        debuggable: Boolean = false
    ) = RiskScorer.Signals(granted, requested, accessibility, admin, installer, system, debuggable)

    @Test fun cleanStoreAppScoresZero() {
        assertEquals(0, RiskScorer.score(signals()).score)
    }

    @Test fun smsAndAccessibilityScoreHigh() {
        val r = RiskScorer.score(
            signals(granted = setOf("android.permission.READ_SMS"), accessibility = true)
        )
        assertTrue(r.score >= 43)
        assertTrue(r.reasons.any { it.contains("Accessibility") })
    }

    @Test fun sideloadedAloneIsNotMalware() {
        val r = RiskScorer.score(signals(installer = null))
        assertTrue("sideload alone must stay low", r.score <= 6)
    }

    @Test fun systemAppDiscounted() {
        val user = RiskScorer.score(signals(granted = setOf("android.permission.CAMERA")))
        val system = RiskScorer.score(signals(granted = setOf("android.permission.CAMERA"), system = true))
        assertTrue(system.score < user.score)
    }

    @Test fun scoreCappedAt100() {
        val all = RiskScorer.permissionWeights.keys
        val r = RiskScorer.score(signals(granted = all, accessibility = true, admin = true))
        assertEquals(100, r.score)
    }
}
