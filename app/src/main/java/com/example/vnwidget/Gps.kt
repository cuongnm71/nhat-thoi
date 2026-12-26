package com.example.vnwidget

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

object Gps {
    fun hasForeground(c: Context): Boolean {
        return c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    fun hasBackground(c: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun lastKnown(c: Context): Location? {
        if (!hasForeground(c)) return null
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        try {
            for (p in lm.getProviders(true)) {
                val loc = lm.getLastKnownLocation(p)
                if (loc != null && (best == null || loc.time > best.time)) {
                    best = loc
                }
            }
        } catch (_: Throwable) {
        }
        return best
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun current(c: Context, onResult: (Location?) -> Unit) {
        if (!hasForeground(c)) {
            onResult(null)
            return
        }
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val provider = when {
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> null
        }
        if (provider == null) {
            onResult(lastKnown(c))
            return
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val handler = Handler(Looper.getMainLooper())
                val cs = CancellationSignal()
                val done = AtomicBoolean(false)
                val timeout = Runnable {
                    if (done.compareAndSet(false, true)) {
                        try {
                            cs.cancel()
                        } catch (_: Throwable) {
                        }
                        onResult(lastKnown(c))
                    }
                }
                handler.postDelayed(timeout, 15_000L)
                lm.getCurrentLocation(provider, cs, c.mainExecutor) { loc ->
                    if (done.compareAndSet(false, true)) {
                        handler.removeCallbacks(timeout)
                        onResult(loc ?: lastKnown(c))
                    }
                }
            } else {
                val handler = Handler(Looper.getMainLooper())
                var done = false
                lateinit var listener: LocationListener
                val timeout = Runnable {
                    if (done) return@Runnable
                    done = true
                    try {
                        lm.removeUpdates(listener)
                    } catch (_: Throwable) {
                    }
                    onResult(lastKnown(c))
                }
                listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        if (done) return
                        done = true
                        handler.removeCallbacks(timeout)
                        onResult(location)
                    }

                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                }
                lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                handler.postDelayed(timeout, 15_000L)
            }
        } catch (_: Throwable) {
            onResult(lastKnown(c))
        }
    }

    @Suppress("DEPRECATION")
    fun placeName(c: Context, lat: Double, lon: Double): String {
        try {
            if (Geocoder.isPresent()) {
                val list = Geocoder(c, Locale("vi", "VN")).getFromLocation(lat, lon, 1)
                if (!list.isNullOrEmpty()) {
                    val a = list[0]
                    val name = a.subLocality ?: a.locality ?: a.subAdminArea ?: a.adminArea
                    if (!name.isNullOrEmpty()) return name
                }
            }
        } catch (_: Throwable) {
        }
        return "V\u1ECB tr\u00ED GPS"
    }

    fun fmt(v: Double): String = String.format(Locale.US, "%.4f", v)

    fun applyLocation(c: Context, loc: Location, resolveName: Boolean) {
        val prefs = c.getSharedPreferences("vnwidget", Context.MODE_PRIVATE)
        val oldLat = prefs.getString("lat", null)?.toDoubleOrNull()
        val oldLon = prefs.getString("lon", null)?.toDoubleOrNull()
        val moved = if (oldLat != null && oldLon != null) {
            val out = FloatArray(1)
            Location.distanceBetween(oldLat, oldLon, loc.latitude, loc.longitude, out)
            out[0] > 3000f
        } else {
            true
        }
        val name = if (resolveName || moved) {
            placeName(c, loc.latitude, loc.longitude)
        } else {
            null
        }
        val ed = prefs.edit()
        ed.putString("lat", fmt(loc.latitude))
        ed.putString("lon", fmt(loc.longitude))
        if (name != null) {
            ed.putString("name", name)
        }
        if (moved) {
            ed.putLong("last", 0L)
        }
        ed.apply()
    }
}
