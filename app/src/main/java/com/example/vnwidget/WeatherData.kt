package com.example.vnwidget

import android.content.SharedPreferences
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

data class HourlyPoint(
    val isoTime: String,
    val hourLabel: String,
    val temp: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val precipProb: Int,
    val precipMm: Double,
    val windSpeed: Double,
    val windDir: Double,
    val uvIndex: Double,
    val aqi: Int?
)

data class DailyPoint(
    val isoDate: String,
    val dayLabel: String,
    val dateLabel: String,
    val weatherCode: Int,
    val nightWeatherCode: Int,
    val tempMax: Double,
    val tempMin: Double,
    val precipProbMax: Int,
    val precipSum: Double,
    val uvMax: Double,
    val windSpeedMax: Double,
    val windDirDom: Double,
    val aqiMax: Int?
)

data class AirCurrent(
    val usAqi: Int?,
    val pm25: Double?,
    val pm10: Double?,
    val ozone: Double?,
    val no2: Double?
)

data class WeatherSnapshot(
    val locationName: String,
    val updatedAtMs: Long,
    val temp: Double,
    val feelsLike: Double?,
    val weatherCode: Int,
    val isDay: Boolean,
    val humidity: Double?,
    val dewPoint: Double?,
    val precipCurrent: Double?,
    val precipTodaySum: Double?,
    val precipTodayProb: Int?,
    val windSpeed: Double?,
    val windDir: Double?,
    val uvCurrent: Double?,
    val uvTodayMax: Double?,
    val dayMax: Double?,
    val dayMin: Double?,
    val hourly: List<HourlyPoint>,
    val daily: List<DailyPoint>,
    val air: AirCurrent
)

object WeatherData {
    private val SHORT_DOW = arrayOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")

    private class CacheEntry(
        val wjson: String,
        val ajson: String?,
        val locName: String,
        val lastMs: Long,
        val snapshot: WeatherSnapshot
    )

    @Volatile
    private var cacheEntry: CacheEntry? = null

    fun load(prefs: SharedPreferences): WeatherSnapshot? {
        val wjson = prefs.getString("wjson", null) ?: return null
        val ajson = prefs.getString("ajson", null)
        val locName = (prefs.getString("name", Weather.DEFAULT_NAME) ?: Weather.DEFAULT_NAME)
            .ifBlank { Weather.DEFAULT_NAME }
        val lastMs = prefs.getLong("last", 0L)

        val cached = cacheEntry
        if (cached != null &&
            cached.lastMs == lastMs &&
            cached.locName == locName &&
            cached.wjson == wjson &&
            cached.ajson == ajson
        ) {
            return cached.snapshot
        }

        return try {
            val root = JSONObject(wjson)
            val cur = root.getJSONObject("current")
            val dailyObj = root.optJSONObject("daily")
            val hourlyObj = root.optJSONObject("hourly")

            val airHourlyByIso = HashMap<String, Int>()
            val airDailyMaxByDate = HashMap<String, Int>()
            var airCurrent = AirCurrent(null, null, null, null, null)

            if (!ajson.isNullOrBlank()) {
                try {
                    val aRoot = JSONObject(ajson)
                    val aCur = aRoot.optJSONObject("current")
                    if (aCur != null) {
                        airCurrent = AirCurrent(
                            usAqi = optNum(aCur, "us_aqi")?.roundToInt(),
                            pm25 = optNum(aCur, "pm2_5"),
                            pm10 = optNum(aCur, "pm10"),
                            ozone = optNum(aCur, "ozone"),
                            no2 = optNum(aCur, "nitrogen_dioxide")
                        )
                    }
                    val aHourly = aRoot.optJSONObject("hourly")
                    val aTimes = aHourly?.optJSONArray("time")
                    val aAqis = aHourly?.optJSONArray("us_aqi")
                    if (aTimes != null && aAqis != null) {
                        val n = minOf(aTimes.length(), aAqis.length())
                        for (i in 0 until n) {
                            val t = aTimes.optString(i, "")
                            if (t.length < 13 || aAqis.isNull(i)) continue
                            val v = aAqis.optDouble(i, Double.NaN)
                            if (v.isNaN()) continue
                            val iv = v.roundToInt()
                            airHourlyByIso[t] = iv
                            val dateKey = t.substring(0, 10)
                            val prev = airDailyMaxByDate[dateKey]
                            if (prev == null || iv > prev) {
                                airDailyMaxByDate[dateKey] = iv
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }

            val apiTime = cur.optString("time", "")
            val todayIso = if (apiTime.length >= 10) {
                apiTime.substring(0, 10)
            } else {
                LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            }
            val nowHourPrefix = if (apiTime.length >= 13) {
                apiTime.substring(0, 13)
            } else {
                java.time.LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH"))
            }

            val dayCodesByDate = HashMap<String, ArrayList<Int>>()
            val nightCodesByDate = HashMap<String, ArrayList<Int>>()
            val prevIsoByDate = HashMap<String, String>()
            val hourlyList = ArrayList<HourlyPoint>()
            if (hourlyObj != null) {
                val times = hourlyObj.optJSONArray("time")
                val temps = hourlyObj.optJSONArray("temperature_2m")
                val codes = hourlyObj.optJSONArray("weather_code")
                val probs = hourlyObj.optJSONArray("precipitation_probability")
                val precs = hourlyObj.optJSONArray("precipitation")
                val winds = hourlyObj.optJSONArray("wind_speed_10m")
                val wdirs = hourlyObj.optJSONArray("wind_direction_10m")
                val uvs = hourlyObj.optJSONArray("uv_index")
                val isDays = hourlyObj.optJSONArray("is_day")
                val totalH = times?.length() ?: 0
                var startIdx = 0
                for (i in 0 until totalH) {
                    val iso = times?.optString(i, "").orEmpty()
                    if (iso.length >= 13 && iso.substring(0, 13) >= nowHourPrefix) {
                        startIdx = i
                        break
                    }
                }
                for (i in 0 until totalH) {
                    val iso = times?.optString(i, "").orEmpty()
                    if (iso.length < 13) continue
                    val dateKey = iso.substring(0, 10)
                    val hh = iso.substring(11, 13).toIntOrNull() ?: 12
                    val code = optInt(codes, i, 0)
                    if (hh in 6..17) {
                        dayCodesByDate.getOrPut(dateKey) { ArrayList() }.add(code)
                    } else if (hh >= 18) {
                        nightCodesByDate.getOrPut(dateKey) { ArrayList() }.add(code)
                    } else {
                        val prevIso = prevIsoByDate.getOrPut(dateKey) {
                            runCatching {
                                LocalDate.parse(dateKey).minusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
                            }.getOrDefault("")
                        }
                        if (prevIso.isNotEmpty()) {
                            nightCodesByDate.getOrPut(prevIso) { ArrayList() }.add(code)
                        }
                    }
                    if (i >= startIdx && hourlyList.size < 48) {
                        val hhmm = if (iso.length >= 16) iso.substring(11, 16) else iso
                        hourlyList.add(
                            HourlyPoint(
                                isoTime = iso,
                                hourLabel = hhmm,
                                temp = optDouble(temps, i, 0.0),
                                weatherCode = code,
                                isDay = optInt(isDays, i, 1) == 1,
                                precipProb = optInt(probs, i, 0),
                                precipMm = optDouble(precs, i, 0.0),
                                windSpeed = optDouble(winds, i, 0.0),
                                windDir = optDouble(wdirs, i, 0.0),
                                uvIndex = optDouble(uvs, i, 0.0),
                                aqi = airHourlyByIso[iso]
                            )
                        )
                    }
                }
            }

            fun pickRepCode(codes: List<Int>?, fallback: Int): Int {
                if (codes.isNullOrEmpty()) return fallback
                val severe = codes.maxByOrNull { c ->
                    when {
                        c >= 95 -> 5
                        c in 61..86 -> 4
                        c in 51..57 -> 3
                        c in 45..48 -> 2
                        c == 3 -> 1
                        else -> 0
                    }
                } ?: fallback
                if (severe >= 51) return severe
                return codes.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: codes[codes.size / 2]
            }

            val dailyList = ArrayList<DailyPoint>()
            if (dailyObj != null) {
                val times = dailyObj.optJSONArray("time")
                val codes = dailyObj.optJSONArray("weather_code")
                val maxs = dailyObj.optJSONArray("temperature_2m_max")
                val mins = dailyObj.optJSONArray("temperature_2m_min")
                val probs = dailyObj.optJSONArray("precipitation_probability_max")
                val sums = dailyObj.optJSONArray("precipitation_sum")
                val uvs = dailyObj.optJSONArray("uv_index_max")
                val winds = dailyObj.optJSONArray("wind_speed_10m_max")
                val wdirs = dailyObj.optJSONArray("wind_direction_10m_dominant")
                val n = times?.length() ?: 0
                for (i in 0 until n) {
                    val iso = times?.optString(i, "").orEmpty()
                    if (iso.length < 10) continue
                    val parsed = runCatching { LocalDate.parse(iso) }.getOrNull()
                    val dayLabel = when {
                        iso == todayIso -> "H\u00F4m nay"
                        parsed != null -> SHORT_DOW[(parsed.dayOfWeek.value - 1).coerceIn(0, 6)]
                        else -> iso.substring(5)
                    }
                    val dateLabel = if (parsed != null) {
                        "%02d/%02d".format(parsed.dayOfMonth, parsed.monthValue)
                    } else {
                        iso.substring(5)
                    }
                    val dailyCode = optInt(codes, i, 0)
                    dailyList.add(
                        DailyPoint(
                            isoDate = iso,
                            dayLabel = dayLabel,
                            dateLabel = dateLabel,
                            weatherCode = pickRepCode(dayCodesByDate[iso], dailyCode),
                            nightWeatherCode = pickRepCode(nightCodesByDate[iso], dailyCode),
                            tempMax = optDouble(maxs, i, 0.0),
                            tempMin = optDouble(mins, i, 0.0),
                            precipProbMax = optInt(probs, i, 0),
                            precipSum = optDouble(sums, i, 0.0),
                            uvMax = optDouble(uvs, i, 0.0),
                            windSpeedMax = optDouble(winds, i, 0.0),
                            windDirDom = optDouble(wdirs, i, 0.0),
                            aqiMax = airDailyMaxByDate[iso]
                        )
                    )
                }
            }

            val todayDaily = dailyList.firstOrNull { it.isoDate == todayIso } ?: dailyList.firstOrNull()
            val snap = WeatherSnapshot(
                locationName = locName,
                updatedAtMs = lastMs,
                temp = cur.optDouble("temperature_2m", 0.0),
                feelsLike = optNum(cur, "apparent_temperature"),
                weatherCode = cur.optInt("weather_code", 0),
                isDay = cur.optInt("is_day", 1) == 1,
                humidity = optNum(cur, "relative_humidity_2m"),
                dewPoint = optNum(cur, "dew_point_2m"),
                precipCurrent = optNum(cur, "precipitation"),
                precipTodaySum = todayDaily?.precipSum,
                precipTodayProb = todayDaily?.precipProbMax,
                windSpeed = optNum(cur, "wind_speed_10m"),
                windDir = optNum(cur, "wind_direction_10m"),
                uvCurrent = optNum(cur, "uv_index"),
                uvTodayMax = todayDaily?.uvMax,
                dayMax = todayDaily?.tempMax,
                dayMin = todayDaily?.tempMin,
                hourly = hourlyList,
                daily = dailyList,
                air = airCurrent
            )
            cacheEntry = CacheEntry(wjson, ajson, locName, lastMs, snap)
            snap
        } catch (_: Throwable) {
            null
        }
    }

    private fun optNum(obj: JSONObject, key: String): Double? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val v = obj.optDouble(key, Double.NaN)
        return if (v.isNaN()) null else v
    }

    private fun optDouble(arr: JSONArray?, idx: Int, def: Double): Double {
        if (arr == null || idx !in 0 until arr.length() || arr.isNull(idx)) return def
        val v = arr.optDouble(idx, def)
        return if (v.isNaN()) def else v
    }

    private fun optInt(arr: JSONArray?, idx: Int, def: Int): Int {
        if (arr == null || idx !in 0 until arr.length() || arr.isNull(idx)) return def
        return arr.optInt(idx, def)
    }

    fun windDirFull(deg: Double?): String {
        if (deg == null) return "Kh\u00F4ng r\u00F5 h\u01B0\u1EDBng"
        val norm = ((deg % 360.0) + 360.0) % 360.0
        val idx = ((norm + 22.5) / 45.0).toInt() % 8
        val names = arrayOf(
            "B\u1EAFc",
            "\u0110\u00F4ng B\u1EAFc",
            "\u0110\u00F4ng",
            "\u0110\u00F4ng Nam",
            "Nam",
            "T\u00E2y Nam",
            "T\u00E2y",
            "T\u00E2y B\u1EAFc"
        )
        return "T\u1EEB h\u01B0\u1EDBng ${names[idx]}"
    }

    fun aqiInfo(aqi: Int?): Pair<String, Int> {
        if (aqi == null) return "Ch\u01B0a c\u00F3" to Pal.SUB
        return when {
            aqi <= 50 -> "T\u1ED1t" to Pal.GREEN
            aqi <= 100 -> "Trung b\u00ECnh" to Color.parseColor("#D97706")
            aqi <= 150 -> "K\u00E9m" to Pal.ORANGE
            aqi <= 200 -> "X\u1EA5u" to Pal.RED
            aqi <= 300 -> "R\u1EA5t x\u1EA5u" to Color.parseColor("#7C3AED")
            else -> "Nguy h\u1EA1i" to Color.parseColor("#991B1B")
        }
    }

    fun uvInfo(uv: Double?): Triple<String, Int, Int> {
        if (uv == null) return Triple("Ch\u01B0a c\u00F3", Pal.SUB, 0)
        return when {
            uv < 3.0 -> Triple("Th\u1EA5p", Pal.GREEN, 0)
            uv < 6.0 -> Triple("Trung b\u00ECnh", Color.parseColor("#D97706"), 1)
            uv < 8.0 -> Triple("Cao", Pal.ORANGE, 2)
            uv < 11.0 -> Triple("R\u1EA5t cao", Pal.RED, 3)
            else -> Triple("C\u1EF1c cao", Color.parseColor("#7C3AED"), 4)
        }
    }

    fun feelsLikeDesc(temp: Double, feels: Double?): String {
        if (feels == null) return "T\u01B0\u01A1ng \u0111\u01B0\u01A1ng nhi\u1EC7t \u0111\u1ED9"
        val diff = feels - temp
        return when {
            diff >= 2.0 -> "\u1EA4m h\u01A1n th\u1EF1c t\u1EBF"
            diff <= -2.0 -> "M\u00E1t h\u01A1n th\u1EF1c t\u1EBF"
            else -> "G\u1EA7n nh\u01B0 th\u1EF1c t\u1EBF"
        }
    }

    fun relativeTime(lastMs: Long): String {
        if (lastMs <= 0L) return "Ch\u01B0a c\u1EADp nh\u1EADt"
        val diffMin = ((System.currentTimeMillis() - lastMs) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMin < 1L -> "V\u1EEBa c\u1EADp nh\u1EADt"
            diffMin < 60L -> "$diffMin ph\u00FAt tr\u01B0\u1EDBc"
            diffMin < 1440L -> "${diffMin / 60L} gi\u1EDD tr\u01B0\u1EDBc"
            else -> "${diffMin / 1440L} ng\u00E0y tr\u01B0\u1EDBc"
        }
    }
}
