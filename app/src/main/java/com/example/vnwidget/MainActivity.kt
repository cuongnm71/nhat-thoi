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
    private lateinit var glassHeader: GlassHeaderView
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

        glassHeader = GlassHeaderView(ui)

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
            },
            onMonthChanged = {
                if (currentTab == 0) updateHeaderForTab(0)
            }
        )
        tools = ToolsTab(
            ui,
            askPerms = { perms, then -> askPermissions(perms, then) },
            onPreviewKindChanged = {
                if (currentTab == 4) updateHeaderForTab(4)
            }
        )
        weather = WeatherTab(
            ui,
            askPerms = { perms, then -> askPermissions(perms, then) },
            onLocationChanged = {
                tools.reloadLocation()
                if (currentTab == TAB_WEATHER) updateHeaderForTab(TAB_WEATHER)
            },
            onHeaderChanged = {
                if (currentTab == TAB_WEATHER) updateHeaderForTab(TAB_WEATHER)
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
                if (currentTab == 3) updateHeaderForTab(3)
            },
            onInspectDate = { date ->
                convert.lookupSolar(date)
                select(2)
            },
            onEventsChanged = { home.refreshEvents() }
        )

        tabViews = listOf(home.view(), weather.view(), convert.view(), feng.view(), tools.view())
        glassHeader.onSurfaceColorChanged = { col ->
            if (Build.VERSION.SDK_INT < 35) {
                @Suppress("DEPRECATION")
                window.statusBarColor = col
            }
        }
        root.addView(glassHeader, ui.params(ui.MATCH, ui.WRAP))

        val content = FrameLayout(this)
        for (v in tabViews) {
            content.addView(v, FrameLayout.LayoutParams(ui.MATCH, ui.MATCH))
        }
        root.addView(content, ui.params(ui.MATCH, 0, weight = 1f))

        home.setTopHeaderPadding(0)
        weather.setTopHeaderPadding(0)
        convert.setTopHeaderPadding(0)
        feng.setTopHeaderPadding(0)
        tools.setTopHeaderPadding(0)

        home.setOnScrollListener { y -> if (currentTab == 0) glassHeader.onScrollChanged(y) }
        weather.setOnScrollListener { y -> if (currentTab == 1) glassHeader.onScrollChanged(y) }
        convert.setOnScrollListener { y -> if (currentTab == 2) glassHeader.onScrollChanged(y) }
        feng.setOnScrollListener { y -> if (currentTab == 3) glassHeader.onScrollChanged(y) }
        tools.setOnScrollListener { y -> if (currentTab == 4) glassHeader.onScrollChanged(y) }

        val navWrap = ui.col()
        navWrap.setBackgroundColor(Pal.SURFACE_CONTAINER)

        val nav = ui.row()
        nav.setPadding(ui.dp(Space.SM), ui.dp(6), ui.dp(Space.SM), ui.dp(6))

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
            itemCol.minimumHeight = ui.dp(56)
            itemCol.setPadding(ui.dp(1), ui.dp(2), ui.dp(1), ui.dp(2))
            itemCol.background = ui.ripple(null, Radius.MD)

            val pill = FrameLayout(this)
            val icon = ui.iconView(tabs[i].first, 20, Pal.SUB)
            pill.addView(icon, FrameLayout.LayoutParams(ui.dp(20), ui.dp(20), Gravity.CENTER))
            itemCol.addView(pill, ui.params(ui.dp(54), ui.dp(30)))

            val lbl = ui.tv(tabs[i].second, 10.5f, Pal.SUB, center = true).apply {
                includeFontPadding = false
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
            itemCol.addView(lbl, ui.params(ui.WRAP, ui.WRAP, top = 4))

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
            val leftInset: Int
            val rightInset: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = ins.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                topInset = bars.top
                bottomInset = bars.bottom
                leftInset = bars.left
                rightInset = bars.right
            } else {
                @Suppress("DEPRECATION")
                topInset = ins.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottomInset = ins.systemWindowInsetBottom
                @Suppress("DEPRECATION")
                leftInset = ins.systemWindowInsetLeft
                @Suppress("DEPRECATION")
                rightInset = ins.systemWindowInsetRight
            }
            root.setPadding(leftInset, 0, rightInset, 0)
            glassHeader.setTopInset(topInset)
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
        Thread { Renderer.updateSystemPreviews(applicationContext) }.start()
        AppUpdater.checkOnLaunch(this, ui)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val requestedTab = intent.getIntExtra(EXTRA_TAB, -1)
        if (requestedTab in tabViews.indices) {
            val changedTab = requestedTab != currentTab
            select(requestedTab, animate = false)
            if (requestedTab == TAB_HOME) {
                home.goToday()
            } else if (requestedTab == TAB_WEATHER && !changedTab) {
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
            window.navigationBarColor = Pal.SURFACE_CONTAINER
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
                navItem.pill.background = ui.rect(Pal.INDIGO_L, Radius.PILL)
                if (animate) {
                    navItem.pill.scaleX = 0.72f
                    navItem.pill.animate().scaleX(1f).setDuration(160L).start()
                }
                navItem.icon.setColorFilter(Pal.ON_PRIMARY_CONTAINER, PorterDuff.Mode.SRC_IN)
                navItem.label.setTextColor(Pal.ON_PRIMARY_CONTAINER)
                navItem.label.setTypeface(null, Typeface.BOLD)
            } else {
                navItem.pill.animate().cancel()
                navItem.pill.scaleX = 1f
                navItem.pill.background = null
                navItem.icon.setColorFilter(Pal.SUB, PorterDuff.Mode.SRC_IN)
                navItem.label.setTextColor(Pal.SUB)
                navItem.label.setTypeface(null, Typeface.NORMAL)
            }
        }
        updateHeaderForTab(idx)
        val scrollY = when (idx) {
            0 -> home.currentScrollY()
            1 -> weather.currentScrollY()
            2 -> convert.currentScrollY()
            3 -> feng.currentScrollY()
            else -> tools.currentScrollY()
        }
        glassHeader.onScrollChanged(scrollY)
        if (Build.VERSION.SDK_INT < 35) {
            @Suppress("DEPRECATION")
            window.statusBarColor = glassHeader.currentSurfaceColor()
        }
        updateBackCallback()
    }

    private fun updateHeaderForTab(idx: Int) {
        when (idx) {
            0 -> {
                glassHeader.setSubBar(null)
                glassHeader.setHeader("Nh\u1EADt Th\u1EDDi")
                glassHeader.setAction("H\u00F4m nay") {
                    home.goToday()
                }
            }
            1 -> {
                glassHeader.setSubBar(null)
                glassHeader.setHeader(weather.headerTitle(), weather.headerSubtitle()) {
                    weather.openLocationPicker()
                }
                val actionLabel = if (weather.isLoading()) "\u0110ang t\u1EA3i\u2026" else "L\u00E0m m\u1EDBi"
                glassHeader.setAction(actionLabel) {
                    if (!weather.isLoading()) weather.refreshNow()
                }
            }
            2 -> {
                glassHeader.setSubBar(null)
                glassHeader.setHeader("\u0110\u1ED5i ng\u00E0y")
                glassHeader.setAction("H\u00F4m nay") {
                    convert.jumpToday()
                }
            }
            3 -> {
                glassHeader.setHeader("Phong th\u1EE7y", feng.headerSubtitle())
                glassHeader.setAction(null)
                glassHeader.setSubBar(feng.subChipBar())
            }
            else -> {
                glassHeader.setSubBar(null)
                glassHeader.setHeader("Widget Studio")
                glassHeader.setAction("+ Th\u00EAm ${tools.currentPreviewKind()}", filled = true) {
                    tools.pinCurrentWidget()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AppUpdater.onResume(this, ui)
        Reminders.schedule(this)
        Weather.schedule(this)
        tools.refreshBatteryCard()
        if (BaseWidget.hasAny(this)) {
            val appCtx = applicationContext
            Thread {
                try {
                    Renderer.updateAll(appCtx)
                } catch (_: Throwable) {
                }
            }.start()
        }
        val prefs = getSharedPreferences("vnwidget", 0)
        val now = System.currentTimeMillis()
        if (prefs.getBoolean("auto_gps", false) &&
            Gps.hasForeground(this) &&
            now - prefs.getLong("gps_ts", 0L) > 600_000L
        ) {
            val appCtx = applicationContext
            Gps.current(this) { loc ->
                if (loc != null) {
                    prefs.edit().putLong("gps_ts", System.currentTimeMillis()).apply()
                    Thread {
                        Gps.applyLocation(appCtx, loc, false)
                        try {
                            Weather.fetch(appCtx, force = false)
                        } catch (_: Throwable) {
                        }
                        runOnUiThread {
                            tools.reloadLocation()
                            weather.reloadLocation()
                        }
                        Renderer.updateAll(appCtx)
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
