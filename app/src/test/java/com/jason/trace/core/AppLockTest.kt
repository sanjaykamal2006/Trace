package com.jason.trace.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockTest {

    @Test
    fun `cold start locks only when enabled and onboarding done`() {
        assertTrue(AppLock.lockOnColdStart(enabled = true, onboardingDone = true))
        assertFalse(AppLock.lockOnColdStart(enabled = false, onboardingDone = true))
        assertFalse(AppLock.lockOnColdStart(enabled = true, onboardingDone = false))
    }

    @Test
    fun `quick app switch does not relock, long absence does`() {
        val backgroundedAt = 1_000_000L
        assertFalse(
            AppLock.shouldRelock(true, true, backgroundedAt, backgroundedAt + 5_000)
        )
        assertTrue(
            AppLock.shouldRelock(
                true, true, backgroundedAt,
                backgroundedAt + AppLock.RELOCK_AFTER_MILLIS
            )
        )
    }

    @Test
    fun `never relocks when disabled, onboarding, or never backgrounded`() {
        assertFalse(AppLock.shouldRelock(false, true, 0L, 10_000_000L))
        assertFalse(AppLock.shouldRelock(true, false, 0L, 10_000_000L))
        assertFalse(AppLock.shouldRelock(true, true, null, 10_000_000L))
    }
}
