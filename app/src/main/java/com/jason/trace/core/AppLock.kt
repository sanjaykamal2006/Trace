package com.jason.trace.core

/**
 * Slice 5: app lock policy (spec: fingerprint and any screen lock).
 * Pure decision logic, unit-tested; the biometric prompt itself is
 * Android UI in TraceApp.
 *
 * Rules: lock is opt-in (default off, so nobody gets locked out of
 * their own expenses by an update), never during first onboarding,
 * and re-locks only after the app has been in the background for
 * [RELOCK_AFTER_MILLIS] — switching to GPay to check a payment and
 * coming straight back should not demand a fingerprint every time.
 */
object AppLock {

    const val RELOCK_AFTER_MILLIS = 30_000L

    /** Cold start: lock only if enabled and onboarding is done. */
    fun lockOnColdStart(enabled: Boolean, onboardingDone: Boolean): Boolean =
        enabled && onboardingDone

    /**
     * Returning to the foreground: re-lock if enabled, onboarding is
     * done, we have actually been backgrounded, and the grace period
     * has passed.
     */
    fun shouldRelock(
        enabled: Boolean,
        onboardingDone: Boolean,
        backgroundedAtMillis: Long?,
        nowMillis: Long
    ): Boolean {
        if (!enabled || !onboardingDone) return false
        val backgroundedAt = backgroundedAtMillis ?: return false
        return nowMillis - backgroundedAt >= RELOCK_AFTER_MILLIS
    }
}
