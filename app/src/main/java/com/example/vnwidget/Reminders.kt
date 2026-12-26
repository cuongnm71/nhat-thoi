package com.example.vnwidget

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.time.LocalDate
import java.util.Calendar

object Reminders {
    const val CH = "lichvannien_reminder"

    private fun intent(c: Context): PendingIntent {
        val i = Intent(c, ReminderReceiver::class.java)
        return PendingIntent.getBroadcast(
            c,
            7001,
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun hasPending(c: Context): Boolean =
        PendingIntent.getBroadcast(
            c,
            7001,
            Intent(c, ReminderReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) != null

    fun schedule(c: Context, forceReset: Boolean = false) {
        val prefs = c.getSharedPreferences("vnwidget", Context.MODE_PRIVATE)
        val remOn = prefs.getBoolean("rem_on", false)
        val remHour = prefs.getInt("rem_hour", 7)
        val cfg = "$remOn|$remHour"
        if (!remOn) {
            val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (forceReset || hasPending(c)) {
                am.cancel(intent(c))
            }
            if (prefs.getString("last_rem_cfg", null) != cfg) {
                prefs.edit().putString("last_rem_cfg", cfg).apply()
            }
            return
        }
        if (!forceReset && prefs.getString("last_rem_cfg", null) == cfg && hasPending(c)) {
            return
        }
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = intent(c)
        am.cancel(pi)
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, remHour)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, cal.timeInMillis, AlarmManager.INTERVAL_DAY, pi)
        prefs.edit().putString("last_rem_cfg", cfg).apply()
    }

    fun compose(c: Context, today: LocalDate): List<String> {
        val out = ArrayList<String>()
        for (offset in 0 until 2) {
            val d = today.plusDays(offset.toLong())
            val l = Lunar.convert(d.dayOfMonth, d.monthValue, d.year)
            val whenLbl = if (offset == 0) "H\u00F4m nay" else "Ng\u00E0y mai"
            if (offset == 0 && l.day == 1) {
                out.add("\uD83C\uDF19 H\u00F4m nay M\u00F9ng 1 th\u00E1ng ${l.month} \u00E2m l\u1ECBch \u2013 ng\u00E0y th\u1EAFp h\u01B0\u01A1ng, s\u1EAFm l\u1EC5 c\u1EA7u b\u00ECnh an.")
            }
            if (offset == 0 && l.day == 15) {
                out.add("\uD83C\uDF15 H\u00F4m nay R\u1EB1m th\u00E1ng ${l.month} \u00E2m l\u1ECBch \u2013 ng\u00E0y c\u00FAng R\u1EB1m.")
            }
            if (offset == 1 && (l.day == 1 || l.day == 15)) {
                val tag = if (l.day == 1) "M\u00F9ng 1" else "R\u1EB1m"
                out.add("\uD83D\uDED2 Ng\u00E0y mai $tag th\u00E1ng ${l.month} \u00E2m l\u1ECBch \u2013 h\u00E3y chu\u1EA9n b\u1ECB m\u00E2m l\u1EC5.")
            }
            val lh = if (l.leap) null else Events.LUNAR_HOLIDAYS[l.day to l.month]
            if (lh != null) {
                out.add("\uD83C\uDF89 $whenLbl: $lh (${l.day}/${l.month} \u00C2L)")
            }
            val sh = Events.SOLAR_HOLIDAYS[d.dayOfMonth to d.monthValue]
            if (sh != null) {
                out.add("\uD83C\uDF89 $whenLbl: $sh")
            }
        }
        for (ev in Events.load(c)) {
            val next = Events.next(ev, today) ?: continue
            if (next == today) {
                out.add("\uD83D\uDD6F\uFE0F H\u00F4m nay: ${ev.name}")
            } else if (next == today.plusDays(1)) {
                out.add("\uD83D\uDD6F\uFE0F Ng\u00E0y mai: ${ev.name}")
            }
        }
        return out
    }

    fun notifyNow(c: Context, forceTest: Boolean) {
        val prefs = c.getSharedPreferences("vnwidget", Context.MODE_PRIVATE)
        if (!forceTest && !prefs.getBoolean("rem_on", false)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        var lines = compose(c, LocalDate.now())
        if (lines.isEmpty()) {
            if (!forceTest) return
            lines = listOf("\u2705 Th\u00F4ng b\u00E1o ho\u1EA1t \u0111\u1ED9ng t\u1ED1t. H\u00F4m nay kh\u00F4ng c\u00F3 m\u00F9ng 1, r\u1EB1m, ng\u00E0y l\u1EC5 hay ng\u00E0y gi\u1ED7.")
        }
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH, "Nh\u1EAFc l\u1ECBch & ng\u00E0y gi\u1ED7", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val pi = PendingIntent.getActivity(
            c,
            0,
            Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(c, CH)
            .setSmallIcon(android.R.drawable.ic_menu_today)
            .setContentTitle(c.getString(R.string.app_name))
            .setContentText(lines[0])
            .setStyle(Notification.BigTextStyle().bigText(lines.joinToString("\n")))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(7001, n)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminders.notifyNow(context, false)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                val pending = goAsync()
                Thread {
                    try {
                        Reminders.schedule(context, forceReset = true)
                        val hasWidgets = BaseWidget.hasAny(context)
                        if (hasWidgets) {
                            try {
                                Renderer.updateAll(context)
                            } catch (_: Throwable) {
                            }
                        }
                        Weather.schedule(context, hasWidgets = hasWidgets, forceReset = true)
                    } finally {
                        pending.finish()
                    }
                }.start()
            }
        }
    }
}
