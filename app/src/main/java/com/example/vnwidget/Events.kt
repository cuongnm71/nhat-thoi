package com.example.vnwidget

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

object Events {
    class Ev(
        val id: Long,
        val name: String,
        val d: Int,
        val m: Int,
        val lunar: Boolean
    )

    val LUNAR_HOLIDAYS: Map<Pair<Int, Int>, String> = mapOf(
        (1 to 1) to "T\u1EBFt Nguy\u00EAn \u0110\u00E1n",
        (15 to 1) to "R\u1EB1m th\u00E1ng Gi\u00EAng (Th\u01B0\u1EE3ng Nguy\u00EAn)",
        (3 to 3) to "T\u1EBFt H\u00E0n Th\u1EF1c",
        (10 to 3) to "Gi\u1ED7 T\u1ED5 H\u00F9ng V\u01B0\u01A1ng",
        (15 to 4) to "L\u1EC5 Ph\u1EADt \u0110\u1EA3n",
        (5 to 5) to "T\u1EBFt \u0110oan Ng\u1ECD",
        (15 to 7) to "R\u1EB1m th\u00E1ng B\u1EA3y (Vu Lan)",
        (15 to 8) to "T\u1EBFt Trung Thu",
        (23 to 12) to "\u00D4ng T\u00E1o ch\u1EA7u tr\u1EDDi"
    )

    val SOLAR_HOLIDAYS: Map<Pair<Int, Int>, String> = mapOf(
        (1 to 1) to "T\u1EBFt D\u01B0\u01A1ng l\u1ECBch",
        (14 to 2) to "Valentine",
        (8 to 3) to "Qu\u1ED1c t\u1EBF Ph\u1EE5 n\u1EEF",
        (30 to 4) to "Gi\u1EA3i ph\u00F3ng mi\u1EC1n Nam",
        (1 to 5) to "Qu\u1ED1c t\u1EBF Lao \u0111\u1ED9ng",
        (1 to 6) to "Qu\u1ED1c t\u1EBF Thi\u1EBFu nhi",
        (2 to 9) to "Qu\u1ED1c kh\u00E1nh",
        (20 to 10) to "Ph\u1EE5 n\u1EEF Vi\u1EC7t Nam",
        (20 to 11) to "Nh\u00E0 gi\u00E1o Vi\u1EC7t Nam",
        (25 to 12) to "Gi\u00E1ng sinh"
    )

    private fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences("vnwidget", Context.MODE_PRIVATE)

    fun load(c: Context): List<Ev> {
        val out = ArrayList<Ev>()
        val raw = prefs(c).getString("events", "[]") ?: "[]"
        val arr = try {
            JSONArray(raw)
        } catch (_: Throwable) {
            return out
        }
        for (i in 0 until arr.length()) {
            try {
                val o = arr.getJSONObject(i)
                out.add(
                    Ev(
                        o.getLong("id"),
                        o.getString("name"),
                        o.getInt("d"),
                        o.getInt("m"),
                        o.getBoolean("lunar")
                    )
                )
            } catch (_: Throwable) {
            }
        }
        return out
    }

    fun save(c: Context, list: List<Ev>) {
        val arr = JSONArray()
        for (ev in list) {
            val o = JSONObject()
            o.put("id", ev.id)
            o.put("name", ev.name)
            o.put("d", ev.d)
            o.put("m", ev.m)
            o.put("lunar", ev.lunar)
            arr.put(o)
        }
        prefs(c).edit().putString("events", arr.toString()).apply()
    }

    fun next(ev: Ev, today: LocalDate): LocalDate? {
        var best: LocalDate? = null
        val maxYear = if (!ev.lunar && ev.d == 29 && ev.m == 2) today.year + 4 else today.year + 1
        for (y in (today.year - 1)..maxYear) {
            var candidate: LocalDate? = null
            if (ev.lunar) {
                val s = Lunar.lunarToSolar(ev.d, ev.m, y, false)
                if (s != null) {
                    try {
                        val ld = LocalDate.of(s[2], s[1], s[0])
                        val check = Lunar.convert(ld.dayOfMonth, ld.monthValue, ld.year)
                        if (check.day == ev.d && check.month == ev.m) {
                            candidate = ld
                        }
                    } catch (_: Throwable) {
                    }
                }
            } else {
                try {
                    candidate = LocalDate.of(y, ev.m, ev.d)
                } catch (_: Throwable) {
                }
            }
            if (candidate != null && !candidate.isBefore(today)) {
                if (best == null || candidate.isBefore(best)) {
                    best = candidate
                }
            }
        }
        return best
    }
}
