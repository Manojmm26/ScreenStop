package com.example.service

import com.example.data.GuardDefaults

data class ActiveAppSession(
    val packageName: String,
    val appLabel: String,
    val targetSeconds: Int,
    val elapsedMillis: Long = 0L,
    val cumulativeUsedMillis: Long = 0L
) {
    val elapsedSeconds: Int
        get() = (elapsedMillis / 1_000L).toInt().coerceAtLeast(0)

    val usedSeconds: Int
        get() = (maxOf(cumulativeUsedMillis, elapsedMillis) / 1_000L).toInt().coerceAtLeast(0)

    val isExpired: Boolean
        get() = elapsedSeconds >= targetSeconds
}

data class ScreenUnlockEvaluation(
    val didReset: Boolean,
    val lockedDurationSeconds: Int,
    val requiredCooldownSeconds: Int = GuardDefaults.DEFAULT_LOCK_COOLDOWN_SECONDS
)

/**
 * Pure-Kotlin monotonic timer and persistent per-app session tracker.
 * Per-app "How Long?" sessions stay alive across brief app switches and require the device
 * to remain locked for the full amount of time spent in that app before resetting.
 * The global continuous usage guard continues to use the configured default lock cool-down.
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
     * Returns the lock cool-down required to reset [sessionPackage] (the time actually used in
     * that app, uncapped so 15m+ sessions require 15m+ locked) or [defaultCooldownSeconds] for
     * global usage guard takeovers.
     */
    fun getRequiredCooldownSeconds(
        sessionPackage: String?,
        defaultCooldownSeconds: Int
    ): Int = synchronized(lock) {
        val safeDefault = clampDefaultCooldown(defaultCooldownSeconds)
        if (sessionPackage.isNullOrBlank()) return@synchronized safeDefault
        val session = perAppSessions[sessionPackage] ?: return@synchronized safeDefault
        if (session.usedSeconds > 0) session.usedSeconds else safeDefault
    }

    /**
     * Returns the longest active lock cool-down currently pending across global usage and any
     * prompted app sessions, or 0 if nothing needs cooling down.
     */
    fun getMaxPendingCooldownSeconds(defaultCooldownSeconds: Int): Int = synchronized(lock) {
        val safeDefault = clampDefaultCooldown(defaultCooldownSeconds)
        val globalPending = if (globalElapsedMillis > 0L || consecutiveOverrides > 0) safeDefault else 0
        val sessionPending = perAppSessions.values.maxOfOrNull { it.usedSeconds } ?: 0
        maxOf(globalPending, sessionPending)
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
     * - Each prompted per-app session resets ONLY once the screen stayed locked for at least the
     *   time actually spent in that app (`session.usedSeconds`), with no artificial 10m cap.
     * - The global continuous usage guard resets once locked for [requiredCooldownSeconds] (default).
     * - Escalation (`consecutiveOverrides`) clears only once the global cool-down passed and no
     *   prompted app session remains active.
     */
    fun evaluateScreenUnlocked(
        nowElapsedRealtimeMs: Long,
        requiredCooldownSeconds: Int,
        suspendedSessionPackage: String? = null
    ): ScreenUnlockEvaluation? = synchronized(lock) {
        val lockedAt = screenLockedAtElapsedRealtimeMs ?: return@synchronized null
        screenLockedAtElapsedRealtimeMs = null
        lastTickElapsedRealtimeMs = null

        val lockedMillis = (nowElapsedRealtimeMs - lockedAt).coerceAtLeast(0L)
        val lockedSeconds = (lockedMillis / 1_000L).toInt()
        val defaultCooldownSec = clampDefaultCooldown(requiredCooldownSeconds)
        val defaultRequiredMillis = defaultCooldownSec * 1_000L

        // Remember the suspended session's required cool-down before clearing eligible sessions.
        val suspendedSessionCooldownSec = suspendedSessionPackage
            ?.let { perAppSessions[it] }
            ?.usedSeconds
            ?.takeIf { it > 0 }

        // Evaluate each per-app session independently against the time spent inside that app.
        val iterator = perAppSessions.entries.iterator()
        while (iterator.hasNext()) {
            val session = iterator.next().value
            val sessionRequiredMillis = maxOf(session.cumulativeUsedMillis, session.elapsedMillis)
            if (lockedMillis >= sessionRequiredMillis) {
                iterator.remove()
            }
        }

        val globalDidReset = lockedMillis >= defaultRequiredMillis
        if (globalDidReset) {
            globalElapsedMillis = 0L
            if (perAppSessions.isEmpty()) {
                consecutiveOverrides = 0
            }
        }

        val targetDidReset = if (!suspendedSessionPackage.isNullOrBlank()) {
            suspendedSessionPackage !in perAppSessions
        } else {
            globalDidReset
        }
        val reportedCooldownSec = if (!suspendedSessionPackage.isNullOrBlank()) {
            suspendedSessionCooldownSec ?: defaultCooldownSec
        } else {
            defaultCooldownSec
        }

        ScreenUnlockEvaluation(
            didReset = targetDidReset,
            lockedDurationSeconds = lockedSeconds,
            requiredCooldownSeconds = reportedCooldownSec
        )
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
            elapsedMillis = 0L,
            cumulativeUsedMillis = 0L
        )
        perAppSessions[packageName] = session
        session
    }

    fun advanceSession(packageName: String, deltaMillis: Long): ActiveAppSession? = synchronized(lock) {
        val current = perAppSessions[packageName] ?: return@synchronized null
        val step = deltaMillis.coerceAtLeast(0L)
        val updated = current.copy(
            elapsedMillis = current.elapsedMillis + step,
            cumulativeUsedMillis = maxOf(current.cumulativeUsedMillis, current.elapsedMillis) + step
        )
        perAppSessions[packageName] = updated
        updated
    }

    fun advanceGlobal(deltaMillis: Long): Int = synchronized(lock) {
        globalElapsedMillis += deltaMillis.coerceAtLeast(0L)
        (globalElapsedMillis / 1_000L).toInt().coerceAtLeast(0)
    }

    /**
     * Called when the user confirms a Takeover challenge word to keep using their phone.
     * Increments consecutive overrides (if escalating friction is enabled), carries forward
     * cumulative time used in the prompted app so its reset cool-down reflects total unbroken
     * usage, and arms the next escalated target.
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
            val previous = perAppSessions[forSessionPackage]
            val carriedUsedMillis = previous?.let { maxOf(it.cumulativeUsedMillis, it.elapsedMillis) } ?: 0L
            perAppSessions[forSessionPackage] = ActiveAppSession(
                packageName = forSessionPackage,
                appLabel = forSessionLabel ?: previous?.appLabel ?: forSessionPackage,
                targetSeconds = nextTargetSeconds,
                elapsedMillis = 0L,
                cumulativeUsedMillis = carriedUsedMillis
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

    private fun clampDefaultCooldown(seconds: Int): Int = seconds.coerceIn(
        GuardDefaults.MIN_LOCK_COOLDOWN_SECONDS,
        GuardDefaults.MAX_LOCK_COOLDOWN_SECONDS
    )
}
