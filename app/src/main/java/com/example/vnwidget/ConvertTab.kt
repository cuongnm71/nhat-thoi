package com.example.vnwidget

import android.app.DatePickerDialog
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.LocalDate
import java.time.Period
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields

class ConvertTab(private val ui: Ui) {
    private val scroll = ScrollView(ui.ctx).apply {
        isVerticalScrollBarEnabled = false
        clipToPadding = false
    }
    private val contentRoot = ui.col()
    private val initToday = LocalDate.now()
    private val eD = ui.input(initToday.dayOfMonth.toString())
    private val eM = ui.input(initToday.monthValue.toString())
    private val eY = ui.input(initToday.year.toString())
    private val out = ui.col()
    private val errTv = ui.tv("", Type.CAPTION, Pal.RED)
    private val leapCb = ui.checkbox("Th\u00E1ng nhu\u1EADn (n\u1EBFu c\u00F3)", false)

    private var lunarMode: Boolean = false
    private val segSolar: TextView
    private val segLunar: TextView
    private lateinit var ageYearEdit: EditText
    private var syncedAgeYear: String = ""

    init {
        val root = contentRoot
        val p = ui.dp(Space.LG)
        root.setPadding(p, p, p, p)

        val card = ui.card(root)
        card.addView(
            ui.tv("Tra c\u1EE9u nhanh", Type.TITLE, Pal.DARK, bold = true)
        )
        card.addView(
            ui.tv(
                "Thu\u1EADt to\u00E1n thi\u00EAn v\u0103n H\u1ED3 Ng\u1ECDc \u0110\u1EE9c (UTC+7).",
                Type.CAPTION,
                Pal.SUB
            ),
            ui.params(ui.MATCH, ui.WRAP, top = 2)
        )

        // Segmented control: Solar -> Lunar | Lunar -> Solar
        val segWrap = ui.row()
        segWrap.background = ui.rect(Pal.SURFACE_LOW, Radius.PILL)
        segWrap.setPadding(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(3))
        segSolar = segmentBtn("D\u01B0\u01A1ng \u2192 \u00C2m") { setLunarMode(false) }
        segLunar = segmentBtn("\u00C2m \u2192 D\u01B0\u01A1ng") { setLunarMode(true) }
        segWrap.addView(segSolar, ui.params(0, ui.dp(Space.TOUCH_MIN), weight = 1f, right = Space.XS))
        segWrap.addView(segLunar, ui.params(0, ui.dp(Space.TOUCH_MIN), weight = 1f))
        ui.put(card, segWrap, Space.MD)

        // Quick-select chips (Selection over Manual Input)
        val quickScroll = HorizontalScrollView(ui.ctx).apply {
            isHorizontalScrollBarEnabled = false
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength(ui.dp(24))
        }
        val quickRow = ui.row()
        quickRow.addView(
            quickChip("Ng\u00E0y mai") { applyQuickDate(LocalDate.now().plusDays(1)) }
        )
        quickRow.addView(
            quickChip("R\u1EB1m t\u1EDBi") { applyQuickDate(nextLunarDay(15)) },
            ui.params(ui.WRAP, ui.WRAP, left = Space.SM)
        )
        quickRow.addView(
            quickChip("M\u00F9ng 1 t\u1EDBi") { applyQuickDate(nextLunarDay(1)) },
            ui.params(ui.WRAP, ui.WRAP, left = Space.SM)
        )
        quickRow.addView(
            quickChip("Ch\u1ECDn l\u1ECBch\u2026") { openDatePicker() },
            ui.params(ui.WRAP, ui.WRAP, left = Space.SM)
        )
        quickScroll.addView(quickRow)
        ui.put(card, quickScroll, Space.MD)

        // Labeled 3-column date input
        ui.put(card, labeledThreeInputs(eD, eM, eY), Space.MD)

        // Leap month option (always in layout to prevent vertical shift when switching mode)
        ui.put(card, leapCb, Space.XS)

        // Inline error message
        errTv.visibility = View.GONE
        ui.put(card, errTv, Space.SM)

        ui.put(
            card,
            ui.btn("Tra c\u1EE9u chi ti\u1EBFt ng\u00E0y", Pal.INDIGO) { run() },
            Space.MD
        )
        ui.put(card, out, Space.LG)

        buildAge(root)
        scroll.addView(root)
        updateModeUi()
        run()
    }

    private fun segmentBtn(label: String, onClick: () -> Unit): TextView {
        val tv = ui.tv(label, Type.CAPTION, Pal.SUB, bold = true, center = true)
        tv.gravity = Gravity.CENTER
        tv.setOnClickListener { onClick() }
        return tv
    }

    private fun quickChip(label: String, onClick: () -> Unit): TextView {
        val tv = ui.tv(label, Type.CAPTION, Pal.ON_PRIMARY_CONTAINER, bold = true)
        tv.gravity = Gravity.CENTER
        tv.minHeight = ui.dp(Space.TOUCH_MIN)
        tv.setPadding(ui.dp(Space.MD), ui.dp(Space.SM), ui.dp(Space.MD), ui.dp(Space.SM))
        tv.background = ui.ripple(ui.rect(Pal.INDIGO_L, Radius.PILL), Radius.PILL)
        tv.setOnClickListener {
            ui.hapticTick(tv)
            onClick()
        }
        return tv
    }

    fun setTopHeaderPadding(px: Int) {
        val p = ui.dp(Space.LG)
        contentRoot.setPadding(p, px + ui.dp(Space.SM), p, p)
    }

    fun setOnScrollListener(listener: (Int) -> Unit) {
        scroll.setOnScrollChangeListener { _, _, scrollY, _, _ -> listener(scrollY) }
    }

    fun currentScrollY(): Int = scroll.scrollY

    fun jumpToday() {
        applyQuickDate(LocalDate.now())
    }

    private fun labeledField(label: String, edit: EditText): LinearLayout {
        val col = ui.col()
        col.addView(ui.tv(label, Type.CAPTION, Pal.SUB, center = true))
        col.addView(edit, ui.params(ui.MATCH, ui.WRAP, top = Space.XS))
        return col
    }

    private fun labeledThreeInputs(d: EditText, m: EditText, y: EditText): LinearLayout {
        val r = ui.row()
        r.addView(
            labeledField("Ng\u00E0y", d),
            ui.params(0, ui.WRAP, weight = 1f, right = Space.SM)
        )
        r.addView(
            labeledField("Th\u00E1ng", m),
            ui.params(0, ui.WRAP, weight = 1f, right = Space.SM)
        )
        r.addView(
            labeledField("N\u0103m", y),
            ui.params(0, ui.WRAP, weight = 1.25f)
        )
        return r
    }

    private fun setLunarMode(isLunar: Boolean) {
        if (lunarMode == isLunar) return
        lunarMode = isLunar
        updateModeUi()
        errTv.visibility = View.GONE
    }

    private fun updateModeUi() {
        if (!lunarMode) {
            segSolar.setTextColor(Color.WHITE)
            segSolar.background = ui.rect(Pal.INDIGO, Radius.PILL)
            segLunar.setTextColor(Pal.SUB)
            segLunar.background = ui.ripple(null, Radius.PILL)
            leapCb.isChecked = false
            leapCb.isEnabled = false
            leapCb.alpha = 0.42f
        } else {
            segLunar.setTextColor(Color.WHITE)
            segLunar.background = ui.rect(Pal.INDIGO, Radius.PILL)
            segSolar.setTextColor(Pal.SUB)
            segSolar.background = ui.ripple(null, Radius.PILL)
            leapCb.isEnabled = true
            leapCb.alpha = 1f
        }
    }

    private fun applyQuickDate(solarDate: LocalDate) {
        if (!lunarMode) {
            lookupSolar(solarDate)
            return
        }
        val l = Lunar.convert(solarDate.dayOfMonth, solarDate.monthValue, solarDate.year)
        errTv.visibility = View.GONE
        eD.setText(l.day.toString())
        eM.setText(l.month.toString())
        eY.setText(l.year.toString())
        leapCb.isChecked = l.leap
        run()
    }

    private fun openDatePicker() {
        val now = LocalDate.now()
        val d = eD.text.toString().toIntOrNull() ?: now.dayOfMonth
        val m = eM.text.toString().toIntOrNull() ?: now.monthValue
        val y = eY.text.toString().toIntOrNull() ?: now.year
        val safe = if (!lunarMode) (fromSolar(d, m, y) ?: now) else now
        DatePickerDialog(
            ui.ctx,
            { _, yr, mo, dy -> applyQuickDate(LocalDate.of(yr, mo + 1, dy)) },
            safe.year,
            safe.monthValue - 1,
            safe.dayOfMonth
        ).show()
    }

    private fun nextLunarDay(targetLunarDay: Int): LocalDate {
        var cur = LocalDate.now()
        for (i in 0..35) {
            val l = Lunar.convert(cur.dayOfMonth, cur.monthValue, cur.year)
            if (l.day == targetLunarDay) return cur
            cur = cur.plusDays(1)
        }
        return LocalDate.now()
    }

    private fun showError(msg: String) {
        errTv.text = msg
        errTv.visibility = View.VISIBLE
    }

    private fun buildAge(root: LinearLayout) {
        val c = ui.card(root)
        ui.put(c, ui.tv("T\u00EDnh Tu\u1ED5i & Sinh Nh\u1EADt", Type.TITLE, Pal.DARK, bold = true))
        ui.put(
            c,
            ui.tv("Nh\u1EADp ng\u00E0y sinh d\u01B0\u01A1ng l\u1ECBch \u0111\u1EC3 xem tu\u1ED5i, \u0111\u1EBFm ng\u01B0\u1EE3c sinh nh\u1EADt v\u00E0 b\u1EA3n m\u1EC7nh.", Type.CAPTION, Pal.SUB),
            2
        )

        val savedYear = ui.ctx.getSharedPreferences("vnwidget", 0).getInt("owner_year", 0)
        val initYear = if (savedYear in 1900..2100) savedYear.toString() else "2000"
        syncedAgeYear = initYear

        val dEdit = ui.input("1")
        val mEdit = ui.input("1")
        val yEdit = ui.input(initYear)
        ageYearEdit = yEdit
        ui.put(c, labeledThreeInputs(dEdit, mEdit, yEdit), Space.MD)

        val ageErr = ui.tv("", Type.CAPTION, Pal.RED).apply { visibility = View.GONE }
        ui.put(c, ageErr, Space.SM)

        val ageResultBox = ui.col().apply { visibility = View.GONE }

        val actionRow = ui.row()
        val calcBtn = ui.btn("T\u00EDnh tu\u1ED5i", Pal.INDIGO) {
            val now = LocalDate.now()
            val dob = try {
                LocalDate.of(
                    yEdit.text.toString().toInt(),
                    mEdit.text.toString().toInt(),
                    dEdit.text.toString().toInt()
                )
            } catch (_: Throwable) {
                null
            }
            if (dob == null || dob.isAfter(now)) {
                ageErr.text = "Ng\u00E0y sinh kh\u00F4ng h\u1EE3p l\u1EC7 ho\u1EB7c l\u1EDBn h\u01A1n hi\u1EC7n t\u1EA1i."
                ageErr.visibility = View.VISIBLE
                ageResultBox.visibility = View.GONE
                return@btn
            }
            ageErr.visibility = View.GONE
            renderAgeResult(ageResultBox, dob, now)
        }
        val pickDobBtn = ui.btn("Ch\u1ECDn l\u1ECBch", Pal.INDIGO_L, Pal.INDIGO) {
            val yr = yEdit.text.toString().toIntOrNull() ?: 2000
            val safeYr = yr.coerceIn(1920, LocalDate.now().year)
            val mo = (mEdit.text.toString().toIntOrNull() ?: 1).coerceIn(1, 12)
            val maxDay = YearMonth.of(safeYr, mo).lengthOfMonth()
            val dy = (dEdit.text.toString().toIntOrNull() ?: 1).coerceIn(1, maxDay)
            DatePickerDialog(
                ui.ctx,
                { _, y, m, d ->
                    dEdit.setText(d.toString())
                    mEdit.setText((m + 1).toString())
                    yEdit.setText(y.toString())
                    val dob = LocalDate.of(y, m + 1, d)
                    val now = LocalDate.now()
                    if (!dob.isAfter(now)) {
                        ageErr.visibility = View.GONE
                        renderAgeResult(ageResultBox, dob, now)
                    }
                },
                safeYr,
                mo - 1,
                dy
            ).show()
        }
        actionRow.addView(calcBtn, ui.params(0, ui.WRAP, weight = 1.3f, right = Space.SM))
        actionRow.addView(pickDobBtn, ui.params(0, ui.WRAP, weight = 1f))
        ui.put(c, actionRow, Space.MD)
        ui.put(c, ageResultBox, Space.MD)
    }

    private fun renderAgeResult(box: LinearLayout, dob: LocalDate, now: LocalDate) {
        box.removeAllViews()
        box.visibility = View.VISIBLE
        box.background = ui.rect(Pal.INDIGO_L, Radius.MD, Pal.INDIGO_15, 1)
        box.setPadding(ui.dp(Space.LG), ui.dp(Space.MD), ui.dp(Space.LG), ui.dp(Space.MD))

        val p = Period.between(dob, now)
        val nextB = dob.withYear(now.year).let {
            if (it.isBefore(now)) dob.withYear(now.year + 1) else it
        }
        val days = ChronoUnit.DAYS.between(now, nextB)
        val info = Lunar.analyze(dob.dayOfMonth, dob.monthValue, dob.year)

        box.addView(
            ui.tv(
                "${p.years} tu\u1ED5i ${p.months} th\u00E1ng ${p.days} ng\u00E0y",
                Type.TITLE,
                Pal.INDIGO_D,
                bold = true,
                tabular = true
            )
        )
        box.addView(
            ui.tv(
                "Sinh nh\u1EADt t\u1EDBi: ${nextB.dayOfMonth}/${nextB.monthValue}/${nextB.year} (c\u00F2n $days ng\u00E0y)",
                Type.BODY,
                Pal.DARK,
                tabular = true
            ),
            ui.params(ui.MATCH, ui.WRAP, top = Space.XS)
        )
        box.addView(
            ui.tv(
                "\u00C2m l\u1ECBch: ${info.lunar.day}/${info.lunar.month}/${info.lunar.year} \u2022 Tu\u1ED5i ${info.canChiYear} \u2022 ${info.napAm}",
                Type.CAPTION,
                Pal.BODY,
                tabular = true
            ),
            ui.params(ui.MATCH, ui.WRAP, top = Space.XS)
        )
    }

    fun view(): View = scroll

    fun refreshOwnerYear() {
        if (!::ageYearEdit.isInitialized) return
        val savedYear = ui.ctx.getSharedPreferences("vnwidget", 0).getInt("owner_year", 0)
        if (savedYear !in 1900..2100) return
        val cur = ageYearEdit.text.toString().trim()
        if (cur == syncedAgeYear || cur == "2000" || cur.isEmpty()) {
            val nextStr = savedYear.toString()
            syncedAgeYear = nextStr
            ageYearEdit.setText(nextStr)
        }
    }

    fun lookupSolar(date: LocalDate) {
        lunarMode = false
        updateModeUi()
        errTv.visibility = View.GONE
        eD.setText(date.dayOfMonth.toString())
        eM.setText(date.monthValue.toString())
        eY.setText(date.year.toString())
        run()
        scroll.smoothScrollTo(0, 0)
    }

    private fun run() {
        val d = eD.text.toString().toIntOrNull()
        val m = eM.text.toString().toIntOrNull()
        val y = eY.text.toString().toIntOrNull()
        if (d == null || m == null || y == null || y < 1900 || y > 2100) {
            showError("Vui l\u00F2ng nh\u1EADp ng\u00E0y h\u1EE3p l\u1EC7 (n\u0103m t\u1EEB 1900 \u0111\u1EBFn 2100).")
            return
        }
        val date = if (lunarMode) fromLunar(d, m, y, leapCb.isChecked) else fromSolar(d, m, y)
        if (date == null) {
            showError(
                if (lunarMode) {
                    val leapSuffix = if (leapCb.isChecked) " (nhu\u1EADn)" else ""
                    "Ng\u00E0y \u00E2m l\u1ECBch $d/$m/$y$leapSuffix kh\u00F4ng t\u1ED3n t\u1EA1i."
                } else {
                    "Ng\u00E0y d\u01B0\u01A1ng l\u1ECBch $d/$m/$y kh\u00F4ng h\u1EE3p l\u1EC7."
                }
            )
            return
        }
        errTv.visibility = View.GONE
        show(date)
    }

    private fun fromSolar(d: Int, m: Int, y: Int): LocalDate? = try {
        LocalDate.of(y, m, d)
    } catch (_: Exception) {
        null
    }

    private fun fromLunar(d: Int, m: Int, y: Int, leap: Boolean): LocalDate? {
        val solar = Lunar.lunarToSolar(d, m, y, leap) ?: return null
        return try {
            val ld = LocalDate.of(solar[2], solar[1], solar[0])
            val check = Lunar.convert(ld.dayOfMonth, ld.monthValue, ld.year)
            if (check.day == d && check.month == m && check.leap == leap) ld else null
        } catch (_: Exception) {
            null
        }
    }

    private fun show(date: LocalDate) {
        val info = Lunar.analyze(date.dayOfMonth, date.monthValue, date.year)
        val lunar = info.lunar
        val week = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
        val nguyetKy = lunar.day in Lunar.NGUYET_KY_DAYS
        val tamNuong = lunar.day in Lunar.TAM_NUONG_DAYS
        val kieng = when {
            nguyetKy -> "Ph\u1EA1m Nguy\u1EC7t K\u1EF5 (5, 14, 23): tr\u00E1nh xu\u1EA5t h\u00E0nh, khai tr\u01B0\u01A1ng, x\u00E2y nh\u00E0."
            tamNuong -> "Ph\u1EA1m Tam N\u01B0\u01A1ng (3, 7, 13, 18, 22, 27): tr\u00E1nh c\u01B0\u1EDBi h\u1ECFi, \u0111\u1ED9ng th\u1ED5, kh\u1EDFi s\u1EF1."
            else -> "Kh\u00F4ng ph\u1EA1m Nguy\u1EC7t K\u1EF5 hay Tam N\u01B0\u01A1ng."
        }
        val lucGood = info.lucDieu == "\u0110\u1EA1i An" ||
            info.lucDieu == "T\u1ED1c H\u1EF7" ||
            info.lucDieu == "Ti\u1EC3u C\u00E1t"
        val nenLam = if (info.isHd) {
            "C\u1EA7u ph\u00FAc, c\u01B0\u1EDBi h\u1ECFi, giao d\u1ECBch, k\u00FD k\u1EBFt nh\u1ECF, d\u1ECDn d\u1EB9p, g\u1EB7p qu\u00FD nh\u00E2n."
        } else {
            "L\u00E0m vi\u1EC7c th\u01B0\u1EDDng ng\u00E0y, h\u1ECDc t\u1EADp, d\u1ECDn d\u1EB9p; h\u1EA1n ch\u1EBF \u0111\u1EA1i s\u1EF1."
        }
        val kiengDaiSu = if (info.isHd) {
            "Tr\u00E1nh \u0111\u1ED9ng th\u1ED5 l\u1EDBn, l\u1EE3p m\u00E1i, s\u1EEDa b\u1EBFp v\u00E0o khung gi\u1EDD H\u1EAFc \u0111\u1EA1o."
        } else {
            "Tr\u00E1nh c\u01B0\u1EDBi h\u1ECFi, khai tr\u01B0\u01A1ng, \u0111\u1ED9ng th\u1ED5; n\u1EBFu c\u1EA7n h\u00E3y ch\u1ECDn gi\u1EDD Ho\u00E0ng \u0111\u1EA1o."
        }

        out.removeAllViews()

        // 1. Hero Summary Card (Solar <-> Lunar + Auspicious badge)
        val summary = ui.col()
        summary.background = ui.rect(Pal.INDIGO_L, Radius.MD, Pal.INDIGO_15, 1)
        summary.setPadding(ui.dp(Space.LG), ui.dp(Space.MD), ui.dp(Space.LG), ui.dp(Space.MD))

        val sumTop = ui.row()
        sumTop.gravity = Gravity.CENTER_VERTICAL
        sumTop.addView(
            ui.tv(
                "${HomeTab.DOW[date.dayOfWeek.value - 1]} \u2022 Tu\u1EA7n $week",
                Type.CAPTION,
                Pal.INDIGO_D,
                bold = true,
                tabular = true
            ),
            ui.params(0, ui.WRAP, weight = 1f)
        )
        val badge = ui.tv(
            if (info.isHd) "Ho\u00E0ng \u0111\u1EA1o" else "H\u1EAFc \u0111\u1EA1o",
            Type.CAPTION,
            if (info.isHd) Pal.GREEN else Pal.RED,
            bold = true
        )
        badge.setPadding(ui.dp(Space.MD), ui.dp(Space.XS), ui.dp(Space.MD), ui.dp(Space.XS))
        badge.background = ui.rect(
            if (info.isHd) Pal.GREEN_L else Pal.RED_L,
            Radius.SM,
            if (info.isHd) Pal.GREEN_B else Pal.RED_B,
            1
        )
        sumTop.addView(badge, ui.params(ui.WRAP, ui.WRAP))
        summary.addView(sumTop, ui.params(ui.MATCH, ui.WRAP))

        val leapTxt = if (lunar.leap) " (Nhu\u1EADn)" else ""
        val pairRow = ui.row()
        pairRow.gravity = Gravity.CENTER_VERTICAL
        val solarCol = ui.col()
        solarCol.addView(ui.tv("D\u01B0\u01A1ng l\u1ECBch", Type.CAPTION, Pal.SUB))
        solarCol.addView(
            ui.tv(
                "${date.dayOfMonth}/${date.monthValue}/${date.year}",
                Type.TITLE,
                Pal.DARK,
                bold = true,
                tabular = true
            ),
            ui.params(ui.MATCH, ui.WRAP, top = 2)
        )
        val arrowTv = ui.tv("\u21C4", Type.TITLE, Pal.INDIGO, bold = true, center = true)
        val lunarCol = ui.col()
        lunarCol.gravity = Gravity.END
        lunarCol.addView(ui.tv("\u00C2m l\u1ECBch", Type.CAPTION, Pal.SUB))
        lunarCol.addView(
            ui.tv(
                "${lunar.day}/${lunar.month}/${lunar.year}$leapTxt",
                Type.TITLE,
                Pal.INDIGO_D,
                bold = true,
                tabular = true
            ),
            ui.params(ui.WRAP, ui.WRAP, top = 2)
        )
        pairRow.addView(solarCol, ui.params(0, ui.WRAP, weight = 1f))
        pairRow.addView(arrowTv, ui.params(ui.dp(32), ui.WRAP))
        pairRow.addView(lunarCol, ui.params(0, ui.WRAP, weight = 1f))
        summary.addView(pairRow, ui.params(ui.MATCH, ui.WRAP, top = Space.SM))

        summary.addView(
            ui.tv(
                "N\u0103m ${info.canChiYear} \u2022 Th\u00E1ng ${info.canChiMonth} \u2022 Ng\u00E0y ${info.canChiDay}",
                Type.CAPTION,
                Pal.BODY
            ),
            ui.params(ui.MATCH, ui.WRAP, top = Space.SM)
        )
        out.addView(summary, ui.params(ui.MATCH, ui.WRAP))

        // 2. Side-by-side Do & Avoid cards (F-pattern scannability)
        val adviceRow = ui.row()
        adviceRow.addView(
            adviceCard("N\u00EAn l\u00E0m", nenLam, Pal.GREEN, Pal.GREEN_L, Pal.GREEN_B),
            ui.params(0, ui.MATCH, weight = 1f, right = Space.SM)
        )
        adviceRow.addView(
            adviceCard("Ki\u00EAng k\u1EF5", kiengDaiSu, Pal.RED, Pal.RED_L, Pal.RED_B),
            ui.params(0, ui.MATCH, weight = 1f)
        )
        out.addView(adviceRow, ui.params(ui.MATCH, ui.WRAP, top = Space.MD))

        // 3. Structured detail list (clean hierarchy: regular label, medium/bold value)
        val table = ui.col()
        table.background = ui.rect(Color.WHITE, Radius.MD, Pal.BORDER, 1)
        val rows = listOf(
            Triple("Ng\u0169 h\u00E0nh N\u1EA1p \u00C2m", info.napAm, Pal.DARK),
            Triple("Tu\u1ED5i xung kh\u1EAFc", info.xung, Pal.RED),
            Triple("Ng\u00E0y k\u1EF5", kieng, if (nguyetKy || tamNuong) Pal.RED else Pal.BODY),
            Triple("Ki\u1EBFn Tr\u1EEB & Nh\u1ECB Th\u1EADp B\u00E1t T\u00FA", "${info.truc} \u2022 Sao ${info.sao}", Pal.DARK),
            Triple(
                "L\u1EE5c Di\u1EC7u",
                "Cung ${info.lucDieu}",
                if (lucGood) Pal.GREEN else Pal.RED
            ),
            Triple("H\u01B0\u1EDBng xu\u1EA5t h\u00E0nh", "H\u1EF7 Th\u1EA7n: ${info.hy} \u2022 T\u00E0i Th\u1EA7n: ${info.tai}", Pal.DARK)
        )
        rows.forEachIndexed { idx, (label, value, color) ->
            table.addView(
                line(label, value, color, idx % 2 == 1),
                ui.params(ui.MATCH, ui.WRAP)
            )
            if (idx < rows.lastIndex) {
                val div = View(ui.ctx)
                div.setBackgroundColor(Pal.DIVIDER)
                table.addView(div, ui.params(ui.MATCH, ui.dp(1)))
            }
        }
        out.addView(table, ui.params(ui.MATCH, ui.WRAP, top = Space.MD))

        // 4. Auspicious & Inauspicious Hours chips
        out.addView(
            hoursSection("Gi\u1EDD Ho\u00E0ng \u0110\u1EA1o", info.gioHd, Pal.INDIGO, Pal.INDIGO_L, Pal.INDIGO_15),
            ui.params(ui.MATCH, ui.WRAP, top = Space.MD)
        )
        out.addView(
            hoursSection("Gi\u1EDD H\u1EAFc \u0110\u1EA1o", info.gioHac, Pal.SUB, Pal.FIELD, Pal.BORDER),
            ui.params(ui.MATCH, ui.WRAP, top = Space.SM)
        )

        out.addView(
            ui.tv(
                "G\u1EE3i \u00FD theo Ho\u00E0ng \u0111\u1EA1o \u2013 H\u1EAFc \u0111\u1EA1o d\u00E2n gian, mang t\u00EDnh tham kh\u1EA3o.",
                Type.CAPTION,
                Pal.MUTED
            ),
            ui.params(ui.MATCH, ui.WRAP, top = Space.MD)
        )
    }

    private fun adviceCard(
        title: String,
        body: String,
        accent: Int,
        bg: Int,
        border: Int
    ): LinearLayout {
        val c = ui.col()
        c.background = ui.rect(bg, Radius.MD, border, 1)
        c.setPadding(ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD))
        c.addView(ui.tv(title, Type.CAPTION, accent, bold = true))
        c.addView(
            ui.tv(body, Type.CAPTION, Pal.BODY),
            ui.params(ui.MATCH, ui.WRAP, top = Space.XS)
        )
        return c
    }

    private fun hoursSection(
        title: String,
        raw: String,
        fg: Int,
        bg: Int,
        border: Int
    ): LinearLayout {
        val wrap = ui.col()
        wrap.addView(ui.tv(title, Type.CAPTION, fg, bold = true))
        val slots = raw.split(", ").filter { it.isNotBlank() }
        val cols = 3
        val rows = (slots.size + cols - 1) / cols
        for (r in 0 until rows) {
            val row = ui.row()
            for (c in 0 until cols) {
                val idx = r * cols + c
                if (idx < slots.size) {
                    val chip = ui.tv(slots[idx], Type.CAPTION, fg, center = true, tabular = true)
                    chip.setPadding(ui.dp(Space.XS), ui.dp(Space.SM), ui.dp(Space.XS), ui.dp(Space.SM))
                    chip.background = ui.rect(bg, Radius.SM, border, 1)
                    row.addView(
                        chip,
                        ui.params(0, ui.WRAP, weight = 1f, right = if (c < cols - 1) Space.SM else 0)
                    )
                } else {
                    row.addView(View(ui.ctx), ui.params(0, ui.WRAP, weight = 1f))
                }
            }
            wrap.addView(row, ui.params(ui.MATCH, ui.WRAP, top = Space.SM))
        }
        return wrap
    }

    private fun line(label: String, value: CharSequence, color: Int, alt: Boolean): LinearLayout {
        val r = ui.row()
        if (alt) r.setBackgroundColor(Pal.FIELD)
        r.setPadding(ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD))
        val lblTv = ui.tv(label, Type.CAPTION, Pal.SUB)
        val valTv = ui.tv(value, Type.CAPTION, color, bold = true)
        valTv.setTypeface(valTv.typeface, Typeface.BOLD)
        r.addView(lblTv, ui.params(0, ui.WRAP, weight = 1f, right = Space.SM))
        r.addView(valTv, ui.params(0, ui.WRAP, weight = 1.8f))
        return r
    }
}
