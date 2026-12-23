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
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) {
            onFail("GPS/Network location on nahi (Settings me location on karo)")
            return
        }
        val last = providers.firstNotNullOfOrNull {
            runCatching { lm.getLastKnownLocation(it) }.getOrNull()
        }
        if (last != null && System.currentTimeMillis() - last.time < 5 * 60_000) {
            onFix(last.latitude, last.longitude)
            return
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                lm.removeUpdates(this)
                onFix(location.latitude, location.longitude)
            }
        }
        providers.forEach { runCatching { lm.requestLocationUpdates(it, 1000L, 0f, listener) } }
        Handler(Looper.getMainLooper()).postDelayed({
            lm.removeUpdates(listener)
            onFail("Location timeout (GPS poori nahi hui — baad me dobara try karo)")
        }, 20_000)
    }
}