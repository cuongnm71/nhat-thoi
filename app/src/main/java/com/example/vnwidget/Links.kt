package com.example.vnwidget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import java.util.Locale

object Links {
    const val CLOCK = "clock"
    const val WEATHER = "weather"
    const val CAL = "calendar"

    private val CLOCK_PKGS = listOf(
        "com.sec.android.app.clockpackage",
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.coloros.alarmclock",
        "com.oplus.alarmclock",
        "com.oneplus.deskclock",
        "com.android.BBKClock",
        "com.huawei.deskclock",
        "com.hihonor.deskclock",
        "com.asus.deskclock"
    )

    private val WEATHER_PKGS = listOf(
        "com.sec.android.daemonapp",
        "com.miui.weather2",
        "com.coloros.weather2",
        "com.oplus.weather",
        "com.vivo.weather",
        "com.huawei.android.totemweather",
        "com.hihonor.android.totemweather",
        "com.oneplus.weather",
        "net.oneplus.weather",
        "com.google.android.apps.weather",
        "com.asus.weather"
    )

    private val CAL_PKGS = listOf(
        "com.samsung.android.calendar",
        "com.google.android.calendar",
        "com.android.calendar",
        "com.coloros.calendar",
        "com.oplus.calendar",
        "com.oneplus.calendar",
        "com.bbk.calendar",
        "com.huawei.calendar",
        "com.asus.calendar"
    )

    private fun launchPkg(pm: PackageManager, pkg: String): Intent? =
        pm.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun ok(pm: PackageManager, intent: Intent): Boolean =
        pm.resolveActivity(intent, 0) != null

    private fun firstInstalled(pm: PackageManager, pkgs: List<String>): Intent? {
        for (p in pkgs) {
            val i = launchPkg(pm, p)
            if (i != null) return i
        }
        return null
    }

    private fun byLabel(c: Context, keywords: List<String>): Intent? {
        val pm = c.packageManager
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = pm.queryIntentActivities(q, 0)
        for (pass in 0 until 2) {
            for (ri in list) {
                val pkg = ri.activityInfo.packageName
                if (pkg == c.packageName) continue
                val isSys = (ri.activityInfo.applicationInfo.flags and
                    (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                if (pass == 0 && !isSys) continue
                val lbl = ri.loadLabel(pm).toString().lowercase(Locale.ROOT)
                if (keywords.any { lbl.contains(it) }) {
                    return Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER)
                        .setClassName(pkg, ri.activityInfo.name)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
        }
        return null
    }

    fun intentFor(c: Context, kind: String): Intent? {
        val pm = c.packageManager
        val prefs = c.getSharedPreferences("vnwidget", Context.MODE_PRIVATE)
        val custom = prefs.getString("app_$kind", "") ?: ""
        if (custom.isNotEmpty()) {
            launchPkg(pm, custom)?.let { return it }
        }
        if (kind == CLOCK) {
            val i = Intent("android.intent.action.SHOW_ALARMS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (ok(pm, i)) return i
            return firstInstalled(pm, CLOCK_PKGS)
                ?: byLabel(c, listOf("clock", "\u0111\u1ED3ng h\u1ED3", "b\u00E1o th\u1EE9c", "alarm"))
        }
        if (kind == CAL) {
            val i1 = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_APP_CALENDAR)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (ok(pm, i1)) return i1
            val i2 = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (ok(pm, i2)) return i2
            return firstInstalled(pm, CAL_PKGS)
                ?: byLabel(c, listOf("calendar", "l\u1ECBch"))
        }
        val i = Intent(Intent.ACTION_MAIN)
            .addCategory("android.intent.category.APP_WEATHER")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (ok(pm, i)) return i
        val found = firstInstalled(pm, WEATHER_PKGS)
            ?: byLabel(c, listOf("weather", "th\u1EDDi ti\u1EBFt"))
        if (found != null) return found
        return Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=th%E1%BB%9Di+ti%E1%BA%BFt")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun pending(c: Context, kind: String, reqCode: Int): PendingIntent? {
        val i = intentFor(c, kind) ?: return null
        return PendingIntent.getActivity(
            c,
            reqCode,
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun pendingHome(c: Context, reqCode: Int = 4): PendingIntent {
        val i = Intent(c, MainActivity::class.java)
            .setAction(MainActivity.ACTION_OPEN_HOME)
            .putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_HOME)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        return PendingIntent.getActivity(
            c,
            reqCode,
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun pendingWeather(c: Context, reqCode: Int = 2): PendingIntent {
        val i = Intent(c, MainActivity::class.java)
            .setAction(MainActivity.ACTION_OPEN_WEATHER)
            .putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_WEATHER)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        return PendingIntent.getActivity(
            c,
            reqCode,
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun launcherApps(c: Context): List<Pair<String, String>> {
        val pm = c.packageManager
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val seen = HashSet<String>()
        val out = ArrayList<Pair<String, String>>()
        for (ri in pm.queryIntentActivities(q, 0)) {
            val pkg = ri.activityInfo.packageName
            if (pkg != c.packageName && seen.add(pkg)) {
                out.add(ri.loadLabel(pm).toString() to pkg)
            }
        }
        out.sortBy { it.first.lowercase(Locale.ROOT) }
        return out
    }
}
