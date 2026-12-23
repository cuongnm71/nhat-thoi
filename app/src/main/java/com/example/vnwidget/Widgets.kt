package com.example.vnwidget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle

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
        Renderer.updateAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            AppWidgetManager.ACTION_APPWIDGET_UPDATE -> {
                val pending = goAsync()
                Thread {
                    try {
                        try {
                            Weather.fetch(context, false)
                        } catch (_: Throwable) {
                        }
                        Renderer.updateAll(context)
                        Weather.schedule(context)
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
                        Renderer.updateAll(context)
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
        val force = intent.action == BaseWidget.ACTION_REFRESH
        val pending = goAsync()
        Thread {
            try {
                if (force || BaseWidget.hasAny(context)) {
                    try {
                        Weather.fetch(context, force)
                    } catch (_: Throwable) {
                    }
                    Renderer.updateAll(context)
                }
            } finally {
                Weather.schedule(context)
                pending.finish()
            }
        }.start()
    }
}

class Widget2x1 : BaseWidget()
class Widget4x1 : BaseWidget()
class Widget4x2 : BaseWidget()
