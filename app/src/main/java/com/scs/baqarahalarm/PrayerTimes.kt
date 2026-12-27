package com.scs.baqarahalarm

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Prayer times (5 salat) — pure math, no network.
 * Algorithm: standard hour-angle method (sun declination + equation of time),
 * Asr shadow factor 1 (Shafi'i/Maliki/Hanbali) ya 2 (Hanafi).
 * Sources (research): praytimes.org/docs/calculation & methodology.md
 * (asr altitude = atan(1 / (k + tan|φ − δ|))).
 */
object PrayerTimes {

    val NAMES = arrayOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")

    data class Method(
        val key: String,
        val name: String,
        val fajr: Double,
        val isha: Double,
        val maghribAngle: Double? = null
    )

    val methods: List<Method> = listOf(
        Method("MWL", "Muslim World League", 18.0, 17.0),
        Method("ISNA", "ISNA", 15.0, 15.0),
        Method("Egypt", "Egyptian (Cairo)", 19.5, 17.5),
        Method("Karachi", "Karachi (India/Pak)", 18.0, 18.0),
        Method("Tehran", "Tehran", 17.7, 14.0, 4.5),
        Method("France", "France", 12.0, 12.0),
        Method("Singapore", "Singapore", 20.0, 18.0)
    )

    fun method(index: Int): Method = methods.getOrElse(index) { methods[3] }

    /**
     * @return map of prayer name -> epoch millis (local time zone) for the given date.
     *         Null crossing (high latitude) ke liye fallback: Fajr=sunrise, Isha=sunset.
     */
    fun compute(
        date: LocalDate,
        lat: Double,
        lng: Double,
        tzId: String,
        method: Method,
        hanafi: Boolean
    ): Map<String, Long> {
        val zone = ZoneId.of(tzId)
        // totalSeconds SECONDS me hai — minutes ke liye /60 (pehle /60000 tha:
        // UTC+05:30 = 19800s -> 0.33 min ho jata tha, noon ~5.5 ghante shift)
        val tzMin: Double = zone.getRules().getOffset(java.time.LocalDateTime.of(date, java.time.LocalTime.MIDNIGHT)).totalSeconds.toDouble() / 60.0

        val n = date.dayOfYear.toDouble()
        val g = 2.0 * Math.PI / 365.0 * (n - 1.0)
        val decl = 0.006918 -
            0.399912 * cos(g) +
            0.070257 * sin(g) -
            0.006758 * cos(2 * g) +
            0.000907 * sin(2 * g) -
            0.002697 * cos(3 * g) +
            0.001480 * sin(3 * g)
        val eot = 229.18 * (
            0.000075 +
            0.001868 * cos(g) -
            0.032077 * sin(g) -
            0.014615 * cos(2 * g) -
            0.040849 * sin(2 * g)
            )

        // Solar noon (minutes, local wall time). tzMin is minutes; 4*lng converts lon to minutes.
        val noon = 720.0 + tzMin - 4.0 * lng - eot

        // Minutes from solar noon for a target sun altitude (+afternoon => after noon)
        fun minutesFromNoon(altitudeDeg: Double, afternoon: Boolean): Double? {
            val latR = Math.toRadians(lat)
            val decR = decl              // already radians
            val a = Math.toRadians(altitudeDeg)
            val denom = cos(latR) * cos(decR)
            if (abs(denom) < 1e-12) return null
            val c = (sin(a) - sin(latR) * sin(decR)) / denom
            if (c < -1.0 || c > 1.0) return null
            val hDeg = acos(c) * 180.0 / Math.PI
            val mins = hDeg / 15.0 * 60.0
            return if (afternoon) mins else -mins
        }

        val sunrise = noon + (minutesFromNoon(-0.833, false) ?: return emptyMap())
        val maghrib = noon + (minutesFromNoon(-(method.maghribAngle ?: 0.833), true) ?: return emptyMap())
        val fajr = noon + (minutesFromNoon(-method.fajr, false) ?: (sunrise - 10.0))
        val isha = noon + (minutesFromNoon(-method.isha, true) ?: (maghrib + 10.0))

        // Asr altitude: atan(1 / (k + tan|φ − δ|)), k = 1 (standard) ya 2 (Hanafi)
        val k = if (hanafi) 2.0 else 1.0
        val asrAlt = Math.toDegrees(atan(1.0 / (k + tan(abs(Math.toRadians(lat) - decl)))))
        val asr = noon + (minutesFromNoon(asrAlt, true) ?: (maghrib - 1.0))

        fun at(minutes: Double): Long {
            val ldt = LocalDateTime.of(date, java.time.LocalTime.MIDNIGHT).plusMinutes(minutes.toLong())
            return ldt.atZone(zone).toInstant().toEpochMilli()
        }

        return linkedMapOf(
            "Fajr" to at(fajr),
            "Dhuhr" to at(noon + 1.0),
            "Asr" to at(asr),
            "Maghrib" to at(maghrib),
            "Isha" to at(isha)
        )
    }
}