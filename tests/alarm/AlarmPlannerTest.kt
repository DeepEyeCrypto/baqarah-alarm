package com.scs.baqarahalarm

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * JVM regression: snooze / test-mode real alarm ko overwrite karte the
 * (Prefs.hour/minute/daily/enabled likh dete the). Planner API me one-shot
 * triggers ke paas real-alarm state ka access hi nahi — overwrite structurally
 * impossible. Abhi RED hai (AlarmPlanner exist nahi karta).
 */
fun main() {
    val zone = ZoneId.of("Asia/Karachi")
    val now = ZonedDateTime.of(2026, 12, 27, 12, 0, 0, 0, zone).toInstant().toEpochMilli()

    // 1. Snooze one-shot = +10 min, test one-shot = +60 s — relative triggers only
    check(AlarmPlanner.snoozeTrigger(now) == now + 10 * 60_000L) { "snooze must be now+10min" }
    check(AlarmPlanner.testTrigger(now) == now + 60_000L) { "test must be now+60s" }

    // 2. Real alarm math stays independent of snooze/test (bug repro):
    //    alarm 6:30 daily, abhi 12:00 -> agla fire KAL 6:30, aaj ka snooze isse touch nahi karta
    val realNext = AlarmPlanner.nextRealTrigger(6, 30, now, zone)
    val realNextLdt = LocalDateTime.ofInstant(Instant.ofEpochMilli(realNext), zone)
    check(realNextLdt == LocalDateTime.of(2026, 12, 28, 6, 30)) {
        "after snooze window, real alarm must still be next-day 06:30, got $realNextLdt"
    }

    // 3. Before today's fire time -> today
    val morning = ZonedDateTime.of(2026, 12, 27, 5, 0, 0, 0, zone).toInstant().toEpochMilli()
    val today = AlarmPlanner.nextRealTrigger(6, 30, morning, zone)
    check(LocalDateTime.ofInstant(Instant.ofEpochMilli(today), zone) == LocalDateTime.of(2026, 12, 27, 6, 30)) {
        "before fire time, next trigger must be today"
    }

    // 4. Exactly at fire time -> tomorrow (<= semantics, Prefs ke purane Calendar logic se match)
    val atFire = ZonedDateTime.of(2026, 12, 27, 6, 30, 0, 0, zone).toInstant().toEpochMilli()
    val afterFire = AlarmPlanner.nextRealTrigger(6, 30, atFire, zone)
    check(LocalDateTime.ofInstant(Instant.ofEpochMilli(afterFire), zone) == LocalDateTime.of(2026, 12, 28, 6, 30)) {
        "at exact fire time, next trigger must be tomorrow"
    }

    // 5. Half-hour zone correctness (UTC+05:30)
    val kZone = ZoneId.of("Asia/Kolkata")
    val kNow = ZonedDateTime.of(2026, 12, 27, 12, 0, 0, 0, kZone).toInstant().toEpochMilli()
    val kNext = AlarmPlanner.nextRealTrigger(6, 30, kNow, kZone)
    check(LocalDateTime.ofInstant(Instant.ofEpochMilli(kNext), kZone) == LocalDateTime.of(2026, 12, 28, 6, 30)) {
        "half-hour zone next-trigger wrong"
    }

    // 6. DST boundary: 2:30 AM America/New_York spring-forward gap date ->
    //    java.time shifts safely, koi crash/April-derail nahi
    val dstZone = ZoneId.of("America/New_York")
    val dstNow = ZonedDateTime.of(2026, 3, 8, 1, 0, 0, 0, dstZone).toInstant().toEpochMilli()
    val dstNext = AlarmPlanner.nextRealTrigger(2, 30, dstNow, dstZone)
    val dstLdt = LocalDateTime.ofInstant(Instant.ofEpochMilli(dstNext), dstZone)
    check(dstLdt == LocalDateTime.of(2026, 3, 9, 2, 30) || dstLdt == LocalDateTime.of(2026, 3, 8, 3, 30)) {
        "DST-gap trigger unexpected: $dstLdt"
    }

    println("PASS alarm planner — snooze/test one-shot, real alarm preserved")
}
