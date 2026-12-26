package com.example.vnwidget

import android.app.job.JobParameters
import android.app.job.JobService
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings

open class BaseWidget : AppWidgetProvider() {
    companion object {
        const val ACTION_REFRESH = "com.example.vnwidget.REFRESH"

        private val WIDGET_CLASSES = listOf(
            Widget4x2::class.java,
            Widget4x1::class.java,
            Widget2x1::class.java
        )

        fun hasAny(c: Context): Boolean {
            val mgr = AppWidgetManager.getInstance(c)
            return WIDGET_CLASSES.any { mgr.getAppWidgetIds(ComponentName(c, it)).isNotEmpty() }
        }

        fun refreshAll(c: Context) {
            c.sendBroadcast(Intent(c, WidgetRefreshReceiver::class.java).setAction(ACTION_REFRESH))
        }

        fun isIgnoringBatteryOptimizations(c: Context): Boolean {
            return try {
                val pm = c.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
                pm.isIgnoringBatteryOptimizations(c.packageName)
            } catch (_: Throwable) {
                true
            }
        }

        fun openAppSettings(c: Context) {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", c.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                c.startActivity(intent)
            } catch (_: Throwable) {
            }
        }

        // Render cached date/lunar/week immediately before any network fetch so slow networks never stall updates
        internal fun syncWidgets(
            context: Context,
            force: Boolean,
            midnightOnly: Boolean,
            shortTimeout: Boolean
        ) {
            val prefs = context.getSharedPreferences(Weather.PREFS, Context.MODE_PRIVATE)
            try {
                if (force || hasAny(context)) {
                    try {
                        Renderer.updateAll(context)
                    } catch (_: Throwable) {
                    }
                    if (!midnightOnly) {
                        val prevLast = prefs.getLong("last", 0L)
                        try {
                            Weather.fetch(context, force, includeAir = false, shortTimeout = shortTimeout)
                        } catch (_: Throwable) {
                        }
                        if (prefs.getLong("last", 0L) != prevLast) {
                            try {
                                Renderer.updateAll(context)
                            } catch (_: Throwable) {
                            }
                        }
                    }
                }
            } finally {
                try {
                    Weather.schedule(context, forceReset = true)
                } catch (_: Throwable) {
                }
            }
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Weather.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        Weather.schedule(context)
    }

    override fun onUpdate(context: Context, m: AppWidgetManager, ids: IntArray) {
        // Handled asynchronously in onReceive for ACTION_APPWIDGET_UPDATE
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        m: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, m, appWidgetId, newOptions)
        val appCtx = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                Renderer.updateAll(appCtx)
            } catch (_: Throwable) {
            } finally {
                pending.finish()
            }
        }.start()
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            AppWidgetManager.ACTION_APPWIDGET_UPDATE -> {
                val pending = goAsync()
                Thread {
                    try {
                        syncWidgets(context, force = false, midnightOnly = false, shortTimeout = true)
                    } finally {
                        pending.finish()
                    }
                }.start()
            }
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                val pending = goAsync()
                Thread {
                    try {
                        syncWidgets(context, force = false, midnightOnly = true, shortTimeout = true)
                    } finally {
                        pending.finish()
                    }
                }.start()
            }
        }
    }
}

class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val midnightOnly = intent.action == Weather.ACTION_MIDNIGHT
        val force = intent.action == BaseWidget.ACTION_REFRESH
        val pending = goAsync()
        Thread {
            try {
                BaseWidget.syncWidgets(
                    context,
                    force = force,
                    midnightOnly = midnightOnly,
                    shortTimeout = true
                )
            } finally {
                pending.finish()
            }
        }.start()
    }
}

class WidgetSyncJobService : JobService() {
    @Volatile
    private var cancelled: Boolean = false

    override fun onStartJob(params: JobParameters): Boolean {
        cancelled = false
        val appCtx = applicationContext
        Thread {
            try {
                if (!cancelled) {
                    BaseWidget.syncWidgets(
                        appCtx,
                        force = false,
                        midnightOnly = false,
                        shortTimeout = false
                    )
                }
            } finally {
                jobFinished(params, cancelled)
            }
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        cancelled = true
        return true
    }
}

class Widget2x1 : BaseWidget()
class Widget4x1 : BaseWidget()
class Widget4x2 : BaseWidget()
