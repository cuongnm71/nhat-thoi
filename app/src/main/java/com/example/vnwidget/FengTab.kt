package com.example.vnwidget

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

class FengTab(
    private val ui: Ui,
    private val monthProvider: () -> YearMonth,
    private val askPerms: (Array<String>, () -> Unit) -> Unit,
    private val onApplyElement: (String) -> Unit,
    private val onOwnerChanged: () -> Unit = {},
    private val onInspectDate: (LocalDate) -> Unit = {},
    private val onEventsChanged: () -> Unit = {}
) {
    private class Purpose(
        val name: String,
        val good: List<String>,
        val bad: List<String>
    )

    private val ctx: Context = ui.ctx
    private val prefs: SharedPreferences = ctx.getSharedPreferences("vnwidget", 0)
    private val rootWrap: LinearLayout = ui.col()
    private val subBarWrap: LinearLayout = ui.col()
    private val contentBody: LinearLayout = ui.col()
    private val scroll: ScrollView = ScrollView(ctx).apply {
        isVerticalScrollBarEnabled = false
        clipToPadding = false
    }

    private val purposes: List<Purpose> = listOf(
        Purpose(
            "C\u01B0\u1EDBi h\u1ECFi",
            listOf("M\u00E3n", "B\u00ECnh", "\u0110\u1ECBnh", "Th\u00E0nh", "Khai"),
            listOf("Ph\u00E1", "Nguy", "B\u1EBF", "Ki\u1EBFn", "Thu")
        ),
        Purpose(
            "Khai tr\u01B0\u01A1ng / m\u1EDF h\u00E0ng",
            listOf("Ki\u1EBFn", "M\u00E3n", "B\u00ECnh", "Th\u00E0nh", "Khai"),
            listOf("Ph\u00E1", "Nguy", "B\u1EBF")
        ),
        Purpose(
            "\u0110\u1ED9ng th\u1ED5 / x\u00E2y nh\u00E0",
            listOf("M\u00E3n", "\u0110\u1ECBnh", "Th\u00E0nh", "Khai"),
            listOf("Ph\u00E1", "Nguy", "B\u1EBF", "Thu")
        ),
        Purpose(
            "Nh\u1EADp tr\u1EA1ch (v\u1EC1 nh\u00E0 m\u1EDBi)",
            listOf("M\u00E3n", "\u0110\u1ECBnh", "Th\u00E0nh", "Khai"),
            listOf("Ph\u00E1", "Nguy", "B\u1EBF")
        ),
        Purpose(
            "K\u00FD h\u1EE3p \u0111\u1ED3ng / giao d\u1ECBch",
            listOf("\u0110\u1ECBnh", "Ch\u1EA5p", "Th\u00E0nh", "Thu", "Khai", "M\u00E3n"),
            listOf("Ph\u00E1", "Nguy", "B\u1EBF")
        ),
        Purpose(
            "Sinh con (ch\u1ECDn ng\u00E0y m\u1ED5, \u0111\u1EB7t t\u00EAn)",
            listOf("M\u00E3n", "B\u00ECnh", "\u0110\u1ECBnh", "Th\u00E0nh", "Khai"),
            listOf("Ph\u00E1", "Nguy", "B\u1EBF")
        ),
        Purpose(
            "Xu\u1EA5t h\u00E0nh / \u0111i xa",
            listOf("Ki\u1EBFn", "\u0110\u1ECBnh", "Th\u00E0nh", "Khai", "M\u00E3n"),
            listOf("Ph\u00E1", "Nguy", "B\u1EBF")
        )
    )

    private val termAdvice: List<String> = listOf(
        "Ng\u00E0y \u0111\u00EAm b\u1EB1ng nhau, kh\u00ED h\u1EADu \u00F4n h\u00F2a; th\u00EDch h\u1EE3p gieo tr\u1ED3ng, c\u00E2n b\u1EB1ng ngh\u1EC9 ng\u01A1i v\u00E0 l\u00E0m vi\u1EC7c.",
        "Tr\u1EDDi trong, ti\u1EBFt t\u1EA3o m\u1ED9 th\u0103m vi\u1EBFng t\u1ED5 ti\u00EAn; gi\u1EEF \u1EA5m khi th\u1EDDi ti\u1EBFt th\u1EA5t th\u01B0\u1EDDng.",
        "M\u01B0a nhi\u1EC1u nu\u00F4i ng\u0169 c\u1ED1c; \u0111\u1EC1 ph\u00F2ng \u1EA9m th\u1EA5p, gi\u1EEF nh\u00E0 kh\u00F4 tho\u00E1ng.",
        "B\u1EAFt \u0111\u1EA7u m\u00F9a h\u00E8; \u0103n u\u1ED1ng thanh nh\u1EB9, ng\u1EE7 \u0111\u1EE7 gi\u1EA5c, tr\u00E1nh n\u1EAFng g\u1EAFt.",
        "L\u00FAa ch\u1EAFc h\u1EA1t, n\u00F3ng \u1EA9m t\u0103ng; u\u1ED1ng \u0111\u1EE7 n\u01B0\u1EDBc, h\u1EA1n ch\u1EBF \u0111\u1ED3 cay n\u00F3ng.",
        "M\u00F9a g\u1EB7t, gieo c\u1EA5y b\u1EADn r\u1ED9n; ch\u00FA \u00FD s\u1EE9c kh\u1ECFe khi l\u00E0m vi\u1EC7c ngo\u00E0i tr\u1EDDi.",
        "Ng\u00E0y d\u00E0i nh\u1EA5t n\u0103m, n\u1EAFng n\u00F3ng \u0111\u1EC9nh \u0111i\u1EC3m; tr\u00E1nh n\u1EAFng gi\u1EEFa tr\u01B0a, b\u00F9 n\u01B0\u1EDBc.",
        "N\u00F3ng oi b\u1EAFt \u0111\u1EA7u; \u0103n nhi\u1EC1u rau c\u1EE7, gi\u1EEF c\u01A1 th\u1EC3 m\u00E1t.",
        "Th\u1EDDi \u0111i\u1EC3m n\u00F3ng nh\u1EA5t n\u0103m; h\u1EA1n ch\u1EBF v\u1EADn \u0111\u1ED9ng n\u1EB7ng l\u00FAc n\u1EAFng g\u1EAFt, \u0111\u1EC1 ph\u00F2ng say n\u1EAFng.",
        "B\u1EAFt \u0111\u1EA7u m\u00F9a thu, th\u1EDDi ti\u1EBFt d\u1ECBu d\u1EA7n nh\u01B0ng c\u00F2n n\u00F3ng; gi\u1EEF s\u1EE9c kh\u1ECFe l\u00FAc giao m\u00F9a.",
        "N\u1EAFng n\u00F3ng gi\u1EA3m d\u1EA7n; ng\u1EE7 s\u1EDBm, \u0103n u\u1ED1ng \u0111i\u1EC1u \u0111\u1ED9.",
        "S\u01B0\u01A1ng tr\u1EAFng xu\u1EA5t hi\u1EC7n, s\u00E1ng t\u1ED1i se l\u1EA1nh; mang \u00E1o m\u1ECFng khi ra ngo\u00E0i.",
        "Ng\u00E0y \u0111\u00EAm b\u1EB1ng nhau; th\u1EDDi \u0111i\u1EC3m t\u1ED1t \u0111\u1EC3 c\u00E2n b\u1EB1ng s\u1EE9c kh\u1ECFe v\u00E0 thu ho\u1EA1ch.",
        "S\u01B0\u01A1ng l\u1EA1nh, hanh kh\u00F4; gi\u1EEF \u1EA5m, u\u1ED1ng \u0111\u1EE7 n\u01B0\u1EDBc, d\u01B0\u1EE1ng \u1EA9m da.",
        "S\u01B0\u01A1ng mu\u1ED1i, tr\u1EDDi l\u1EA1nh d\u1EA7n; ph\u00F2ng c\u1EA3m c\u00FAm, gi\u1EEF \u1EA5m ch\u00E2n tay.",
        "B\u1EAFt \u0111\u1EA7u m\u00F9a \u0111\u00F4ng; \u0103n u\u1ED1ng b\u1ED3i b\u1ED5, gi\u1EEF \u1EA5m c\u1ED5 v\u00E0 ng\u1EF1c.",
        "R\u00E9t h\u01A1n, \u00EDt m\u01B0a; m\u1EB7c \u0111\u1EE7 \u1EA5m, ng\u1EE7 s\u1EDBm.",
        "R\u00E9t \u0111\u1EADm; tr\u00E1nh ra ngo\u00E0i \u0111\u1ED9t ng\u1ED9t t\u1EEB n\u01A1i \u1EA5m, b\u1EA3o v\u1EC7 ng\u01B0\u1EDDi gi\u00E0 v\u00E0 tr\u1EBB nh\u1ECF.",
        "\u0110\u00EAm d\u00E0i nh\u1EA5t n\u0103m; sum h\u1ECDp gia \u0111\u00ECnh, \u0103n \u1EA5m, ngh\u1EC9 ng\u01A1i \u0111\u1EA7y \u0111\u1EE7.",
        "B\u1EAFt \u0111\u1EA7u r\u00E9t \u0111\u1EADm; gi\u1EEF \u1EA5m k\u1EF9, chu\u1EA9n b\u1ECB \u0111\u00F3n T\u1EBFt.",
        "R\u00E9t nh\u1EA5t n\u0103m; ph\u00F2ng b\u1EC7nh h\u00F4 h\u1EA5p, d\u1ECDn d\u1EB9p nh\u00E0 c\u1EEDa cu\u1ED1i n\u0103m.",
        "B\u1EAFt \u0111\u1EA7u m\u00F9a xu\u00E2n, kh\u00ED \u1EA5m d\u1EA7n; th\u00EDch h\u1EE3p kh\u1EDFi s\u1EF1 vi\u1EC7c m\u1EDBi, v\u1EABn n\u00EAn gi\u1EEF \u1EA5m.",
        "M\u01B0a xu\u00E2n b\u1EAFt \u0111\u1EA7u; ch\u00FA \u00FD \u1EA9m th\u1EA5p, ch\u0103m s\u00F3c c\u00E2y c\u1ED1i, v\u01B0\u1EDDn t\u01B0\u1EE3c.",
        "S\u00E2u b\u1ECD th\u1EE9c gi\u1EA5c, m\u01B0a d\u00F4ng; \u0111\u1EC1 ph\u00F2ng d\u1ECBch b\u1EC7nh giao m\u00F9a, v\u1EC7 sinh nh\u00E0 c\u1EEDa."
    )

    private val prayers: List<String> = listOf(
        "Nam m\u00F4 A Di \u0110\u00E0 Ph\u1EADt! (3 l\u1EA7n)\nCon l\u1EA1y ch\u00EDn ph\u01B0\u01A1ng Tr\u1EDDi, m\u01B0\u1EDDi ph\u01B0\u01A1ng Ch\u01B0 Ph\u1EADt.\nCon k\u00EDnh l\u1EA1y Ho\u00E0ng thi\u00EAn, H\u1EADu th\u1ED5 ch\u01B0 v\u1ECB T\u00F4n th\u1EA7n.\nH\u00F4m nay l\u00E0 ng\u00E0y R\u1EB1m / M\u00F9ng M\u1ED9t, t\u00EDn ch\u1EE7 con th\u00E0nh t\u00E2m s\u1EEDa bi\u1EC7n h\u01B0\u01A1ng hoa l\u1EC5 v\u1EADt d\u00E2ng l\u00EAn tr\u01B0\u1EDBc \u00E1n, c\u1EA7u xin ph\u00F9 h\u1ED9 \u0111\u1ED9 tr\u00EC cho to\u00E0n gia b\u00ECnh an, v\u1EA1n s\u1EF1 hanh th\u00F4ng.",
        "Nam m\u00F4 A Di \u0110\u00E0 Ph\u1EADt! (3 l\u1EA7n)\nCon k\u00EDnh l\u1EA1y Ho\u00E0ng Thi\u00EAn H\u1EADu Th\u1ED5 ch\u01B0 v\u1ECB T\u00F4n th\u1EA7n.\nCon k\u00EDnh l\u1EA1y Th\u1EA7n T\u00E0i v\u1ECB ti\u1EC1n.\nT\u00EDn ch\u1EE7 con th\u00E0nh t\u00E2m s\u1EEDa bi\u1EC7n h\u01B0\u01A1ng hoa l\u1EC5 v\u1EADt k\u00EDnh m\u1EDDi ng\u00E0i Th\u1EA7n T\u00E0i gi\u00E1ng l\u00E2m tr\u01B0\u1EDBc \u00E1n, ph\u00F9 tr\u00EC gia \u0111\u1EA1o h\u01B0ng long, l\u1ED9c t\u00E0i v\u01B0\u1EE3ng ti\u1EBFn.",
        "Nam m\u00F4 A Di \u0110\u00E0 Ph\u1EADt! (3 l\u1EA7n)\nCon k\u00EDnh l\u1EA1y Quan \u0110\u01B0\u01A1ng ni\u00EAn h\u00E0nh khi\u1EC3n, ng\u00E0i B\u1EA3n c\u1EA3nh Th\u00E0nh ho\u00E0ng, c\u00E1c ng\u00E0i Th\u1ED5 \u0111\u1ECBa, T\u00E1o qu\u00E2n, Long m\u1EA1ch T\u00F4n th\u1EA7n.\nNay ch\u1ECDn \u0111\u01B0\u1EE3c ng\u00E0y l\u00E0nh th\u00E1ng t\u1ED1t, t\u00EDn ch\u1EE7 con th\u00E0nh t\u00E2m k\u00EDnh c\u00E1o ch\u01B0 v\u1ECB linh th\u1EA7n cho ph\u00E9p \u0111\u01B0\u1EE3c \u0111\u1ED9ng th\u1ED5 kh\u1EDFi c\u00F4ng thu\u1EADn l\u1EE3i, b\u00ECnh an."
    )

    private var ym: YearMonth = monthProvider()
    private lateinit var monthLabel: TextView
    private val dayList: LinearLayout = ui.col()
    private val ownerResultBox: LinearLayout = ui.col().apply { visibility = View.GONE }
    private val evList: LinearLayout = ui.col()
    private val termOut: TextView = ui.tv("", Type.BODY, Pal.BODY)
    private val termAll: LinearLayout = ui.col()

    private lateinit var pickAgeEdit: EditText
    private lateinit var ownerBirthEdit: EditText
    private var ownerIsMale: Boolean = true
    private lateinit var ownerBadgeTv: TextView
    private lateinit var compatEdit1: EditText

    private val subChipViews = ArrayList<TextView>()
    private val subPanels = ArrayList<LinearLayout>()
    private var activeSub: Int = -1
    private var termsLoaded: Boolean = false
    private lateinit var termsToggleBtn: android.widget.Button
    private var prayerSp: Float = 15f
    private var refreshPickList: (() -> Unit)? = null

    init {
        subBarWrap.setBackgroundColor(Color.TRANSPARENT)
        val chipScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength(ui.dp(24))
        }
        val chipRow = ui.row()
        chipRow.setPadding(ui.dp(Space.LG), ui.dp(2), ui.dp(Space.LG), ui.dp(Space.SM))

        val categories = listOf(
            "Ch\u1ECDn ng\u00E0y",
            "Gia ch\u1EE7",
            "Ti\u1EBFt kh\u00ED",
            "Ng\u00E0y gi\u1ED7",
            "V\u0103n kh\u1EA5n"
        )
        for (i in categories.indices) {
            val chip = ui.tv(categories[i], Type.CAPTION, Pal.SUB, bold = true)
            chip.gravity = Gravity.CENTER
            chip.minHeight = ui.dp(38)
            chip.setPadding(ui.dp(Space.LG), ui.dp(Space.SM), ui.dp(Space.LG), ui.dp(Space.SM))
            chip.setOnClickListener {
                if (activeSub != i) ui.hapticTick(chip)
                selectSub(i)
            }
            subChipViews.add(chip)
            chipRow.addView(
                chip,
                ui.params(ui.WRAP, ui.dp(38), right = if (i < categories.lastIndex) Space.SM else 0)
            )
        }
        chipScroll.addView(chipRow)
        subBarWrap.addView(chipScroll, ui.params(ui.MATCH, ui.WRAP))

        val body = contentBody
        val p = ui.dp(Space.LG)
        body.setPadding(p, p, p, p)

        val panelPick = ui.col().also { buildPick(it) }
        val panelOwner = ui.col().also {
            buildOwner(it)
            buildCompat(it)
        }
        val panelTerms = ui.col().also { buildTerms(it) }
        val panelEvents = ui.col().also {
            buildEvents(it)
            buildReminder(it)
        }
        val panelPrayer = ui.col().also { buildPrayer(it) }

        subPanels.addAll(listOf(panelPick, panelOwner, panelTerms, panelEvents, panelPrayer))
        for (panel in subPanels) {
            body.addView(panel, ui.params(ui.MATCH, ui.WRAP))
        }
        scroll.addView(body)
        rootWrap.addView(scroll, ui.params(ui.MATCH, 0, weight = 1f))

        selectSub(0, animate = false)
    }

    fun openOwnerProfile() {
        selectSub(1, animate = true)
    }

    private fun savedOwnerYear(): Int = prefs.getInt("owner_year", 0)

    private fun savedOwnerMale(): Boolean = prefs.getBoolean("owner_male", true)

    private fun saveOwnerProfile(year: Int, male: Boolean) {
        prefs.edit()
            .putInt("owner_year", year)
            .putBoolean("owner_male", male)
            .apply()
        pickAgeEdit.setText(year.toString())
        compatEdit1.setText(year.toString())
        refreshOwnerBadge()
        onOwnerChanged()
    }

    private fun refreshOwnerBadge() {
        val y = savedOwnerYear()
        if (y in 1900..2100) {
            val gender = if (savedOwnerMale()) "Nam" else "N\u1EEF"
            ownerBadgeTv.text = "\u2713 H\u1ED3 s\u01A1 \u0111\u00E3 l\u01B0u: $y (${Lunar.yearCanChi(y)}) \u2022 $gender \u2014 t\u1EF1 \u0111\u1ED9ng c\u00E1 nh\u00E2n h\u00F3a Trang ch\u1EE7"
            ownerBadgeTv.setTextColor(Pal.GREEN)
            ownerBadgeTv.background = ui.rect(Pal.GREEN_L, Radius.SM, Pal.GREEN_B, 1)
        } else {
            ownerBadgeTv.text = "L\u01B0u n\u0103m sinh 1 l\u1EA7n \u0111\u1EC3 t\u1EF1 \u0111i\u1EC1n v\u00E0 xem ng\u00E0y h\u1EE3p/xung tu\u1ED5i ngay tr\u00EAn Trang ch\u1EE7."
            ownerBadgeTv.setTextColor(Pal.INDIGO_D)
            ownerBadgeTv.background = ui.rect(Pal.INDIGO_L, Radius.SM, Pal.INDIGO_15, 1)
        }
    }

    private fun selectSub(idx: Int, animate: Boolean = true) {
        if (idx == activeSub) return
        activeSub = idx
        for (i in subPanels.indices) {
            val panel = subPanels[i]
            panel.animate().cancel()
            if (i == idx) {
                panel.visibility = View.VISIBLE
                if (animate) {
                    panel.alpha = 0f
                    panel.animate().alpha(1f).setDuration(140L).start()
                } else {
                    panel.alpha = 1f
                }
            } else {
                panel.visibility = View.GONE
            }

            val chip = subChipViews[i]
            val sel = i == idx
            if (sel) {
                chip.setTextColor(Pal.ON_PRIMARY_CONTAINER)
                chip.background = ui.rect(Pal.INDIGO_L, Radius.PILL)
            } else {
                chip.setTextColor(Pal.SUB)
                chip.background = ui.ripple(ui.rect(Pal.SURFACE_LOW, Radius.PILL), Radius.PILL)
            }
        }
        scroll.scrollTo(0, 0)
        if (idx == 2) {
            loadTermsIfNeeded()
        }
    }

    fun view(): View = rootWrap

    fun subChipBar(): View = subBarWrap

    fun setTopHeaderPadding(px: Int) {
        val p = ui.dp(Space.LG)
        contentBody.setPadding(p, px + ui.dp(Space.SM), p, p)
    }

    fun setOnScrollListener(listener: (Int) -> Unit) {
        scroll.setOnScrollChangeListener { _, _, scrollY, _, _ -> listener(scrollY) }
    }

    fun currentScrollY(): Int = scroll.scrollY

    fun headerSubtitle(): String {
        val y = savedOwnerYear()
        return if (y in 1900..2100) {
            "Gia ch\u1EE7 $y \u00B7 ${Lunar.yearCanChi(y)}"
        } else {
            ""
        }
    }

    fun onShow() {
        val nextYm = monthProvider()
        if (nextYm != ym) {
            ym = nextYm
            monthLabel.text = "Th\u00E1ng ${ym.monthValue}/${ym.year}"
            refreshPickList?.invoke()
        }
        renderEvents()
    }

    private fun labeledInput(label: String, view: View): LinearLayout {
        val col = ui.col()
        col.addView(ui.tv(label, Type.CAPTION, Pal.SUB))
        col.addView(view, ui.params(ui.MATCH, ui.WRAP, top = Space.XS))
        return col
    }

    private fun arrowBtn(iconRes: Int, onClick: () -> Unit): View {
        val box = FrameLayout(ctx)
        box.background = ui.rippleOval(ui.oval(Pal.FIELD, Pal.BORDER, 1))
        val icon = ui.iconView(iconRes, 20, Pal.DARK)
        box.addView(icon, FrameLayout.LayoutParams(ui.dp(20), ui.dp(20), Gravity.CENTER))
        box.setOnClickListener { onClick() }
        return box
    }

    private fun buildPick(root: LinearLayout) {
        val c = ui.card(root)
        c.addView(ui.tv("Ch\u1ECDn ng\u00E0y theo m\u1EE5c \u0111\u00EDch", Type.TITLE, Pal.DARK, true))
        c.addView(
            ui.tv(
                "L\u1ECDc ng\u00E0y Ho\u00E0ng \u0111\u1EA1o, h\u1EE3p Tr\u1EF1c, tr\u00E1nh Nguy\u1EC7t k\u1EF5 \u2013 Tam n\u01B0\u01A1ng v\u00E0 ng\u00E0y xung tu\u1ED5i.",
                Type.CAPTION,
                Pal.SUB
            ),
            ui.params(ui.MATCH, ui.WRAP, top = 2)
        )

        val sp = ui.dropdown(
            purposes.map { it.name },
            "M\u1EE5c \u0111\u00EDch c\u00F4ng vi\u1EC7c"
        )
        ui.put(c, labeledInput("M\u1EE5c \u0111\u00EDch c\u00F4ng vi\u1EC7c", sp), Space.MD)

        val nav = ui.row()
        nav.gravity = Gravity.CENTER_VERTICAL
        monthLabel = ui.tv("Th\u00E1ng ${ym.monthValue}/${ym.year}", Type.BODY, Pal.DARK, true, true, tabular = true)

        val initYear = savedOwnerYear().let { if (it in 1900..2100) it.toString() else "1996" }
        pickAgeEdit = ui.input(initYear)

        fun runFilter() {
            val p = purposes[sp.selectedItemPosition]
            val rawBy = pickAgeEdit.text.toString().toIntOrNull() ?: 0
            val by = if (rawBy in 1900..2100) rawBy else 0
            val clash = if (by > 0) ((by + 8) % 12 + 6) % 12 else -1
            val taboo = listOf(5, 14, 23, 3, 7, 13, 18, 22, 27)
            dayList.removeAllViews()
            var count = 0
            val ageNote = if (by > 0) " \u2022 tu\u1ED5i ${Lunar.yearCanChi(by)}" else ""
            dayList.addView(
                ui.tv("${p.name} \u2022 Th\u00E1ng ${ym.monthValue}/${ym.year}$ageNote", Type.CAPTION, Pal.SUB, true),
                ui.params(ui.MATCH, ui.WRAP, top = Space.SM)
            )
            for (d in 1..ym.lengthOfMonth()) {
                val info = Lunar.analyze(d, ym.monthValue, ym.year)
                val truc = info.truc.removePrefix("Tr\u1EF1c ")
                if (info.isHd &&
                    p.good.contains(truc) &&
                    !p.bad.contains(truc) &&
                    !taboo.contains(info.lunar.day) &&
                    info.chiD != clash
                ) {
                    val item = ui.row()
                    item.gravity = Gravity.CENTER_VERTICAL
                    item.minimumHeight = ui.dp(56)
                    item.background = ui.ripple(ui.rect(Pal.GREEN_L, Radius.MD, Pal.GREEN_B, 1), Radius.MD)
                    item.setPadding(ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD))

                    val datePill = ui.tv(
                        "$d/${ym.monthValue}",
                        Type.BODY,
                        Color.WHITE,
                        bold = true,
                        center = true,
                        tabular = true
                    )
                    datePill.background = ui.rect(Pal.GREEN, Radius.SM)
                    datePill.setPadding(ui.dp(Space.SM), ui.dp(Space.XS), ui.dp(Space.SM), ui.dp(Space.XS))
                    item.addView(datePill, ui.params(ui.dp(56), ui.WRAP, right = Space.MD))

                    val meta = ui.col()
                    meta.addView(
                        ui.tv(
                            "\u00C2m ${info.lunar.day}/${info.lunar.month} \u2022 Ng\u00E0y ${info.canChiDay}",
                            Type.BODY,
                            Pal.DARK,
                            bold = true,
                            tabular = true
                        )
                    )
                    meta.addView(
                        ui.tv("Tr\u1EF1c $truc \u2022 Ho\u00E0ng \u0111\u1EA1o", Type.CAPTION, Pal.GREEN)
                    )
                    item.addView(meta, ui.params(0, ui.WRAP, weight = 1f, right = Space.SM))
                    item.addView(ui.iconView(R.drawable.ic_chevron_right, 18, Pal.GREEN))

                    val targetDate = LocalDate.of(ym.year, ym.monthValue, d)
                    item.setOnClickListener {
                        ui.hapticTick(item)
                        onInspectDate(targetDate)
                    }
                    dayList.addView(item, ui.params(ui.MATCH, ui.WRAP, top = Space.SM))
                    count++
                }
            }
            if (count == 0) {
                val empty = ui.tv(
                    "Kh\u00F4ng c\u00F3 ng\u00E0y ph\u00F9 h\u1EE3p trong th\u00E1ng n\u00E0y. H\u00E3y ch\u1ECDn th\u00E1ng kh\u00E1c.",
                    Type.BODY,
                    Pal.SUB,
                    center = true
                )
                empty.background = ui.rect(Pal.FIELD, Radius.MD, Pal.BORDER, 1)
                empty.setPadding(ui.dp(Space.LG), ui.dp(Space.LG), ui.dp(Space.LG), ui.dp(Space.LG))
                dayList.addView(empty, ui.params(ui.MATCH, ui.WRAP, top = Space.SM))
            }
        }
        refreshPickList = { runFilter() }

        sp.onItemSelected = { runFilter() }

        val prev = arrowBtn(R.drawable.ic_chevron_left) {
            ui.hapticTick(monthLabel)
            ym = ym.minusMonths(1)
            monthLabel.text = "Th\u00E1ng ${ym.monthValue}/${ym.year}"
            runFilter()
        }
        val next = arrowBtn(R.drawable.ic_chevron_right) {
            ui.hapticTick(monthLabel)
            ym = ym.plusMonths(1)
            monthLabel.text = "Th\u00E1ng ${ym.monthValue}/${ym.year}"
            runFilter()
        }
        nav.addView(prev, ui.params(ui.dp(Space.TOUCH_MIN), ui.dp(Space.TOUCH_MIN)))
        nav.addView(monthLabel, ui.params(0, ui.WRAP, 1f))
        nav.addView(next, ui.params(ui.dp(Space.TOUCH_MIN), ui.dp(Space.TOUCH_MIN)))
        ui.put(c, nav, Space.MD)

        val ageRow = ui.row()
        ageRow.gravity = Gravity.CENTER_VERTICAL
        ageRow.addView(
            ui.tv("N\u0103m sinh (0 = b\u1ECF l\u1ECDc tu\u1ED5i)", Type.CAPTION, Pal.SUB, true),
            ui.params(0, ui.WRAP, 1f, right = Space.SM)
        )
        ageRow.addView(pickAgeEdit, ui.params(ui.dp(108), ui.WRAP))
        ui.put(c, ageRow, Space.MD)

        ui.put(c, ui.btn("L\u1ECDc ng\u00E0y \u0111\u1EB9p trong th\u00E1ng", Pal.INDIGO) { runFilter() }, Space.MD)

        ui.put(c, dayList, Space.XS)
        runFilter()
        ui.put(
            c,
            ui.tv(
                "K\u1EBFt qu\u1EA3 mang t\u00EDnh tham kh\u1EA3o d\u00E2n gian. Vi\u1EC7c sinh con c\u1EA7n theo ch\u1EC9 \u0111\u1ECBnh c\u1EE7a b\u00E1c s\u0129.",
                Type.CAPTION,
                Pal.MUTED
            ),
            Space.MD
        )
    }

    private fun buildOwner(root: LinearLayout) {
        val c = ui.card(root)

        val headRow = ui.row()
        headRow.gravity = Gravity.CENTER_VERTICAL
        headRow.addView(
            ui.tv("H\u1ED3 S\u01A1 & Phong Th\u1EE7y Gia Ch\u1EE7", Type.TITLE, Pal.DARK, true),
            ui.params(0, ui.WRAP, weight = 1f, right = Space.SM)
        )
        val saveProfileBtn = ui.tv("L\u01B0u h\u1ED3 s\u01A1", Type.CAPTION, Pal.INDIGO, bold = true)
        saveProfileBtn.gravity = Gravity.CENTER
        saveProfileBtn.minHeight = ui.dp(Space.TOUCH_MIN)
        saveProfileBtn.setPadding(ui.dp(Space.MD), 0, ui.dp(Space.MD), 0)
        saveProfileBtn.background = ui.ripple(ui.rect(Pal.INDIGO_L, Radius.SM, Pal.INDIGO_15, 1), Radius.SM)
        headRow.addView(saveProfileBtn, ui.params(ui.WRAP, ui.dp(Space.TOUCH_MIN)))
        ui.put(c, headRow, 0)

        ownerBadgeTv = ui.tv("", Type.CAPTION, Pal.INDIGO_D)
        ownerBadgeTv.setPadding(ui.dp(Space.MD), ui.dp(Space.SM), ui.dp(Space.MD), ui.dp(Space.SM))
        ui.put(c, ownerBadgeTv, Space.SM)
        refreshOwnerBadge()

        val initYear = savedOwnerYear().let { if (it in 1900..2100) it.toString() else "1990" }
        ownerBirthEdit = ui.input(initYear)
        val yEdit = ui.input(LocalDate.now().year.toString())
        ownerIsMale = savedOwnerMale()

        val genderWrap = ui.row()
        genderWrap.background = ui.rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1)
        genderWrap.setPadding(ui.dp(2), ui.dp(2), ui.dp(2), ui.dp(2))
        val maleBtn = ui.tv("Nam", Type.CAPTION, Pal.SUB, bold = true, center = true).apply {
            gravity = Gravity.CENTER
        }
        val femaleBtn = ui.tv("N\u1EEF", Type.CAPTION, Pal.SUB, bold = true, center = true).apply {
            gravity = Gravity.CENTER
        }
        fun refreshGenderUi() {
            if (ownerIsMale) {
                maleBtn.setTextColor(Color.WHITE)
                maleBtn.background = ui.rect(Pal.INDIGO, Radius.INNER)
                femaleBtn.setTextColor(Pal.SUB)
                femaleBtn.background = ui.ripple(null, Radius.INNER)
            } else {
                femaleBtn.setTextColor(Color.WHITE)
                femaleBtn.background = ui.rect(Pal.INDIGO, Radius.INNER)
                maleBtn.setTextColor(Pal.SUB)
                maleBtn.background = ui.ripple(null, Radius.INNER)
            }
        }
        genderWrap.addView(maleBtn, ui.params(0, ui.dp(Space.TOUCH_MIN), weight = 1f, right = 2))
        genderWrap.addView(femaleBtn, ui.params(0, ui.dp(Space.TOUCH_MIN), weight = 1f))

        val row = ui.row()
        row.addView(labeledInput("N\u0103m sinh (\u00C2L)", ownerBirthEdit), ui.params(0, ui.WRAP, 1f, right = Space.SM))
        row.addView(labeledInput("Gi\u1EDBi t\u00EDnh", genderWrap), ui.params(0, ui.WRAP, 1.15f, right = Space.SM))
        row.addView(labeledInput("N\u0103m l\u00E0m nh\u00E0", yEdit), ui.params(0, ui.WRAP, 1f))
        ui.put(c, row, Space.MD)

        val errTv = ui.tv("", Type.CAPTION, Pal.RED).apply { visibility = View.GONE }
        ui.put(c, errTv, Space.SM)

        fun inputs(): Triple<Int, Boolean, Int>? {
            val by = ownerBirthEdit.text.toString().toIntOrNull()
            val gy = yEdit.text.toString().toIntOrNull()
            if (by != null && by in 1900..2100 && gy != null && gy in by..2100) {
                errTv.visibility = View.GONE
                return Triple(by, ownerIsMale, gy)
            }
            errTv.text = "Vui l\u00F2ng nh\u1EADp n\u0103m sinh (1900\u20132100) v\u00E0 n\u0103m l\u00E0m nh\u00E0 h\u1EE3p l\u1EC7."
            errTv.visibility = View.VISIBLE
            return null
        }

        // Compact 3-way segmented control replacing 3 stacked buttons
        var ownerSubIdx = 0
        val segWrap = ui.row()
        segWrap.background = ui.rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1)
        segWrap.setPadding(ui.dp(2), ui.dp(2), ui.dp(2), ui.dp(2))
        val segLabels = listOf("B\u00E1t Tr\u1EA1ch", "L\u00E0m nh\u00E0", "M\u1EC7nh & M\u00E0u")
        val segButtons = ArrayList<TextView>()

        fun refreshOwnerSegUi() {
            for (i in segButtons.indices) {
                val b = segButtons[i]
                val active = i == ownerSubIdx
                b.setTextColor(if (active) Color.WHITE else Pal.SUB)
                b.background = if (active) ui.rect(Pal.INDIGO, Radius.INNER) else ui.ripple(null, Radius.INNER)
            }
        }

        fun renderActiveOwner(saveProfile: Boolean) {
            val inp = inputs() ?: return
            if (saveProfile) {
                saveOwnerProfile(inp.first, inp.second)
            }
            when (ownerSubIdx) {
                0 -> renderBatTrach(inp.first, inp.second)
                1 -> renderBuildYear(inp.first, inp.third)
                else -> {
                    val info = Lunar.analyze(1, 7, inp.first)
                    val hanh = Feng.hanhOf(info.napAm)
                    renderElement(inp.first, info, hanh)
                }
            }
        }

        for (i in segLabels.indices) {
            val seg = ui.tv(segLabels[i], Type.CAPTION, Pal.SUB, bold = true, center = true).apply {
                gravity = Gravity.CENTER
            }
            seg.setOnClickListener {
                ui.hapticTick(seg)
                ownerSubIdx = i
                refreshOwnerSegUi()
                renderActiveOwner(saveProfile = false)
            }
            segButtons.add(seg)
            segWrap.addView(
                seg,
                ui.params(0, ui.dp(Space.TOUCH_MIN), weight = 1f, right = if (i < segLabels.lastIndex) 2 else 0)
            )
        }
        refreshOwnerSegUi()
        ui.put(c, segWrap, Space.MD)

        maleBtn.setOnClickListener {
            ownerIsMale = true
            refreshGenderUi()
            renderActiveOwner(saveProfile = false)
        }
        femaleBtn.setOnClickListener {
            ownerIsMale = false
            refreshGenderUi()
            renderActiveOwner(saveProfile = false)
        }
        refreshGenderUi()

        saveProfileBtn.setOnClickListener {
            val by = ownerBirthEdit.text.toString().toIntOrNull()
            if (by == null || by !in 1900..2100) {
                errTv.text = "N\u0103m sinh ph\u1EA3i n\u1EB1m trong kho\u1EA3ng 1900\u20132100."
                errTv.visibility = View.VISIBLE
                return@setOnClickListener
            }
            errTv.visibility = View.GONE
            ui.hapticTick(saveProfileBtn)
            saveOwnerProfile(by, ownerIsMale)
            renderActiveOwner(saveProfile = false)
            ui.toast("\u0110\u00E3 l\u01B0u h\u1ED3 s\u01A1 gia ch\u1EE7 & c\u1EADp nh\u1EADt Trang ch\u1EE7")
        }

        ui.put(c, ui.btn("Xem & C\u1EADp nh\u1EADt ph\u00E2n t\u00EDch", Pal.INDIGO) {
            renderActiveOwner(saveProfile = true)
        }, Space.SM)

        ui.put(c, ownerResultBox, Space.MD)
        ui.put(c, ui.tv("Theo c\u00E1ch t\u00EDnh d\u00E2n gian, mang t\u00EDnh tham kh\u1EA3o.", Type.CAPTION, Pal.MUTED), Space.SM)
        renderActiveOwner(saveProfile = false)
    }

    private fun animateResultBox() {
        ownerResultBox.visibility = View.VISIBLE
        ownerResultBox.animate().cancel()
        ownerResultBox.alpha = 0f
        ownerResultBox.animate().alpha(1f).setDuration(220L).start()
    }

    private fun renderBatTrach(birthYear: Int, male: Boolean) {
        val cung = Feng.cungPhi(birthYear, male)
        val h = Feng.huong(cung)
        val cungName = Feng.CUNG[cung]
        val groupName = Feng.nhom(cung)
        val hanh = Feng.cungHanh(cung)

        ownerResultBox.removeAllViews()
        ownerResultBox.background = ui.rect(Pal.FIELD, Radius.MD, Pal.BORDER, 1)
        ownerResultBox.setPadding(ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD))

        ownerResultBox.addView(
            ui.tv(
                "Cung $cungName ($groupName) \u2022 H\u00E0nh $hanh",
                Type.BODY,
                Pal.DARK,
                bold = true,
                center = true
            )
        )

        val compass = CompassView(ctx)
        compass.setData(cungName, groupName, h)
        val compassWrap = ui.col()
        compassWrap.gravity = Gravity.CENTER_HORIZONTAL
        compassWrap.addView(compass, ui.params(ui.WRAP, ui.WRAP, top = Space.SM))
        ownerResultBox.addView(compassWrap, ui.params(ui.MATCH, ui.WRAP))

        // 2-column Good vs Bad directions summary
        val cols = ui.row()
        val goodBox = ui.col().apply {
            background = ui.rect(Pal.GREEN_L, Radius.SM, Pal.GREEN_B, 1)
            setPadding(ui.dp(Space.MD), ui.dp(Space.SM), ui.dp(Space.MD), ui.dp(Space.SM))
            addView(ui.tv("4 H\u01B0\u1EDBng T\u1ED1t", Type.CAPTION, Pal.GREEN, bold = true))
            addView(ui.tv("Sinh Kh\u00ED: ${h[0]}", Type.CAPTION, Pal.DARK, bold = true), ui.params(ui.MATCH, ui.WRAP, top = Space.XS))
            addView(ui.tv("Thi\u00EAn Y: ${h[1]}", Type.CAPTION, Pal.BODY), ui.params(ui.MATCH, ui.WRAP, top = 2))
            addView(ui.tv("Di\u00EAn Ni\u00EAn: ${h[2]}", Type.CAPTION, Pal.BODY), ui.params(ui.MATCH, ui.WRAP, top = 2))
            addView(ui.tv("Ph\u1EE5c V\u1ECB: ${h[3]}", Type.CAPTION, Pal.BODY), ui.params(ui.MATCH, ui.WRAP, top = 2))
        }
        val badBox = ui.col().apply {
            background = ui.rect(Pal.RED_L, Radius.SM, Pal.RED_B, 1)
            setPadding(ui.dp(Space.MD), ui.dp(Space.SM), ui.dp(Space.MD), ui.dp(Space.SM))
            addView(ui.tv("4 H\u01B0\u1EDBng X\u1EA5u", Type.CAPTION, Pal.RED, bold = true))
            addView(ui.tv("Tuy\u1EC7t M\u1EC7nh: ${h[4]}", Type.CAPTION, Pal.BODY), ui.params(ui.MATCH, ui.WRAP, top = Space.XS))
            addView(ui.tv("Ng\u0169 Qu\u1EF7: ${h[5]}", Type.CAPTION, Pal.BODY), ui.params(ui.MATCH, ui.WRAP, top = 2))
            addView(ui.tv("L\u1EE5c S\u00E1t: ${h[6]}", Type.CAPTION, Pal.BODY), ui.params(ui.MATCH, ui.WRAP, top = 2))
            addView(ui.tv("H\u1ECDa H\u1EA1i: ${h[7]}", Type.CAPTION, Pal.BODY), ui.params(ui.MATCH, ui.WRAP, top = 2))
        }
        cols.addView(goodBox, ui.params(0, ui.MATCH, weight = 1f, right = Space.SM))
        cols.addView(badBox, ui.params(0, ui.MATCH, weight = 1f))
        ownerResultBox.addView(cols, ui.params(ui.MATCH, ui.WRAP, top = Space.MD))

        ownerResultBox.addView(
            ui.tv(
                "G\u1EE3i \u00FD: \u0111\u1EB7t c\u1EEDa ch\u00EDnh, gi\u01B0\u1EDDng, b\u00E0n l\u00E0m vi\u1EC7c h\u01B0\u1EDBng ${h[0]} ho\u1EB7c ${h[1]}; b\u1EBFp t\u1ECDa h\u01B0\u1EDBng x\u1EA5u quay v\u1EC1 h\u01B0\u1EDBng t\u1ED1t.",
                Type.CAPTION,
                Pal.SUB
            ),
            ui.params(ui.MATCH, ui.WRAP, top = Space.SM)
        )
        animateResultBox()
    }

    private fun renderBuildYear(birthYear: Int, checkYear: Int) {
        val tuoi = Feng.tuoiMu(birthYear, checkYear)
        val kl = Feng.kimLau(tuoi)
        val ho = Feng.hoangOc(tuoi)
        val tt = Feng.tamTai(birthYear, checkYear)
        var bad = 0
        if (kl != null) bad++
        if (!ho.second) bad++
        if (tt > 0) bad++

        ownerResultBox.removeAllViews()
        ownerResultBox.background = ui.rect(Pal.FIELD, Radius.MD, Pal.BORDER, 1)
        ownerResultBox.setPadding(ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD))

        ownerResultBox.addView(
            ui.tv(
                "Gia ch\u1EE7 $birthYear (${Lunar.yearCanChi(birthYear)}) \u2022 N\u0103m $checkYear",
                Type.BODY,
                Pal.DARK,
                bold = true,
                center = true,
                tabular = true
            )
        )
        ownerResultBox.addView(
            ui.tv("Tu\u1ED5i m\u1EE5: $tuoi tu\u1ED5i", Type.CAPTION, Pal.INDIGO, bold = true, center = true, tabular = true),
            ui.params(ui.MATCH, ui.WRAP, top = 2)
        )

        // 3 side-by-side status cards for Kim Lau / Hoang Oc / Tam Tai
        val triad = ui.row()
        triad.addView(
            statusMiniCard(
                "Kim L\u00E2u",
                if (kl == null) "\u2713 Kh\u00F4ng ph\u1EA1m" else "\u2717 Ph\u1EA1m",
                kl ?: "An to\u00E0n",
                kl == null
            ),
            ui.params(0, ui.MATCH, weight = 1f, right = Space.XS)
        )
        triad.addView(
            statusMiniCard(
                "Ho\u00E0ng \u1ED0c",
                if (ho.second) "\u2713 T\u1ED1t" else "\u2717 Ph\u1EA1m",
                ho.first,
                ho.second
            ),
            ui.params(0, ui.MATCH, weight = 1f, right = Space.XS)
        )
        triad.addView(
            statusMiniCard(
                "Tam Tai",
                if (tt == 0) "\u2713 Kh\u00F4ng ph\u1EA1m" else "\u2717 Ph\u1EA1m",
                if (tt == 0) "An to\u00E0n" else "N\u0103m $tt/3",
                tt == 0
            ),
            ui.params(0, ui.MATCH, weight = 1f)
        )
        ownerResultBox.addView(triad, ui.params(ui.MATCH, ui.WRAP, top = Space.MD))

        val verdictBox = ui.tv(
            if (bad == 0) {
                "\u2713 N\u0103m $checkYear \u0111\u1EA1t 3/3 ti\u00EAu ch\u00ED, r\u1EA5t thu\u1EADn l\u1EE3i \u0111\u1EC3 kh\u1EDFi c\u00F4ng x\u00E2y d\u1EF1ng."
            } else {
                "Ph\u1EA1m $bad/3 h\u1EA1n. C\u00F3 th\u1EC3 ch\u1ECDn n\u0103m kh\u00E1c ho\u1EB7c m\u01B0\u1EE3n tu\u1ED5i ng\u01B0\u1EDDi h\u1EE3p \u0111\u1EE9ng t\u00EAn \u0111\u1ED9ng th\u1ED5."
            },
            Type.CAPTION,
            if (bad == 0) Pal.GREEN else Pal.RED,
            bold = true
        )
        verdictBox.background = ui.rect(
            if (bad == 0) Pal.GREEN_L else Pal.RED_L,
            Radius.SM,
            if (bad == 0) Pal.GREEN_B else Pal.RED_B,
            1
        )
        verdictBox.setPadding(ui.dp(Space.MD), ui.dp(Space.SM), ui.dp(Space.MD), ui.dp(Space.SM))
        ownerResultBox.addView(verdictBox, ui.params(ui.MATCH, ui.WRAP, top = Space.MD))
        animateResultBox()
    }

    private fun statusMiniCard(title: String, state: String, detail: String, ok: Boolean): LinearLayout {
        val box = ui.col()
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.background = ui.rect(
            if (ok) Pal.GREEN_L else Pal.RED_L,
            Radius.SM,
            if (ok) Pal.GREEN_B else Pal.RED_B,
            1
        )
        box.setPadding(ui.dp(Space.SM), ui.dp(Space.SM), ui.dp(Space.SM), ui.dp(Space.SM))
        box.addView(ui.tv(title, Type.CAPTION, Pal.SUB, center = true))
        box.addView(
            ui.tv(state, Type.CAPTION, if (ok) Pal.GREEN else Pal.RED, bold = true, center = true),
            ui.params(ui.MATCH, ui.WRAP, top = Space.XS)
        )
        box.addView(
            ui.tv(detail, Type.MICRO, Pal.BODY, center = true),
            ui.params(ui.MATCH, ui.WRAP, top = 2)
        )
        return box
    }

    private fun renderElement(birthYear: Int, info: Lunar.DayInfo, hanh: String) {
        val m = Feng.menh(hanh)
        val swatches = Feng.theme(hanh)

        ownerResultBox.removeAllViews()
        ownerResultBox.background = ui.rect(Pal.FIELD, Radius.MD, Pal.BORDER, 1)
        ownerResultBox.setPadding(ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD))

        ownerResultBox.addView(
            ui.tv(
                "Sinh $birthYear (${info.canChiYear}) \u2022 M\u1EC7nh $hanh",
                Type.BODY,
                Pal.DARK,
                bold = true
            )
        )
        ownerResultBox.addView(
            ui.tv("N\u1EA1p \u00E2m: ${info.napAm}", Type.CAPTION, Pal.INDIGO, bold = true),
            ui.params(ui.MATCH, ui.WRAP, top = 2)
        )

        val swRow = ui.row()
        swRow.gravity = Gravity.CENTER_VERTICAL
        for (hex in swatches.take(4)) {
            val dot = View(ctx)
            dot.background = ui.oval(Color.parseColor(hex), Pal.LINE, 1)
            swRow.addView(dot, ui.params(ui.dp(24), ui.dp(24), right = Space.SM))
        }
        swRow.addView(ui.tv("B\u1EA3ng m\u00E0u widget h\u1EE3p m\u1EC7nh", Type.CAPTION, Pal.SUB))
        ownerResultBox.addView(swRow, ui.params(ui.MATCH, ui.WRAP, top = Space.SM))

        ownerResultBox.addView(
            ui.tv(
                "\u2022 M\u00E0u h\u1EE3p: ${m.mau}\n" +
                    "\u2022 T\u01B0\u01A1ng sinh: ${m.mauSinh}\n" +
                    "\u2022 N\u00EAn tr\u00E1nh: ${m.mauKhac}\n" +
                    "\u2022 S\u1ED1 h\u1EE3p: ${m.so} \u2022 H\u01B0\u1EDBng: ${m.huong}",
                Type.CAPTION,
                Pal.BODY
            ),
            ui.params(ui.MATCH, ui.WRAP, top = Space.SM)
        )
        ownerResultBox.addView(
            ui.btn("\u00C1p b\u1ED9 m\u00E0u m\u1EC7nh $hanh cho Widget \u2192", Pal.INDIGO_L, Pal.INDIGO) {
                onApplyElement(hanh)
            },
            ui.params(ui.MATCH, ui.WRAP, top = Space.MD)
        )
        animateResultBox()
    }

    private fun buildCompat(root: LinearLayout) {
        val c = ui.card(root)
        c.addView(ui.tv("Xem Tu\u1ED5i T\u01B0\u01A1ng H\u1EE3p & Xung Kh\u1EAFc", Type.TITLE, Pal.DARK, true))

        val init1 = savedOwnerYear().let { if (it in 1900..2100) it.toString() else "1993" }
        compatEdit1 = ui.input(init1)
        val e2 = ui.input("1996")
        val row = ui.row()
        row.addView(labeledInput("Ng\u01B0\u1EDDi 1 (n\u0103m sinh)", compatEdit1), ui.params(0, ui.WRAP, 1f, right = Space.SM))
        row.addView(labeledInput("Ng\u01B0\u1EDDi 2 (n\u0103m sinh)", e2), ui.params(0, ui.WRAP, 1f))
        ui.put(c, row, Space.MD)

        // Peak Moment visual card: ScoreRingView + personalized summary
        val resultCard = ui.row()
        resultCard.gravity = Gravity.CENTER_VERTICAL
        resultCard.setPadding(ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD))

        val ring = ScoreRingView(ctx)
        val textCol = ui.col()
        val pairTitle = ui.tv("", Type.BODY, Pal.DARK, bold = true)
        val verdictTv = ui.tv("", Type.CAPTION, Pal.INDIGO, bold = true)
        val noteTv = ui.tv("", Type.CAPTION, Pal.BODY)
        textCol.addView(pairTitle)
        textCol.addView(verdictTv, ui.params(ui.MATCH, ui.WRAP, top = Space.XS))
        textCol.addView(noteTv, ui.params(ui.MATCH, ui.WRAP, top = Space.XS))

        resultCard.addView(ring, ui.params(ui.WRAP, ui.WRAP, right = Space.MD))
        resultCard.addView(textCol, ui.params(0, ui.WRAP, weight = 1f))

        fun runCompat(animate: Boolean) {
            val y1 = compatEdit1.text.toString().toIntOrNull()?.takeIf { it in 1900..2100 } ?: 1993
            val y2 = e2.text.toString().toIntOrNull()?.takeIf { it in 1900..2100 } ?: 1996
            val diff = abs((y1 + 8) % 12 - (y2 + 8) % 12)
            val score: Int
            val label: String
            val note: String
            val bg: Int
            val border: Int
            val accent: Int
            when (diff) {
                4, 8 -> {
                    score = 90
                    label = "Tam H\u1EE3p \u2022 R\u1EA5t h\u1EE3p nhau"
                    note = "N\u0103ng l\u01B0\u1EE3ng \u0111\u1ED3ng \u0111i\u1EC7u, h\u1ED7 tr\u1EE3 t\u1ED1t trong c\u00F4ng vi\u1EC7c v\u00E0 gia \u0111\u1EA1o."
                    bg = Pal.GREEN_L
                    border = Pal.GREEN_B
                    accent = Pal.GREEN
                }
                6 -> {
                    score = 45
                    label = "L\u1EE5c Xung \u2022 C\u1EA7n th\u1EA5u hi\u1EC3u"
                    note = "C\u00E1 t\u00EDnh kh\u00E1c bi\u1EC7t; n\u00EAn l\u1EAFng nghe v\u00E0 c\u00E2n b\u1EB1ng khi h\u1EE3p t\u00E1c l\u1EDBn."
                    bg = Pal.RED_L
                    border = Pal.RED_B
                    accent = Pal.RED
                }
                else -> {
                    score = 75
                    label = "B\u00ECnh H\u00F2a \u2022 \u1ED4n \u0111\u1ECBnh"
                    note = "Kh\u00F4ng xung kh\u1EAFc, thu\u1EADn l\u1EE3i \u0111\u1EC3 \u0111\u1ED3ng h\u00E0nh l\u00E2u d\u00E0i v\u00E0 b\u1EC1n v\u1EEFng."
                    bg = Pal.INDIGO_L
                    border = Pal.INDIGO_15
                    accent = Pal.INDIGO
                }
            }
            resultCard.background = ui.rect(bg, Radius.MD, border, 1)
            pairTitle.text = "${Lunar.yearCanChi(y1)} ($y1) & ${Lunar.yearCanChi(y2)} ($y2)"
            verdictTv.text = label
            verdictTv.setTextColor(accent)
            noteTv.text = note
            ring.setScore(score, accent, animate = animate)
        }

        ui.put(c, ui.btn("Ph\u00E2n t\u00EDch \u0111\u1ED9 h\u1EE3p kh\u1EAFc", Pal.INDIGO) { runCompat(true) }, Space.MD)
        ui.put(c, resultCard, Space.MD)
        runCompat(false)
    }

    private fun buildTerms(root: LinearLayout) {
        val c = ui.card(root)
        c.addView(ui.tv("24 Ti\u1EBFt Kh\u00ED & L\u1EDDi Khuy\u00EAn Theo M\u00F9a", Type.TITLE, Pal.DARK, true))

        termOut.background = ui.rect(Pal.GREEN_L, Radius.MD, Pal.GREEN_B, 1)
        termOut.setPadding(ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD))
        ui.put(c, termOut, Space.MD)

        termsToggleBtn = ui.btn("Xem \u0111\u1EE7 24 ti\u1EBFt kh\u00ED", Pal.INDIGO_L, Pal.INDIGO) {}
        ui.put(c, termsToggleBtn, Space.MD)
        ui.put(c, termAll, Space.SM)
    }

    // Defer 3-year solar term astronomy loop until user opens the Terms sub-panel
    private fun loadTermsIfNeeded() {
        if (termsLoaded) return
        termsLoaded = true

        val now = LocalDate.now()
        val all = termsAround()
        var cur: Pair<Int, LocalDate>? = null
        var next: Pair<Int, LocalDate>? = null
        for (p in all) {
            if (!p.second.isAfter(now)) {
                cur = p
            } else if (next == null) {
                next = p
            }
        }
        val sb = StringBuilder()
        if (cur != null) {
            sb.append("\u0110ang trong ti\u1EBFt: ${Lunar.TERM_NAMES[cur.first]} (t\u1EEB ${cur.second.dayOfMonth}/${cur.second.monthValue}/${cur.second.year})\n")
            sb.append(termAdvice[cur.first]).append("\n\n")
        }
        if (next != null) {
            val days = ChronoUnit.DAYS.between(now, next.second)
            sb.append("Ti\u1EBFt k\u1EBF ti\u1EBFp: ${Lunar.TERM_NAMES[next.first]} \u2013 ${next.second.dayOfMonth}/${next.second.monthValue}/${next.second.year} (c\u00F2n $days ng\u00E0y)")
        }
        termOut.text = sb.toString()

        var expanded = false
        termsToggleBtn.text = "Xem \u0111\u1EE7 24 ti\u1EBFt kh\u00ED n\u0103m ${now.year}"
        termsToggleBtn.setOnClickListener {
            expanded = !expanded
            if (!expanded) {
                termAll.removeAllViews()
                termsToggleBtn.text = "Xem \u0111\u1EE7 24 ti\u1EBFt kh\u00ED n\u0103m ${now.year}"
                return@setOnClickListener
            }
            termsToggleBtn.text = "Thu g\u1ECDn danh s\u00E1ch 24 ti\u1EBFt kh\u00ED"
            termAll.removeAllViews()
            for (t in Lunar.solarTerms(now.year)) {
                val dt = LocalDate.of(t[3], t[2], t[1])
                val past = dt.isBefore(now)
                val row = ui.row()
                row.gravity = Gravity.CENTER_VERTICAL
                row.setPadding(ui.dp(Space.SM), ui.dp(Space.SM), ui.dp(Space.SM), ui.dp(Space.SM))
                row.addView(
                    ui.tv(Lunar.TERM_NAMES[t[0]], Type.BODY, if (past) Pal.MUTED else Pal.DARK, !past),
                    ui.params(0, ui.WRAP, weight = 1f)
                )
                row.addView(
                    ui.tv("${t[1]}/${t[2]}", Type.CAPTION, if (past) Pal.MUTED else Pal.INDIGO, !past, tabular = true),
                    ui.params(ui.WRAP, ui.WRAP)
                )
                termAll.addView(row, ui.params(ui.MATCH, ui.WRAP))
                val div = View(ctx)
                div.setBackgroundColor(Pal.DIVIDER)
                termAll.addView(div, ui.params(ui.MATCH, ui.dp(1)))
            }
        }
    }

    private fun termsAround(): List<Pair<Int, LocalDate>> {
        val y = LocalDate.now().year
        val out = ArrayList<Pair<Int, LocalDate>>()
        for (yy in (y - 1)..(y + 1)) {
            for (t in Lunar.solarTerms(yy)) {
                out.add(Pair(t[0], LocalDate.of(t[3], t[2], t[1])))
            }
        }
        out.sortBy { it.second }
        return out
    }

    private fun buildEvents(root: LinearLayout) {
        val c = ui.card(root)
        c.addView(ui.tv("L\u1ECBch Ng\u00E0y Gi\u1ED7 & S\u1EF1 Ki\u1EC7n \u00C2m L\u1ECBch", Type.TITLE, Pal.DARK, true))
        c.addView(
            ui.tv(
                "L\u01B0u ng\u00E0y gi\u1ED7, sinh nh\u1EADt; app t\u1EF1 quy \u0111\u1ED5i ng\u00E0y d\u01B0\u01A1ng m\u1ED7i n\u0103m v\u00E0 \u0111\u1EBFm ng\u01B0\u1EE3c.",
                Type.CAPTION,
                Pal.SUB
            ),
            ui.params(ui.MATCH, ui.WRAP, top = 2)
        )

        val nameEdit = ui.input("", false)
        nameEdit.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        nameEdit.hint = "T\u00EAn s\u1EF1 ki\u1EC7n (VD: Gi\u1ED7 \u00F4ng n\u1ED9i)"
        ui.put(c, labeledInput("T\u00EAn ng\u00E0y gi\u1ED7 / s\u1EF1 ki\u1EC7n", nameEdit), Space.MD)

        val dEdit = ui.input("15")
        val mEdit = ui.input("3")
        val row = ui.row()
        row.addView(labeledInput("Ng\u00E0y", dEdit), ui.params(0, ui.WRAP, 1f, right = Space.SM))
        row.addView(labeledInput("Th\u00E1ng", mEdit), ui.params(0, ui.WRAP, 1f))
        ui.put(c, row, Space.SM)

        val cb = ui.checkbox("Ng\u00E0y \u00E2m l\u1ECBch (l\u1EB7p l\u1EA1i m\u1ED7i n\u0103m)", true)
        ui.put(c, cb, Space.SM)

        val errTv = ui.tv("", Type.CAPTION, Pal.RED).apply { visibility = View.GONE }
        ui.put(c, errTv, Space.XS)

        ui.put(c, ui.btn("Th\u00EAm s\u1EF1 ki\u1EC7n", Pal.INDIGO) {
            val d = dEdit.text.toString().toIntOrNull()
            val m = mEdit.text.toString().toIntOrNull()
            val name = nameEdit.text.toString().trim()
            val isLunar = cb.isChecked
            val validDate = if (d != null && m != null && m in 1..12) {
                if (isLunar) {
                    d in 1..30
                } else {
                    try {
                        LocalDate.of(2024, m, d)
                        true
                    } catch (_: Throwable) {
                        false
                    }
                }
            } else {
                false
            }
            if (name.isEmpty() || !validDate || d == null || m == null) {
                errTv.text = "Vui l\u00F2ng nh\u1EADp t\u00EAn v\u00E0 ng\u00E0y/th\u00E1ng h\u1EE3p l\u1EC7."
                errTv.visibility = View.VISIBLE
            } else {
                errTv.visibility = View.GONE
                val list = Events.load(ctx).toMutableList()
                list.add(Events.Ev(System.currentTimeMillis(), name, d, m, isLunar))
                Events.save(ctx, list)
                nameEdit.setText("")
                renderEvents()
                onEventsChanged()
                ui.toast("\u0110\u00E3 l\u01B0u s\u1EF1 ki\u1EC7n")
            }
        }, Space.MD)

        ui.put(c, evList, Space.MD)
        renderEvents()
    }

    private fun renderEvents() {
        evList.removeAllViews()
        val now = LocalDate.now()
        val list = Events.load(ctx)
        val pairs = ArrayList<Pair<Events.Ev, LocalDate?>>()
        for (ev in list) {
            pairs.add(Pair(ev, Events.next(ev, now)))
        }
        pairs.sortBy { it.second ?: LocalDate.MAX }

        if (pairs.isEmpty()) {
            val emptyBox = ui.col()
            emptyBox.gravity = Gravity.CENTER_HORIZONTAL
            emptyBox.background = ui.rect(Pal.FIELD, Radius.MD, Pal.BORDER, 1)
            emptyBox.setPadding(ui.dp(Space.LG), ui.dp(Space.LG), ui.dp(Space.LG), ui.dp(Space.LG))
            emptyBox.addView(
                ui.tv("Ch\u01B0a c\u00F3 ng\u00E0y gi\u1ED7 hay s\u1EF1 ki\u1EC7n n\u00E0o", Type.BODY, Pal.DARK, bold = true, center = true)
            )
            emptyBox.addView(
                ui.tv(
                    "Th\u00EAm ng\u00E0y gi\u1ED7 ho\u1EB7c sinh nh\u1EADt \u00E2m l\u1ECBch \u0111\u1EC3 app t\u1EF1 nh\u1EAFc m\u1ED7i n\u0103m.",
                    Type.CAPTION,
                    Pal.SUB,
                    center = true
                ),
                ui.params(ui.MATCH, ui.WRAP, top = Space.XS)
            )
            emptyBox.addView(
                ui.btn("+ Th\u00EAm m\u1EABu: Vu Lan (15/7 \u00C2L)", Pal.INDIGO_L, Pal.INDIGO) {
                    val cur = Events.load(ctx).toMutableList()
                    cur.add(Events.Ev(System.currentTimeMillis(), "L\u1EC5 Vu Lan / R\u1EB1m th\u00E1ng 7", 15, 7, true))
                    Events.save(ctx, cur)
                    renderEvents()
                    onEventsChanged()
                },
                ui.params(ui.MATCH, ui.WRAP, top = Space.MD)
            )
            evList.addView(emptyBox, ui.params(ui.MATCH, ui.WRAP))
            return
        }

        for (pair in pairs) {
            val ev = pair.first
            val next = pair.second
            val row = ui.row()
            row.gravity = Gravity.CENTER_VERTICAL
            row.background = ui.rect(Pal.FIELD, Radius.MD, Pal.BORDER, 1)
            row.setPadding(ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.SM), ui.dp(Space.MD))

            val col = ui.col()
            col.addView(ui.tv(ev.name, Type.BODY, Pal.DARK, bold = true))
            val sub = if (next == null) {
                "Kh\u00F4ng x\u00E1c \u0111\u1ECBnh \u0111\u01B0\u1EE3c ng\u00E0y"
            } else {
                val tag = if (ev.lunar) "${ev.d}/${ev.m} \u00C2L" else "${ev.d}/${ev.m}"
                val days = ChronoUnit.DAYS.between(now, next)
                "$tag \u2192 ${next.dayOfMonth}/${next.monthValue}/${next.year} (c\u00F2n $days ng\u00E0y)"
            }
            col.addView(
                ui.tv(sub, Type.CAPTION, Pal.SUB, tabular = true),
                ui.params(ui.MATCH, ui.WRAP, top = 2)
            )
            row.addView(col, ui.params(0, ui.WRAP, 1f, right = Space.SM))

            val del = ui.tv("X\u00F3a", Type.CAPTION, Pal.RED, bold = true)
            del.gravity = Gravity.CENTER
            del.minWidth = ui.dp(Space.TOUCH_MIN)
            del.minHeight = ui.dp(Space.TOUCH_MIN)
            del.setPadding(ui.dp(Space.MD), 0, ui.dp(Space.MD), 0)
            del.background = ui.ripple(ui.rect(Pal.RED_L, Radius.SM, Pal.RED_B, 1), Radius.SM)
            del.setOnClickListener {
                val box = ui.dialogContainer()
                ui.put(box, ui.tv("X\u00F3a s\u1EF1 ki\u1EC7n?", Type.TITLE, Pal.DARK, bold = true))
                ui.put(
                    box,
                    ui.tv(
                        "B\u1EA1n c\u00F3 ch\u1EAFc mu\u1ED1n x\u00F3a \"${ev.name}\" kh\u1ECFi danh s\u00E1ch nh\u1EAFc?",
                        Type.BODY,
                        Pal.BODY
                    ),
                    Space.SM
                )
                val btnRow = ui.row()
                val dlg = AlertDialog.Builder(ctx).setView(box).create()
                btnRow.addView(
                    ui.btn("H\u1EE7y", Pal.FIELD, Pal.SUB) { dlg.dismiss() },
                    ui.params(0, ui.WRAP, weight = 1f, right = Space.SM)
                )
                btnRow.addView(
                    ui.btn("X\u00F3a", Pal.RED, Color.WHITE) {
                        val remaining = Events.load(ctx).filter { it.id != ev.id }
                        Events.save(ctx, remaining)
                        renderEvents()
                        onEventsChanged()
                        dlg.dismiss()
                    },
                    ui.params(0, ui.WRAP, weight = 1f)
                )
                ui.put(box, btnRow, Space.LG)
                dlg.show()
                ui.styleDialogWindow(dlg, 0.86f, 360)
            }
            row.addView(del, ui.params(ui.WRAP, ui.dp(Space.TOUCH_MIN)))
            evList.addView(row, ui.params(ui.MATCH, ui.WRAP, top = Space.SM))
        }
    }

    private fun buildReminder(root: LinearLayout) {
        val c = ui.card(root)
        c.addView(ui.tv("Nh\u1EAFc M\u00F9ng 1, R\u1EB1m, Ng\u00E0y L\u1EC5 & Ng\u00E0y Gi\u1ED7", Type.TITLE, Pal.DARK, true))
        c.addView(
            ui.tv(
                "M\u1ED7i s\u00E1ng app ki\u1EC3m tra v\u00E0 g\u1EEDi th\u00F4ng b\u00E1o cho h\u00F4m nay v\u00E0 ng\u00E0y mai.",
                Type.CAPTION,
                Pal.SUB
            ),
            ui.params(ui.MATCH, ui.WRAP, top = 2)
        )

        val cb = ui.checkbox("B\u1EADt nh\u1EAFc h\u1EB1ng ng\u00E0y", prefs.getBoolean("rem_on", false))
        cb.setOnCheckedChangeListener { _, checked ->
            if (checked && Build.VERSION.SDK_INT >= 33) {
                askPerms(arrayOf("android.permission.POST_NOTIFICATIONS")) {
                    val granted = ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == 0
                    if (granted) {
                        prefs.edit().putBoolean("rem_on", true).apply()
                        Reminders.schedule(ctx)
                    } else {
                        cb.isChecked = false
                        ui.toast("Ch\u01B0a c\u1EA5p quy\u1EC1n th\u00F4ng b\u00E1o. H\u00E3y b\u1EADt trong C\u00E0i \u0111\u1EB7t \u1EE9ng d\u1EE5ng.")
                    }
                }
            } else {
                prefs.edit().putBoolean("rem_on", checked).apply()
                Reminders.schedule(ctx)
            }
        }
        ui.put(c, cb, Space.MD)

        // Discrete hour selection chips (Selection over Sliders)
        var selHour = prefs.getInt("rem_hour", 7).coerceIn(5, 10)
        val tv = ui.tv("Gi\u1EDD nh\u1EAFc: $selHour:00", Type.CAPTION, Pal.SUB, true, tabular = true)
        ui.put(c, tv, Space.SM)

        val hours = listOf(5, 6, 7, 8, 9, 10)
        val hourChips = ArrayList<TextView>()
        fun refreshHourChips() {
            tv.text = "Gi\u1EDD nh\u1EAFc: $selHour:00"
            for (i in hours.indices) {
                val chip = hourChips[i]
                val active = hours[i] == selHour
                chip.setTextColor(if (active) Color.WHITE else Pal.INDIGO)
                chip.background = if (active) {
                    ui.rect(Pal.INDIGO, Radius.SM)
                } else {
                    ui.ripple(ui.rect(Pal.INDIGO_L, Radius.SM, Pal.INDIGO_15, 1), Radius.SM)
                }
            }
        }
        val hourGrid = ui.col()
        for (r in 0 until 2) {
            val row = ui.row()
            for (colIdx in 0 until 3) {
                val hVal = hours[r * 3 + colIdx]
                val chip = ui.tv("$hVal:00", Type.CAPTION, Pal.INDIGO, bold = true, center = true, tabular = true)
                chip.gravity = Gravity.CENTER
                chip.minHeight = ui.dp(Space.TOUCH_MIN)
                chip.setOnClickListener {
                    ui.hapticTick(chip)
                    selHour = hVal
                    prefs.edit().putInt("rem_hour", hVal).apply()
                    Reminders.schedule(ctx)
                    refreshHourChips()
                }
                hourChips.add(chip)
                row.addView(
                    chip,
                    ui.params(0, ui.dp(Space.TOUCH_MIN), weight = 1f, right = if (colIdx < 2) Space.SM else 0)
                )
            }
            hourGrid.addView(row, ui.params(ui.MATCH, ui.WRAP, top = if (r > 0) Space.SM else 0))
        }
        refreshHourChips()
        ui.put(c, hourGrid, Space.SM)

        ui.put(c, ui.btn("G\u1EEDi th\u1EED th\u00F4ng b\u00E1o ngay", Pal.INDIGO_L, Pal.INDIGO) {
            if (Build.VERSION.SDK_INT >= 33) {
                askPerms(arrayOf("android.permission.POST_NOTIFICATIONS")) {
                    if (ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == 0) {
                        Reminders.notifyNow(ctx, true)
                        ui.toast("\u0110\u00E3 g\u1EEDi th\u00F4ng b\u00E1o th\u1EED")
                    } else {
                        ui.toast("Ch\u01B0a c\u1EA5p quy\u1EC1n th\u00F4ng b\u00E1o. H\u00E3y b\u1EADt trong C\u00E0i \u0111\u1EB7t \u1EE9ng d\u1EE5ng.")
                    }
                }
            } else {
                Reminders.notifyNow(ctx, true)
                ui.toast("\u0110\u00E3 g\u1EEDi th\u00F4ng b\u00E1o th\u1EED")
            }
        }, Space.MD)

        ui.put(
            c,
            ui.tv(
                "M\u1ED9t s\u1ED1 m\u00E1y (Xiaomi, Oppo, Vivo) c\u1EA7n cho ph\u00E9p \"T\u1EF1 kh\u1EDFi \u0111\u1ED9ng\" v\u00E0 b\u1ECF t\u1ED1i \u01B0u pin \u0111\u1EC3 nh\u1EADn th\u00F4ng b\u00E1o \u0111\u00FAng gi\u1EDD.",
                Type.CAPTION,
                Pal.MUTED
            ),
            Space.SM
        )
    }

    private fun buildPrayer(root: LinearLayout) {
        val c = ui.card(root)
        c.addView(ui.tv("V\u0103n Kh\u1EA5n C\u1ED5 Truy\u1EC1n (Offline)", Type.TITLE, Pal.DARK, true))

        val sp = ui.dropdown(
            listOf(
                "V\u0103n kh\u1EA5n M\u00F9ng 1 & Ng\u00E0y R\u1EB1m",
                "V\u0103n kh\u1EA5n Th\u1EA7n T\u00E0i - Th\u1ED5 \u0110\u1ECBa",
                "V\u0103n kh\u1EA5n \u0110\u1ED9ng Th\u1ED5 / X\u00E2y Nh\u00E0"
            ),
            "Ch\u1ECDn b\u00E0i v\u0103n kh\u1EA5n"
        )
        ui.put(c, sp, Space.MD)

        val sizeLbl = ui.tv("C\u1EE1 ch\u1EEF: ${prayerSp.toInt()}sp", Type.CAPTION, Pal.SUB, tabular = true)
        val txt = ui.tv(prayers[0], prayerSp, Pal.DARK)
        txt.setLineSpacing(ui.dp(6).toFloat(), 1.15f)
        txt.background = ui.rect(Pal.AMBER_L, Radius.MD, Pal.AMBER_B, 1)
        txt.setPadding(ui.dp(Space.LG), ui.dp(Space.LG), ui.dp(Space.LG), ui.dp(Space.LG))

        fun smallPill(label: String, onClick: () -> Unit): TextView {
            val b = ui.tv(label, Type.CAPTION, Pal.INDIGO, bold = true)
            b.gravity = Gravity.CENTER
            b.minWidth = ui.dp(Space.TOUCH_MIN)
            b.minHeight = ui.dp(Space.TOUCH_MIN)
            b.setPadding(ui.dp(Space.MD), 0, ui.dp(Space.MD), 0)
            b.background = ui.ripple(ui.rect(Pal.INDIGO_L, Radius.SM, Pal.INDIGO_15, 1), Radius.SM)
            b.setOnClickListener { onClick() }
            return b
        }

        var keepAwake = false
        val awakeBtn = smallPill("Gi\u1EEF s\u00E1ng") {}
        fun refreshAwakeBtn() {
            txt.keepScreenOn = keepAwake
            if (keepAwake) {
                awakeBtn.text = "\u2713 Gi\u1EEF s\u00E1ng"
                awakeBtn.setTextColor(Color.WHITE)
                awakeBtn.background = ui.ripple(ui.rect(Pal.INDIGO, Radius.SM), Radius.SM, Color.parseColor("#3DFFFFFF"))
            } else {
                awakeBtn.text = "Gi\u1EEF s\u00E1ng"
                awakeBtn.setTextColor(Pal.INDIGO)
                awakeBtn.background = ui.ripple(ui.rect(Pal.INDIGO_L, Radius.SM, Pal.INDIGO_15, 1), Radius.SM)
            }
        }
        awakeBtn.setOnClickListener {
            ui.hapticTick(awakeBtn)
            keepAwake = !keepAwake
            refreshAwakeBtn()
        }
        refreshAwakeBtn()

        lateinit var minusBtn: TextView
        lateinit var plusBtn: TextView
        fun refreshFontButtons() {
            sizeLbl.text = "C\u1EE1 ch\u1EEF: ${prayerSp.toInt()}sp"
            val canDec = prayerSp > 13f
            val canInc = prayerSp < 22f
            minusBtn.isEnabled = canDec
            minusBtn.alpha = if (canDec) 1f else 0.4f
            plusBtn.isEnabled = canInc
            plusBtn.alpha = if (canInc) 1f else 0.4f
        }

        minusBtn = smallPill("A-") {
            prayerSp = (prayerSp - 1.5f).coerceAtLeast(13f)
            txt.textSize = prayerSp
            refreshFontButtons()
        }
        plusBtn = smallPill("A+") {
            prayerSp = (prayerSp + 1.5f).coerceAtMost(22f)
            txt.textSize = prayerSp
            refreshFontButtons()
        }
        val copyBtn = smallPill("Sao ch\u00E9p") {
            ui.hapticTick(txt)
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Van khan", txt.text))
            ui.toast("\u0110\u00E3 sao ch\u00E9p b\u00E0i v\u0103n kh\u1EA5n")
        }
        refreshFontButtons()

        val ctrlRow1 = ui.row()
        ctrlRow1.gravity = Gravity.CENTER_VERTICAL
        ctrlRow1.addView(sizeLbl, ui.params(0, ui.WRAP, weight = 1f))
        ctrlRow1.addView(minusBtn, ui.params(ui.WRAP, ui.dp(Space.TOUCH_MIN), right = Space.SM))
        ctrlRow1.addView(plusBtn, ui.params(ui.WRAP, ui.dp(Space.TOUCH_MIN)))
        ui.put(c, ctrlRow1, Space.MD)

        val ctrlRow2 = ui.row()
        ctrlRow2.gravity = Gravity.CENTER_VERTICAL
        ctrlRow2.addView(awakeBtn, ui.params(0, ui.dp(Space.TOUCH_MIN), weight = 1f, right = Space.SM))
        ctrlRow2.addView(copyBtn, ui.params(0, ui.dp(Space.TOUCH_MIN), weight = 1f))
        ui.put(c, ctrlRow2, Space.SM)

        ui.put(c, txt, Space.MD)

        sp.onItemSelected = { position ->
            txt.text = prayers[position]
        }

        ui.put(
            c,
            ui.tv(
                "V\u0103n kh\u1EA5n mang t\u00EDnh tham kh\u1EA3o, c\u00F3 th\u1EC3 \u0111i\u1EC1u ch\u1EC9nh theo phong t\u1EE5c gia \u0111\u00ECnh.",
                Type.CAPTION,
                Pal.MUTED
            ),
            Space.MD
        )
    }
}
