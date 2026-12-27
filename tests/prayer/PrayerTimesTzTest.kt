package com.scs.baqarahalarm

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * JVM regression: timezone math bug — ZoneOffset.totalSeconds (seconds!) ko
 * /60000 se "minutes" bana rahe the => UTC+05:30 -> 0.33 min, prayer times
 * ghanton se galat. Abhi RED hai.
 */
fun main() {
    fun dhuhrLocal(lat: Double, lng: Double, tz: String, date: LocalDate): LocalTime {
        val times = PrayerTimes.compute(date, lat, lng, tz, PrayerTimes.methods[3], hanafi = true)
        check(times.isNotEmpty()) { "compute returned empty map (bad fallback path)" }
        return Instant.ofEpochMilli(times["Dhuhr"]!!).atZone(ZoneId.of(tz)).toLocalTime()
    }

    // Karachi UTC+05:00 (positive full-hour offset): solar noon ~12:33 in June
    val khi = dhuhrLocal(24.86, 67.01, "Asia/Karachi", LocalDate.of(2026, 6, 15))
    check(khi.isAfter(LocalTime.of(12, 0)) && khi.isBefore(LocalTime.of(13, 30))) {
        "Karachi Dhuhr $khi — timezone math bug (expected ~12:33, bug gives ~07:32)"
    }

    // New York UTC-04:00 DST (negative offset): solar noon ~12:55 EDT
    val ny = dhuhrLocal(40.71, -74.01, "America/New_York", LocalDate.of(2026, 6, 15))
    check(ny.isAfter(LocalTime.of(12, 0)) && ny.isBefore(LocalTime.of(14, 0))) {
        "New York (DST) Dhuhr $ny — bug gives ~16:56"
    }

    // Kolkata UTC+05:30 (half-hour offset, worst case): solar noon ~11:36
    val kol = dhuhrLocal(22.57, 88.37, "Asia/Kolkata", LocalDate.of(2026, 6, 15))
    check(kol.isAfter(LocalTime.of(11, 0)) && kol.isBefore(LocalTime.of(13, 0))) {
        "Kolkata Dhuhr $kol — half-hour offset bug gives ~06:06"
    }

    // Winter NY (standard -05:00, no DST): solar noon ~11:53
    val nyw = dhuhrLocal(40.71, -74.01, "America/New_York", LocalDate.of(2026, 12, 21))
    check(nyw.isAfter(LocalTime.of(11, 0)) && nyw.isBefore(LocalTime.of(13, 0))) {
        "New York (winter) Dhuhr $nyw"
    }

    // Order sanity — Fajr < Dhuhr < Asr < Maghrib < Isha (same zone)
    val khiTimes = PrayerTimes.compute(
        LocalDate.of(2026, 6, 15), 24.86, 67.01, "Asia/Karachi", PrayerTimes.methods[3], true
    )
    check(
        khiTimes["Fajr"]!! < khiTimes["Dhuhr"]!! && khiTimes["Dhuhr"]!! < khiTimes["Asr"]!! &&
            khiTimes["Asr"]!! < khiTimes["Maghrib"]!! && khiTimes["Maghrib"]!! < khiTimes["Isha"]!!
    ) { "Prayer order violated: $khiTimes" }

    println("PASS prayer-time timezone math (Karachi/NY-DST/Kolkata/NY-winter)")
}
