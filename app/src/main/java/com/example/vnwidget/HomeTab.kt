package com.example.vnwidget

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.IsoFields
import java.util.Locale
import kotlin.math.abs

class HomeTab(
    private val ui: Ui,
    private val onDetail: (LocalDate) -> Unit,
    private val onOpenProfile: () -> Unit = {},
    private val onMonthChanged: () -> Unit = {}
) {
    companion object {
        val DOW: Array<String> = arrayOf(
            "Th\u1EE9 Hai",
            "Th\u1EE9 Ba",
            "Th\u1EE9 T\u01B0",
            "Th\u1EE9 N\u0103m",
            "Th\u1EE9 S\u00E1u",
            "Th\u1EE9 B\u1EA3y",
            "Ch\u1EE7 Nh\u1EADt"
        )
        private val SLOT_RX = Regex("\\((\\d+)-(\\d+)h\\)")
    }

    private class SwipeableCol(
        ctx: Context,
        private val thresholdPx: Float,
        private val onSwipeLeft: () -> Unit,
        private val onSwipeRight: () -> Unit
    ) : LinearLayout(ctx) {
        private var downX = 0f
        private var downY = 0f
        private var swiping = false

        init {
            orientation = VERTICAL
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x
                    downY = ev.y
                    swiping = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    if (abs(dx) > thresholdPx && abs(dx) > abs(dy) * 1.4f) {
                        swiping = true
                        parent?.requestDisallowInterceptTouchEvent(true)
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    swiping = false
                }
            }
            return super.onInterceptTouchEvent(ev)
        }

        override fun performClick(): Boolean {
            return super.performClick()
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_UP -> {
                    if (swiping) {
                        val dx = ev.x - downX
                        swiping = false
                        if (dx < -thresholdPx) {
                            onSwipeLeft()
                        } else if (dx > thresholdPx) {
                            onSwipeRight()
                        }
                        performClick()
                        return true
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    swiping = false
                }
            }
            return swiping || super.onTouchEvent(ev)
        }
    }

    private class DayCell(
        val box: LinearLayout,
        val solarTv: TextView,
        val lunarTv: TextView,
        val hdDot: View,
        val evDot: View,
        var date: LocalDate = LocalDate.now()
    )

    var ym: YearMonth = YearMonth.now()
        private set
    private var sel: LocalDate = LocalDate.now()
    private val scroll = ScrollView(ui.ctx).apply {
        isVerticalScrollBarEnabled = false
        clipToPadding = false
    }
    private val contentRoot = ui.col()
    private val calBox = SwipeableCol(
        ui.ctx,
        ui.dp(40).toFloat(),
        onSwipeLeft = { changeMonth(1) },
        onSwipeRight = { changeMonth(-1) }
    )
    private lateinit var monthTitleTv: TextView
    private lateinit var monthSubTv: TextView
    private lateinit var gridCol: LinearLayout
    private val dayCells = ArrayList<DayCell>(42)
    private val dayInfos = arrayOfNulls<Lunar.DayInfo>(42)
    private val dayHasEvent = BooleanArray(42)
    private var cachedToday: LocalDate = LocalDate.now()
    private var cachedUserEvents: List<Events.Ev> = emptyList()
    private var selCellIdx: Int = -1
    private val detailBox = ui.col()
    private val gioBox = ui.col()

    init {
        val p = ui.dp(Space.LG)
        contentRoot.setPadding(p, p, p, p)
        buildCalendarShell()
        contentRoot.addView(calBox, ui.params(ui.MATCH, ui.WRAP, bottom = Space.LG))
        contentRoot.addView(detailBox, ui.params(ui.MATCH, ui.WRAP, bottom = Space.LG))
        contentRoot.addView(gioBox, ui.params(ui.MATCH, ui.WRAP, bottom = Space.LG))
        scroll.addView(contentRoot)
        renderAll()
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

    fun goToday() {
        ym = YearMonth.now()
        sel = LocalDate.now()
        renderAll(animateCal = true, slideDir = 0)
        scroll.smoothScrollTo(0, 0)
    }

    fun refreshProfile() {
        renderDetail()
    }

    fun refreshEvents() {
        renderCal(animate = false)
        renderDetail()
    }

    private fun changeMonth(delta: Int) {
        ym = ym.plusMonths(delta.toLong())
        val today = LocalDate.now()
        sel = if (YearMonth.from(today) == ym) today else ym.atDay(1)
        ui.hapticTick(calBox)
        renderAll(animateCal = true, slideDir = if (delta > 0) 1 else -1)
    }

    private fun renderAll(animateCal: Boolean = false, slideDir: Int = 0) {
        val userEvents = Events.load(ui.ctx)
        cachedUserEvents = userEvents
        renderCal(animateCal, slideDir, userEvents)
        val cachedInfo = if (selCellIdx in 0 until 42) dayInfos[selCellIdx] else null
        renderDetail(userEvents, cachedInfo)
    }

    private fun navBtn(iconRes: Int, contentDesc: String, onClick: () -> Unit): View {
        val box = FrameLayout(ui.ctx)
        box.contentDescription = contentDesc
        box.background = ui.rippleOval(ui.oval(Pal.FIELD, Pal.BORDER, 1))
        val icon = ui.iconView(iconRes, 20, Pal.DARK)
        box.addView(icon, FrameLayout.LayoutParams(ui.dp(20), ui.dp(20), Gravity.CENTER))
        box.setOnClickListener { onClick() }
        return box
    }

    private fun eventsForDate(
        date: LocalDate,
        info: Lunar.DayInfo,
        userEvents: List<Events.Ev>
    ): List<String> {
        val list = ArrayList<String>()
        Events.SOLAR_HOLIDAYS[date.dayOfMonth to date.monthValue]?.let { list.add(it) }
        if (!info.lunar.leap) {
            Events.LUNAR_HOLIDAYS[info.lunar.day to info.lunar.month]?.let { list.add(it) }
        }
        for (ev in userEvents) {
            val match = if (ev.lunar) {
                !info.lunar.leap && info.lunar.day == ev.d && info.lunar.month == ev.m
            } else {
                date.dayOfMonth == ev.d && date.monthValue == ev.m
            }
            if (match) list.add(ev.name)
        }
        return list
    }

    private fun hasEventForDate(
        date: LocalDate,
        info: Lunar.DayInfo,
        userEvents: List<Events.Ev>
    ): Boolean {
        if (Events.SOLAR_HOLIDAYS.containsKey(date.dayOfMonth to date.monthValue)) return true
        if (!info.lunar.leap && Events.LUNAR_HOLIDAYS.containsKey(info.lunar.day to info.lunar.month)) return true
        for (ev in userEvents) {
            val match = if (ev.lunar) {
                !info.lunar.leap && info.lunar.day == ev.d && info.lunar.month == ev.m
            } else {
                date.dayOfMonth == ev.d && date.monthValue == ev.m
            }
            if (match) return true
        }
        return false
    }

    private fun openMonthYearPicker() {
        var pickYear = ym.year
        val todayYm = YearMonth.now()
        val box = ui.dialogContainer()
        val dlg = AlertDialog.Builder(ui.ctx).setView(box).create()

        val yearRow = ui.row()
        yearRow.gravity = Gravity.CENTER_VERTICAL
        val yearTv = ui.tv("N\u0103m $pickYear", Type.TITLE, Pal.DARK, bold = true, center = true, tabular = true)
        val gridWrap = ui.col()

        fun rebuildGrid() {
            yearTv.text = "N\u0103m $pickYear"
            gridWrap.removeAllViews()
            for (r in 0 until 4) {
                val row = ui.row()
                for (c in 0 until 3) {
                    val m = r * 3 + c + 1
                    val itemYm = YearMonth.of(pickYear, m)
                    val isCur = itemYm == ym
                    val isTodayM = itemYm == todayYm
                    val cellTv = ui.tv(
                        "Thg $m",
                        Type.BODY,
                        when {
                            isCur -> Color.WHITE
                            isTodayM -> Pal.INDIGO
                            else -> Pal.DARK
                        },
                        bold = isCur || isTodayM,
                        center = true,
                        tabular = true
                    )
                    cellTv.gravity = Gravity.CENTER
                    cellTv.minHeight = ui.dp(Space.TOUCH_MIN)
                    val bg = when {
                        isCur -> ui.rect(Pal.INDIGO, Radius.SM)
                        isTodayM -> ui.rect(Pal.INDIGO_L, Radius.SM, Pal.INDIGO_15, 1)
                        else -> ui.rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1)
                    }
                    cellTv.background = ui.ripple(bg, Radius.SM)
                    cellTv.setOnClickListener {
                        ui.hapticTick(cellTv)
                        ym = itemYm
                        val today = LocalDate.now()
                        sel = if (YearMonth.from(today) == ym) today else ym.atDay(1)
                        dlg.dismiss()
                        renderAll(animateCal = true, slideDir = 0)
                    }
                    row.addView(
                        cellTv,
                        ui.params(
                            0,
                            ui.dp(Space.TOUCH_MIN),
                            weight = 1f,
                            right = if (c < 2) Space.SM else 0
                        )
                    )
                }
                gridWrap.addView(row, ui.params(ui.MATCH, ui.WRAP, top = if (r > 0) Space.SM else 0))
            }
        }

        val prevY = navBtn(R.drawable.ic_chevron_left, "Previous year") {
            if (pickYear > 1900) {
                pickYear--
                rebuildGrid()
            }
        }
        val nextY = navBtn(R.drawable.ic_chevron_right, "Next year") {
            if (pickYear < 2100) {
                pickYear++
                rebuildGrid()
            }
        }
        yearRow.addView(prevY, ui.params(ui.dp(Space.TOUCH_MIN), ui.dp(Space.TOUCH_MIN)))
        yearRow.addView(yearTv, ui.params(0, ui.WRAP, weight = 1f))
        yearRow.addView(nextY, ui.params(ui.dp(Space.TOUCH_MIN), ui.dp(Space.TOUCH_MIN)))
        ui.put(box, yearRow, 0)
        ui.put(box, gridWrap, Space.MD)

        val footer = ui.row()
        footer.addView(
            ui.btn("H\u00F4m nay", Pal.INDIGO_L, Pal.INDIGO) {
                dlg.dismiss()
                goToday()
            },
            ui.params(0, ui.WRAP, weight = 1f, right = Space.SM)
        )
        footer.addView(
            ui.btn("\u0110\u00F3ng", Pal.FIELD, Pal.SUB) { dlg.dismiss() },
            ui.params(0, ui.WRAP, weight = 1f)
        )
        ui.put(box, footer, Space.MD)

        rebuildGrid()
        dlg.show()
        ui.styleDialogWindow(dlg, 0.9f, 380)
    }

    private fun buildCalendarShell() {
        calBox.removeAllViews()
        calBox.background = ui.rect(Pal.CARD, Radius.LG)
        val p = ui.dp(Space.LG)
        calBox.setPadding(p, p, p, ui.dp(Space.MD))
        ui.applyCardElevation(calBox, 1)

        val header = ui.row()
        header.gravity = Gravity.CENTER_VERTICAL
        header.addView(
            navBtn(R.drawable.ic_chevron_left, "Previous month") { changeMonth(-1) },
            ui.params(ui.dp(Space.TOUCH_MIN), ui.dp(Space.TOUCH_MIN))
        )

        val titleCol = ui.col()
        titleCol.gravity = Gravity.CENTER
        titleCol.minimumHeight = ui.dp(Space.TOUCH_MIN)
        titleCol.background = ui.ripple(null, Radius.SM)
        titleCol.setPadding(ui.dp(Space.SM), ui.dp(Space.XS), ui.dp(Space.SM), ui.dp(Space.XS))

        val monthRow = ui.row()
        monthRow.gravity = Gravity.CENTER
        monthTitleTv = ui.tv("", Type.TITLE, Pal.DARK, bold = true, center = true, tabular = true).apply {
            maxLines = 1
        }
        monthRow.addView(monthTitleTv)
        monthRow.addView(
            ui.iconView(R.drawable.ic_chevron_down, 16, Pal.SUB),
            ui.params(ui.dp(16), ui.dp(16), left = Space.XS)
        )
        titleCol.addView(monthRow, ui.params(ui.WRAP, ui.WRAP))

        monthSubTv = ui.tv("", Type.CAPTION, Pal.INDIGO, bold = true, center = true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        titleCol.addView(monthSubTv, ui.params(ui.MATCH, ui.WRAP, top = 2))
        titleCol.setOnClickListener {
            ui.hapticTick(titleCol)
            openMonthYearPicker()
        }
        header.addView(titleCol, ui.params(0, ui.WRAP, weight = 1f, left = Space.XS, right = Space.XS))
        header.addView(
            navBtn(R.drawable.ic_chevron_right, "Next month") { changeMonth(1) },
            ui.params(ui.dp(Space.TOUCH_MIN), ui.dp(Space.TOUCH_MIN))
        )
        calBox.addView(header, ui.params(ui.MATCH, ui.WRAP))

        val dowRow = ui.row()
        val dowLabels = arrayOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
        for (i in 0 until 7) {
            val t = ui.tv(dowLabels[i], Type.CAPTION, if (i == 6) Pal.RED else Pal.SUB, bold = true)
            t.gravity = Gravity.CENTER
            dowRow.addView(t, ui.params(0, ui.WRAP, weight = 1f))
        }
        calBox.addView(dowRow, ui.params(ui.MATCH, ui.WRAP, top = Space.LG, bottom = Space.SM))

        // Fixed 6x7 (42 cells) grid so calendar height never jumps between months
        val gridClip = FrameLayout(ui.ctx).apply {
            clipChildren = true
            clipToPadding = true
        }
        gridCol = ui.col()
        dayCells.clear()
        repeat(6) {
            val weekRow = ui.row()
            repeat(7) {
                val cell = createDayCell()
                dayCells.add(cell)
                weekRow.addView(
                    cell.box,
                    ui.params(0, ui.dp(52), weight = 1f, left = 2, right = 2)
                )
            }
            gridCol.addView(weekRow, ui.params(ui.MATCH, ui.WRAP, top = Space.XS))
        }
        gridClip.addView(gridCol, FrameLayout.LayoutParams(ui.MATCH, ui.WRAP))
        calBox.addView(gridClip, ui.params(ui.MATCH, ui.WRAP))

        val legendDivider = View(ui.ctx)
        legendDivider.setBackgroundColor(Pal.DIVIDER)
        calBox.addView(legendDivider, ui.params(ui.MATCH, ui.dp(1), top = Space.MD, bottom = Space.SM))

        val legendScroll = android.widget.HorizontalScrollView(ui.ctx).apply {
            isHorizontalScrollBarEnabled = false
        }
        val legend = ui.row()
        legend.gravity = Gravity.CENTER_VERTICAL
        legend.addView(legendItem(Pal.INDIGO, "H\u00F4m nay", ring = true))
        legend.addView(
            legendItem(Pal.EMERALD, "Ho\u00E0ng \u0111\u1EA1o", ring = false),
            ui.params(ui.WRAP, ui.WRAP, left = Space.MD)
        )
        legend.addView(
            legendItem(Pal.ORANGE, "L\u1EC5 / Gi\u1ED7", ring = false),
            ui.params(ui.WRAP, ui.WRAP, left = Space.MD)
        )
        legend.addView(
            legendItem(Pal.RED, "M1 / R\u1EB1m", ring = false),
            ui.params(ui.WRAP, ui.WRAP, left = Space.MD)
        )
        legendScroll.addView(legend)
        calBox.addView(legendScroll, ui.params(ui.MATCH, ui.WRAP))
    }

    private fun createDayCell(): DayCell {
        val box = ui.col()
        box.gravity = Gravity.CENTER
        box.setPadding(0, ui.dp(4), 0, ui.dp(4))

        val solarTv = ui.tv("", Type.BODY, Pal.DARK, center = true, tabular = true).apply {
            maxLines = 1
            includeFontPadding = false
        }
        box.addView(solarTv)

        val subRow = ui.row()
        subRow.gravity = Gravity.CENTER_VERTICAL
        val lunarTv = ui.tv("", Type.MICRO, Pal.MUTED, tabular = true).apply {
            maxLines = 1
            includeFontPadding = false
        }
        val hdDot = View(ui.ctx).apply { visibility = View.GONE }
        val evDot = View(ui.ctx).apply { visibility = View.GONE }
        subRow.addView(lunarTv)
        subRow.addView(hdDot, ui.params(ui.dp(4), ui.dp(4), left = 2))
        subRow.addView(evDot, ui.params(ui.dp(4), ui.dp(4), left = 2))
        box.addView(subRow, ui.params(ui.WRAP, ui.WRAP, top = 3))

        val cell = DayCell(box, solarTv, lunarTv, hdDot, evDot)
        box.setOnClickListener {
            val clicked = cell.date
            val clickedYm = YearMonth.from(clicked)
            if (clickedYm != ym) {
                val dir = if (clickedYm.isAfter(ym)) 1 else -1
                ui.hapticTick(box)
                ym = clickedYm
                sel = clicked
                renderAll(animateCal = true, slideDir = dir)
            } else if (sel != clicked) {
                ui.hapticTick(box)
                val prevIdx = selCellIdx
                sel = clicked
                val nextIdx = dayCells.indexOf(cell)
                selCellIdx = nextIdx
                if (prevIdx in 0 until 42) {
                    val prevCell = dayCells[prevIdx]
                    val prevInfo = dayInfos[prevIdx]
                    if (prevInfo != null) {
                        val prevInMonth = prevCell.date.monthValue == ym.monthValue && prevCell.date.year == ym.year
                        bindDayCell(prevCell, prevCell.date, prevInfo, prevInMonth, (prevIdx % 7) == 6, prevCell.date == cachedToday, dayHasEvent[prevIdx])
                    }
                }
                if (nextIdx in 0 until 42) {
                    val nextInfo = dayInfos[nextIdx]
                    if (nextInfo != null) {
                        bindDayCell(cell, clicked, nextInfo, true, (nextIdx % 7) == 6, clicked == cachedToday, dayHasEvent[nextIdx])
                    }
                }
                renderDetail(cachedUserEvents, if (nextIdx in 0 until 42) dayInfos[nextIdx] else null)
            }
        }
        return cell
    }

    private fun renderCal(
        animate: Boolean = false,
        slideDir: Int = 0,
        userEvents: List<Events.Ev> = Events.load(ui.ctx)
    ) {
        val midInfo = Lunar.analyze(15, ym.monthValue, ym.year)
        val today = LocalDate.now()
        cachedToday = today
        cachedUserEvents = userEvents

        monthTitleTv.text = "TH\u00C1NG ${ym.monthValue}, ${ym.year}"
        monthSubTv.text = "Th\u00E1ng ${midInfo.canChiMonth} \u2022 N\u0103m ${midInfo.canChiYear}"
        onMonthChanged()

        val firstOfMonth = ym.atDay(1)
        val offset = firstOfMonth.dayOfWeek.value - 1
        val gridStart = firstOfMonth.minusDays(offset.toLong())
        selCellIdx = -1

        for (i in 0 until 42) {
            val date = gridStart.plusDays(i.toLong())
            val inMonth = date.monthValue == ym.monthValue && date.year == ym.year
            val info = Lunar.analyze(date.dayOfMonth, date.monthValue, date.year)
            val hasEv = hasEventForDate(date, info, userEvents)
            dayInfos[i] = info
            dayHasEvent[i] = hasEv
            if (inMonth && date == sel) selCellIdx = i
            bindDayCell(dayCells[i], date, info, inMonth, (i % 7) == 6, date == today, hasEv)
        }

        gridCol.animate().cancel()
        if (animate) {
            gridCol.alpha = 0f
            gridCol.translationX = if (slideDir != 0) ui.dp(20 * slideDir).toFloat() else 0f
            gridCol.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(160L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        } else {
            gridCol.alpha = 1f
            gridCol.translationX = 0f
        }
    }

    private fun bindDayCell(
        cell: DayCell,
        date: LocalDate,
        info: Lunar.DayInfo,
        inMonth: Boolean,
        isSun: Boolean,
        isToday: Boolean,
        hasEvent: Boolean
    ) {
        cell.date = date
        val isSel = inMonth && date == sel
        val isSpecialLunar = info.lunar.day == 1 || info.lunar.day == 15

        cell.solarTv.text = date.dayOfMonth.toString()
        cell.lunarTv.text = if (info.lunar.day == 1) {
            "1/${info.lunar.month}"
        } else {
            info.lunar.day.toString()
        }

        if (!inMonth) {
            cell.box.alpha = 0.42f
            cell.box.background = ui.ripple(null, Radius.SM, Pal.INDIGO_15)
            cell.solarTv.setTextColor(if (isSun) Pal.RED else Pal.SUB)
            cell.solarTv.setTypeface(null, Typeface.NORMAL)
            cell.lunarTv.setTextColor(if (isSpecialLunar) Pal.RED else Pal.MUTED)
            cell.lunarTv.setTypeface(null, Typeface.NORMAL)
        } else {
            cell.box.alpha = 1f
            val bg = when {
                isSel -> ui.rect(Pal.INDIGO, Radius.SM)
                isToday -> ui.rect(Pal.INDIGO_L, Radius.SM, Pal.INDIGO, 2)
                else -> null
            }
            val rippleCol = if (isSel) Pal.RIPPLE_LIGHT else Pal.INDIGO_15
            cell.box.background = ui.ripple(bg, Radius.SM, rippleCol)

            val solarColor = when {
                isSel -> Color.WHITE
                isToday -> Pal.INDIGO
                isSun -> Pal.RED
                else -> Pal.DARK
            }
            cell.solarTv.setTextColor(solarColor)
            cell.solarTv.setTypeface(null, if (isSel || isToday || isSun) Typeface.BOLD else Typeface.NORMAL)

            val lunarColor = when {
                isSel -> Pal.INDIGO_L
                isSpecialLunar -> Pal.RED
                isToday -> Pal.INDIGO
                else -> Pal.MUTED
            }
            cell.lunarTv.setTextColor(lunarColor)
            cell.lunarTv.setTypeface(null, if (isSpecialLunar && !isSel) Typeface.BOLD else Typeface.NORMAL)
        }

        if (info.isHd) {
            cell.hdDot.visibility = View.VISIBLE
            val dotCol = if (isSel) Pal.EMERALD_L else Pal.EMERALD
            cell.hdDot.background = ui.oval(dotCol)
        } else {
            cell.hdDot.visibility = View.GONE
        }

        if (hasEvent) {
            cell.evDot.visibility = View.VISIBLE
            val evCol = if (isSel) Pal.YELLOW else Pal.ORANGE
            cell.evDot.background = ui.oval(evCol)
        } else {
            cell.evDot.visibility = View.GONE
        }
    }

    private fun legendItem(color: Int, text: String, ring: Boolean): LinearLayout {
        val r = ui.row()
        r.gravity = Gravity.CENTER_VERTICAL
        val dot = View(ui.ctx)
        dot.background = if (ring) {
            ui.oval(Pal.INDIGO_L, color, 2)
        } else {
            ui.oval(color)
        }
        r.addView(dot, ui.params(ui.dp(7), ui.dp(7), right = Space.XS))
        r.addView(ui.tv(text, Type.MICRO, Pal.SUB))
        return r
    }

    private fun renderDetail(
        userEvents: List<Events.Ev> = Events.load(ui.ctx),
        infoOverride: Lunar.DayInfo? = null
    ) {
        val info = infoOverride ?: Lunar.analyze(sel.dayOfMonth, sel.monthValue, sel.year)
        val week = sel.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
        val isSun = sel.dayOfWeek.value == 7
        val isToday = sel == LocalDate.now()
        val dayEvents = eventsForDate(sel, info, userEvents)

        detailBox.removeAllViews()
        detailBox.background = ui.rect(Pal.CARD, Radius.LG)
        val p = ui.dp(Space.LG)
        detailBox.setPadding(p, p, p, p)
        ui.applyCardElevation(detailBox, 1)

        val topRow = ui.row()
        topRow.gravity = Gravity.CENTER_VERTICAL

        val leftCol = ui.col()
        leftCol.gravity = Gravity.CENTER_HORIZONTAL
        leftCol.addView(
            ui.tv(
                DOW[sel.dayOfWeek.value - 1].uppercase(Locale.ROOT),
                Type.CAPTION,
                if (isSun) Pal.RED else Pal.SUB,
                bold = true,
                center = true
            )
        )
        leftCol.addView(
            ui.tv(
                sel.dayOfMonth.toString(),
                Type.DISPLAY,
                if (isSun) Pal.RED else Pal.INDIGO,
                bold = true,
                center = true,
                tabular = true
            )
        )
        leftCol.addView(
            ui.tv(
                "Thg ${sel.monthValue}/${sel.year} \u2022 Tu\u1EA7n $week",
                Type.CAPTION,
                Pal.SUB,
                center = true,
                tabular = true
            )
        )
        topRow.addView(leftCol, ui.params(0, ui.WRAP, weight = 1f))

        val divider = View(ui.ctx)
        divider.setBackgroundColor(Pal.DIVIDER)
        topRow.addView(divider, ui.params(ui.dp(1), ui.dp(104), left = Space.SM, right = Space.SM))

        val rightCol = ui.col()
        rightCol.gravity = Gravity.CENTER_HORIZONTAL
        val badge = ui.tv(
            if (info.isHd) "Ng\u00E0y Ho\u00E0ng \u0111\u1EA1o" else "Ng\u00E0y H\u1EAFc \u0111\u1EA1o",
            Type.CAPTION,
            if (info.isHd) Pal.GREEN else Pal.RED,
            bold = true
        )
        badge.setPadding(ui.dp(Space.MD), ui.dp(Space.XS), ui.dp(Space.MD), ui.dp(Space.XS))
        badge.background = ui.rect(
            if (info.isHd) Pal.GREEN_L else Pal.RED_L,
            Radius.PILL
        )
        rightCol.addView(badge, ui.params(ui.WRAP, ui.WRAP))

        val leapTxt = if (info.lunar.leap) " (Nhu\u1EADn)" else ""
        rightCol.addView(
            ui.tv(
                "${info.lunar.day} Th\u00E1ng ${info.lunar.month}$leapTxt",
                Type.TITLE,
                Pal.DARK,
                bold = true,
                center = true,
                tabular = true
            ).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            },
            ui.params(ui.MATCH, ui.WRAP, top = Space.SM)
        )
        rightCol.addView(
            ui.tv("N\u0103m ${info.canChiYear} \u00C2m l\u1ECBch", Type.CAPTION, Pal.BODY, center = true).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            },
            ui.params(ui.MATCH, ui.WRAP, top = 2)
        )
        rightCol.addView(
            ui.tv(
                "Ng\u00E0y ${info.canChiDay} \u2022 ${info.truc}",
                Type.CAPTION,
                Pal.SUB,
                center = true
            ).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            },
            ui.params(ui.MATCH, ui.WRAP, top = Space.XS)
        )
        topRow.addView(rightCol, ui.params(0, ui.WRAP, weight = 1.15f))

        detailBox.addView(topRow, ui.params(ui.MATCH, ui.WRAP))

        val hasEv = dayEvents.isNotEmpty()
        val evBanner = ui.row()
        evBanner.gravity = Gravity.CENTER_VERTICAL
        evBanner.minimumHeight = ui.dp(36)
        evBanner.background = if (hasEv) {
            ui.rect(Pal.AMBER_L, Radius.MD)
        } else {
            ui.rect(Pal.SURFACE_LOW, Radius.MD)
        }
        evBanner.setPadding(ui.dp(Space.MD), ui.dp(Space.SM), ui.dp(Space.MD), ui.dp(Space.SM))
        val evDot = View(ui.ctx)
        evDot.background = ui.oval(if (hasEv) Pal.ORANGE else Pal.MUTED)
        evBanner.addView(evDot, ui.params(ui.dp(8), ui.dp(8), right = Space.SM))
        evBanner.addView(
            ui.tv(
                if (hasEv) dayEvents.joinToString(" \u2022 ")
                else "Kh\u00F4ng c\u00F3 ng\u00E0y l\u1EC5 hay s\u1EF1 ki\u1EC7n",
                Type.CAPTION,
                if (hasEv) Pal.AMBER else Pal.MUTED,
                bold = hasEv
            ).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            },
            ui.params(0, ui.WRAP, weight = 1f)
        )
        detailBox.addView(evBanner, ui.params(ui.MATCH, ui.WRAP, top = Space.MD))

        detailBox.addView(
            buildPersonalBanner(info),
            ui.params(ui.MATCH, ui.WRAP, top = Space.MD)
        )
        detailBox.addView(
            ui.btn(
                "Xem chi ti\u1EBFt T\u1ED1t X\u1EA5u & Ki\u00EAng K\u1EF5 \u2192",
                Pal.INDIGO_L,
                Pal.INDIGO
            ) { onDetail(sel) },
            ui.params(ui.MATCH, ui.WRAP, top = Space.MD)
        )

        renderGioCard(info, isToday)
    }

    private fun buildPersonalBanner(info: Lunar.DayInfo): View {
        val prefs = ui.ctx.getSharedPreferences("vnwidget", 0)
        val ownerYear = prefs.getInt("owner_year", 0)
        val row = ui.row()
        row.gravity = Gravity.CENTER_VERTICAL
        row.minimumHeight = ui.dp(Space.TOUCH_MIN)
        row.setPadding(ui.dp(Space.MD), ui.dp(Space.SM), ui.dp(Space.MD), ui.dp(Space.SM))

        if (ownerYear !in 1900..2100) {
            row.background = ui.ripple(ui.rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1), Radius.SM)
            row.addView(
                ui.tv(
                    "Thi\u1EBFt l\u1EADp n\u0103m sinh \u0111\u1EC3 xem ng\u00E0y h\u1EE3p tu\u1ED5i c\u1EE7a b\u1EA1n",
                    Type.CAPTION,
                    Pal.SUB
                ).apply {
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                },
                ui.params(0, ui.WRAP, weight = 1f)
            )
            row.addView(
                ui.tv("C\u00E0i \u0111\u1EB7t \u2192", Type.CAPTION, Pal.INDIGO, bold = true),
                ui.params(ui.WRAP, ui.WRAP, left = Space.SM)
            )
            row.setOnClickListener { onOpenProfile() }
            return row
        }

        val ownerChi = (ownerYear + 8) % 12
        val diff = abs(info.chiD - ownerChi)
        val canChi = Lunar.yearCanChi(ownerYear)
        val msg: String
        val fg: Int
        val bg: Int
        val border: Int
        when {
            diff == 6 -> {
                msg = "L\u01B0u \u00FD: Ng\u00E0y xung tu\u1ED5i $canChi ($ownerYear) c\u1EE7a b\u1EA1n"
                fg = Pal.RED
                bg = Pal.RED_L
                border = Pal.RED_B
            }
            diff == 4 || diff == 8 -> {
                msg = "\u2713 Tam H\u1EE3p v\u1EDBi tu\u1ED5i $canChi ($ownerYear) c\u1EE7a b\u1EA1n"
                fg = Pal.GREEN
                bg = Pal.GREEN_L
                border = Pal.GREEN_B
            }
            diff == 0 -> {
                msg = "Tr\u00F9ng Chi v\u1EDBi tu\u1ED5i $canChi ($ownerYear) c\u1EE7a b\u1EA1n"
                fg = Pal.INDIGO_D
                bg = Pal.INDIGO_L
                border = Pal.INDIGO_15
            }
            else -> {
                msg = "B\u00ECnh h\u00F2a v\u1EDBi tu\u1ED5i $canChi ($ownerYear) c\u1EE7a b\u1EA1n"
                fg = Pal.BODY
                bg = Pal.FIELD
                border = Pal.BORDER
            }
        }
        row.background = ui.ripple(ui.rect(bg, Radius.SM, border, 1), Radius.SM)
        row.addView(
            ui.tv(msg, Type.CAPTION, fg, bold = diff == 6 || diff == 4 || diff == 8).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            },
            ui.params(0, ui.WRAP, weight = 1f)
        )
        row.addView(
            ui.tv("H\u1ED3 s\u01A1", Type.CAPTION, Pal.INDIGO, bold = true),
            ui.params(ui.WRAP, ui.WRAP, left = Space.SM)
        )
        row.setOnClickListener { onOpenProfile() }
        return row
    }

    private fun renderGioCard(info: Lunar.DayInfo, isToday: Boolean) {
        gioBox.removeAllViews()
        val p = ui.dp(Space.LG)
        gioBox.setPadding(p, p, p, p)
        if (isToday) {
            gioBox.background = ui.gradient(Pal.INDIGO, Pal.INDIGO_D, Radius.LG)
            ui.applyCardElevation(gioBox, 3)
        } else {
            gioBox.background = ui.rect(Pal.CARD, Radius.LG, Pal.BORDER, 1)
            ui.applyCardElevation(gioBox, 2)
        }

        val nowHour = LocalTime.now().hour
        val slots = info.gioHd.split(", ").filter { it.isNotBlank() }
        val activeSlots = if (isToday) slots.map { isCurrentSlot(it, nowHour) } else emptyList()

        val titleRow = ui.row()
        titleRow.gravity = Gravity.CENTER_VERTICAL
        titleRow.minimumHeight = ui.dp(26)
        titleRow.addView(
            ui.tv(
                "GI\u1EDC HO\u00C0NG \u0110\u1EA0O",
                Type.CAPTION,
                if (isToday) Pal.INDIGO_200 else Pal.INDIGO,
                bold = true
            ),
            ui.params(0, ui.WRAP, weight = 1f)
        )
        if (activeSlots.any { it }) {
            val livePill = ui.tv(
                "\u0110ang gi\u1EDD t\u1ED1t",
                Type.CAPTION,
                Pal.DARK,
                bold = true
            )
            livePill.setPadding(ui.dp(Space.SM), ui.dp(2), ui.dp(Space.SM), ui.dp(2))
            livePill.background = ui.rect(Pal.YELLOW, Radius.SM)
            titleRow.addView(livePill, ui.params(ui.WRAP, ui.WRAP))
        }
        gioBox.addView(titleRow, ui.params(ui.MATCH, ui.WRAP))

        val cols = 3
        val rows = (slots.size + cols - 1) / cols
        for (r in 0 until rows) {
            val chipRow = ui.row()
            for (c in 0 until cols) {
                val idx = r * cols + c
                if (idx < slots.size) {
                    val slot = slots[idx]
                    val active = activeSlots.getOrElse(idx) { false }
                    val chipFg = when {
                        active -> Pal.DARK
                        isToday -> Color.WHITE
                        else -> Pal.INDIGO_D
                    }
                    val chip = ui.tv(
                        slot,
                        Type.CAPTION,
                        chipFg,
                        bold = active,
                        center = true,
                        tabular = true
                    )
                    chip.setPadding(ui.dp(Space.XS), ui.dp(Space.SM), ui.dp(Space.XS), ui.dp(Space.SM))
                    chip.background = when {
                        active -> ui.rect(Pal.YELLOW, Radius.SM)
                        isToday -> ui.rect(Pal.WHITE_14, Radius.SM, Pal.WHITE_20, 1)
                        else -> ui.rect(Pal.INDIGO_L, Radius.SM, Pal.INDIGO_15, 1)
                    }
                    chipRow.addView(
                        chip,
                        ui.params(
                            0,
                            ui.WRAP,
                            weight = 1f,
                            right = if (c < cols - 1) Space.SM else 0
                        )
                    )
                } else {
                    chipRow.addView(View(ui.ctx), ui.params(0, ui.WRAP, weight = 1f))
                }
            }
            gioBox.addView(chipRow, ui.params(ui.MATCH, ui.WRAP, top = Space.SM))
        }

        val dirDivider = View(ui.ctx)
        dirDivider.setBackgroundColor(if (isToday) Pal.WHITE_2E else Pal.DIVIDER)
        gioBox.addView(dirDivider, ui.params(ui.MATCH, ui.dp(1), top = Space.LG, bottom = Space.MD))

        val dirRow = ui.row()
        dirRow.addView(
            directionBox("H\u1EF7 Th\u1EA7n", info.hy, isToday),
            ui.params(0, ui.WRAP, weight = 1f, right = Space.SM)
        )
        dirRow.addView(
            directionBox("T\u00E0i Th\u1EA7n", info.tai, isToday),
            ui.params(0, ui.WRAP, weight = 1f)
        )
        gioBox.addView(dirRow, ui.params(ui.MATCH, ui.WRAP))
    }

    private fun directionBox(label: String, value: String, darkBg: Boolean): LinearLayout {
        val box = ui.col()
        box.background = if (darkBg) {
            ui.rect(Pal.WHITE_1A, Radius.SM)
        } else {
            ui.rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1)
        }
        box.setPadding(ui.dp(Space.MD), ui.dp(Space.SM), ui.dp(Space.MD), ui.dp(Space.SM))
        box.addView(
            ui.tv(
                label,
                Type.CAPTION,
                if (darkBg) Pal.INDIGO_200 else Pal.SUB
            )
        )
        box.addView(
            ui.tv(
                value,
                Type.BODY,
                if (darkBg) Pal.AMBER_B else Pal.DARK,
                bold = true
            ),
            ui.params(ui.MATCH, ui.WRAP, top = 2)
        )
        return box
    }

    private fun isCurrentSlot(slot: String, hour: Int): Boolean {
        val m = SLOT_RX.find(slot) ?: return false
        val start = m.groupValues[1].toIntOrNull() ?: return false
        val end = m.groupValues[2].toIntOrNull() ?: return false
        return if (start < end) {
            hour in start until end
        } else {
            hour >= start || hour < end
        }
    }
}
