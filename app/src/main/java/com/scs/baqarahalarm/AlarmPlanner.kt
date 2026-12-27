package com.scs.baqarahalarm

import java.time.Instant
import java.time.ZoneId

/**
 * Pure alarm planning — no Android imports, JVM-testable (tests/alarm).
 *
 * Snooze aur Test dono ONE-SHOT hain: inka trigger relative hota hai (now+X)
 * aur ye real alarm state (Prefs.hour/minute/daily/enabled) ko kabhi touch
 * nahi karte — API me hi write ka koi rasta nahi. Pehle snooze/test
 * Prefs.hour/minute/daily overwrite karke real alarm ko hijack kar lete the.
 */
object AlarmPlanner {

    const val SNOOZE_MINUTES = 10L
    const val TEST_DELAY_MS = 60_000L

    /** Snooze one-shot: abhi se +10 minute. Real alarm par zero asar. */
    fun snoozeTrigger(now: Long): Long = now + SNOOZE_MINUTES * 60_000L

    /** Test one-shot: abhi se +60 second. Real alarm par zero asar. */
    fun testTrigger(now: Long): Long = now + TEST_DELAY_MS

    /**
     * Real alarm ka agla fire time (Prefs.nextTrigger ka tested core).
     * <= now ho to kal ke liye — purane Calendar logic se semantics match.
     */
    fun nextRealTrigger(hour: Int, minute: Int, now: Long, zone: ZoneId): Long {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val at = today.atTime(hour, minute).atZone(zone)
        return if (at.toInstant().toEpochMilli() > now) at.toInstant().toEpochMilli()
        else today.plusDays(1).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
    }
}
