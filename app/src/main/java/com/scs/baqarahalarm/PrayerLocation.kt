package com.scs.baqarahalarm

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

object PrayerLocation {

    fun hasPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

    /** GPS/Network fix lo; 20s timeout. onFix(lat, lng) ya onFail(msg) */
    fun getFix(
        ctx: Context,
        onFix: (Double, Double) -> Unit,
        onFail: (String) -> Unit
    ) {
        // Permission yahan check karo — user ne deny/withdraw kiya to SecurityException
        // crash ya lint MissingPermission error, na lastKnownLocation, na requestUpdates.
        val fine = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            onFail("Location permission nahi — Settings se allow karo")
            return
        }
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) {
            onFail("GPS/Network location on nahi (Settings me location on karo)")
            return
        }
        val handler = Handler(Looper.getMainLooper())
        var finished = false
        // Ek hi completion: fix ho jaye to timeout callback cancel — warna live fix
        // ke baad bhi 20s baad false "timeout" onFail fire hota tha.
        fun finish(fix: Pair<Double, Double>?) {
            if (finished) return
            finished = true
            handler.removeCallbacksAndMessages(null)
            if (fix != null) onFix(fix.first, fix.second)
            else onFail("Location timeout (GPS poori nahi hui — baad me dobara try karo)")
        }
        val last = providers.firstNotNullOfOrNull {
            runCatching { lm.getLastKnownLocation(it) }.getOrNull()
        }
        if (last != null && System.currentTimeMillis() - last.time < 5 * 60_000) {
            finish(last.latitude to last.longitude)
            return
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                lm.removeUpdates(this)
                finish(location.latitude to location.longitude)
            }
        }
        providers.forEach { runCatching { lm.requestLocationUpdates(it, 1000L, 0f, listener) } }
        handler.postDelayed({ lm.removeUpdates(listener); finish(null) }, 20_000)
    }
}