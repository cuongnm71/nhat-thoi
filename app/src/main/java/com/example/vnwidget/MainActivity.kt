package com.example.vnwidget

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

class MainActivity : Activity() {
    companion object {
        const val ACTION_OPEN_HOME = "com.example.vnwidget.OPEN_HOME"
        const val ACTION_OPEN_WEATHER = "com.example.vnwidget.OPEN_WEATHER"
        const val EXTRA_TAB = "open_tab"
        const val TAB_HOME = 0
        const val TAB_WEATHER = 1
    }

    private class NavItem(
        val pill: FrameLayout,
        val icon: ImageView,
        val label: TextView
    )

    private lateinit var ui: Ui
    private lateinit var headerWrap: View
    private lateinit var home: HomeTab
    private lateinit var weather: WeatherTab
    private lateinit var convert: ConvertTab
    private lateinit var feng: FengTab
    private lateinit var tools: ToolsTab
    private lateinit var tabViews: List<View>
    private val navItems = ArrayList<NavItem>()
    private var currentTab: Int = -1
    private var permCallback: (() -> Unit)? = null
    private var backCallback: OnBackInvokedCallback? = null
    private var backCallbackRegistered: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = Ui(this)
        configureSystemBars()

        val root = ui.col()
        root.setBackgroundColor(Pal.BG)
        if (Build.VERSION.SDK_INT >= 29) {
            root.isForceDarkAllowed = false
        }

        val topWrap = ui.col()
        topWrap.setBackgroundColor(Pal.BG)
        headerWrap = topWrap
        root.addView(topWrap, ui.params(ui.MATCH, ui.WRAP))

        convert = ConvertTab(ui)
        home = HomeTab(
            ui,
            onDetail = { date ->
                convert.lookupSolar(date)
                select(2)
            },
            onOpenProfile = {
                select(3)
                feng.openOwnerProfile()
            }
        )
        tools = ToolsTab(
            ui,
            askPerms = { perms, then -> askPermissions(perms, then) }
        )
        weather = WeatherTab(
            ui,
            askPerms = { perms, then -> askPermissions(perms, then) },
            onLocationChanged = {
                tools.reloadLocation()
            }
        )
        feng = FengTab(
            ui,
            monthProvider = { home.ym },
            askPerms = { perms, then -> askPermissions(perms, then) },
            onApplyElement = { hanh ->
                tools.applyElementTheme(hanh)
                select(4)
            },
            onOwnerChanged = {
                home.refreshProfile()
                convert.refreshOwnerYear()
            },
            onInspectDate = { date ->
                convert.lookupSolar(date)
                select(2)
            },
            onEventsChanged = { home.refreshEvents() }
        )

        tabViews = listOf(home.view(), weather.view(), convert.view(), feng.view(), tools.view())
        val content = FrameLayout(this)
        for (v in tabViews) {
            content.addView(v, FrameLayout.LayoutParams(ui.MATCH, ui.MATCH))
        }
        root.addView(content, ui.params(ui.MATCH, 0, weight = 1f))

        val navWrap = ui.col()
        navWrap.setBackgroundColor(Color.WHITE)
        ui.applyCardElevation(navWrap, 4)

        val navDivider = View(this)
        navDivider.setBackgroundColor(Pal.BORDER)
        navWrap.addView(navDivider, ui.params(ui.MATCH, ui.dp(1)))

        val nav = ui.row()
        nav.setPadding(ui.dp(Space.SM), ui.dp(Space.XS), ui.dp(Space.SM), ui.dp(Space.XS))

        val tabs = listOf(
            Pair(R.drawable.ic_nav_calendar, "Trang ch\u1EE7"),
            Pair(R.drawable.ic_nav_weather, "Th\u1EDDi ti\u1EBFt"),
            Pair(R.drawable.ic_nav_convert, "\u0110\u1ED5i ng\u00E0y"),
            Pair(R.drawable.ic_nav_compass, "Phong th\u1EE7y"),
            Pair(R.drawable.ic_nav_widget, "Ti\u1EC7n \u00EDch")
        )
        for (i in tabs.indices) {
            val itemCol = ui.col()
            itemCol.gravity = Gravity.CENTER
            itemCol.minimumHeight = ui.dp(48)
            itemCol.setPadding(ui.dp(1), ui.dp(2), ui.dp(1), ui.dp(2))
            itemCol.background = ui.ripple(null, Radius.SM)

            val pill = FrameLayout(this)
            val icon = ui.iconView(tabs[i].first, 18, Pal.SUB)
            pill.addView(icon, FrameLayout.LayoutParams(ui.dp(18), ui.dp(18), Gravity.CENTER))
            itemCol.addView(pill, ui.params(ui.dp(42), ui.dp(26)))

            val lbl = ui.tv(tabs[i].second, 10.5f, Pal.SUB, center = true).apply {
                includeFontPadding = false
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
            itemCol.addView(lbl, ui.params(ui.WRAP, ui.WRAP, top = 2))

            itemCol.setOnClickListener {
                if (currentTab != i) {
                    ui.hapticTick(itemCol)
                }
                select(i)
            }
            navItems.add(NavItem(pill, icon, lbl))
            nav.addView(itemCol, ui.params(0, ui.WRAP, weight = 1f))
        }
        navWrap.addView(nav, ui.params(ui.MATCH, ui.WRAP))
        root.addView(navWrap, ui.params(ui.MATCH, ui.WRAP))

        root.setOnApplyWindowInsetsListener { _, ins ->
            val topInset: Int
            val bottomInset: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = ins.getInsets(WindowInsets.Type.systemBars())
                topInset = bars.top
                bottomInset = bars.bottom
            } else {
                @Suppress("DEPRECATION")
                topInset = ins.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottomInset = ins.systemWindowInsetBottom
            }
            headerWrap.setPadding(0, topInset, 0, 0)
            navWrap.setPadding(0, 0, 0, bottomInset)
            ins
        }

        setContentView(root)
        if (Build.VERSION.SDK_INT >= 33) {
            backCallback = OnBackInvokedCallback {
                if (currentTab != 0) {
                    select(0)
                }
            }
        }
        val initialTab = intent?.getIntExtra(EXTRA_TAB, TAB_HOME)
            ?.takeIf { it in tabViews.indices } ?: TAB_HOME
        select(initialTab, animate = false)
        AppUpdater.checkOnLaunch(this, ui)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val requestedTab = intent.getIntExtra(EXTRA_TAB, -1)
        if (requestedTab in tabViews.indices) {
            select(requestedTab, animate = false)
            if (requestedTab == TAB_HOME) {
                home.goToday()
            } else if (requestedTab == TAB_WEATHER) {
                weather.onShow()
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (currentTab != 0) {
            select(0)
            return
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    private fun updateBackCallback() {
        if (Build.VERSION.SDK_INT < 33) return
        val cb = backCallback ?: return
        val want = currentTab != 0
        if (want && !backCallbackRegistered) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                cb
            )
            backCallbackRegistered = true
        } else if (!want && backCallbackRegistered) {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(cb)
            backCallbackRegistered = false
        }
    }

    private fun configureSystemBars() {
        if (Build.VERSION.SDK_INT < 35) {
            @Suppress("DEPRECATION")
            window.statusBarColor = Pal.BG
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.WHITE
        }
        if (Build.VERSION.SDK_INT >= 30) {
            window.decorView.post {
                val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                window.insetsController?.setSystemBarsAppearance(mask, mask)
            }
        } else {
            @Suppress("DEPRECATION")
            var flags = window.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            if (Build.VERSION.SDK_INT >= 27) {
                @Suppress("DEPRECATION")
                flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = flags
        }
    }

    private fun select(idx: Int, animate: Boolean = true) {
        if (idx == currentTab) return
        currentTab = idx
        if (idx == TAB_WEATHER) weather.onShow()
        if (idx == 3) feng.onShow()
        for (i in tabViews.indices) {
            val view = tabViews[i]
            view.animate().cancel()
            if (i == idx) {
                view.visibility = View.VISIBLE
                if (animate) {
                    view.alpha = 0f
                    view.animate().alpha(1f).setDuration(150L).start()
                } else {
                    view.alpha = 1f
                }
            } else {
                view.visibility = View.GONE
                view.alpha = 1f
            }

            val navItem = navItems[i]
            val active = i == idx
            if (active) {
                navItem.pill.background = ui.rect(Pal.INDIGO_L, Radius.SM)
                navItem.icon.setColorFilter(Pal.INDIGO, PorterDuff.Mode.SRC_IN)
                navItem.label.setTextColor(Pal.INDIGO)
                navItem.label.setTypeface(null, Typeface.BOLD)
            } else {
                navItem.pill.background = null
                navItem.icon.setColorFilter(Pal.SUB, PorterDuff.Mode.SRC_IN)
                navItem.label.setTextColor(Pal.SUB)
                navItem.label.setTypeface(null, Typeface.NORMAL)
            }
        }
        val topBarColor = if (idx == 3) Color.WHITE else Pal.BG
        headerWrap.setBackgroundColor(topBarColor)
        if (Build.VERSION.SDK_INT < 35) {
            @Suppress("DEPRECATION")
            window.statusBarColor = topBarColor
        }
        updateBackCallback()
    }

    override fun onResume() {
        super.onResume()
        AppUpdater.onResume(this, ui)
        Reminders.schedule(this)
        Weather.schedule(this)
        val prefs = getSharedPreferences("vnwidget", 0)
        val now = System.currentTimeMillis()
        if (prefs.getBoolean("auto_gps", false) &&
            Gps.hasForeground(this) &&
            now - prefs.getLong("gps_ts", 0L) > 600_000L
        ) {
            prefs.edit().putLong("gps_ts", now).apply()
            val appCtx = applicationContext
            Gps.current(this) { loc ->
                if (loc != null) {
                    Thread {
                        Gps.applyLocation(appCtx, loc, false)
                        runOnUiThread {
                            tools.reloadLocation()
                            weather.reloadLocation()
                        }
                        Renderer.updateAll(appCtx)
                        BaseWidget.refreshAll(appCtx)
                    }.start()
                }
            }
        }
    }

    fun askPermissions(perms: Array<String>, then: () -> Unit) {
        val missing = perms.filter { checkSelfPermission(it) != 0 }
        if (missing.isEmpty()) {
            then()
            return
        }
        permCallback = then
        requestPermissions(missing.toTypedArray(), 101)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101) {
            val cb = permCallback
            permCallback = null
            cb?.invoke()
        }
    }
}
