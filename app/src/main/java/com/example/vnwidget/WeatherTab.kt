package com.example.vnwidget

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.graphics.drawable.GradientDrawable
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt

class WeatherTab(
    private val ui: Ui,
    private val askPerms: (Array<String>, () -> Unit) -> Unit,
    private val onLocationChanged: () -> Unit,
    private val onHeaderChanged: () -> Unit = {}
) {
    private val ctx: Context = ui.ctx
    private val prefs: SharedPreferences = ctx.getSharedPreferences(Weather.PREFS, Context.MODE_PRIVATE)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val scroll = ScrollView(ctx).apply {
        isVerticalScrollBarEnabled = false
        clipToPadding = false
    }
    private val contentRoot = ui.col()

    private lateinit var updatedTv: TextView
    private lateinit var heroTempTv: TextView
    private lateinit var heroDescTv: TextView
    private lateinit var heroFeelsTv: TextView
    private lateinit var heroRangeTv: TextView

    private val dailyChart = DailyForecastChartView(ctx)
    private val hourlyChart = HourlyForecastChartView(ctx)
    private lateinit var dailyHintTv: TextView
    private lateinit var hourlyHintTv: TextView
    private val dailyPills = ArrayList<TextView>()
    private val hourlyPills = ArrayList<TextView>()
    private var dailyMode: ForecastMode = ForecastMode.CONDITIONS
    private var hourlyMode: ForecastMode = ForecastMode.CONDITIONS

    private val precipCard = PrecipCardView(ctx)
    private val windCard = WindCardView(ctx)
    private val aqiCard = AqiCardView(ctx)
    private val uvCard = UvCardView(ctx)
    private val humidityCard = HumidityCardView(ctx)
    private val feelsCard = FeelsLikeCardView(ctx)

    private var currentSnapshot: WeatherSnapshot? = null
    private var lastRenderedSnapshot: WeatherSnapshot? = null
    private var hasRenderedEmpty: Boolean = false
    private var loading: Boolean = false
    private var searchSeq: Int = 0

    private class ChartHScroll(ctx: Context, private val touchSlop: Float) : HorizontalScrollView(ctx) {
        private var downX = 0f
        private var downY = 0f

        init {
            isHorizontalScrollBarEnabled = false
            overScrollMode = OVER_SCROLL_NEVER
            isHorizontalFadingEdgeEnabled = false
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x
                    downY = ev.y
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = abs(ev.x - downX)
                    val dy = abs(ev.y - downY)
                    if (dx > touchSlop && dx > dy) {
                        parent?.requestDisallowInterceptTouchEvent(true)
                    }
                }
            }
            return super.onInterceptTouchEvent(ev)
        }
    }

    init {
        buildUi()
    }

    fun view(): View = scroll

    fun setTopHeaderPadding(px: Int) {
        val p = ui.dp(Space.LG)
        contentRoot.setPadding(p, px + ui.dp(Space.SM), p, p)
    }

    fun setOnScrollListener(listener: (Int) -> Unit) {
        scroll.setOnScrollChangeListener { _, _, scrollY, _, _ -> listener(scrollY) }
    }

    fun currentScrollY(): Int = scroll.scrollY

    fun headerTitle(): String {
        val name = (prefs.getString("name", Weather.DEFAULT_NAME) ?: Weather.DEFAULT_NAME)
            .ifBlank { Weather.DEFAULT_NAME }
        return "$name \u25BE"
    }

    fun headerSubtitle(): String = if (::updatedTv.isInitialized) updatedTv.text.toString() else "Open-Meteo"

    fun isLoading(): Boolean = loading

    fun openLocationPicker() {
        openLocationDialog()
    }

    fun refreshNow() {
        refreshWeather(force = true)
    }

    fun onShow() {
        renderFromCache()
        val snap = currentSnapshot
        val stale = System.currentTimeMillis() - prefs.getLong("last", 0L) >= Weather.minRefreshAgeMs(prefs)
        val missingHourly = snap == null || snap.hourly.isEmpty()
        val missingAir = prefs.getBoolean("show_extra", true) && prefs.getString("ajson", null).isNullOrBlank()
        if (!loading && (stale || missingHourly || missingAir)) {
            refreshWeather(force = missingHourly)
        }
    }

    fun reloadLocation() {
        renderFromCache()
    }

    private fun buildUi() {
        val root = contentRoot
        val p = ui.dp(Space.LG)
        root.setPadding(p, p, p, p)

        // Frameless centered hero current weather section
        val heroWrap = ui.col().apply {
            setPadding(0, ui.dp(Space.SM), 0, ui.dp(Space.LG))
        }
        updatedTv = ui.tv("Ch\u01B0a c\u1EADp nh\u1EADt", Type.CAPTION, Pal.SUB, center = true)

        heroDescTv = ui.tv("\u0110ang t\u1EA3i th\u1EDDi ti\u1EBFt\u2026", 18f, Pal.BODY, center = true)
        heroWrap.addView(heroDescTv, ui.params(ui.MATCH, ui.WRAP, bottom = Space.XS))

        val tempRow = ui.row().apply {
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
        }
        heroTempTv = TextView(ctx).apply {
            text = "--"
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 76f)
            setTextColor(Pal.DARK)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            includeFontPadding = false
            fontFeatureSettings = "tnum"
        }
        val unitTv = TextView(ctx).apply {
            text = "\u00B0C"
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 28f)
            setTextColor(Pal.DARK)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            includeFontPadding = false
            setPadding(ui.dp(2), ui.dp(8), 0, 0)
        }
        tempRow.addView(heroTempTv, ui.params(ui.WRAP, ui.WRAP))
        tempRow.addView(unitTv, ui.params(ui.WRAP, ui.WRAP))
        heroWrap.addView(tempRow, ui.params(ui.MATCH, ui.WRAP, bottom = Space.XS))

        heroFeelsTv = ui.tv("C\u1EA3m gi\u00E1c nh\u01B0 --\u00B0", 16f, Pal.BODY, center = true)
        heroWrap.addView(heroFeelsTv, ui.params(ui.MATCH, ui.WRAP, bottom = Space.XS))

        heroRangeTv = ui.tv("\u0110\u00EAm: --\u00B0 \u2022 Ng\u00E0y: --\u00B0", Type.BODY, Pal.SUB, bold = true, center = true)
        heroWrap.addView(heroRangeTv, ui.params(ui.MATCH, ui.WRAP))

        root.addView(heroWrap, ui.params(ui.MATCH, ui.WRAP, bottom = Space.SM))

        // Card 1: Daily forecast (full-bleed horizontal chart)
        val dailyCard = fullBleedCard(root)
        val dailyHeaderWrap = ui.col().apply {
            setPadding(ui.dp(Space.LG), 0, ui.dp(Space.LG), 0)
        }
        val dailyTitleRow = ui.row().apply { gravity = Gravity.CENTER_VERTICAL }
        dailyTitleRow.addView(
            ui.tv("D\u1EF1 b\u00E1o theo ng\u00E0y", Type.TITLE, Pal.DARK, bold = true),
            ui.params(0, ui.WRAP, weight = 1f, right = Space.SM)
        )
        dailyHintTv = ui.tv("", Type.CAPTION, Pal.MUTED)
        dailyTitleRow.addView(dailyHintTv, ui.params(ui.WRAP, ui.WRAP))
        dailyHeaderWrap.addView(dailyTitleRow, ui.params(ui.MATCH, ui.WRAP, bottom = Space.SM))
        dailyHeaderWrap.addView(
            buildModePills(dailyPills) { mode ->
                dailyMode = mode
                updatePillStates(dailyPills, mode)
                updateForecastHints(currentSnapshot)
                currentSnapshot?.let { dailyChart.setData(it.daily, dailyMode) }
            },
            ui.params(ui.MATCH, ui.WRAP, bottom = Space.MD)
        )
        dailyCard.addView(dailyHeaderWrap, ui.params(ui.MATCH, ui.WRAP))
        val dailyScroll = ChartHScroll(ctx, ui.dp(10).toFloat())
        dailyScroll.addView(dailyChart)
        dailyCard.addView(wrapWithEdgeFade(dailyScroll, dailyChart), ui.params(ui.MATCH, ui.WRAP))

        // Card 2: Hourly forecast (full-bleed horizontal chart)
        val hourlyCard = fullBleedCard(root)
        val hourlyHeaderWrap = ui.col().apply {
            setPadding(ui.dp(Space.LG), 0, ui.dp(Space.LG), 0)
        }
        val hourlyTitleRow = ui.row().apply { gravity = Gravity.CENTER_VERTICAL }
        hourlyTitleRow.addView(
            ui.tv("D\u1EF1 b\u00E1o theo gi\u1EDD", Type.TITLE, Pal.DARK, bold = true),
            ui.params(0, ui.WRAP, weight = 1f, right = Space.SM)
        )
        hourlyHintTv = ui.tv("", Type.CAPTION, Pal.MUTED)
        hourlyTitleRow.addView(hourlyHintTv, ui.params(ui.WRAP, ui.WRAP))
        hourlyHeaderWrap.addView(hourlyTitleRow, ui.params(ui.MATCH, ui.WRAP, bottom = Space.SM))
        hourlyHeaderWrap.addView(
            buildModePills(hourlyPills) { mode ->
                hourlyMode = mode
                updatePillStates(hourlyPills, mode)
                currentSnapshot?.let { hourlyChart.setData(it.hourly, hourlyMode) }
            },
            ui.params(ui.MATCH, ui.WRAP, bottom = Space.MD)
        )
        hourlyCard.addView(hourlyHeaderWrap, ui.params(ui.MATCH, ui.WRAP))
        val hourlyScroll = ChartHScroll(ctx, ui.dp(10).toFloat())
        hourlyScroll.addView(hourlyChart)
        hourlyCard.addView(wrapWithEdgeFade(hourlyScroll, hourlyChart), ui.params(ui.MATCH, ui.WRAP))

        // 3x2 Detail Metric Grid (6 cards)
        aqiCard.setOnClickListener { showAqiDetailDialog() }

        root.addView(metricRow(precipCard, windCard), ui.params(ui.MATCH, ui.WRAP, bottom = Space.MD))
        root.addView(metricRow(aqiCard, humidityCard), ui.params(ui.MATCH, ui.WRAP, bottom = Space.MD))
        root.addView(metricRow(uvCard, feelsCard), ui.params(ui.MATCH, ui.WRAP, bottom = Space.LG))

        // Attribution footer
        val footer = ui.tv(
            "Ngu\u1ED3n d\u1EEF li\u1EC7u: Open-Meteo (CC BY 4.0)",
            Type.MICRO,
            Pal.MUTED,
            center = true
        )
        root.addView(footer, ui.params(ui.MATCH, ui.WRAP, bottom = Space.SM))

        scroll.addView(root)
    }

    private fun fullBleedCard(parent: LinearLayout): LinearLayout {
        val c = ui.col()
        c.background = ui.rect(Pal.CARD, Radius.LG)
        val pv = ui.dp(Space.LG)
        c.setPadding(0, pv, 0, pv)
        ui.applyCardElevation(c, 1)
        parent.addView(c, ui.params(ui.MATCH, ui.WRAP, bottom = Space.LG))
        return c
    }

    private fun wrapWithEdgeFade(scroll: HorizontalScrollView, chart: View): FrameLayout {
        val container = FrameLayout(ctx)
        container.addView(
            scroll,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        val fadeView = View(ctx).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.TRANSPARENT, Pal.CARD)
            )
            isClickable = false
            isFocusable = false
            visibility = View.GONE
        }
        val fadeLp = FrameLayout.LayoutParams(
            ui.dp(20),
            FrameLayout.LayoutParams.MATCH_PARENT,
            Gravity.END
        )
        container.addView(fadeView, fadeLp)

        fun updateFade() {
            val canRight = scroll.width > 0 && chart.width - scroll.width - scroll.scrollX > ui.dp(2)
            val target = if (canRight) View.VISIBLE else View.GONE
            if (fadeView.visibility != target) fadeView.visibility = target
        }

        scroll.setOnScrollChangeListener { _, _, _, _, _ -> updateFade() }
        chart.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateFade() }
        scroll.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateFade() }
        return container
    }

    private fun updateForecastHints(snap: WeatherSnapshot?) {
        if (!::dailyHintTv.isInitialized || !::hourlyHintTv.isInitialized) return
        if (snap == null) {
            dailyHintTv.text = ""
            hourlyHintTv.text = ""
            return
        }
        dailyHintTv.text = if (dailyMode == ForecastMode.AIR) {
            val aqiDays = snap.daily.count { it.aqiMax != null }
            if (aqiDays > 0) "$aqiDays ng\u00E0y AQI \u203A" else "${snap.daily.size} ng\u00E0y \u203A"
        } else {
            "${snap.daily.size} ng\u00E0y \u203A"
        }
        hourlyHintTv.text = "${snap.hourly.size} gi\u1EDD \u203A"
    }

    private fun metricRow(left: View, right: View): LinearLayout {
        val r = ui.row()
        r.addView(left, ui.params(0, ui.WRAP, weight = 1f, right = Space.SM))
        r.addView(right, ui.params(0, ui.WRAP, weight = 1f, left = Space.SM))
        return r
    }

    private fun buildModePills(
        targetList: MutableList<TextView>,
        onPick: (ForecastMode) -> Unit
    ): LinearLayout {
        val wrap = ui.row()
        val labels = listOf(
            ForecastMode.CONDITIONS to "T\u1ED5ng quan",
            ForecastMode.AIR to "Kh\u00F4ng kh\u00ED",
            ForecastMode.WIND to "Gi\u00F3"
        )
        for ((idx, pair) in labels.withIndex()) {
            val tv = ui.tv(pair.second, Type.CAPTION, Pal.SUB, bold = true, center = true).apply {
                gravity = Gravity.CENTER
                minimumHeight = ui.dp(34)
                setPadding(ui.dp(Space.MD), ui.dp(6), ui.dp(Space.MD), ui.dp(6))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setOnClickListener {
                    ui.hapticTick(this)
                    onPick(pair.first)
                }
            }
            targetList.add(tv)
            val rightMargin = if (idx < labels.lastIndex) Space.SM else 0
            wrap.addView(tv, ui.params(0, ui.WRAP, weight = 1f, right = rightMargin))
        }
        updatePillStates(targetList, ForecastMode.CONDITIONS)
        return wrap
    }

    private fun updatePillStates(pills: List<TextView>, active: ForecastMode) {
        val activeIdx = when (active) {
            ForecastMode.CONDITIONS -> 0
            ForecastMode.AIR -> 1
            ForecastMode.WIND -> 2
        }
        for (i in pills.indices) {
            val tv = pills[i]
            tv.minimumHeight = ui.dp(48)
            if (i == activeIdx) {
                tv.background = ui.rect(Pal.INDIGO, Radius.PILL)
                tv.setTextColor(Color.WHITE)
            } else {
                tv.background = ui.rect(Pal.SURFACE_LOW, Radius.PILL)
                tv.setTextColor(Pal.SUB)
            }
        }
    }

    private fun renderFromCache() {
        val snap = WeatherData.load(prefs)
        currentSnapshot = snap

        if (snap == null) {
            if (hasRenderedEmpty) {
                onHeaderChanged()
                return
            }
            lastRenderedSnapshot = null
            hasRenderedEmpty = true
            updatedTv.text = "Ch\u01B0a c\u00F3 d\u1EEF li\u1EC7u"
            heroTempTv.text = "--"
            heroDescTv.text = "Ch\u1EA1m L\u00E0m m\u1EDBi \u0111\u1EC3 t\u1EA3i th\u1EDDi ti\u1EBFt"
            heroFeelsTv.text = "C\u1EA3m gi\u00E1c nh\u01B0 --\u00B0"
            heroRangeTv.text = "\u0110\u00EAm: --\u00B0 \u2022 Ng\u00E0y: --\u00B0"
            updateForecastHints(null)
            dailyChart.setData(emptyList(), dailyMode)
            hourlyChart.setData(emptyList(), hourlyMode)
            precipCard.setData(null, null)
            windCard.setData(null, null)
            aqiCard.setData(null)
            uvCard.setData(null)
            humidityCard.setData(null, null)
            feelsCard.setData(0.0, null)
            onHeaderChanged()
            return
        }

        updatedTv.text = WeatherData.relativeTime(snap.updatedAtMs)
        if (snap === lastRenderedSnapshot) {
            onHeaderChanged()
            return
        }
        lastRenderedSnapshot = snap
        hasRenderedEmpty = false
        heroTempTv.text = "${snap.temp.roundToInt()}"
        heroDescTv.text = Weather.desc(snap.weatherCode)

        val feelsStr = snap.feelsLike?.roundToInt()?.toString() ?: "${snap.temp.roundToInt()}"
        heroFeelsTv.text = "C\u1EA3m gi\u00E1c nh\u01B0 $feelsStr\u00B0"

        val hi = snap.dayMax?.roundToInt()?.toString() ?: "--"
        val lo = snap.dayMin?.roundToInt()?.toString() ?: "--"
        heroRangeTv.text = "\u0110\u00EAm: $lo\u00B0 \u2022 Ng\u00E0y: $hi\u00B0"

        updateForecastHints(snap)
        dailyChart.setData(snap.daily, dailyMode)
        hourlyChart.setData(snap.hourly, hourlyMode)

        precipCard.setData(snap.precipTodaySum ?: snap.precipCurrent, snap.precipTodayProb)
        windCard.setData(snap.windSpeed, snap.windDir)
        aqiCard.setData(snap.air.usAqi)
        uvCard.setData(snap.uvCurrent ?: snap.uvTodayMax)
        humidityCard.setData(snap.humidity, snap.dewPoint)
        feelsCard.setData(snap.temp, snap.feelsLike)
        onHeaderChanged()
    }

    private fun refreshWeather(force: Boolean) {
        if (loading) return
        loading = true
        onHeaderChanged()
        val appCtx = ctx.applicationContext
        val prevLast = prefs.getLong("last", 0L)
        val prevAjson = prefs.getString("ajson", null)
        Thread {
            var ok = true
            try {
                Weather.fetch(appCtx, force = force, includeAir = true)
            } catch (_: Throwable) {
                ok = false
            }
            val changed = prefs.getLong("last", 0L) != prevLast ||
                prefs.getString("ajson", null) != prevAjson
            // Update app UI immediately before redrawing home screen widgets
            mainHandler.post {
                loading = false
                renderFromCache()
                onHeaderChanged()
                if (!ok) {
                    ui.toast("Kh\u00F4ng t\u1EA3i \u0111\u01B0\u1EE3c d\u1EEF li\u1EC7u th\u1EDDi ti\u1EBFt.")
                }
            }
            if (ok && (changed || force)) {
                try {
                    Renderer.updateAll(appCtx)
                } catch (_: Throwable) {
                }
            }
        }.start()
    }

    private fun openLocationDialog() {
        val box = ui.dialogContainer()
        val dlg = AlertDialog.Builder(ctx).setView(box).create()

        box.addView(
            ui.tv("Ch\u1ECDn \u0111\u1ECBa \u0111i\u1EC3m th\u1EDDi ti\u1EBFt", Type.TITLE, Pal.DARK, bold = true),
            ui.params(ui.MATCH, ui.WRAP, bottom = Space.SM)
        )

        val gpsBtn = ui.btn("L\u1EA5y v\u1ECB tr\u00ED GPS hi\u1EC7n t\u1EA1i", Pal.INDIGO) {
            dlg.dismiss()
            fetchGpsAndSync()
        }
        box.addView(gpsBtn, ui.params(ui.MATCH, ui.WRAP, bottom = Space.MD))

        val searchRow = ui.row().apply { gravity = Gravity.CENTER_VERTICAL }
        val searchEdit = EditText(ctx).apply {
            hint = "Nh\u1EADp t\u00EAn t\u1EC9nh / th\u00E0nh ph\u1ED1\u2026"
            textSize = Type.BODY
            setTextColor(Pal.DARK)
            setHintTextColor(Pal.MUTED)
            isSingleLine = true
            minHeight = ui.dp(46)
            setPadding(ui.dp(Space.MD), ui.dp(Space.SM), ui.dp(Space.MD), ui.dp(Space.SM))
            background = ui.rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1)
        }
        searchRow.addView(searchEdit, ui.params(0, ui.WRAP, weight = 1f, right = Space.SM))

        val resultsCol = ui.col()
        val searchBtn = ui.btn("T\u00ECm", Pal.INDIGO_L, Pal.INDIGO) {
            val q = searchEdit.text.toString().trim()
            if (q.length < 2) {
                ui.toast("Nh\u1EADp \u00EDt nh\u1EA5t 2 k\u00FD t\u1EF1.")
                return@btn
            }
            val seq = ++searchSeq
            resultsCol.removeAllViews()
            resultsCol.addView(ui.tv("\u0110ang t\u00ECm ki\u1EBFm\u2026", Type.CAPTION, Pal.SUB))
            Thread {
                val found = Weather.searchPlaces(q)
                mainHandler.post {
                    if (seq != searchSeq || !dlg.isShowing) return@post
                    resultsCol.removeAllViews()
                    if (found.isEmpty()) {
                        resultsCol.addView(ui.tv("Kh\u00F4ng t\u00ECm th\u1EA5y \u0111\u1ECBa \u0111i\u1EC3m ph\u00F9 h\u1EE3p.", Type.CAPTION, Pal.SUB))
                        return@post
                    }
                    for (place in found) {
                        val row = ui.tv(place.displayLabel(), Type.BODY, Pal.DARK).apply {
                            minimumHeight = ui.dp(44)
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(ui.dp(Space.MD), ui.dp(Space.SM), ui.dp(Space.MD), ui.dp(Space.SM))
                            background = ui.ripple(ui.rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1), Radius.SM)
                            setOnClickListener {
                                prefs.edit()
                                    .putString("name", place.name)
                                    .putString("lat", Gps.fmt(place.lat))
                                    .putString("lon", Gps.fmt(place.lon))
                                    .putLong("last", 0L)
                                    .apply()
                                dlg.dismiss()
                                onLocationChanged()
                                refreshWeather(force = true)
                            }
                        }
                        resultsCol.addView(row, ui.params(ui.MATCH, ui.WRAP, bottom = Space.XS))
                    }
                }
            }.start()
        }
        searchRow.addView(searchBtn, ui.params(ui.WRAP, ui.WRAP))
        box.addView(searchRow, ui.params(ui.MATCH, ui.WRAP, bottom = Space.MD))

        val resScroll = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
            addView(resultsCol)
        }
        box.addView(resScroll, ui.params(ui.MATCH, ui.WRAP, bottom = Space.SM))

        val closeBtn = ui.btn("\u0110\u00F3ng", Pal.FIELD, Pal.SUB) { dlg.dismiss() }
        box.addView(closeBtn, ui.params(ui.MATCH, ui.WRAP))

        dlg.show()
        ui.styleDialogWindow(dlg)
    }

    private fun fetchGpsAndSync() {
        askPerms(
            arrayOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        ) {
            if (!Gps.hasForeground(ctx)) {
                ui.toast("Ch\u01B0a c\u1EA5p quy\u1EC1n v\u1ECB tr\u00ED GPS.")
                return@askPerms
            }
            ui.toast("\u0110ang l\u1EA5y v\u1ECB tr\u00ED GPS\u2026")
            val appCtx = ctx.applicationContext
            Gps.current(ctx) { loc ->
                if (loc == null) {
                    mainHandler.post { ui.toast("Kh\u00F4ng l\u1EA5y \u0111\u01B0\u1EE3c v\u1ECB tr\u00ED GPS.") }
                    return@current
                }
                Thread {
                    Gps.applyLocation(appCtx, loc, resolveName = true)
                    mainHandler.post {
                        onLocationChanged()
                        refreshWeather(force = true)
                    }
                }.start()
            }
        }
    }

    private fun showAqiDetailDialog() {
        val air = currentSnapshot?.air ?: return
        val (lbl, col) = WeatherData.aqiInfo(air.usAqi)
        val box = ui.dialogContainer()
        val dlg = AlertDialog.Builder(ctx).setView(box).create()

        box.addView(
            ui.tv("Chi ti\u1EBFt ch\u1EA5t l\u01B0\u1EE3ng kh\u00F4ng kh\u00ED", Type.TITLE, Pal.DARK, bold = true),
            ui.params(ui.MATCH, ui.WRAP, bottom = Space.SM)
        )
        val summary = "US AQI: ${air.usAqi ?: "--"} \u2022 $lbl"
        box.addView(
            ui.tv(summary, Type.BODY, col, bold = true),
            ui.params(ui.MATCH, ui.WRAP, bottom = Space.MD)
        )

        fun metricLine(name: String, value: Double?, unit: String) {
            val r = ui.row()
            r.setPadding(0, ui.dp(6), 0, ui.dp(6))
            r.addView(ui.tv(name, Type.BODY, Pal.BODY), ui.params(0, ui.WRAP, weight = 1f))
            val txt = if (value != null) "%.1f %s".format(value, unit) else "--"
            r.addView(ui.tv(txt, Type.BODY, Pal.DARK, bold = true, tabular = true), ui.params(ui.WRAP, ui.WRAP))
            box.addView(r, ui.params(ui.MATCH, ui.WRAP))
        }

        metricLine("PM2.5", air.pm25, "\u00B5g/m\u00B3")
        metricLine("PM10", air.pm10, "\u00B5g/m\u00B3")
        metricLine("Ozone (O\u2083)", air.ozone, "\u00B5g/m\u00B3")
        metricLine("NO\u2082", air.no2, "\u00B5g/m\u00B3")

        val closeBtn = ui.btn("\u0110\u00F3ng", Pal.INDIGO_L, Pal.INDIGO) { dlg.dismiss() }
        box.addView(closeBtn, ui.params(ui.MATCH, ui.WRAP, top = Space.MD))

        dlg.show()
        ui.styleDialogWindow(dlg)
    }
}
