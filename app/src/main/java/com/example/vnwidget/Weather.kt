package com.example.vnwidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.concurrent.atomic.AtomicLong

object Weather {
    const val PREFS = "vnwidget"
    const val DEFAULT_NAME = "H\u00E0 N\u1ED9i"
    const val DEFAULT_LAT = "20.9630"
    const val DEFAULT_LON = "105.8327"
    private val prefsWriteLock = Any()
    private val fetchGen = AtomicLong(0L)

    fun parseCoord(raw: String?, min: Double, max: Double): Double? {
        val norm = raw?.trim()?.replace(',', '.') ?: return null
        val v = norm.toDoubleOrNull() ?: return null
        if (!v.isFinite() || v < min || v > max) return null
        return v
    }

    private fun isValidJsonBody(body: String): Boolean {
        return try {
            org.json.JSONObject(body).has("current")
        } catch (_: Throwable) {
            false
        }
    }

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

    fun minRefreshAgeMs(prefs: SharedPreferences): Long {
        val interval = refreshIntervalMs(prefs)
        return if (interval > 0L) (interval - 60_000L).coerceAtLeast(600_000L) else 600_000L
    }

    const val ACTION_MIDNIGHT = "com.example.vnwidget.MIDNIGHT_REFRESH"
    private const val REFRESH_REQ_CODE = 7002
    private const val MIDNIGHT_REQ_CODE = 7003
    private const val SYNC_JOB_ID = 7004
    private const val AUTO_JOB_INTERVAL_MS = 30L * 60_000L

    private fun refreshPendingIntent(c: Context): PendingIntent {
        val i = Intent(c, WidgetRefreshReceiver::class.java)
        return PendingIntent.getBroadcast(
            c,
            REFRESH_REQ_CODE,
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun midnightPendingIntent(c: Context): PendingIntent {
        val i = Intent(c, WidgetRefreshReceiver::class.java).setAction(ACTION_MIDNIGHT)
        return PendingIntent.getBroadcast(
            c,
            MIDNIGHT_REQ_CODE,
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun nextMidnightMs(nowMs: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMs
        cal.add(Calendar.DAY_OF_YEAR, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 5)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun hasPendingAlarm(c: Context, reqCode: Int, action: String?): Boolean {
        val i = Intent(c, WidgetRefreshReceiver::class.java)
        if (action != null) i.action = action
        return PendingIntent.getBroadcast(
            c,
            reqCode,
            i,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) != null
    }

    private fun todayKey(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    }

    fun scheduleMidnight(
        c: Context,
        hasWidgets: Boolean = BaseWidget.hasAny(c),
        forceReset: Boolean = false
    ) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!hasWidgets) {
            am.cancel(midnightPendingIntent(c))
            prefs.edit().remove("last_midnight_day").apply()
            return
        }
        val dayKey = todayKey()
        if (!forceReset &&
            prefs.getInt("last_midnight_day", -1) == dayKey &&
            hasPendingAlarm(c, MIDNIGHT_REQ_CODE, ACTION_MIDNIGHT)
        ) {
            return
        }
        val pi = midnightPendingIntent(c)
        am.cancel(pi)
        val triggerAt = nextMidnightMs()
        if (Build.VERSION.SDK_INT >= 31 && am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
        prefs.edit().putInt("last_midnight_day", dayKey).apply()
    }

    fun scheduleJob(c: Context, hasWidgets: Boolean = BaseWidget.hasAny(c)) {
        val js = c.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        if (!hasWidgets) {
            js.cancel(SYNC_JOB_ID)
            return
        }
        val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val interval = refreshIntervalMs(prefs)
        val periodMs = if (interval > 0L) interval.coerceAtLeast(15L * 60_000L) else AUTO_JOB_INTERVAL_MS
        val existing = js.getPendingJob(SYNC_JOB_ID)
        if (existing != null && existing.intervalMillis == periodMs) return
        val job = JobInfo.Builder(SYNC_JOB_ID, ComponentName(c, WidgetSyncJobService::class.java))
            .setPeriodic(periodMs)
            .setPersisted(true)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_NONE)
            .build()
        try {
            js.schedule(job)
        } catch (_: Throwable) {
        }
    }

    fun schedule(
        c: Context,
        hasWidgets: Boolean = BaseWidget.hasAny(c),
        forceReset: Boolean = false
    ) {
        val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (!hasWidgets) {
            am.cancel(refreshPendingIntent(c))
            prefs.edit().remove("last_sched_interval").apply()
            scheduleMidnight(c, hasWidgets = false, forceReset = forceReset)
            scheduleJob(c, hasWidgets = false)
            return
        }
        val interval = refreshIntervalMs(prefs)
        if (interval <= 0L) {
            if (forceReset || hasPendingAlarm(c, REFRESH_REQ_CODE, null)) {
                am.cancel(refreshPendingIntent(c))
            }
            if (prefs.getLong("last_sched_interval", -1L) != 0L) {
                prefs.edit().putLong("last_sched_interval", 0L).apply()
            }
        } else if (forceReset ||
            prefs.getLong("last_sched_interval", -1L) != interval ||
            !hasPendingAlarm(c, REFRESH_REQ_CODE, null)
        ) {
            val pi = refreshPendingIntent(c)
            am.cancel(pi)
            am.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + interval,
                pi
            )
            prefs.edit().putLong("last_sched_interval", interval).apply()
        }
        scheduleMidnight(c, hasWidgets = true, forceReset = forceReset)
        scheduleJob(c, hasWidgets = true)
    }

    data class PlaceResult(
        val name: String,
        val admin: String,
        val country: String,
        val lat: Double,
        val lon: Double
    ) {
        fun displayLabel(): String {
            val parts = ArrayList<String>()
            parts.add(name)
            if (admin.isNotBlank() && !admin.equals(name, ignoreCase = true)) parts.add(admin)
            if (country.isNotBlank()) parts.add(country)
            return parts.joinToString(", ")
        }
    }

    private fun coordsMatch(prefs: SharedPreferences, reqLat: String, reqLon: String): Boolean {
        val curLat = parseCoord(prefs.getString("lat", DEFAULT_LAT), -90.0, 90.0)
            ?.let { Gps.fmt(it) } ?: DEFAULT_LAT
        val curLon = parseCoord(prefs.getString("lon", DEFAULT_LON), -180.0, 180.0)
            ?.let { Gps.fmt(it) } ?: DEFAULT_LON
        return curLat == reqLat && curLon == reqLon
    }

    fun fetch(
        c: Context,
        force: Boolean,
        includeAir: Boolean = false,
        shortTimeout: Boolean = false
    ) {
        val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!shortTimeout && prefs.getBoolean("auto_gps", false)) {
            try {
                val loc = Gps.lastKnown(c)
                if (loc != null) {
                    Gps.applyLocation(c, loc, false)
                }
            } catch (_: Throwable) {
            }
        }
        val lat = parseCoord(prefs.getString("lat", DEFAULT_LAT), -90.0, 90.0)
            ?.let { Gps.fmt(it) } ?: DEFAULT_LAT
        val lon = parseCoord(prefs.getString("lon", DEFAULT_LON), -180.0, 180.0)
            ?.let { Gps.fmt(it) } ?: DEFAULT_LON
        val minAge = minRefreshAgeMs(prefs)
        if (!force && now - prefs.getLong("last", 0L) < minAge) {
            if (includeAir && prefs.getString("ajson", null).isNullOrBlank()) {
                val gen = fetchGen.get()
                try {
                    fetchAir(prefs, lat, lon, gen, shortTimeout)
                } catch (_: Throwable) {
                }
            }
            return
        }
        val myGen = fetchGen.incrementAndGet()
        val wantAir = includeAir || prefs.getBoolean("show_extra", true)
        val airThread = if (wantAir) {
            Thread {
                try {
                    fetchAir(prefs, lat, lon, myGen, shortTimeout)
                } catch (_: Throwable) {
                }
            }.apply { start() }
        } else {
            null
        }
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,apparent_temperature,is_day,weather_code,relative_humidity_2m,dew_point_2m,precipitation,wind_speed_10m,wind_direction_10m,uv_index" +
            "&hourly=temperature_2m,weather_code,precipitation_probability,precipitation,wind_speed_10m,wind_direction_10m,uv_index,is_day" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,uv_index_max,wind_speed_10m_max,wind_direction_10m_dominant" +
            "&timezone=auto&forecast_days=16"
        val conn = URL(url).openConnection() as HttpURLConnection
        val wxTimeout = if (shortTimeout) 4_000 else 8_000
        conn.connectTimeout = wxTimeout
        conn.readTimeout = wxTimeout
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            if (!isValidJsonBody(body)) {
                throw IllegalStateException("Invalid weather JSON")
            }
            val savedAt = System.currentTimeMillis()
            synchronized(prefsWriteLock) {
                if (myGen >= fetchGen.get() && coordsMatch(prefs, lat, lon)) {
                    prefs.edit()
                        .putString("wjson", body)
                        .putLong("last", savedAt)
                        .apply()
                }
            }
        } finally {
            conn.disconnect()
        }
        if (airThread != null) {
            val airWaitMs = if (shortTimeout) 4_000L else 7_000L
            try {
                airThread.join(airWaitMs)
            } catch (_: InterruptedException) {
            }
        }
    }

    private fun fetchAir(
        prefs: SharedPreferences,
        lat: String,
        lon: String,
        myGen: Long,
        shortTimeout: Boolean = false
    ) {
        val url = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=$lat&longitude=$lon" +
            "&current=us_aqi,pm2_5,pm10,ozone,nitrogen_dioxide" +
            "&hourly=us_aqi,pm2_5&timezone=auto&forecast_days=7"
        val conn = URL(url).openConnection() as HttpURLConnection
        val airTimeout = if (shortTimeout) 3_000 else 6_000
        conn.connectTimeout = airTimeout
        conn.readTimeout = airTimeout
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            if (!isValidJsonBody(body)) return
            val savedAt = System.currentTimeMillis()
            synchronized(prefsWriteLock) {
                if (myGen >= fetchGen.get() && coordsMatch(prefs, lat, lon)) {
                    prefs.edit()
                        .putString("ajson", body)
                        .putLong("ajson_ts", savedAt)
                        .putInt("ajson_hash", body.hashCode())
                        .apply()
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    fun searchPlaces(query: String): List<PlaceResult> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val encoded = java.net.URLEncoder.encode(q, "UTF-8")
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=8&language=vi&format=json"
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8_000
        conn.readTimeout = 8_000
        return try {
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val arr = org.json.JSONObject(body).optJSONArray("results") ?: return emptyList()
            val out = ArrayList<PlaceResult>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim()
                if (name.isEmpty()) continue
                out.add(
                    PlaceResult(
                        name = name,
                        admin = o.optString("admin1", "").trim(),
                        country = o.optString("country", "").trim(),
                        lat = o.optDouble("latitude", 0.0),
                        lon = o.optDouble("longitude", 0.0)
                    )
                )
            }
            out
        } catch (_: Throwable) {
            emptyList()
        } finally {
            conn.disconnect()
        }
    }

    fun iconRes(code: Int, isDay: Boolean = true): Int = when (code) {
        0, 1 -> if (isDay) R.drawable.ic_wx_sun else R.drawable.ic_wx_moon
        2 -> if (isDay) R.drawable.ic_wx_partly else R.drawable.ic_wx_partly_night
        3 -> R.drawable.ic_wx_cloud
        45, 48 -> R.drawable.ic_wx_fog
        in 51..57, in 61..67, in 80..82 -> R.drawable.ic_wx_rain
        in 71..77, 85, 86 -> R.drawable.ic_wx_snow
        in 95..99 -> R.drawable.ic_wx_storm
        else -> if (isDay) R.drawable.ic_wx_partly else R.drawable.ic_wx_partly_night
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
