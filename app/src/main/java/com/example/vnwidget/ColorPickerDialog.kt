package com.example.vnwidget

import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object ColorPickerDialog {
    private const val PREF_SAVED = "saved_colors"

    fun show(
        ui: Ui,
        prefs: SharedPreferences,
        title: String,
        initialHex: String,
        presets: List<String>,
        onPick: (String) -> Unit
    ) {
        val ctx = ui.ctx
        val initColor = Renderer.hexColor(initialHex, Color.parseColor("#6EC1F2"))
        val hsv = FloatArray(3)
        Color.colorToHSV(initColor, hsv)

        val savedColors = loadSaved(prefs)
        var currentColor = initColor
        var currentHex = formatHex(initColor)
        var updatingInput = false

        val root = ui.dialogContainer()

        // Header: title + color preview + quick HEX input
        val header = ui.row()
        header.gravity = Gravity.CENTER_VERTICAL
        val titleTv = ui.tv(title, Type.TITLE, Pal.DARK, true)
        header.addView(titleTv, ui.params(0, ui.WRAP, 1f, right = Space.SM))

        val previewSwatch = View(ctx)
        header.addView(previewSwatch, ui.params(ui.dp(32), ui.dp(32), right = Space.SM))

        val hexInput = EditText(ctx).apply {
            setText(currentHex)
            gravity = Gravity.CENTER
            textSize = Type.CAPTION
            setTextColor(Pal.DARK)
            fontFeatureSettings = "tnum"
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            filters = arrayOf(InputFilter.LengthFilter(7))
            background = ui.rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1)
            setPadding(ui.dp(Space.SM), ui.dp(Space.SM), ui.dp(Space.SM), ui.dp(Space.SM))
            setOnFocusChangeListener { _, hasFocus ->
                background = if (hasFocus) {
                    ui.rectStrokeF(Color.WHITE, Radius.SM, Pal.INDIGO, 1.5f)
                } else {
                    ui.rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1)
                }
            }
        }
        header.addView(hexInput, ui.params(ui.dp(96), ui.dp(Space.TOUCH_MIN)))
        ui.put(root, header, 0)

        val divider = View(ctx)
        divider.setBackgroundColor(Pal.BORDER)
        root.addView(divider, ui.params(ui.MATCH, ui.dp(1), top = 10, bottom = 10))

        // Main 2-column body
        val body = ui.row()
        body.gravity = Gravity.TOP

        // Left column: color wheel + brightness bar + Save/Delete buttons
        val leftCol = ui.col()

        val wheel = ColorWheelView(ctx)
        wheel.setHsv(hsv[0], hsv[1], hsv[2])
        leftCol.addView(wheel, ui.params(ui.MATCH, ui.WRAP))

        val brightRow = ui.row()
        brightRow.gravity = Gravity.CENTER_VERTICAL
        val brightLbl = ui.tv("\u0110\u1ED9 s\u00E1ng", Type.CAPTION, Pal.SUB, true)
        val brightPct = ui.tv("${(hsv[2] * 100f).roundToInt()}%", Type.CAPTION, Pal.DARK, true, tabular = true).apply {
            minWidth = ui.dp(40)
            gravity = Gravity.END
        }
        brightRow.addView(brightLbl, ui.params(0, ui.WRAP, 1f))
        brightRow.addView(brightPct, ui.params(ui.WRAP, ui.WRAP))
        leftCol.addView(brightRow, ui.params(ui.MATCH, ui.WRAP, top = 8))

        val brightBar = BrightnessBarView(ctx)
        brightBar.setHsv(hsv[0], hsv[1], hsv[2])
        leftCol.addView(brightBar, ui.params(ui.MATCH, ui.dp(32), top = 2))

        val actionRow = ui.row()
        val saveBtn = smallBtn(ui, "+ L\u01B0u m\u00E0u", Pal.INDIGO_L, Pal.INDIGO, Pal.INDIGO_15)
        val delBtn = smallBtn(ui, "X\u00F3a", Pal.FIELD, Pal.SUB, Pal.BORDER)
        actionRow.addView(saveBtn, ui.params(0, ui.dp(Space.TOUCH_MIN), 1.25f, right = 6))
        actionRow.addView(delBtn, ui.params(0, ui.dp(Space.TOUCH_MIN), 0.75f))
        leftCol.addView(actionRow, ui.params(ui.MATCH, ui.WRAP, top = Space.SM))

        body.addView(leftCol, ui.params(0, ui.WRAP, 1.18f, right = 10))

        // Right column: scrollable saved colors + preset palette
        val rightScroll = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = true
            isFillViewport = false
        }
        val rightCol = ui.col()
        rightCol.setPadding(ui.dp(2), 0, ui.dp(2), 0)
        rightScroll.addView(rightCol, ViewGroup.LayoutParams(ui.MATCH, ui.WRAP))
        body.addView(rightScroll, ui.params(0, ui.dp(230), 1f))

        // Match right scroll height to left column height once laid out
        leftCol.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
            val h = bottom - top
            if (h > 0 && rightScroll.layoutParams.height != h) {
                rightScroll.layoutParams.height = h
                rightScroll.requestLayout()
            }
        }

        ui.put(root, body, 0)

        // Footer: Close & Select buttons
        val footer = ui.row()
        footer.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        val closeBtn = smallBtn(ui, "\u0110\u00F3ng", Pal.FIELD, Pal.SUB, Pal.BORDER)
        val okBtn = smallBtn(ui, "Ch\u1ECDn", Pal.INDIGO, Color.WHITE)
        footer.addView(closeBtn, ui.params(ui.WRAP, ui.dp(Space.TOUCH_MIN), right = Space.SM))
        footer.addView(okBtn, ui.params(ui.WRAP, ui.dp(Space.TOUCH_MIN)))
        closeBtn.setPadding(ui.dp(Space.LG), 0, ui.dp(Space.LG), 0)
        okBtn.setPadding(ui.dp(20), 0, ui.dp(20), 0)
        ui.put(root, footer, Space.MD)

        lateinit var rebuildRight: () -> Unit

        fun updateDeleteState() {
            val canDelete = savedColors.any { it.equals(currentHex, ignoreCase = true) }
            delBtn.isEnabled = canDelete
            if (canDelete) {
                delBtn.alpha = 1f
                delBtn.setTextColor(Pal.RED)
                delBtn.background = ui.ripple(ui.rect(Pal.RED_L, Radius.SM, Pal.RED_B, 1), Radius.SM)
            } else {
                delBtn.alpha = 0.45f
                delBtn.setTextColor(Pal.SUB)
                delBtn.background = ui.rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1)
            }
        }

        fun syncVisuals(updateText: Boolean, refreshGrid: Boolean) {
            currentColor = Color.HSVToColor(hsv)
            currentHex = formatHex(currentColor)
            previewSwatch.background = ui.rect(currentColor, Radius.XS, Pal.BORDER, 1)
            wheel.setHsv(hsv[0], hsv[1], hsv[2])
            brightBar.setHsv(hsv[0], hsv[1], hsv[2])
            brightPct.text = "${(hsv[2] * 100f).roundToInt()}%"
            if (updateText) {
                updatingInput = true
                hexInput.setText(currentHex)
                hexInput.setSelection(currentHex.length)
                updatingInput = false
            }
            updateDeleteState()
            if (refreshGrid) {
                rebuildRight()
            }
        }

        fun selectColorHex(hex: String) {
            val c = Renderer.hexColor(hex, currentColor)
            Color.colorToHSV(c, hsv)
            syncVisuals(updateText = true, refreshGrid = true)
        }

        fun addSwatchGrid(parent: LinearLayout, colors: List<String>, columns: Int) {
            val rows = (colors.size + columns - 1) / columns
            for (r in 0 until rows) {
                val row = ui.row()
                for (c in 0 until columns) {
                    val idx = r * columns + c
                    if (idx < colors.size) {
                        val hex = colors[idx]
                        val selected = hex.equals(currentHex, ignoreCase = true)
                        val sw = View(ctx)
                        sw.background = if (selected) {
                            ui.rect(Color.parseColor(hex), Radius.XS, Pal.INDIGO, 2)
                        } else {
                            ui.rect(Color.parseColor(hex), Radius.XS, Pal.BORDER, 1)
                        }
                        sw.setOnClickListener { selectColorHex(hex) }
                        row.addView(sw, ui.params(0, ui.dp(34), 1f, 3, 3, 3, 3))
                    } else {
                        row.addView(View(ctx), ui.params(0, ui.dp(34), 1f, 3, 3, 3, 3))
                    }
                }
                parent.addView(row, ui.params(ui.MATCH, ui.WRAP))
            }
        }

        rebuildRight = {
            rightCol.removeAllViews()
            ui.put(
                rightCol,
                ui.tv("\u0110\u00E3 l\u01B0u (${savedColors.size})", Type.CAPTION, Pal.DARK, true),
                0
            )
            if (savedColors.isEmpty()) {
                ui.put(
                    rightCol,
                    ui.tv("Ch\u01B0a c\u00F3 m\u00E0u l\u01B0u", Type.MICRO, Pal.SUB),
                    4
                )
            } else {
                val savedWrap = ui.col()
                addSwatchGrid(savedWrap, savedColors, 4)
                ui.put(rightCol, savedWrap, 4)
            }

            ui.put(
                rightCol,
                ui.tv("M\u00E0u c\u00F3 s\u1EB5n", Type.CAPTION, Pal.DARK, true),
                10
            )
            val presetWrap = ui.col()
            addSwatchGrid(presetWrap, presets, 4)
            ui.put(rightCol, presetWrap, 4)
        }

        wheel.onChanged = { h, s ->
            hsv[0] = h
            hsv[1] = s
            if (hsv[2] <= 0.01f) {
                hsv[2] = 1f
            }
            syncVisuals(updateText = true, refreshGrid = false)
        }
        wheel.onReleased = {
            rebuildRight()
        }

        brightBar.onChanged = { v ->
            hsv[2] = v
            syncVisuals(updateText = true, refreshGrid = false)
        }
        brightBar.onReleased = {
            rebuildRight()
        }

        hexInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, ct: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, bf: Int, ct: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (updatingInput) return
                val parsed = parseStrictHex(s?.toString() ?: "") ?: return
                Color.colorToHSV(parsed, hsv)
                syncVisuals(updateText = false, refreshGrid = true)
            }
        })

        saveBtn.setOnClickListener {
            val hex = currentHex
            if (savedColors.any { it.equals(hex, ignoreCase = true) }) {
                ui.toast("M\u00E0u n\u00E0y \u0111\u00E3 \u0111\u01B0\u1EE3c l\u01B0u r\u1ED3i")
            } else {
                savedColors.add(0, hex)
                persistSaved(prefs, savedColors)
                rebuildRight()
                updateDeleteState()
                ui.toast("\u0110\u00E3 l\u01B0u m\u00E0u $hex")
            }
        }

        delBtn.setOnClickListener {
            val idx = savedColors.indexOfFirst { it.equals(currentHex, ignoreCase = true) }
            if (idx >= 0) {
                val removed = savedColors.removeAt(idx)
                persistSaved(prefs, savedColors)
                rebuildRight()
                updateDeleteState()
                ui.toast("\u0110\u00E3 x\u00F3a m\u00E0u $removed")
            }
        }

        syncVisuals(updateText = true, refreshGrid = true)

        val dlg = AlertDialog.Builder(ctx)
            .setView(root)
            .create()

        closeBtn.setOnClickListener { dlg.dismiss() }
        okBtn.setOnClickListener {
            onPick(currentHex)
            dlg.dismiss()
        }

        dlg.show()
        ui.styleDialogWindow(dlg, 0.94f, 420)
    }

    private fun smallBtn(
        ui: Ui,
        label: String,
        bg: Int,
        fg: Int,
        stroke: Int = 0
    ): Button = Button(ui.ctx).apply {
        text = label
        isAllCaps = false
        textSize = Type.CAPTION
        setTextColor(fg)
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        val content = if (stroke != 0) ui.rect(bg, Radius.SM, stroke, 1) else ui.rect(bg, Radius.SM)
        val rippleCol = if (Color.luminance(bg) > 0.6f) Pal.INDIGO_15 else Color.parseColor("#3DFFFFFF")
        background = ui.ripple(content, Radius.SM, rippleCol)
        stateListAnimator = null
        minHeight = 0
        minimumHeight = 0
        minWidth = 0
        minimumWidth = 0
        setPadding(ui.dp(Space.SM), 0, ui.dp(Space.SM), 0)
    }

    private fun formatHex(color: Int): String =
        String.format(Locale.US, "#%06X", color and 0x00FFFFFF)

    private fun parseStrictHex(raw: String): Int? {
        val t = raw.trim()
        val clean = if (t.startsWith("#")) t.substring(1) else t
        if (clean.length != 6) return null
        return try {
            Color.parseColor("#$clean")
        } catch (_: Exception) {
            null
        }
    }

    private fun loadSaved(prefs: SharedPreferences): MutableList<String> {
        val raw = prefs.getString(PREF_SAVED, "") ?: ""
        if (raw.isBlank()) return ArrayList()
        return raw.split(",")
            .map { it.trim().uppercase(Locale.US) }
            .filter { parseStrictHex(it) != null }
            .distinct()
            .toMutableList()
    }

    private fun persistSaved(prefs: SharedPreferences, list: List<String>) {
        prefs.edit().putString(PREF_SAVED, list.joinToString(",")).apply()
    }

    private class ColorWheelView(ctx: Context) : View(ctx) {
        private val density = ctx.resources.displayMetrics.density
        private val huePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val satPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * density
            color = Pal.LINE
        }
        private val thumbFill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val thumbOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f * density
            color = Color.argb(170, 15, 23, 42)
        }
        private val thumbInner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
            color = Color.WHITE
        }

        private var hue = 0f
        private var sat = 0f
        private var value = 1f
        private var cx = 0f
        private var cy = 0f
        private var radius = 0f
        private val tmpHsv = FloatArray(3)

        var onChanged: ((Float, Float) -> Unit)? = null
        var onReleased: (() -> Unit)? = null

        fun setHsv(h: Float, s: Float, v: Float) {
            hue = h
            sat = s
            value = v
            invalidate()
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            val maxSide = (190f * density).toInt()
            val side = if (w > 0) min(w, maxSide) else maxSide
            setMeasuredDimension(side, side)
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val pad = 10f * density
            cx = w / 2f
            cy = h / 2f
            radius = (min(w, h) / 2f - pad).coerceAtLeast(1f)
            huePaint.shader = SweepGradient(
                cx,
                cy,
                intArrayOf(
                    0xFFFF0000.toInt(),
                    0xFFFFFF00.toInt(),
                    0xFF00FF00.toInt(),
                    0xFF00FFFF.toInt(),
                    0xFF0000FF.toInt(),
                    0xFFFF00FF.toInt(),
                    0xFFFF0000.toInt()
                ),
                null
            )
            satPaint.shader = RadialGradient(
                cx,
                cy,
                radius,
                Color.WHITE,
                0x00FFFFFF,
                Shader.TileMode.CLAMP
            )
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawCircle(cx, cy, radius, huePaint)
            canvas.drawCircle(cx, cy, radius, satPaint)
            canvas.drawCircle(cx, cy, radius, borderPaint)

            val rad = Math.toRadians(hue.toDouble())
            val tx = cx + (cos(rad) * sat * radius).toFloat()
            val ty = cy + (sin(rad) * sat * radius).toFloat()
            val tr = 8f * density
            tmpHsv[0] = hue
            tmpHsv[1] = sat
            tmpHsv[2] = value
            thumbFill.color = Color.HSVToColor(tmpHsv)
            canvas.drawCircle(tx, ty, tr, thumbFill)
            canvas.drawCircle(tx, ty, tr + 1f * density, thumbOuter)
            canvas.drawCircle(tx, ty, tr, thumbInner)
        }

        override fun performClick(): Boolean = super.performClick()

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    val dx = event.x - cx
                    val dy = event.y - cy
                    val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    sat = (dist / radius).coerceIn(0f, 1f)
                    var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                    if (deg < 0f) deg += 360f
                    hue = deg % 360f
                    onChanged?.invoke(hue, sat)
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
                    onReleased?.invoke()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }

    private class BrightnessBarView(ctx: Context) : View(ctx) {
        private val density = ctx.resources.displayMetrics.density
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * density
            color = Pal.LINE
        }
        private val thumbFill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val thumbOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f * density
            color = Color.argb(170, 15, 23, 42)
        }
        private val thumbInner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
            color = Color.WHITE
        }
        private val trackRect = RectF()

        private var hue = 0f
        private var sat = 0f
        private var value = 1f
        private val tmpHsv = FloatArray(3)

        var onChanged: ((Float) -> Unit)? = null
        var onReleased: (() -> Unit)? = null

        fun setHsv(h: Float, s: Float, v: Float) {
            hue = h
            sat = s
            value = v
            updateShader()
            invalidate()
        }

        private fun updateShader() {
            if (trackRect.width() <= 0f) return
            tmpHsv[0] = hue
            tmpHsv[1] = sat
            tmpHsv[2] = 1f
            val fullColor = Color.HSVToColor(tmpHsv)
            trackPaint.shader = LinearGradient(
                trackRect.left,
                0f,
                trackRect.right,
                0f,
                Color.BLACK,
                fullColor,
                Shader.TileMode.CLAMP
            )
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val padX = 11f * density
            val barH = 12f * density
            val top = (h - barH) / 2f
            trackRect.set(padX, top, (w - padX).coerceAtLeast(padX + 1f), top + barH)
            updateShader()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val corner = trackRect.height() / 2f
            canvas.drawRoundRect(trackRect, corner, corner, trackPaint)
            canvas.drawRoundRect(trackRect, corner, corner, borderPaint)

            val tx = trackRect.left + value * trackRect.width()
            val ty = height / 2f
            val tr = 8.5f * density
            tmpHsv[0] = hue
            tmpHsv[1] = sat
            tmpHsv[2] = value
            thumbFill.color = Color.HSVToColor(tmpHsv)
            canvas.drawCircle(tx, ty, tr, thumbFill)
            canvas.drawCircle(tx, ty, tr + 1f * density, thumbOuter)
            canvas.drawCircle(tx, ty, tr, thumbInner)
        }

        override fun performClick(): Boolean = super.performClick()

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    val w = trackRect.width().coerceAtLeast(1f)
                    value = ((event.x - trackRect.left) / w).coerceIn(0f, 1f)
                    onChanged?.invoke(value)
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
                    onReleased?.invoke()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }
}
