package com.example.service

import com.example.data.GuardDefaults

data class ActiveAppSession(
    val packageName: String,
    val appLabel: String,
    val targetSeconds: Int,
    val elapsedMillis: Long = 0L
) {
    val elapsedSeconds: Int
        get() = (elapsedMillis / 1_000L).toInt().coerceAtLeast(0)

    val isExpired: Boolean
        get() = elapsedSeconds >= targetSeconds
}

data class ScreenUnlockEvaluation(
    val didReset: Boolean,
    val lockedDurationSeconds: Int
)

/**
 * Pure-Kotlin monotonic timer and persistent per-app session tracker.
 * Per-app "How Long?" sessions stay alive across brief app switches and reset only after
 * the device remains locked for the configured lock cool-down (or when enforcement stops).
 */
class GuardSessionTracker {

    private val lock = Any()
    private val perAppSessions = LinkedHashMap<String, ActiveAppSession>()

    private var globalElapsedMillis: Long = 0L
    private var consecutiveOverrides: Int = 0
    private var lastTickElapsedRealtimeMs: Long? = null
    private var screenLockedAtElapsedRealtimeMs: Long? = null

    fun consumeDeltaMillis(nowElapsedRealtimeMs: Long, maxSingleStepMs: Long = 10_000L): Long =
        synchronized(lock) {
            val previous = lastTickElapsedRealtimeMs
            lastTickElapsedRealtimeMs = nowElapsedRealtimeMs
            if (previous == null) return@synchronized 0L
            val rawDelta = nowElapsedRealtimeMs - previous
            if (rawDelta <= 0L) 0L else rawDelta.coerceAtMost(maxSingleStepMs)
        }

    fun resetTickClock() = synchronized(lock) {
        lastTickElapsedRealtimeMs = null
    }

    fun getGlobalElapsedSeconds(): Int = synchronized(lock) {
        (globalElapsedMillis / 1_000L).toInt().coerceAtLeast(0)
    }

    fun getConsecutiveOverrides(): Int = synchronized(lock) {
        consecutiveOverrides
    }

    fun getSession(packageName: String): ActiveAppSession? = synchronized(lock) {
        perAppSessions[packageName]
    }

    fun isScreenLocked(): Boolean = synchronized(lock) {
        screenLockedAtElapsedRealtimeMs != null
    }

    /**
     * Records when the screen entered a locked/off state without wiping timers immediately.
     * Idempotent if already marked locked so repeated lock broadcasts don't reset the start time.
     */
    fun markScreenLocked(nowElapsedRealtimeMs: Long) = synchronized(lock) {
        if (screenLockedAtElapsedRealtimeMs == null) {
            screenLockedAtElapsedRealtimeMs = nowElapsedRealtimeMs
        }
        lastTickElapsedRealtimeMs = null
    }

    /**
     * Evaluates how long the screen remained locked once unlocked.
     * Resets elapsed time, escalation, and per-app sessions ONLY if the full cool-down elapsed;
     * otherwise keeps all session progress intact to defeat quick lock/unlock bypasses.
     */
    fun evaluateScreenUnlocked(
        nowElapsedRealtimeMs: Long,
        requiredCooldownSeconds: Int
    ): ScreenUnlockEvaluation? = synchronized(lock) {
        val lockedAt = screenLockedAtElapsedRealtimeMs ?: return@synchronized null
        screenLockedAtElapsedRealtimeMs = null
        lastTickElapsedRealtimeMs = null

        val lockedMillis = (nowElapsedRealtimeMs - lockedAt).coerceAtLeast(0L)
        val lockedSeconds = (lockedMillis / 1_000L).toInt()
        val requiredMillis = requiredCooldownSeconds
            .coerceIn(
                GuardDefaults.MIN_LOCK_COOLDOWN_SECONDS,
                GuardDefaults.MAX_LOCK_COOLDOWN_SECONDS
            ) * 1_000L

        if (lockedMillis >= requiredMillis) {
            globalElapsedMillis = 0L
            consecutiveOverrides = 0
            perAppSessions.clear()
            ScreenUnlockEvaluation(didReset = true, lockedDurationSeconds = lockedSeconds)
        } else {
            ScreenUnlockEvaluation(didReset = false, lockedDurationSeconds = lockedSeconds)
        }
    }

    fun startOrReplaceSession(
        packageName: String,
        appLabel: String,
        targetSeconds: Int
    ): ActiveAppSession = synchronized(lock) {
        val session = ActiveAppSession(
            packageName = packageName,
            appLabel = appLabel,
            targetSeconds = targetSeconds.coerceAtLeast(GuardDefaults.MIN_ESCALATED_INTERVAL_SECONDS),
            elapsedMillis = 0L
        )
        perAppSessions[packageName] = session
        session
    }

    fun advanceSession(packageName: String, deltaMillis: Long): ActiveAppSession? = synchronized(lock) {
        val current = perAppSessions[packageName] ?: return@synchronized null
        val updated = current.copy(elapsedMillis = current.elapsedMillis + deltaMillis.coerceAtLeast(0L))
        perAppSessions[packageName] = updated
        updated
    }

    fun advanceGlobal(deltaMillis: Long): Int = synchronized(lock) {
        globalElapsedMillis += deltaMillis.coerceAtLeast(0L)
        (globalElapsedMillis / 1_000L).toInt().coerceAtLeast(0)
    }

    /**
     * Called when the user confirms a Takeover challenge word to keep using their phone.
     * Increments consecutive overrides (if escalating friction is enabled) and arms the next
     * escalated target for either the active per-app session or the global timer.
     */
    fun recordTakeoverOverride(
        forSessionPackage: String?,
        forSessionLabel: String?,
        baseIntervalMinutes: Int,
        escalatingEnabled: Boolean
    ) = synchronized(lock) {
        if (escalatingEnabled) {
            consecutiveOverrides += 1
        }
        val nextTargetSeconds = GuardDefaults.effectiveIntervalSeconds(
            baseMinutes = baseIntervalMinutes,
            consecutiveOverrides = consecutiveOverrides,
            escalatingEnabled = escalatingEnabled
        )
        if (!forSessionPackage.isNullOrBlank()) {
            perAppSessions[forSessionPackage] = ActiveAppSession(
                packageName = forSessionPackage,
                appLabel = forSessionLabel ?: forSessionPackage,
                targetSeconds = nextTargetSeconds,
                elapsedMillis = 0L
            )
        } else {
            globalElapsedMillis = 0L
        }
    }

    fun resetOnScreenOff() = synchronized(lock) {
        globalElapsedMillis = 0L
        consecutiveOverrides = 0
        perAppSessions.clear()
        lastTickElapsedRealtimeMs = null
        screenLockedAtElapsedRealtimeMs = null
    }
}
