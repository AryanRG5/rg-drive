package com.drdisagree.teledrive.core.backup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupStartDateFilterTest {

    // 26 Feb 2025, 00:00 UTC epoch ms (user ki misaal wali date).
    private val start = 1_740_528_000_000L
    private val dayMs = 24L * 60 * 60 * 1000

    @Test
    fun `file before start date is skipped`() {
        assertTrue(BackupStartDateFilter.shouldSkip(start - dayMs, start))
        assertTrue(BackupStartDateFilter.shouldSkip(start - 1, start))
    }

    @Test
    fun `file on or after start date is backed up`() {
        assertFalse(BackupStartDateFilter.shouldSkip(start, start))
        assertFalse(BackupStartDateFilter.shouldSkip(start + dayMs, start))
    }

    @Test
    fun `feature off means nothing is skipped`() {
        assertFalse(BackupStartDateFilter.shouldSkip(start - dayMs, 0L))
        assertFalse(BackupStartDateFilter.shouldSkip(1L, -5L))
    }

    @Test
    fun `unknown file date is not skipped`() {
        assertFalse(BackupStartDateFilter.shouldSkip(0L, start))
    }
}
