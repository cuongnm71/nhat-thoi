package com.example.vnwidget

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import java.time.YearMonth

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
    private lateinit var tabContent: FrameLayout
    private val mainHandler = Handler(Looper.getMainLooper())
    private var startupBgTask: Runnable? = null
    private var resumeSyncTask: Runnable? = null
    private var home: HomeTab? = null
    private var weather: WeatherTab? = null
    private var convert: ConvertTab? = null
    private var feng: FengTab? = null
    private var tools: ToolsTab? = null
    private val tabViews = arrayOfNulls<View>(5)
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
        glassHeader.onSurfaceColorChanged = { col ->
            if (Build.VERSION.SDK_INT < 35) {
                @Suppress("DEPRECATION")
                window.statusBarColor = col
            }
        }
        root.addView(glassHeader, ui.params(ui.MATCH, ui.WRAP))

        tabContent = FrameLayout(this)
        root.addView(tabContent, ui.params(ui.MATCH, 0, weight = 1f))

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
        // Defer non-critical background startup work until after initial frame settles
        val startup = Runnable {
            startupBgTask = null
            if (isFinishing || isDestroyed) return@Runnable
            val appCtx = applicationContext
            Thread { Renderer.updateSystemPreviews(appCtx) }.start()
            AppUpdater.checkOnLaunch(this, ui)
        }
        startupBgTask = startup
        mainHandler.postDelayed(startup, 900L)
    }

    private fun ensureTab(idx: Int): View {
        tabViews[idx]?.let { return it }
        val view: View = when (idx) {
            0 -> {
                val tab = HomeTab(
                    ui,
                    onDetail = { date ->
                        ensureTab(2)
                        convert?.lookupSolar(date)
                        select(2)
                    },
                    onOpenProfile = {
                        ensureTab(3)
                        select(3)
                        feng?.openOwnerProfile()
                    },
                    onMonthChanged = {
                        if (currentTab == 0) updateHeaderForTab(0)
                    }
                )
                tab.setTopHeaderPadding(0)
                tab.setOnScrollListener { y -> if (currentTab == 0) glassHeader.onScrollChanged(y) }
                home = tab
                tab.view()
            }
            TAB_WEATHER -> {
                val tab = WeatherTab(
                    ui,
                    askPerms = { perms, then -> askPermissions(perms, then) },
                    onLocationChanged = {
                        tools?.reloadLocation()
                        if (currentTab == TAB_WEATHER) updateHeaderForTab(TAB_WEATHER)
                    },
                    onHeaderChanged = {
                        if (currentTab == TAB_WEATHER) updateHeaderForTab(TAB_WEATHER)
                    }
                )
                tab.setTopHeaderPadding(0)
                tab.setOnScrollListener { y -> if (currentTab == TAB_WEATHER) glassHeader.onScrollChanged(y) }
                weather = tab
                tab.view()
            }
            2 -> {
                val tab = ConvertTab(ui)
                tab.setTopHeaderPadding(0)
                tab.setOnScrollListener { y -> if (currentTab == 2) glassHeader.onScrollChanged(y) }
                convert = tab
                tab.view()
            }
            3 -> {
                val tab = FengTab(
                    ui,
                    monthProvider = { home?.ym ?: YearMonth.now() },
                    askPerms = { perms, then -> askPermissions(perms, then) },
                    onApplyElement = { hanh ->
                        ensureTab(4)
                        tools?.applyElementTheme(hanh)
                        select(4)
                    },
                    onOwnerChanged = {
                        home?.refreshProfile()
                        convert?.refreshOwnerYear()
                        if (currentTab == 3) updateHeaderForTab(3)
                    },
                    onInspectDate = { date ->
                        ensureTab(2)
                        convert?.lookupSolar(date)
                        select(2)
                    },
                    onEventsChanged = { home?.refreshEvents() }
                )
                tab.setTopHeaderPadding(0)
                tab.setOnScrollListener { y -> if (currentTab == 3) glassHeader.onScrollChanged(y) }
                feng = tab
                tab.view()
            }
            else -> {
                val tab = ToolsTab(
                    ui,
                    askPerms = { perms, then -> askPermissions(perms, then) },
                    onPreviewKindChanged = {
                        if (currentTab == 4) updateHeaderForTab(4)
                    }
                )
                tab.setTopHeaderPadding(0)
                tab.setOnScrollListener { y -> if (currentTab == 4) glassHeader.onScrollChanged(y) }
                tools = tab
                tab.view()
            }
        }
        view.visibility = View.GONE
        tabViews[idx] = view
        tabContent.addView(view, FrameLayout.LayoutParams(ui.MATCH, ui.MATCH))
        return view
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val requestedTab = intent.getIntExtra(EXTRA_TAB, -1)
        if (requestedTab in tabViews.indices) {
            val changedTab = requestedTab != currentTab
            select(requestedTab, animate = false)
            if (requestedTab == TAB_HOME) {
                home?.goToday()
            } else if (requestedTab == TAB_WEATHER && !changedTab) {
                weather?.onShow()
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
        ensureTab(idx)
        currentTab = idx
        if (idx == TAB_WEATHER) weather?.onShow()
        if (idx == 3) feng?.onShow()
        for (i in tabViews.indices) {
            val view = tabViews[i]
            if (view != null) {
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
            0 -> home?.currentScrollY() ?: 0
            1 -> weather?.currentScrollY() ?: 0
            2 -> convert?.currentScrollY() ?: 0
            3 -> feng?.currentScrollY() ?: 0
            else -> tools?.currentScrollY() ?: 0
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
                    home?.goToday()
                }
            }
            1 -> {
                val w = weather ?: return
                glassHeader.setSubBar(null)
                glassHeader.setHeader(w.headerTitle(), w.headerSubtitle()) {
                    w.openLocationPicker()
                }
                val actionLabel = if (w.isLoading()) "\u0110ang t\u1EA3i\u2026" else "L\u00E0m m\u1EDBi"
                glassHeader.setAction(actionLabel) {
                    if (!w.isLoading()) w.refreshNow()
                }
            }
            2 -> {
                glassHeader.setSubBar(null)
                glassHeader.setHeader("\u0110\u1ED5i ng\u00E0y")
                glassHeader.setAction("H\u00F4m nay") {
                    convert?.jumpToday()
                }
            }
            3 -> {
                val f = feng ?: return
                glassHeader.setHeader("Phong th\u1EE7y", f.headerSubtitle())
                glassHeader.setAction(null)
                glassHeader.setSubBar(f.subChipBar())
            }
            else -> {
                val t = tools ?: return
                glassHeader.setSubBar(null)
                glassHeader.setHeader("Widget Studio")
                glassHeader.setAction("+ Th\u00EAm ${t.currentPreviewKind()}", filled = true) {
                    t.pinCurrentWidget()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AppUpdater.onResume(this, ui)
        tools?.refreshBatteryCard()
        val appCtx = applicationContext
        resumeSyncTask?.let { mainHandler.removeCallbacks(it) }
        val sync = Runnable {
            resumeSyncTask = null
            Thread {
                try {
                    val prefs = appCtx.getSharedPreferences("vnwidget", 0)
                    Reminders.schedule(appCtx)
                    val hasWidgets = BaseWidget.hasAny(appCtx)
                    Weather.schedule(appCtx, hasWidgets = hasWidgets)
                    if (hasWidgets) {
                        val sig = Renderer.widgetSyncSignature(appCtx)
                        if (sig != prefs.getString("last_render_sig", null)) {
                            Renderer.updateAll(appCtx)
                        }
                    }
                } catch (_: Throwable) {
                }
            }.start()
        }
        resumeSyncTask = sync
        mainHandler.postDelayed(sync, 250L)

        val prefs = getSharedPreferences("vnwidget", 0)
        val now = System.currentTimeMillis()
        if (prefs.getBoolean("auto_gps", false) &&
            Gps.hasForeground(this) &&
            now - prefs.getLong("gps_ts", 0L) > 600_000L
        ) {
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
                            if (isFinishing || isDestroyed) return@runOnUiThread
                            tools?.reloadLocation()
                            weather?.reloadLocation()
                        }
                        Renderer.updateAll(appCtx)
                    }.start()
                }
            }
        }
    }

    override fun onDestroy() {
        startupBgTask?.let { mainHandler.removeCallbacks(it) }
        startupBgTask = null
        resumeSyncTask?.let { mainHandler.removeCallbacks(it) }
        resumeSyncTask = null
        super.onDestroy()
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
