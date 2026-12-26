package com.example.vnwidget

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

object Lunar {
    const val TZ: Double = 7.0
    val NGUYET_KY_DAYS: Set<Int> = setOf(5, 14, 23)
    val TAM_NUONG_DAYS: Set<Int> = setOf(3, 7, 13, 18, 22, 27)
    val TABOO_DAYS: Set<Int> = NGUYET_KY_DAYS + TAM_NUONG_DAYS

    private const val MAX_CACHE = 512
    private val cacheLock = Any()
    private val newMoonCache = HashMap<Int, Int>()
    private val month11Cache = HashMap<Int, Int>()
    private val leapOffsetCache = HashMap<Int, Int>()

    private fun cachedPut(map: HashMap<Int, Int>, key: Int, value: Int): Int {
        if (map.size >= MAX_CACHE) map.clear()
        map[key] = value
        return value
    }

    data class Result(
        val day: Int,
        val month: Int,
        val year: Int,
        val leap: Boolean
    )

    data class DayInfo(
        val lunar: Result,
        val canChiDay: String,
        val canChiMonth: String,
        val canChiYear: String,
        val chiD: Int,
        val napAm: String,
        val xung: String,
        val truc: String,
        val sao: String,
        val lucDieu: String,
        val isHd: Boolean,
        val hy: String,
        val tai: String,
        val gioHd: String,
        val gioHac: String
    )

    val CAN: Array<String> = arrayOf(
        "Gi\u00E1p",
        "\u1EA4t",
        "B\u00EDnh",
        "\u0110inh",
        "M\u1EADu",
        "K\u1EF7",
        "Canh",
        "T\u00E2n",
        "Nh\u00E2m",
        "Qu\u00FD"
    )

    val CHI: Array<String> = arrayOf(
        "T\u00FD",
        "S\u1EEDu",
        "D\u1EA7n",
        "M\u00E3o",
        "Th\u00ECn",
        "T\u1EF5",
        "Ng\u1ECD",
        "M\u00F9i",
        "Th\u00E2n",
        "D\u1EADu",
        "Tu\u1EA5t",
        "H\u1EE3i"
    )

    private val TRUC: Array<String> = arrayOf(
        "Tr\u1EF1c Ki\u1EBFn",
        "Tr\u1EF1c Tr\u1EEB",
        "Tr\u1EF1c M\u00E3n",
        "Tr\u1EF1c B\u00ECnh",
        "Tr\u1EF1c \u0110\u1ECBnh",
        "Tr\u1EF1c Ch\u1EA5p",
        "Tr\u1EF1c Ph\u00E1",
        "Tr\u1EF1c Nguy",
        "Tr\u1EF1c Th\u00E0nh",
        "Tr\u1EF1c Thu",
        "Tr\u1EF1c Khai",
        "Tr\u1EF1c B\u1EBF"
    )

    private val SAO: Array<String> = arrayOf(
        "Gi\u00E1c M\u1ED9c Giao",
        "Cang Kim Long",
        "\u0110\u00EA Th\u1ED5 L\u1EA1c",
        "Ph\u00F2ng Nh\u1EADt Th\u1ED1",
        "T\u00E2m Nguy\u1EC7t H\u1ED3",
        "V\u0129 H\u1ECFa H\u1ED5",
        "C\u01A1 Th\u1EE7y B\u00E1o",
        "\u0110\u1EA9u M\u1ED9c Gi\u1EA3i",
        "Ng\u01B0u Kim Ng\u01B0u",
        "N\u1EEF Th\u1ED5 B\u1EE9c",
        "H\u01B0 Nh\u1EADt Th\u1EED",
        "Nguy Nguy\u1EC7t Y\u1EBFn",
        "Th\u1EA5t H\u1ECFa Tr\u01B0",
        "B\u00EDch Th\u1EE7y Du",
        "Khu\u00EA M\u1ED9c Lang",
        "L\u00E2u Kim C\u1EA9u",
        "V\u1ECB Th\u1ED5 Tr\u0129",
        "M\u00E3o Nh\u1EADt K\u00EA",
        "T\u1EA5t Nguy\u1EC7t \u00D4",
        "Ch\u1EE7y H\u1ECFa H\u1EA7u",
        "S\u00E2m Th\u1EE7y Vi\u00EAn",
        "T\u1EC9nh M\u1ED9c H\u00E3n",
        "Qu\u1EF7 Kim D\u01B0\u01A1ng",
        "Li\u1EC5u Th\u1ED5 Ch\u01B0\u01A1ng",
        "Tinh Nh\u1EADt M\u00E3",
        "Tr\u01B0\u01A1ng Nguy\u1EC7t L\u1ED9c",
        "D\u1EF1c H\u1ECFa X\u00E0",
        "Ch\u1EA9n Th\u1EE7y D\u1EABn"
    )

    private val LUC: Array<String> = arrayOf(
        "\u0110\u1EA1i An",
        "L\u01B0u Ni\u00EAn",
        "T\u1ED1c H\u1EF7",
        "X\u00EDch Kh\u1EA9u",
        "Ti\u1EC3u C\u00E1t",
        "Kh\u00F4ng Vong"
    )

    private val NAP_AM: Array<String> = arrayOf(
        "H\u1EA3i Trung Kim",
        "L\u01B0 Trung H\u1ECFa",
        "\u0110\u1EA1i L\u00E2m M\u1ED9c",
        "L\u1ED9 B\u00E0ng Th\u1ED5",
        "Ki\u1EBFm Phong Kim",
        "S\u01A1n \u0110\u1EA7u H\u1ECFa",
        "Gi\u1EA3n H\u1EA1 Th\u1EE7y",
        "Th\u00E0nh \u0110\u1EA7u Th\u1ED5",
        "B\u1EA1ch L\u1EA1p Kim",
        "D\u01B0\u01A1ng Li\u1EC5u M\u1ED9c",
        "Tuy\u1EC1n Trung Th\u1EE7y",
        "\u1ED0c Th\u01B0\u1EE3ng Th\u1ED5",
        "T\u00EDch L\u1ECBch H\u1ECFa",
        "T\u00F9ng B\u00E1ch M\u1ED9c",
        "Tr\u01B0\u1EDDng L\u01B0u Th\u1EE7y",
        "Sa Trung Kim",
        "S\u01A1n H\u1EA1 H\u1ECFa",
        "B\u00ECnh \u0110\u1ECBa M\u1ED9c",
        "B\u00EDch Th\u01B0\u1EE3ng Th\u1ED5",
        "Kim B\u1EA1ch Kim",
        "Ph\u00FAc \u0110\u0103ng H\u1ECFa",
        "Thi\u00EAn H\u00E0 Th\u1EE7y",
        "\u0110\u1EA1i Tr\u1EA1ch Th\u1ED5",
        "Thoa Xuy\u1EBFn Kim",
        "Tang \u0110\u1ED1 M\u1ED9c",
        "\u0110\u1EA1i Kh\u00EA Th\u1EE7y",
        "Sa Trung Th\u1ED5",
        "Thi\u00EAn Th\u01B0\u1EE3ng H\u1ECFa",
        "Th\u1EA1ch L\u1EF1u M\u1ED9c",
        "\u0110\u1EA1i H\u1EA3i Th\u1EE7y"
    )

    private val HY: Array<String> = arrayOf(
        "\u0110\u00F4ng B\u1EAFc",
        "T\u00E2y B\u1EAFc",
        "T\u00E2y Nam",
        "Ch\u00EDnh Nam",
        "\u0110\u00F4ng Nam"
    )

    private val TAI: Array<String> = arrayOf(
        "\u0110\u00F4ng Nam",
        "\u0110\u00F4ng Nam",
        "Ch\u00EDnh \u0110\u00F4ng",
        "Ch\u00EDnh \u0110\u00F4ng",
        "Ch\u00EDnh B\u1EAFc",
        "Ch\u00EDnh Nam",
        "T\u00E2y Nam",
        "T\u00E2y Nam",
        "Ch\u00EDnh T\u00E2y",
        "Ch\u00EDnh T\u00E2y"
    )

    private val GIO_HD: Array<String> = arrayOf(
        "T\u00FD (23-1h), S\u1EEDu (1-3h), M\u00E3o (5-7h), Ng\u1ECD (11-13h), Th\u00E2n (15-17h), D\u1EADu (17-19h)",
        "D\u1EA7n (3-5h), M\u00E3o (5-7h), T\u1EF5 (9-11h), Th\u00E2n (15-17h), Tu\u1EA5t (19-21h), H\u1EE3i (21-23h)",
        "T\u00FD (23-1h), S\u1EEDu (1-3h), Th\u00ECn (7-9h), T\u1EF5 (9-11h), M\u00F9i (13-15h), Tu\u1EA5t (19-21h)",
        "T\u00FD (23-1h), D\u1EA7n (3-5h), M\u00E3o (5-7h), Ng\u1ECD (11-13h), M\u00F9i (13-15h), D\u1EADu (17-19h)",
        "D\u1EA7n (3-5h), Th\u00ECn (7-9h), T\u1EF5 (9-11h), Th\u00E2n (15-17h), D\u1EADu (17-19h), H\u1EE3i (21-23h)",
        "S\u1EEDu (1-3h), Th\u00ECn (7-9h), Ng\u1ECD (11-13h), M\u00F9i (13-15h), Tu\u1EA5t (19-21h), H\u1EE3i (21-23h)"
    )

    private val GIO_HAC: Array<String> = arrayOf(
        "D\u1EA7n (3-5h), Th\u00ECn (7-9h), T\u1EF5 (9-11h), M\u00F9i (13-15h), Tu\u1EA5t (19-21h), H\u1EE3i (21-23h)",
        "T\u00FD (23-1h), S\u1EEDu (1-3h), Th\u00ECn (7-9h), Ng\u1ECD (11-13h), M\u00F9i (13-15h), D\u1EADu (17-19h)",
        "D\u1EA7n (3-5h), M\u00E3o (5-7h), Ng\u1ECD (11-13h), Th\u00E2n (15-17h), D\u1EADu (17-19h), H\u1EE3i (21-23h)",
        "S\u1EEDu (1-3h), Th\u00ECn (7-9h), T\u1EF5 (9-11h), Th\u00E2n (15-17h), Tu\u1EA5t (19-21h), H\u1EE3i (21-23h)",
        "T\u00FD (23-1h), S\u1EEDu (1-3h), M\u00E3o (5-7h), Ng\u1ECD (11-13h), M\u00F9i (13-15h), Tu\u1EA5t (19-21h)",
        "T\u00FD (23-1h), D\u1EA7n (3-5h), M\u00E3o (5-7h), T\u1EF5 (9-11h), Th\u00E2n (15-17h), D\u1EADu (17-19h)"
    )

    private val HD: Array<IntArray> = arrayOf(
        intArrayOf(8, 9, 0, 1, 3, 6),
        intArrayOf(10, 11, 2, 3, 5, 8),
        intArrayOf(0, 1, 4, 5, 7, 10),
        intArrayOf(2, 3, 6, 7, 9, 0),
        intArrayOf(4, 5, 8, 9, 11, 2),
        intArrayOf(6, 7, 10, 11, 1, 4),
        intArrayOf(8, 9, 0, 1, 3, 6),
        intArrayOf(10, 11, 2, 3, 5, 8),
        intArrayOf(0, 1, 4, 5, 7, 10),
        intArrayOf(2, 3, 6, 7, 9, 0),
        intArrayOf(4, 5, 8, 9, 11, 2),
        intArrayOf(6, 7, 10, 11, 1, 4)
    )

    val TERM_NAMES: Array<String> = arrayOf(
        "Xu\u00E2n Ph\u00E2n",
        "Thanh Minh",
        "C\u1ED1c V\u0169",
        "L\u1EADp H\u1EA1",
        "Ti\u1EC3u M\u00E3n",
        "Mang Ch\u1EE7ng",
        "H\u1EA1 Ch\u00ED",
        "Ti\u1EC3u Th\u1EED",
        "\u0110\u1EA1i Th\u1EED",
        "L\u1EADp Thu",
        "X\u1EED Th\u1EED",
        "B\u1EA1ch L\u1ED9",
        "Thu Ph\u00E2n",
        "H\u00E0n L\u1ED9",
        "S\u01B0\u01A1ng Gi\u00E1ng",
        "L\u1EADp \u0110\u00F4ng",
        "Ti\u1EC3u Tuy\u1EBFt",
        "\u0110\u1EA1i Tuy\u1EBFt",
        "\u0110\u00F4ng Ch\u00ED",
        "Ti\u1EC3u H\u00E0n",
        "\u0110\u1EA1i H\u00E0n",
        "L\u1EADp Xu\u00E2n",
        "V\u0169 Th\u1EE7y",
        "Kinh Tr\u1EADp"
    )

    fun jd(dd: Int, mm: Int, yy: Int): Int {
        val a = (14 - mm) / 12
        val y = yy + 4800 - a
        val m = mm + 12 * a - 3
        var j = dd + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045
        if (j < 2299161) {
            j = dd + (153 * m + 2) / 5 + 365 * y + y / 4 - 32083
        }
        return j
    }

    fun jdToDate(j: Int): IntArray {
        val a: Int
        val b: Int
        val c: Int
        if (j > 2299160) {
            a = j + 32044
            b = (4 * a + 3) / 146097
            c = a - (b * 146097) / 4
        } else {
            b = 0
            c = j + 32082
        }
        val d = (4 * c + 3) / 1461
        val e = c - (1461 * d) / 4
        val m = (5 * e + 2) / 153
        val day = e - (153 * m + 2) / 5 + 1
        val month = m + 3 - 12 * (m / 10)
        val year = b * 100 + d - 4800 + m / 10
        return intArrayOf(day, month, year)
    }

    private fun newMoon(k: Int): Int {
        synchronized(cacheLock) {
            newMoonCache[k]?.let { return it }
        }
        val t = k / 1236.85
        val t2 = t * t
        val t3 = t2 * t
        val dr = PI / 180.0
        var jd1 = 2415020.75933 + 29.53058868 * k + 0.0001178 * t2 - 1.55e-07 * t3
        jd1 += 0.00033 * sin((166.56 + 132.87 * t - 0.009173 * t2) * dr)
        val m = 359.2242 + 29.10535608 * k - 3.33e-05 * t2 - 3.47e-06 * t3
        val mpr = 306.0253 + 385.81691806 * k + 0.0107306 * t2 + 1.236e-05 * t3
        val f = 21.2964 + 390.67050646 * k - 0.0016528 * t2 - 2.39e-06 * t3
        var c1 = (0.1734 - 0.000393 * t) * sin(m * dr) + 0.0021 * sin(2 * dr * m)
        c1 = c1 - 0.4068 * sin(mpr * dr) + 0.0161 * sin(dr * 2 * mpr)
        c1 -= 0.0004 * sin(dr * 3 * mpr)
        c1 = c1 + 0.0104 * sin(dr * 2 * f) - 0.0051 * sin(dr * (m + mpr))
        c1 = c1 - 0.0074 * sin(dr * (m - mpr)) + 0.0004 * sin(dr * (2 * f + m))
        c1 = c1 - 0.0004 * sin(dr * (2 * f - m)) - 0.0006 * sin(dr * (2 * f + mpr))
        c1 = c1 + 0.001 * sin(dr * (2 * f - mpr)) + 0.0005 * sin(dr * (2 * mpr + m))
        val deltaT = if (t < -11.0) {
            0.001 + 0.000839 * t + 0.0002261 * t2 - 8.45e-06 * t3 - 8.1e-08 * t * t3
        } else {
            -0.000278 + 0.000265 * t + 0.000262 * t2
        }
        val jdNew = jd1 + c1 - deltaT
        val res = floor(jdNew + 0.5 + TZ / 24.0).toInt()
        synchronized(cacheLock) {
            return cachedPut(newMoonCache, k, res)
        }
    }

    private fun sunLongitudeRad(jdn: Int): Double {
        val t = (jdn - 2451545.5 - TZ / 24.0) / 36525.0
        val t2 = t * t
        val dr = PI / 180.0
        val m = 357.5291 + 35999.0503 * t - 0.0001559 * t2 - 4.8e-07 * t * t2
        val l0 = 280.46645 + 36000.76983 * t + 0.0003032 * t2
        var dl = (1.9146 - 0.004817 * t - 1.4e-05 * t2) * sin(dr * m)
        dl += (0.019993 - 0.000101 * t) * sin(dr * 2 * m) + 0.00029 * sin(dr * 3 * m)
        var l = (l0 + dl) * dr
        l -= PI * 2 * floor(l / (PI * 2))
        return l
    }

    private fun sunLongitude(jdn: Int): Int = floor(sunLongitudeRad(jdn) / PI * 6).toInt()

    private fun sunIdx24(jdn: Int): Int = floor(sunLongitudeRad(jdn) / PI * 12).toInt()

    private fun month11(yy: Int): Int {
        synchronized(cacheLock) {
            month11Cache[yy]?.let { return it }
        }
        val off = jd(31, 12, yy) - 2415021
        val k = floor(off / 29.530588853).toInt()
        var nm = newMoon(k)
        if (sunLongitude(nm) >= 9) {
            nm = newMoon(k - 1)
        }
        synchronized(cacheLock) {
            return cachedPut(month11Cache, yy, nm)
        }
    }

    private fun leapOffset(a11: Int): Int {
        synchronized(cacheLock) {
            leapOffsetCache[a11]?.let { return it }
        }
        val k = floor((a11 - 2415021.076998695) / 29.530588853 + 0.5).toInt()
        var i = 1
        var arc = sunLongitude(newMoon(k + i))
        var last: Int
        do {
            last = arc
            i++
            arc = sunLongitude(newMoon(k + i))
        } while (arc != last && i < 14)
        val res = i - 1
        synchronized(cacheLock) {
            return cachedPut(leapOffsetCache, a11, res)
        }
    }

    fun convert(dd: Int, mm: Int, yy: Int): Result {
        val dayNumber = jd(dd, mm, yy)
        val k = floor((dayNumber - 2415021.076998695) / 29.530588853).toInt()
        var monthStart = newMoon(k + 1)
        if (monthStart > dayNumber) {
            monthStart = newMoon(k)
        }
        var a11 = month11(yy)
        var b11 = a11
        var lunarYear: Int
        if (a11 >= monthStart) {
            lunarYear = yy
            a11 = month11(yy - 1)
        } else {
            lunarYear = yy + 1
            b11 = month11(yy + 1)
        }
        val lunarDay = dayNumber - monthStart + 1
        val diff = (monthStart - a11) / 29
        var lunarLeap = false
        var lunarMonth = diff + 11
        if (b11 - a11 > 365) {
            val leapMonthDiff = leapOffset(a11)
            if (diff >= leapMonthDiff) {
                lunarMonth = diff + 10
                if (diff == leapMonthDiff) {
                    lunarLeap = true
                }
            }
        }
        if (lunarMonth > 12) {
            lunarMonth -= 12
        }
        if (lunarMonth >= 11 && diff < 4) {
            lunarYear -= 1
        }
        return Result(lunarDay, lunarMonth, lunarYear, lunarLeap)
    }

    fun lunarToSolar(ld: Int, lm: Int, ly: Int, leap: Boolean): IntArray? {
        val a11: Int
        val b11: Int
        if (lm < 11) {
            a11 = month11(ly - 1)
            b11 = month11(ly)
        } else {
            a11 = month11(ly)
            b11 = month11(ly + 1)
        }
        var off = lm - 11
        if (off < 0) off += 12
        if (b11 - a11 > 365) {
            val leapOff = leapOffset(a11)
            var leapMonth = leapOff - 2
            if (leapMonth <= 0) leapMonth += 12
            if (leap && lm != leapMonth) {
                return null
            } else if (leap || off >= leapOff) {
                off += 1
            }
        } else if (leap) {
            return null
        }
        val k = floor(0.5 + (a11 - 2415021.076998695) / 29.530588853).toInt()
        val monthStart = newMoon(k + off)
        return jdToDate(monthStart + ld - 1)
    }

    fun yearCanChi(yy: Int): String = "${CAN[(yy + 6) % 10]} ${CHI[(yy + 8) % 12]}"

    fun analyze(dd: Int, mm: Int, yy: Int): DayInfo {
        val l = convert(dd, mm, yy)
        val j = jd(dd, mm, yy)
        val canD = (j + 9) % 10
        val chiD = (j + 1) % 12
        val canY = (l.year + 6) % 10
        val chiY = (l.year + 8) % 12
        val canM = (l.year * 12 + l.month + 3) % 10
        val chiM = (l.month + 1) % 12
        val sexagenary = ((6 * canD - 5 * chiD) % 60 + 60) % 60
        val xungChi = CHI[(chiD + 6) % 12]
        return DayInfo(
            lunar = l,
            canChiDay = "${CAN[canD]} ${CHI[chiD]}",
            canChiMonth = "${CAN[canM]} ${CHI[chiM]}",
            canChiYear = "${CAN[canY]} ${CHI[chiY]}",
            chiD = chiD,
            napAm = NAP_AM[sexagenary / 2],
            xung = "${CAN[(canD + 4) % 10]} $xungChi, ${CAN[(canD + 6) % 10]} $xungChi",
            truc = TRUC[(chiD - chiM + 12) % 12],
            sao = SAO[(j + 11) % 28],
            lucDieu = LUC[(l.month + l.day - 2) % 6],
            isHd = HD[chiM].contains(chiD),
            hy = HY[canD % 5],
            tai = TAI[canD],
            gioHd = GIO_HD[chiD % 6],
            gioHac = GIO_HAC[chiD % 6]
        )
    }

    fun solarTerms(yy: Int): List<IntArray> {
        val out = ArrayList<IntArray>()
        val start = jd(1, 1, yy)
        val end = jd(31, 12, yy)
        var prev = sunIdx24(start)
        for (j in start..end) {
            val cur = sunIdx24(j + 1)
            if (cur != prev) {
                val d = jdToDate(j)
                out.add(intArrayOf(cur, d[0], d[1], d[2]))
            }
            prev = cur
        }
        return out
    }
}
