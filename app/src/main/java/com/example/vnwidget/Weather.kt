package com.example.vnwidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.SystemClock
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

object Weather {
    const val PREFS = "vnwidget"
    const val DEFAULT_NAME = "H\u00E0 N\u1ED9i"
    const val DEFAULT_LAT = "20.9630"
    const val DEFAULT_LON = "105.8327"

    const val DEFAULT_REFRESH_IDX = 1

    val REFRESH_NAMES: List<String> = listOf(
        "Auto",
        "30 ph\u00FAt (m\u1EB7c \u0111\u1ECBnh)",
        "1 gi\u1EDD",
        "3 gi\u1EDD",
        "6 gi\u1EDD",
        "12 gi\u1EDD",
        "24 gi\u1EDD"
    )

    private val REFRESH_MS: LongArray = longArrayOf(
        0L,
        30L * 60_000L,
        60L * 60_000L,
        3L * 60L * 60_000L,
        6L * 60L * 60_000L,
        12L * 60L * 60_000L,
        24L * 60L * 60_000L
    )

    fun refreshIntervalMs(prefs: SharedPreferences): Long {
        val idx = prefs.getInt("refresh_idx", DEFAULT_REFRESH_IDX).coerceIn(0, REFRESH_MS.lastIndex)
        return REFRESH_MS[idx]
    }

    private fun refreshPendingIntent(c: Context): PendingIntent {
        val i = Intent(c, WidgetRefreshReceiver::class.java)
        return PendingIntent.getBroadcast(
            c,
            7002,
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun schedule(c: Context) {
        val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = refreshPendingIntent(c)
        am.cancel(pi)
        val interval = refreshIntervalMs(prefs)
        if (interval <= 0L || !BaseWidget.hasAny(c)) return
        am.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + interval,
            pi
        )
    }

    fun fetch(c: Context, force: Boolean) {
        val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (prefs.getBoolean("auto_gps", false)) {
            try {
                val loc = Gps.lastKnown(c)
                if (loc != null) {
                    Gps.applyLocation(c, loc, false)
                }
            } catch (_: Throwable) {
            }
        }
        val interval = refreshIntervalMs(prefs)
        val minAge = if (interval > 0L) (interval - 60_000L).coerceAtLeast(600_000L) else 600_000L
        if (!force && now - prefs.getLong("last", 0L) < minAge) {
            return
        }
        val lat = prefs.getString("lat", DEFAULT_LAT) ?: DEFAULT_LAT
        val lon = prefs.getString("lon", DEFAULT_LON) ?: DEFAULT_LON
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code,relative_humidity_2m,wind_speed_10m" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,uv_index_max" +
            "&timezone=auto&forecast_days=8"
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        try {
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).readText()
            prefs.edit()
                .putString("wjson", body)
                .putLong("last", now)
                .apply()
        } finally {
            conn.disconnect()
        }
        if (prefs.getBoolean("show_extra", true)) {
            try {
                fetchAir(prefs, lat, lon)
            } catch (_: Throwable) {
            }
        }
    }

    private fun fetchAir(prefs: SharedPreferences, lat: String, lon: String) {
        val url = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=$lat&longitude=$lon" +
            "&current=us_aqi,pm2_5&timezone=auto"
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 6_000
        conn.readTimeout = 6_000
        try {
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).readText()
            prefs.edit()
                .putString("ajson", body)
                .apply()
        } finally {
            conn.disconnect()
        }
    }

    fun iconRes(code: Int): Int = when (code) {
        0 -> R.drawable.ic_wx_sun
        1, 2 -> R.drawable.ic_wx_partly
        3 -> R.drawable.ic_wx_cloud
        45, 48 -> R.drawable.ic_wx_fog
        in 51..57 -> R.drawable.ic_wx_drizzle
        in 61..67 -> R.drawable.ic_wx_rain
        in 71..77 -> R.drawable.ic_wx_snow
        in 80..82 -> R.drawable.ic_wx_drizzle
        85, 86 -> R.drawable.ic_wx_snow
        in 95..99 -> R.drawable.ic_wx_storm
        else -> R.drawable.ic_wx_partly
    }

    fun desc(code: Int): String = when (code) {
        0 -> "Tr\u1EDDi quang"
        1 -> "\u00CDt m\u00E2y"
        2 -> "C\u00F3 m\u00E2y r\u1EA3i r\u00E1c"
        3 -> "Nhi\u1EC1u m\u00E2y"
        45, 48 -> "S\u01B0\u01A1ng m\u00F9"
        in 51..57 -> "M\u01B0a ph\u00F9n"
        in 61..65 -> "M\u01B0a"
        66, 67 -> "M\u01B0a l\u1EA1nh"
        in 71..77 -> "Tuy\u1EBFt"
        in 80..82 -> "M\u01B0a r\u00E0o"
        85, 86 -> "Tuy\u1EBFt r\u01A1i"
        in 95..99 -> "D\u00F4ng"
        else -> "Kh\u00F4ng r\u00F5"
    }
}
