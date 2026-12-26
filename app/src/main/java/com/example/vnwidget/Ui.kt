package com.example.vnwidget

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.text.Normalizer
import java.util.Locale

object Pal {
    // Material 3 Tonal Surface hierarchy (Indigo seed)
    const val BG: Int = 0xFFF5F7FC.toInt()
    const val CARD: Int = Color.WHITE
    const val SURFACE_LOW: Int = 0xFFEEF2FA.toInt()
    const val SURFACE_CONTAINER: Int = 0xFFEAEEF8.toInt()
    const val FIELD: Int = 0xFFF1F4FA.toInt()
    const val BORDER: Int = 0xFFDCE3F0.toInt()
    const val LINE: Int = 0xFFCBD5E1.toInt()
    const val DIVIDER: Int = 0xFFE6ECF5.toInt()

    // Text hierarchy
    const val DARK: Int = 0xFF0F172A.toInt()
    const val BODY: Int = 0xFF334155.toInt()
    const val SUB: Int = 0xFF5B677C.toInt()
    const val MUTED: Int = 0xFF8D99AE.toInt()
    const val SLATE_400: Int = 0xFF94A3B8.toInt()
    const val SLATE_500: Int = 0xFF64748B.toInt()
    const val SLATE_600: Int = 0xFF475569.toInt()

    // Brand accent (Indigo M3 tonal roles)
    const val INDIGO: Int = 0xFF4F46E5.toInt()
    const val INDIGO_D: Int = 0xFF3730A3.toInt()
    const val INDIGO_L: Int = 0xFFE0E7FF.toInt()
    const val INDIGO_200: Int = 0xFFC7D2FE.toInt()
    const val ON_PRIMARY_CONTAINER: Int = 0xFF1E1B4B.toInt()
    const val INDIGO_08: Int = 0x144F46E5
    const val INDIGO_15: Int = 0x264F46E5
    const val SHADOW_TINT: Int = 0x244F46E5

    // Semantic colors & shared overlays
    const val GREEN: Int = 0xFF047857.toInt()
    const val GREEN_L: Int = 0xFFECFDF5.toInt()
    const val GREEN_B: Int = 0xFFA7F3D0.toInt()
    const val EMERALD: Int = 0xFF10B981.toInt()
    const val EMERALD_L: Int = 0xFF6EE7B7.toInt()
    const val EMERALD_BG: Int = 0xFFDCFCE7.toInt()
    const val EMERALD_TOP: Int = 0xFFBBF7D0.toInt()
    const val RED: Int = 0xFFE11D48.toInt()
    const val RED_600: Int = 0xFFDC2626.toInt()
    const val RED_800: Int = 0xFF991B1B.toInt()
    const val RED_L: Int = 0xFFFFF1F2.toInt()
    const val RED_B: Int = 0xFFFECDD3.toInt()
    const val ROSE_BG: Int = 0xFFFFE4E6.toInt()
    const val ROSE_D: Int = 0xFFBE123C.toInt()
    const val ORANGE: Int = 0xFFF97316.toInt()
    const val AMBER: Int = 0xFF92400E.toInt()
    const val AMBER_600: Int = 0xFFD97706.toInt()
    const val AMBER_L: Int = 0xFFFFFBEB.toInt()
    const val AMBER_B: Int = 0xFFFDE68A.toInt()
    const val YELLOW: Int = 0xFFFDE047.toInt()
    const val VIOLET_600: Int = 0xFF7C3AED.toInt()
    const val SKY_100: Int = 0xFFE0F2FE.toInt()

    const val RIPPLE_LIGHT: Int = 0x3DFFFFFF
    const val WHITE_14: Int = 0x24FFFFFF
    const val WHITE_1A: Int = 0x1AFFFFFF
    const val WHITE_20: Int = 0x33FFFFFF
    const val WHITE_2E: Int = 0x2EFFFFFF
    const val SHADOW_GLASS: Int = 0x380F172A
    const val SHADOW_FLAT: Int = 0x330F172A
}

object Space {
    const val XS: Int = 4
    const val SM: Int = 8
    const val MD: Int = 12
    const val LG: Int = 16
    const val XL: Int = 24
    const val TOUCH_MIN: Int = 48
}

// Material 3 rounded corner system:
// SHEET = 28dp: Bottom sheets top corners
// LG = 24dp: Outer cards, dialogs
// MD = 16dp: Nested panels, result boxes, info cards
// SM = 12dp: Chips, inputs, dropdowns, segmented wraps
// INNER = 10dp: Active segment inside 12dp wrap with 2dp inset
// XS = 8dp: Compact color swatches
// PILL = 999dp: Primary/Tonal CTA buttons, navigation active indicator
object Radius {
    const val XS: Int = 8
    const val INNER: Int = 10
    const val SM: Int = 12
    const val MD: Int = 16
    const val LG: Int = 24
    const val SHEET: Int = 28
    const val PILL: Int = 999
}

object Type {
    const val DISPLAY: Float = 44f
    const val TITLE: Float = 16f
    const val BODY: Float = 14f
    const val CAPTION: Float = 12f
    const val MICRO: Float = 11f
}

class UiDropdown(
    private val ui: Ui,
    private var options: List<String>,
    private val sheetTitle: String = "",
    private val dotColors: List<Int>? = null,
    private val searchable: Boolean = options.size >= 8
) : LinearLayout(ui.ctx) {

    var selectedItemPosition: Int = 0
        private set

    var onItemSelected: ((Int) -> Unit)? = null

    private val dotView: View?
    private val labelTv: TextView
    private val arrowIv: ImageView

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = ui.dp(48)
        isClickable = true
        isFocusable = true
        setPadding(ui.dp(Space.MD), ui.dp(Space.SM), ui.dp(Space.MD), ui.dp(Space.SM))
        applyIdleBackground()

        if (dotColors != null) {
            dotView = View(ui.ctx)
            addView(dotView, ui.params(ui.dp(14), ui.dp(14), right = Space.SM))
        } else {
            dotView = null
        }

        labelTv = ui.tv(options.firstOrNull().orEmpty(), Type.BODY, Pal.DARK).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        addView(labelTv, ui.params(0, ui.WRAP, weight = 1f, right = Space.SM))

        arrowIv = ui.iconView(R.drawable.ic_chevron_down, 18, Pal.SUB)
        addView(arrowIv, ui.params(ui.dp(18), ui.dp(18)))

        refreshDisplay()
        setOnClickListener { openSheet() }
    }

    fun setSelection(index: Int, notify: Boolean = false) {
        if (options.isEmpty()) return
        val clamped = index.coerceIn(0, options.lastIndex)
        val changed = clamped != selectedItemPosition
        selectedItemPosition = clamped
        refreshDisplay()
        if (notify && changed) {
            onItemSelected?.invoke(clamped)
        }
    }

    fun setOptions(newOptions: List<String>, selectedIndex: Int = 0) {
        options = newOptions
        selectedItemPosition = if (newOptions.isEmpty()) {
            0
        } else {
            selectedIndex.coerceIn(0, newOptions.lastIndex)
        }
        refreshDisplay()
    }

    fun selectedText(): String = options.getOrElse(selectedItemPosition) { "" }

    private fun applyIdleBackground() {
        background = ui.ripple(ui.rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1), Radius.SM)
    }

    private fun applyActiveBackground() {
        background = ui.rectStrokeF(Color.WHITE, Radius.SM, Pal.INDIGO, 1.5f)
    }

    private fun refreshDisplay() {
        labelTv.text = selectedText()
        val colors = dotColors
        if (dotView != null && colors != null && selectedItemPosition in colors.indices) {
            dotView.background = ui.oval(colors[selectedItemPosition], Pal.BORDER, 1)
        }
    }

    private fun openSheet() {
        if (options.isEmpty()) return
        applyActiveBackground()
        arrowIv.setColorFilter(Pal.INDIGO, PorterDuff.Mode.SRC_IN)
        arrowIv.animate().rotation(180f).setDuration(150L).start()

        val dlg = Dialog(ui.ctx)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val sheet = ui.col()
        sheet.background = ui.rectTop(Color.WHITE, Radius.SHEET)
        sheet.setPadding(ui.dp(Space.LG), ui.dp(Space.MD), ui.dp(Space.LG), ui.dp(Space.LG))

        // Drag handle
        val handle = View(ui.ctx)
        handle.background = ui.rect(Pal.LINE, Radius.PILL)
        val handleLp = LayoutParams(ui.dp(40), ui.dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = ui.dp(Space.MD)
        }
        sheet.addView(handle, handleLp)

        // Header row
        val header = ui.row()
        header.gravity = Gravity.CENTER_VERTICAL
        val titleStr = sheetTitle.ifBlank { "Ch\u1ECDn m\u1EE5c" }
        header.addView(
            ui.tv(titleStr, Type.TITLE, Pal.DARK, bold = true),
            ui.params(0, ui.WRAP, weight = 1f, right = Space.SM)
        )
        val closeTv = ui.tv("\u0110\u00F3ng", Type.CAPTION, Pal.SUB, bold = true)
        closeTv.gravity = Gravity.CENTER
        closeTv.minHeight = ui.dp(Space.TOUCH_MIN)
        closeTv.minWidth = ui.dp(Space.TOUCH_MIN)
        closeTv.setPadding(ui.dp(Space.MD), 0, ui.dp(Space.MD), 0)
        closeTv.background = ui.ripple(ui.rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1), Radius.SM)
        closeTv.setOnClickListener { dlg.dismiss() }
        header.addView(closeTv, ui.params(ui.WRAP, ui.dp(Space.TOUCH_MIN)))
        sheet.addView(header, ui.params(ui.MATCH, ui.WRAP, bottom = Space.MD))

        val listCol = ui.col()
        var query = ""

        fun populate() {
            listCol.removeAllViews()
            val normQ = foldText(query)
            var shown = 0
            for (i in options.indices) {
                val itemText = options[i]
                if (normQ.isNotEmpty() && !foldText(itemText).contains(normQ)) continue
                val sel = i == selectedItemPosition
                val row = ui.row()
                row.gravity = Gravity.CENTER_VERTICAL
                row.minimumHeight = ui.dp(48)
                row.setPadding(ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD), ui.dp(Space.MD))
                row.background = if (sel) {
                    ui.ripple(ui.rect(Pal.INDIGO_L, Radius.SM, Pal.INDIGO_15, 1), Radius.SM)
                } else {
                    ui.ripple(null, Radius.SM)
                }

                if (dotColors != null && i in dotColors.indices) {
                    val dot = View(ui.ctx)
                    dot.background = ui.oval(dotColors[i], Pal.BORDER, 1)
                    row.addView(dot, ui.params(ui.dp(16), ui.dp(16), right = Space.MD))
                }

                val tv = ui.tv(
                    itemText,
                    Type.BODY,
                    if (sel) Pal.INDIGO else Pal.DARK,
                    bold = sel
                )
                row.addView(tv, ui.params(0, ui.WRAP, weight = 1f, right = Space.SM))

                if (sel) {
                    row.addView(ui.iconView(R.drawable.ic_check, 18, Pal.INDIGO))
                }

                row.setOnClickListener {
                    val changed = i != selectedItemPosition
                    selectedItemPosition = i
                    refreshDisplay()
                    dlg.dismiss()
                    if (changed) {
                        onItemSelected?.invoke(i)
                    }
                }
                listCol.addView(row, ui.params(ui.MATCH, ui.WRAP, bottom = Space.XS))
                shown++
            }
            if (shown == 0) {
                val empty = ui.tv(
                    "Kh\u00F4ng t\u00ECm th\u1EA5y k\u1EBFt qu\u1EA3 ph\u00F9 h\u1EE3p.",
                    Type.BODY,
                    Pal.SUB,
                    center = true
                )
                empty.setPadding(0, ui.dp(Space.XL), 0, ui.dp(Space.XL))
                listCol.addView(empty, ui.params(ui.MATCH, ui.WRAP))
            }
        }

        if (searchable) {
            val searchWrap = ui.row()
            searchWrap.gravity = Gravity.CENTER_VERTICAL
            searchWrap.background = ui.rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1)
            searchWrap.setPadding(ui.dp(Space.MD), 0, ui.dp(Space.MD), 0)
            searchWrap.addView(ui.iconView(R.drawable.ic_search, 18, Pal.MUTED), ui.params(ui.dp(18), ui.dp(18), right = Space.SM))
            val searchEdit = EditText(ui.ctx).apply {
                hint = "T\u00ECm nhanh\u2026"
                textSize = Type.BODY
                setTextColor(Pal.DARK)
                setHintTextColor(Pal.MUTED)
                background = null
                isSingleLine = true
                minimumHeight = ui.dp(44)
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, st: Int, ct: Int, af: Int) {}
                    override fun onTextChanged(s: CharSequence?, st: Int, bf: Int, ct: Int) {}
                    override fun afterTextChanged(s: Editable?) {
                        query = s?.toString()?.trim().orEmpty()
                        populate()
                    }
                })
            }
            searchWrap.addView(searchEdit, ui.params(0, ui.WRAP, weight = 1f))
            sheet.addView(searchWrap, ui.params(ui.MATCH, ui.WRAP, bottom = Space.MD))
        }

        populate()

        val maxListH = (ui.ctx.resources.displayMetrics.heightPixels * 0.52f).toInt()
        val scroll = object : ScrollView(ui.ctx) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val capped = MeasureSpec.makeMeasureSpec(maxListH, MeasureSpec.AT_MOST)
                super.onMeasure(widthMeasureSpec, capped)
            }
        }.apply {
            isVerticalScrollBarEnabled = true
            addView(listCol, ViewGroup.LayoutParams(ui.MATCH, ui.WRAP))
        }
        sheet.addView(scroll, ui.params(ui.MATCH, ui.WRAP))

        sheet.setOnApplyWindowInsetsListener { v, ins ->
            val bottom = if (Build.VERSION.SDK_INT >= 30) {
                ins.getInsets(android.view.WindowInsets.Type.systemBars()).bottom
            } else {
                @Suppress("DEPRECATION")
                ins.systemWindowInsetBottom
            }
            v.setPadding(ui.dp(Space.LG), ui.dp(Space.MD), ui.dp(Space.LG), ui.dp(Space.LG) + bottom)
            ins
        }
        dlg.setContentView(sheet)
        dlg.setOnDismissListener {
            applyIdleBackground()
            arrowIv.setColorFilter(Pal.SUB, PorterDuff.Mode.SRC_IN)
            arrowIv.animate().rotation(0f).setDuration(150L).start()
        }

        dlg.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setGravity(Gravity.BOTTOM)
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setDimAmount(0.42f)
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }

        sheet.translationY = ui.dp(36).toFloat()
        sheet.alpha = 0f
        dlg.show()
        sheet.animate()
            .translationY(0f)
            .alpha(1f)
            .setDuration(170L)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun foldText(raw: String): String {
        if (raw.isEmpty()) return ""
        val n = Normalizer.normalize(raw, Normalizer.Form.NFD)
        val sb = StringBuilder(n.length)
        for (ch in n) {
            when {
                Character.getType(ch) == Character.NON_SPACING_MARK.toInt() -> {}
                ch == '\u0111' || ch == '\u0110' -> sb.append('d')
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString().lowercase(Locale.ROOT)
    }
}

class Ui(val ctx: Context) {
    val MATCH: Int = ViewGroup.LayoutParams.MATCH_PARENT
    val WRAP: Int = ViewGroup.LayoutParams.WRAP_CONTENT

    fun dp(v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun dpF(v: Float): Float = v * ctx.resources.displayMetrics.density

    fun rect(bg: Int, radiusDp: Int, strokeColor: Int = 0, strokeDp: Int = 0): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(bg)
        d.cornerRadius = dp(radiusDp).toFloat()
        if (strokeDp > 0) {
            d.setStroke(dp(strokeDp), strokeColor)
        }
        return d
    }

    fun rectStrokeF(bg: Int, radiusDp: Int, strokeColor: Int, strokeDp: Float): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(bg)
        d.cornerRadius = dp(radiusDp).toFloat()
        val px = (dpF(strokeDp) + 0.5f).toInt().coerceAtLeast(1)
        d.setStroke(px, strokeColor)
        return d
    }

    fun rectTop(bg: Int, radiusDp: Int, strokeColor: Int = 0, strokeDp: Int = 0): GradientDrawable {
        val r = dp(radiusDp).toFloat()
        val d = GradientDrawable()
        d.setColor(bg)
        d.cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        if (strokeDp > 0) {
            d.setStroke(dp(strokeDp), strokeColor)
        }
        return d
    }

    fun gradient(c1: Int, c2: Int, radiusDp: Int): GradientDrawable {
        val d = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2))
        d.cornerRadius = dp(radiusDp).toFloat()
        return d
    }

    fun oval(color: Int, strokeColor: Int = 0, strokeDp: Int = 0): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.OVAL
        d.setColor(color)
        if (strokeDp > 0) {
            d.setStroke(dp(strokeDp), strokeColor)
        }
        return d
    }

    fun ripple(
        content: Drawable?,
        radiusDp: Int = Radius.SM,
        rippleColor: Int = Pal.INDIGO_15
    ): Drawable {
        val mask = rect(Color.WHITE, radiusDp)
        return RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
    }

    fun rippleOval(
        content: Drawable?,
        rippleColor: Int = Pal.INDIGO_15
    ): Drawable {
        val mask = oval(Color.WHITE)
        return RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
    }

    fun applyCardElevation(v: View, elevationDp: Int = 2, shadowTint: Int = Pal.SHADOW_TINT) {
        v.elevation = dp(elevationDp).toFloat()
        if (Build.VERSION.SDK_INT >= 28) {
            v.outlineAmbientShadowColor = shadowTint
            v.outlineSpotShadowColor = shadowTint
        }
    }

    fun styleDialogWindow(dlg: Dialog, widthFraction: Float = 0.92f, maxWidthDp: Int = 420) {
        val w = dlg.window ?: return
        w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val dm = ctx.resources.displayMetrics
        val targetW = ((dm.widthPixels * widthFraction).toInt()).coerceAtMost(dp(maxWidthDp))
        w.setLayout(targetW, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    fun dialogContainer(): LinearLayout {
        val box = col()
        box.background = rect(Color.WHITE, Radius.LG)
        val p = dp(Space.LG)
        box.setPadding(p, p, p, p)
        return box
    }

    fun col(): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
    }

    fun row(): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        isBaselineAligned = false
    }

    fun params(
        w: Int,
        h: Int,
        weight: Float = 0f,
        top: Int = 0,
        bottom: Int = 0,
        left: Int = 0,
        right: Int = 0
    ): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(w, h, weight)
        p.setMargins(dp(left), dp(top), dp(right), dp(bottom))
        return p
    }

    fun <T : View> put(parent: LinearLayout, v: T, top: Int = 0): T {
        parent.addView(v, params(MATCH, WRAP, top = top))
        return v
    }

    fun card(parent: LinearLayout): LinearLayout {
        val c = col()
        c.background = rect(Pal.CARD, Radius.LG)
        val p = dp(Space.LG)
        c.setPadding(p, p, p, p)
        applyCardElevation(c, 1)
        parent.addView(c, params(MATCH, WRAP, bottom = Space.LG))
        return c
    }

    fun tonalCard(
        parent: LinearLayout,
        bg: Int = Pal.SURFACE_LOW,
        radiusDp: Int = Radius.LG
    ): LinearLayout {
        val c = col()
        c.background = rect(bg, radiusDp)
        val p = dp(Space.LG)
        c.setPadding(p, p, p, p)
        parent.addView(c, params(MATCH, WRAP, bottom = Space.LG))
        return c
    }

    fun tv(
        text: CharSequence,
        size: Float = Type.BODY,
        color: Int = Pal.DARK,
        bold: Boolean = false,
        center: Boolean = false,
        tabular: Boolean = false
    ): TextView {
        val t = TextView(ctx)
        t.text = text
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.setTypeface(t.typeface, Typeface.BOLD)
        if (center) t.gravity = Gravity.CENTER_HORIZONTAL
        if (tabular) t.fontFeatureSettings = "tnum"
        return t
    }

    fun iconView(resId: Int, sizeDp: Int = 22, tint: Int = Pal.DARK): ImageView {
        return ImageView(ctx).apply {
            setImageResource(resId)
            setColorFilter(tint, PorterDuff.Mode.SRC_IN)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        }
    }

    fun btn(label: String, bg: Int, fg: Int = Color.WHITE, onClick: () -> Unit): Button {
        val b = Button(ctx)
        b.text = label
        b.isAllCaps = false
        b.setTextColor(fg)
        b.textSize = Type.BODY
        b.setTypeface(b.typeface, Typeface.BOLD)
        b.minHeight = dp(48)
        b.minimumHeight = dp(48)
        val hPad = dp(Space.LG)
        val vPad = dp(Space.MD)
        b.setPadding(hPad, vPad, hPad, vPad)

        val isLightBg = Color.luminance(bg) > 0.6f
        val content = rect(bg, Radius.PILL)
        val rippleCol = if (isLightBg) Pal.INDIGO_15 else Pal.RIPPLE_LIGHT
        b.background = ripple(content, Radius.PILL, rippleCol)
        b.stateListAnimator = null
        b.setOnClickListener { onClick() }
        return b
    }

    fun input(def: String, num: Boolean = true): EditText {
        val e = EditText(ctx)
        e.setText(def)
        e.gravity = Gravity.CENTER
        e.textSize = Type.BODY
        e.setTextColor(Pal.DARK)
        e.setHintTextColor(Pal.MUTED)
        e.minHeight = dp(48)
        e.minimumHeight = dp(48)
        e.background = rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1)
        val h = dp(Space.MD)
        val v = dp(Space.MD)
        e.setPadding(h, v, h, v)
        e.setOnFocusChangeListener { _, hasFocus ->
            e.background = if (hasFocus) {
                rectStrokeF(Color.WHITE, Radius.SM, Pal.INDIGO, 1.5f)
            } else {
                rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1)
            }
        }
        if (num) {
            e.inputType = InputType.TYPE_CLASS_NUMBER
            e.fontFeatureSettings = "tnum"
        }
        return e
    }

    fun dropdown(
        options: List<String>,
        title: String = "",
        dotColors: List<Int>? = null,
        searchable: Boolean = options.size >= 8
    ): UiDropdown = UiDropdown(this, options, title, dotColors, searchable)

    fun checkbox(label: String, checked: Boolean = false): CheckBox {
        return CheckBox(ctx).apply {
            text = label
            textSize = Type.BODY
            setTextColor(Pal.DARK)
            minHeight = dp(Space.TOUCH_MIN)
            minimumHeight = dp(Space.TOUCH_MIN)
            isChecked = checked
            buttonTintList = ColorStateList(
                arrayOf(
                    intArrayOf(android.R.attr.state_checked),
                    intArrayOf()
                ),
                intArrayOf(Pal.INDIGO, Pal.SUB)
            )
        }
    }

    fun seekBar(max: Int, progress: Int = 0): SeekBar {
        return SeekBar(ctx).apply {
            this.max = max
            this.progress = progress.coerceIn(0, max)
            minimumHeight = dp(Space.TOUCH_MIN)
            progressTintList = ColorStateList.valueOf(Pal.INDIGO)
            thumbTintList = ColorStateList.valueOf(Pal.INDIGO)
            progressBackgroundTintList = ColorStateList.valueOf(Pal.LINE)
        }
    }

    fun hapticTick(v: View) {
        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun toast(msg: String) {
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }
}
