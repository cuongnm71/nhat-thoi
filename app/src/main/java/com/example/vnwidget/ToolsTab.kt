package com.example.vnwidget

import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min

class ToolsTab(
    private val ui: Ui,
    private val askPerms: (Array<String>, () -> Unit) -> Unit,
    private val onPreviewKindChanged: () -> Unit = {}
) {
    private class Slider(
        val min: Int,
        val def: Int,
        val sb: SeekBar
    ) {
        fun value(): Int = sb.progress + min
    }

    private val ctx: Context = ui.ctx
    private val prefs: SharedPreferences = ctx.getSharedPreferences("vnwidget", 0)
    private val rootWrap: LinearLayout = ui.col()
    private val scroll: ScrollView = ScrollView(ctx).apply {
        isVerticalScrollBarEnabled = false
    }
    private val colorValues = LinkedHashMap<String, String>()
    private val colorRefreshers = LinkedHashMap<String, () -> Unit>()
    private val sliders = LinkedHashMap<String, Slider>()
    private val checks = LinkedHashMap<String, Pair<CheckBox, Boolean>>()
    private val dropdowns = LinkedHashMap<String, Pair<UiDropdown, Int>>()
    private val pickers = LinkedHashMap<String, Pair<UiDropdown, List<Pair<String, String>>>>()
    private val appPickerDropdowns = LinkedHashMap<String, UiDropdown>()
    private var appsLoaded: Boolean = false
    private var appsLoading: Boolean = false
    private val autoAppLabel: String = "T\u1EF1 \u0111\u1ED9ng (khuy\u00EAn d\u00F9ng)"
    private val kindButtons = LinkedHashMap<String, TextView>()
    private val groupChips = ArrayList<TextView>()
    private val groupPanels = ArrayList<LinearLayout>()
    private var activeGroup: Int = -1
    private var dirty: Boolean = false
    private var gpsLoading: Boolean = false
    private var previewHiddenManual: Boolean = false
    private var previewAutoCompact: Boolean = false
    private var lastCompactToggleMs: Long = 0L
    private var lastBaseW: Int = 0
    private var lastBaseH: Int = 0
    private var previewStageBg: Int = prefs.getInt("preview_stage_bg", 0).coerceIn(0, 2)

    private lateinit var nameEdit: EditText
    private lateinit var latEdit: EditText
    private lateinit var lonEdit: EditText
    private lateinit var gpsBtn: Button
    private lateinit var batteryCard: LinearLayout
    private lateinit var previewStageWrap: LinearLayout
    private lateinit var previewFrame: FrameLayout
    private lateinit var stageBgBtn: FrameLayout
    private lateinit var stageBgDot: View
    private lateinit var togglePreviewBtn: FrameLayout
    private lateinit var togglePreviewIcon: android.widget.ImageView
    private lateinit var bottomBar: LinearLayout
    private lateinit var discardBtn: Button
    private lateinit var saveBtn: Button
    private val mainHandler = Handler(Looper.getMainLooper())
    private var resetSaveBtnRunnable: Runnable? = null
    private var previewRenderRunnable: Runnable? = null
    private var showingSavedToastBar: Boolean = false

    private val defaults: Map<String, String> = mapOf(
        "col_bg1" to Renderer.DEFAULT_BG1,
        "col_bg2" to Renderer.DEFAULT_BG2,
        "col_clock" to Renderer.DEFAULT_CLOCK,
        "col_temp" to Renderer.DEFAULT_TEMP,
        "col_date" to Renderer.DEFAULT_DATE,
        "col_foot" to Renderer.DEFAULT_FOOT,
        "col_border" to Renderer.DEFAULT_BORDER
    )

    private val palette: List<String> = listOf(
        "#FFFFFF", "#F1F5F9", "#CBD5E1", "#64748B", "#1E293B", "#0F172A", "#000000", "#7F1D1D",
        "#FDE047", "#FBBF24", "#F97316", "#EF4444", "#E11D48", "#EC4899", "#D946EF", "#8B5CF6",
        "#6366F1", "#3B82F6", "#0EA5E9", "#06B6D4", "#14B8A6", "#10B981", "#22C55E", "#84CC16",
        "#FEF3C7", "#FECACA", "#FBCFE8", "#E0E7FF", "#BAE6FD", "#A7F3D0", "#BBF7D0", "#D9F99D"
    )

    private var previewKind: String = (prefs.getString("preview_kind", "4x2") ?: "4x2").let {
        if (it in listOf("2x1", "4x1", "4x2")) it else "4x2"
    }
    private val previewHost: FrameLayout = FrameLayout(ctx).apply {
        setBackgroundColor(Color.TRANSPARENT)
        clipChildren = false
        clipToPadding = false
    }
    private var ready: Boolean = false

    init {
        buildStickyHeader()
        buildScrollPanels()
        buildStickySaveBar()
        ready = true
        selectGroup(0, animate = false)
        renderPreview()
    }

    fun view(): View = rootWrap

    fun setTopHeaderPadding(px: Int) {
        rootWrap.setPadding(0, px, 0, 0)
    }

    fun setOnScrollListener(listener: (Int) -> Unit) {
        scroll.setOnScrollChangeListener { _, _, scrollY, _, _ -> listener(scrollY) }
    }

    fun currentScrollY(): Int = scroll.scrollY

    fun currentPreviewKind(): String = previewKind

    private fun widgetClassFor(kind: String): Class<*> = when (kind) {
        "2x1" -> Widget2x1::class.java
        "4x1" -> Widget4x1::class.java
        else -> Widget4x2::class.java
    }

    private fun kindForClass(cls: Class<*>): String = when (cls) {
        Widget2x1::class.java -> "2x1"
        Widget4x1::class.java -> "4x1"
        else -> "4x2"
    }

    fun pinCurrentWidget() {
        pin(widgetClassFor(previewKind))
    }

    fun reloadLocation() {
        val prevReady = ready
        ready = false
        nameEdit.setText(prefs.getString("name", Weather.DEFAULT_NAME) ?: Weather.DEFAULT_NAME)
        latEdit.setText(prefs.getString("lat", Weather.DEFAULT_LAT) ?: Weather.DEFAULT_LAT)
        lonEdit.setText(prefs.getString("lon", Weather.DEFAULT_LON) ?: Weather.DEFAULT_LON)
        ready = prevReady
        renderPreview()
    }

    fun applyElementTheme(hanh: String) {
        val th = Feng.theme(hanh)
        val keys = listOf("col_bg1", "col_bg2", "col_clock", "col_temp", "col_date")
        for (i in keys.indices) {
            colorValues[keys[i]] = th[i]
            colorRefreshers[keys[i]]?.invoke()
        }
        previewHiddenManual = false
        previewAutoCompact = false
        selectGroup(0, animate = false)
        updatePreviewVisibilityAndScale(animate = false)
        markDirty()
        renderPreview()
    }

    private fun markDirty() {
        if (!ready) return
        if (!dirty) {
            dirty = true
            updateSaveBarUi()
        }
    }

    private fun updateSaveBarUi() {
        if (!::bottomBar.isInitialized || !::saveBtn.isInitialized) return
        resetSaveBtnRunnable?.let { mainHandler.removeCallbacks(it) }
        showingSavedToastBar = false
        if (!dirty) {
            bottomBar.visibility = View.GONE
            return
        }
        bottomBar.visibility = View.VISIBLE
        discardBtn.visibility = View.VISIBLE
        saveBtn.text = "L\u01B0u & C\u1EADp nh\u1EADt"
        saveBtn.background = ui.ripple(ui.rect(Pal.INDIGO, Radius.SM), Radius.SM, Pal.RIPPLE_LIGHT)
    }

    private fun discardChanges() {
        val prevReady = ready
        ready = false
        for ((k, defHex) in defaults) {
            colorValues[k] = prefs.getString(k, defHex) ?: defHex
            colorRefreshers[k]?.invoke()
        }
        for ((k, s) in sliders) {
            val saved = prefs.getInt(k, s.def)
            s.sb.progress = (saved - s.min).coerceIn(0, s.sb.max)
        }
        for ((k, pair) in checks) {
            pair.first.isChecked = prefs.getBoolean(k, pair.second)
        }
        for ((k, pair) in dropdowns) {
            pair.first.setSelection(prefs.getInt(k, pair.second))
        }
        for ((k, pair) in pickers) {
            val saved = prefs.getString(k, "") ?: ""
            val idx = pair.second.indexOfFirst { it.second == saved }
            pair.first.setSelection(if (idx >= 0) idx + 1 else 0)
        }
        nameEdit.setText(prefs.getString("name", Weather.DEFAULT_NAME) ?: Weather.DEFAULT_NAME)
        latEdit.setText(prefs.getString("lat", Weather.DEFAULT_LAT) ?: Weather.DEFAULT_LAT)
        lonEdit.setText(prefs.getString("lon", Weather.DEFAULT_LON) ?: Weather.DEFAULT_LON)
        ready = prevReady
        dirty = false
        updateSaveBarUi()
        renderPreview()
        ui.toast("\u0110\u00E3 ho\u00E0n t\u00E1c c\u00E1c thay \u0111\u1ED5i ch\u01B0a l\u01B0u")
    }

    private inner class StageWallpaperDrawable(private val mode: Int) : Drawable() {
        private val radiusPx = ui.dp(Radius.LG).toFloat()
        private val strokePx = ui.dp(1).toFloat().coerceAtLeast(1f)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
        }
        private val clipPath = Path()
        private val rect = RectF()

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            val w = b.width().toFloat()
            val h = b.height().toFloat()
            rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
            clipPath.reset()
            clipPath.addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW)

            canvas.save()
            canvas.clipPath(clipPath)

            when (mode) {
                1 -> {
                    // Dark midnight wallpaper
                    paint.shader = LinearGradient(
                        rect.left, rect.top, rect.right, rect.bottom,
                        intArrayOf(
                            Color.parseColor("#0B1120"),
                            Color.parseColor("#1E293B"),
                            Color.parseColor("#0F172A")
                        ),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(rect, paint)

                    orbPaint.shader = RadialGradient(
                        rect.left + w * 0.82f, rect.top + h * 0.18f, max(w, h) * 0.62f,
                        intArrayOf(Color.parseColor("#446366F1"), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(rect, orbPaint)

                    orbPaint.shader = RadialGradient(
                        rect.left + w * 0.16f, rect.top + h * 0.88f, max(w, h) * 0.52f,
                        intArrayOf(Color.parseColor("#2E0EA5E9"), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(rect, orbPaint)
                    borderPaint.color = Color.parseColor("#26FFFFFF")
                }
                2 -> {
                    // Soft light daylight wallpaper
                    paint.shader = LinearGradient(
                        rect.left, rect.top, rect.right, rect.bottom,
                        intArrayOf(
                            Color.parseColor("#CBD5E1"),
                            Color.parseColor("#E2E8F0"),
                            Color.parseColor("#DBEAFE")
                        ),
                        floatArrayOf(0f, 0.52f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(rect, paint)

                    orbPaint.shader = RadialGradient(
                        rect.left + w * 0.22f, rect.top + h * 0.14f, max(w, h) * 0.58f,
                        intArrayOf(Color.parseColor("#66FFFFFF"), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(rect, orbPaint)

                    orbPaint.shader = RadialGradient(
                        rect.left + w * 0.84f, rect.top + h * 0.88f, max(w, h) * 0.54f,
                        intArrayOf(Color.parseColor("#3393C5FD"), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(rect, orbPaint)
                    borderPaint.color = Color.parseColor("#2E0F172A")
                }
                else -> {
                    // Default vivid dawn-sky wallpaper (showcases Liquid Glass transparency)
                    paint.shader = LinearGradient(
                        rect.left, rect.top, rect.right, rect.bottom,
                        intArrayOf(
                            Color.parseColor("#1D4ED8"),
                            Color.parseColor("#3B82F6"),
                            Color.parseColor("#4F46E5")
                        ),
                        floatArrayOf(0f, 0.52f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(rect, paint)

                    orbPaint.shader = RadialGradient(
                        rect.left + w * 0.16f, rect.top + h * 0.14f, max(w, h) * 0.64f,
                        intArrayOf(Color.parseColor("#6638BDF8"), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(rect, orbPaint)

                    orbPaint.shader = RadialGradient(
                        rect.left + w * 0.86f, rect.top + h * 0.90f, max(w, h) * 0.58f,
                        intArrayOf(
                            Color.parseColor("#78F59E0B"),
                            Color.parseColor("#38FB7185"),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.48f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(rect, orbPaint)
                    borderPaint.color = Color.parseColor("#33FFFFFF")
                }
            }

            val half = strokePx / 2f
            val insetRect = RectF(
                rect.left + half,
                rect.top + half,
                rect.right - half,
                rect.bottom - half
            )
            canvas.drawRoundRect(insetRect, radiusPx - half, radiusPx - half, borderPaint)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
            orbPaint.alpha = alpha
            borderPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
            orbPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private fun applyStageBackdrop(container: FrameLayout) {
        container.background = StageWallpaperDrawable(previewStageBg)
        val pad = ui.dp(Space.MD)
        container.setPadding(pad, pad, pad, pad)
    }

    private fun updateStageBackdropButton(animatePop: Boolean = false) {
        if (!::stageBgBtn.isInitialized || !::stageBgDot.isInitialized) return
        val (dotCols, strokeCol, desc) = when (previewStageBg) {
            1 -> Triple(
                intArrayOf(Color.parseColor("#0F172A"), Color.parseColor("#334155")),
                Color.parseColor("#94A3B8"),
                "N\u1EC1n xem tr\u01B0\u1EDBc: T\u1ED1i (ch\u1EA1m \u0111\u1EC3 \u0111\u1ED5i)"
            )
            2 -> Triple(
                intArrayOf(Color.parseColor("#FFFFFF"), Color.parseColor("#CBD5E1")),
                Color.parseColor("#64748B"),
                "N\u1EC1n xem tr\u01B0\u1EDBc: S\u00E1ng (ch\u1EA1m \u0111\u1EC3 \u0111\u1ED5i)"
            )
            else -> Triple(
                intArrayOf(Color.parseColor("#2563EB"), Color.parseColor("#F59E0B")),
                Color.parseColor("#60A5FA"),
                "N\u1EC1n xem tr\u01B0\u1EDBc: N\u1EC1n m\u00E0u (ch\u1EA1m \u0111\u1EC3 \u0111\u1ED5i)"
            )
        }
        stageBgDot.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, dotCols).apply {
            shape = GradientDrawable.OVAL
            setStroke(ui.dp(1), strokeCol)
        }
        stageBgBtn.contentDescription = desc
        stageBgBtn.tooltipText = desc
        if (animatePop) {
            stageBgDot.animate().cancel()
            stageBgDot.scaleX = 0.78f
            stageBgDot.scaleY = 0.78f
            stageBgDot.animate().scaleX(1f).scaleY(1f).setDuration(130L).start()
        }
    }

    private fun cycleStageBackdropMode() {
        previewStageBg = (previewStageBg + 1) % 3
        prefs.edit().putInt("preview_stage_bg", previewStageBg).apply()
        if (::previewFrame.isInitialized) {
            applyStageBackdrop(previewFrame)
        }
        updateStageBackdropButton(animatePop = true)
    }

    private fun updatePreviewVisibilityAndScale(animate: Boolean = false) {
        if (!::previewFrame.isInitialized) return
        if (previewHiddenManual) {
            previewFrame.visibility = View.GONE
            if (::togglePreviewBtn.isInitialized && ::togglePreviewIcon.isInitialized) {
                togglePreviewIcon.rotation = 0f
                togglePreviewIcon.setColorFilter(Pal.INDIGO, android.graphics.PorterDuff.Mode.SRC_IN)
                togglePreviewBtn.contentDescription = "Hi\u1EC7n m\u1EABu xem tr\u01B0\u1EDBc"
                togglePreviewBtn.background = ui.ripple(
                    ui.rect(Pal.INDIGO_L, Radius.PILL),
                    Radius.PILL
                )
            }
            return
        }
        previewFrame.visibility = View.VISIBLE
        if (::togglePreviewBtn.isInitialized && ::togglePreviewIcon.isInitialized) {
            togglePreviewIcon.rotation = if (previewAutoCompact) 0f else 180f
            togglePreviewIcon.setColorFilter(
                if (previewAutoCompact) Pal.INDIGO else Pal.SUB,
                android.graphics.PorterDuff.Mode.SRC_IN
            )
            togglePreviewBtn.contentDescription = if (previewAutoCompact) {
                "M\u1EDF r\u1ED9ng m\u1EABu xem tr\u01B0\u1EDBc"
            } else {
                "Thu g\u1ECDn m\u1EABu xem tr\u01B0\u1EDBc"
            }
            togglePreviewBtn.background = ui.ripple(
                ui.rect(if (previewAutoCompact) Pal.INDIGO_L else Color.WHITE, Radius.PILL),
                Radius.PILL
            )
        }
        applyPreviewScale(animate)
    }

    private fun computePreviewScale(baseH: Int, compact: Boolean): Float {
        if (baseH <= 0) return 1f
        val dm = ctx.resources.displayMetrics
        val maxNormalH = (dm.heightPixels * 0.245f).coerceIn(ui.dp(156).toFloat(), ui.dp(206).toFloat())
        val normalScale = min(1f, maxNormalH / baseH.toFloat())
        if (!compact) return normalScale
        val maxCompactH = (dm.heightPixels * 0.135f).coerceIn(ui.dp(86).toFloat(), ui.dp(116).toFloat())
        return min(normalScale, maxCompactH / baseH.toFloat()).coerceAtLeast(0.45f)
    }

    private fun computeTargetPreviewScale(baseH: Int): Float =
        computePreviewScale(baseH, previewAutoCompact)

    private fun previewCompactShrinkDeltaPx(): Int {
        val baseH = lastBaseH
        if (baseH <= 0) return 0
        val normalH = (baseH * computePreviewScale(baseH, compact = false)).toInt().coerceAtLeast(ui.dp(64))
        val compactH = (baseH * computePreviewScale(baseH, compact = true)).toInt().coerceAtLeast(ui.dp(64))
        return (normalH - compactH).coerceAtLeast(0)
    }

    private fun applyPreviewScale(animate: Boolean) {
        val child = if (previewHost.childCount > 0) previewHost.getChildAt(0) else return
        val baseH = lastBaseH
        if (baseH <= 0) return
        val targetScale = computeTargetPreviewScale(baseH)
        val targetH = (baseH * targetScale).toInt().coerceAtLeast(ui.dp(64))

        child.pivotX = (lastBaseW / 2f)
        child.pivotY = (baseH / 2f)
        if (animate) {
            child.animate().cancel()
            child.animate().scaleX(targetScale).scaleY(targetScale).setDuration(150L).start()
        } else {
            child.animate().cancel()
            child.scaleX = targetScale
            child.scaleY = targetScale
        }
        val hostLp = previewHost.layoutParams
        if (hostLp != null && hostLp.height != targetH) {
            hostLp.height = targetH
            previewHost.layoutParams = hostLp
        }
    }

    private fun confirmResetDefaults() {
        val box = ui.dialogContainer()
        val dlg = AlertDialog.Builder(ctx).setView(box).create()
        ui.put(box, ui.tv("Kh\u00F4i ph\u1EE5c m\u1EB7c \u0111\u1ECBnh?", Type.TITLE, Pal.DARK, bold = true))
        ui.put(
            box,
            ui.tv(
                "\u0110\u01B0a m\u00E0u s\u1EAFc, vi\u1EC1n, c\u1EE1 ch\u1EEF v\u00E0 hi\u1EC7u \u1EE9ng widget v\u1EC1 c\u1EA5u h\u00ECnh ban \u0111\u1EA7u. V\u1ECB tr\u00ED GPS v\u00E0 \u1EE9ng d\u1EE5ng li\u00EAn k\u1EBFt v\u1EABn \u0111\u01B0\u1EE3c gi\u1EEF nguy\u00EAn.",
                Type.BODY,
                Pal.BODY
            ),
            Space.SM
        )
        val btnRow = ui.row()
        btnRow.addView(
            ui.btn("H\u1EE7y", Pal.FIELD, Pal.SUB) { dlg.dismiss() },
            ui.params(0, ui.WRAP, weight = 1f, right = Space.SM)
        )
        btnRow.addView(
            ui.btn("Kh\u00F4i ph\u1EE5c", Pal.INDIGO, Color.WHITE) {
                dlg.dismiss()
                resetStyleDefaults()
            },
            ui.params(0, ui.WRAP, weight = 1f)
        )
        ui.put(box, btnRow, Space.LG)
        dlg.show()
        ui.styleDialogWindow(dlg, 0.88f, 380)
    }

    private fun resetStyleDefaults() {
        val prevReady = ready
        ready = false
        for ((k, defHex) in defaults) {
            colorValues[k] = defHex
            colorRefreshers[k]?.invoke()
        }
        for ((_, s) in sliders) {
            s.sb.progress = s.def - s.min
        }
        for ((k, pair) in checks) {
            if (k != "auto_gps") {
                pair.first.isChecked = pair.second
            }
        }
        for ((k, pair) in dropdowns) {
            if (k != "refresh_idx") {
                pair.first.setSelection(pair.second)
            }
        }
        ready = prevReady
        markDirty()
        renderPreview()
        ui.toast("\u0110\u00E3 kh\u00F4i ph\u1EE5c m\u1EB7c \u0111\u1ECBnh (b\u1EA5m L\u01B0u \u0111\u1EC3 \u00E1p d\u1EE5ng)")
    }

    private fun buildStickyHeader() {
        val topWrap = ui.col()
        topWrap.setBackgroundColor(Color.WHITE)

        // Compact single-row preview toolbar + collapsible live preview stage
        previewStageWrap = ui.col().apply {
            setBackgroundColor(Pal.BG)
            clipChildren = false
            clipToPadding = false
            setPadding(ui.dp(Space.MD), ui.dp(Space.SM), ui.dp(Space.MD), ui.dp(Space.SM))
        }

        val ctrlRow = ui.row()
        ctrlRow.gravity = Gravity.CENTER_VERTICAL

        val kindWrap = ui.row()
        kindWrap.background = ui.rect(Color.WHITE, Radius.PILL)
        kindWrap.setPadding(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(3))
        for (k in listOf("2x1", "4x1", "4x2")) {
            val btn = ui.tv(k, Type.CAPTION, Pal.SUB, bold = true, tabular = true)
            btn.gravity = Gravity.CENTER
            btn.maxLines = 1
            btn.minHeight = ui.dp(34)
            btn.setPadding(0, 0, 0, 0)
            btn.setOnClickListener {
                ui.hapticTick(btn)
                previewKind = k
                prefs.edit().putString("preview_kind", k).apply()
                if (previewHiddenManual) {
                    previewHiddenManual = false
                    previewAutoCompact = false
                }
                updateKindButtons()
                updatePreviewVisibilityAndScale(animate = false)
                renderPreview()
            }
            kindButtons[k] = btn
            kindWrap.addView(btn, ui.params(ui.dp(40), ui.dp(34)))
        }
        ctrlRow.addView(kindWrap, ui.params(ui.WRAP, ui.WRAP, right = 6))

        // Compact 3-mode cycling backdrop button (Color -> Dark -> Light) next to size toggle
        stageBgDot = View(ctx)
        stageBgBtn = FrameLayout(ctx).apply {
            background = ui.ripple(ui.rect(Color.WHITE, Radius.PILL), Radius.PILL)
            addView(stageBgDot, FrameLayout.LayoutParams(ui.dp(18), ui.dp(18), Gravity.CENTER))
            setOnClickListener {
                ui.hapticTick(this)
                cycleStageBackdropMode()
            }
        }
        updateStageBackdropButton(animatePop = false)
        ctrlRow.addView(stageBgBtn, ui.params(ui.dp(40), ui.dp(40)))

        ctrlRow.addView(View(ctx), ui.params(0, ui.dp(1), weight = 1f))

        // Compact icon toggle button for collapse/expand preview
        togglePreviewIcon = ui.iconView(R.drawable.ic_chevron_down, 18, Pal.SUB)
        togglePreviewBtn = FrameLayout(ctx).apply {
            addView(togglePreviewIcon, FrameLayout.LayoutParams(ui.dp(18), ui.dp(18), Gravity.CENTER))
            setOnClickListener {
                ui.hapticTick(this)
                if (previewHiddenManual) {
                    previewHiddenManual = false
                    previewAutoCompact = false
                } else if (previewAutoCompact) {
                    previewAutoCompact = false
                    scroll.smoothScrollTo(0, 0)
                } else {
                    previewHiddenManual = true
                }
                updatePreviewVisibilityAndScale(animate = true)
            }
        }
        ctrlRow.addView(togglePreviewBtn, ui.params(ui.dp(40), ui.dp(40), right = 6))

        // Compact reset button
        val resetBtn = ui.tv("\u21BA", Type.TITLE, Pal.SUB, bold = true).apply {
            gravity = Gravity.CENTER
            minWidth = ui.dp(40)
            minHeight = ui.dp(40)
            contentDescription = "Kh\u00F4i ph\u1EE5c m\u1EB7c \u0111\u1ECBnh"
            background = ui.ripple(ui.rect(Color.WHITE, Radius.PILL), Radius.PILL)
            setOnClickListener { confirmResetDefaults() }
        }
        ctrlRow.addView(resetBtn, ui.params(ui.dp(40), ui.dp(40)))

        previewStageWrap.addView(ctrlRow, ui.params(ui.MATCH, ui.WRAP))
        updateKindButtons()

        // Wallpaper preview stage frame (clean single-child height, zero scroll-jitter)
        previewFrame = FrameLayout(ctx).apply {
            clipChildren = false
            clipToPadding = false
            addView(previewHost, FrameLayout.LayoutParams(ui.MATCH, ui.WRAP, Gravity.CENTER))
            setOnClickListener {
                if (previewAutoCompact) {
                    ui.hapticTick(this)
                    previewAutoCompact = false
                    updatePreviewVisibilityAndScale(animate = true)
                }
            }
        }
        applyStageBackdrop(previewFrame)
        previewStageWrap.addView(previewFrame, ui.params(ui.MATCH, ui.WRAP, top = 6))
        updatePreviewVisibilityAndScale(animate = false)
        topWrap.addView(previewStageWrap, ui.params(ui.MATCH, ui.WRAP))

        val stageDiv = View(ctx)
        stageDiv.setBackgroundColor(Pal.DIVIDER)
        topWrap.addView(stageDiv, ui.params(ui.MATCH, ui.dp(1)))

        // Compact horizontal category chip bar
        val chipScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength(ui.dp(24))
        }
        val chipRow = ui.row()
        chipRow.setPadding(ui.dp(Space.MD), ui.dp(6), ui.dp(Space.MD), ui.dp(6))

        val labels = listOf(
            "M\u00E0u s\u1EAFc",
            "Vi\u1EC1n & K\u00EDnh",
            "C\u1EE1 ch\u1EEF & Bo",
            "Hi\u1EC7u \u1EE9ng",
            "Hi\u1EC3n th\u1ECB",
            "V\u1ECB tr\u00ED GPS"
        )
        for (i in labels.indices) {
            val chip = ui.tv(labels[i], Type.CAPTION, Pal.SUB, bold = true)
            chip.gravity = Gravity.CENTER
            chip.minHeight = ui.dp(36)
            chip.setPadding(ui.dp(14), ui.dp(6), ui.dp(14), ui.dp(6))
            chip.setOnClickListener {
                if (activeGroup != i) ui.hapticTick(chip)
                selectGroup(i)
            }
            groupChips.add(chip)
            chipRow.addView(
                chip,
                ui.params(ui.WRAP, ui.dp(36), right = if (i < labels.lastIndex) 6 else 0)
            )
        }
        chipScroll.addView(chipRow)
        topWrap.addView(chipScroll, ui.params(ui.MATCH, ui.WRAP))

        val div = View(ctx)
        div.setBackgroundColor(Pal.DIVIDER)
        topWrap.addView(div, ui.params(ui.MATCH, ui.dp(1)))
        rootWrap.addView(topWrap, ui.params(ui.MATCH, ui.WRAP))
    }

    private fun buildScrollPanels() {
        val body = ui.col().apply {
            clipChildren = false
            clipToPadding = false
        }
        val hPad = ui.dp(Space.MD)
        body.setPadding(hPad, ui.dp(10), hPad, ui.dp(Space.LG))

        val pColors = ui.col().also { buildColorGroup(it) }
        val pBorder = ui.col().also { buildBorderGroup(it) }
        val pSize = ui.col().also { buildSizeGroup(it) }
        val pFx = ui.col().also { buildFxGroup(it) }
        val pDisplay = ui.col().also { buildDisplayGroup(it) }
        val pGps = ui.col().also { buildGpsGroup(it) }

        groupPanels.addAll(listOf(pColors, pBorder, pSize, pFx, pDisplay, pGps))
        for (panel in groupPanels) {
            body.addView(panel, ui.params(ui.MATCH, ui.WRAP))
        }
        scroll.addView(body)
        scroll.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            if (previewHiddenManual) return@setOnScrollChangeListener
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastCompactToggleMs < 260L) return@setOnScrollChangeListener
            val child = scroll.getChildAt(0) ?: return@setOnScrollChangeListener
            val overflow = child.height - scroll.height
            val shrinkDelta = previewCompactShrinkDeltaPx()
            if (!previewAutoCompact &&
                shrinkDelta >= ui.dp(16) &&
                scrollY > ui.dp(32) &&
                overflow > shrinkDelta + ui.dp(64)
            ) {
                lastCompactToggleMs = now
                previewAutoCompact = true
                updatePreviewVisibilityAndScale(animate = true)
            } else if (previewAutoCompact && scrollY <= ui.dp(2)) {
                lastCompactToggleMs = now
                previewAutoCompact = false
                updatePreviewVisibilityAndScale(animate = true)
            }
        }
        rootWrap.addView(scroll, ui.params(ui.MATCH, 0, weight = 1f))
    }

    private fun buildStickySaveBar() {
        bottomBar = ui.col().apply {
            setBackgroundColor(Color.WHITE)
            visibility = View.GONE
        }

        val div = View(ctx)
        div.setBackgroundColor(Pal.BORDER)
        bottomBar.addView(div, ui.params(ui.MATCH, ui.dp(1)))

        val row = ui.row()
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(ui.dp(Space.MD), ui.dp(Space.SM), ui.dp(Space.MD), ui.dp(Space.SM))

        discardBtn = ui.btn("Ho\u00E0n t\u00E1c", Pal.FIELD, Pal.SUB) { discardChanges() }.apply {
            minHeight = ui.dp(44)
            minimumHeight = ui.dp(44)
            setPadding(ui.dp(14), ui.dp(Space.SM), ui.dp(14), ui.dp(Space.SM))
        }
        saveBtn = ui.btn("L\u01B0u & C\u1EADp nh\u1EADt", Pal.INDIGO) { save() }.apply {
            minHeight = ui.dp(44)
            minimumHeight = ui.dp(44)
            setPadding(ui.dp(16), ui.dp(Space.SM), ui.dp(16), ui.dp(Space.SM))
        }
        row.addView(discardBtn, ui.params(ui.WRAP, ui.WRAP, right = Space.SM))
        row.addView(saveBtn, ui.params(0, ui.WRAP, weight = 1f))

        bottomBar.addView(row, ui.params(ui.MATCH, ui.WRAP))
        rootWrap.addView(bottomBar, ui.params(ui.MATCH, ui.WRAP))
    }

    private fun selectGroup(idx: Int, animate: Boolean = true) {
        if (idx == activeGroup) return
        activeGroup = idx
        if (previewAutoCompact) {
            previewAutoCompact = false
            updatePreviewVisibilityAndScale(animate = false)
        }
        if (!showingSavedToastBar) {
            updateSaveBarUi()
        }

        for (i in groupPanels.indices) {
            val panel = groupPanels[i]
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

            val chip = groupChips[i]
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
        if (idx == 4) {
            loadInstalledAppsIfNeeded()
        }
    }

    private fun buildColorGroup(root: LinearLayout) {
        val c = panelCard(root)
        ui.put(c, ui.tv("Ph\u1ED1i m\u00E0u nhanh", Type.BODY, Pal.DARK, true))

        val prScroll = HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false }
        val prRow = ui.row()
        prRow.gravity = Gravity.CENTER_VERTICAL
        preset(
            prRow,
            listOf(
                Renderer.DEFAULT_BG1,
                Renderer.DEFAULT_BG2,
                Renderer.DEFAULT_CLOCK,
                Renderer.DEFAULT_TEMP,
                Renderer.DEFAULT_DATE
            ),
            liquidGlass = true
        )
        preset(prRow, listOf("#6EC1F2", "#3B82F6", "#0F172A", "#0F172A", "#0F172A"))
        preset(prRow, listOf("#FB923C", "#DB2777", "#FFFFFF", "#FEF08A", "#FFFFFF"))
        preset(prRow, listOf("#10B981", "#065F46", "#FFFFFF", "#FDE047", "#ECFDF5"))
        preset(prRow, listOf("#8B5CF6", "#312E81", "#FFFFFF", "#FDE047", "#E0E7FF"))
        preset(prRow, listOf("#0F172A", "#020617", "#FFFFFF", "#38BDF8", "#CBD5E1"))
        prScroll.addView(prRow)
        ui.put(c, prScroll, Space.SM)

        ui.put(c, ui.tv("T\u00F9y ch\u1EC9nh t\u1EEBng m\u00E0u", Type.CAPTION, Pal.INDIGO, true), Space.MD)
        colorPairRow(c, "col_bg1", "N\u1EC1n 1", "col_bg2", "N\u1EC1n 2")
        colorPairRow(c, "col_clock", "M\u00E0u gi\u1EDD", "col_temp", "Nhi\u1EC7t \u0111\u1ED9")
        colorPairRow(c, "col_date", "Ng\u00E0y & ch\u1EEF", "col_foot", "N\u1EC1n d\u1EA3i tu\u1EA7n")
        dropdown(
            c,
            "acc",
            "M\u00E0u nh\u1EA5n ng\u00E0y h\u00F4m nay (d\u1EA3i tu\u1EA7n)",
            Renderer.ACC_NAMES,
            0,
            dotColors = Renderer.ACC_COLORS.map { Color.parseColor(it) }
        )
    }

    private fun buildBorderGroup(root: LinearLayout) {
        val c = panelCard(root)
        ui.put(c, ui.tv("Vi\u1EC1n & Hi\u1EC7u \u1EE9ng Liquid Glass", Type.BODY, Pal.DARK, true))
        dropdown(
            c,
            "border_style",
            "Ki\u1EC3u vi\u1EC1n",
            listOf("Kh\u00F4ng vi\u1EC1n", "Vi\u1EC1n m\u1EA3nh", "Liquid Glass", "\u0110\u1ED5 b\u00F3ng"),
            Renderer.DEFAULT_BORDER_STYLE
        )
        ui.put(c, colorTile("col_border", "M\u00E0u vi\u1EC1n"), Space.SM)
        slider(c, "border_w", "\u0110\u1ED9 d\u00E0y vi\u1EC1n", 1, 8, Renderer.DEFAULT_BORDER_W, "dp")
        slider(c, "border_alpha", "\u0110\u1ED9 s\u00E1ng vi\u1EC1n", 0, 100, Renderer.DEFAULT_BORDER_ALPHA, "%")
        slider(c, "border_glow", "\u0110\u1ED9 \u0111\u1ED5 b\u00F3ng / ph\u1EA3n quang", 0, 100, Renderer.DEFAULT_BORDER_GLOW, "%")
    }

    private fun buildSizeGroup(root: LinearLayout) {
        val c = panelCard(root)
        ui.put(c, ui.tv("\u0110\u1ED9 \u0110\u1EADm, Bo G\u00F3c & C\u1EE1 Ch\u1EEF", Type.BODY, Pal.DARK, true))
        slider(c, "bgop", "\u0110\u1ED9 \u0111\u1EADm / trong su\u1ED1t n\u1EC1n", 0, 100, Renderer.DEFAULT_OPACITY, "%")
        slider(c, "foot_alpha", "\u0110\u1ED9 \u0111\u1EADm n\u1EC1n d\u1EA3i tu\u1EA7n", 0, 100, Renderer.DEFAULT_FOOT_ALPHA, "%")
        slider(c, "radius", "\u0110\u1ED9 bo g\u00F3c widget", 0, 40, Renderer.DEFAULT_RADIUS, "dp")
        ui.put(
            c,
            ui.tv(
                "Android/One UI t\u1EF1 bo t\u1ED1i thi\u1EC3u g\u00F3c widget, n\u00EAn gi\u00E1 tr\u1ECB qu\u00E1 nh\u1ECF s\u1EBD \u0111\u01B0\u1EE3c n\u00E2ng l\u00EAn m\u1EE9c an to\u00E0n \u0111\u1EC3 kh\u00F4ng m\u1EA5t vi\u1EC1n.",
                Type.CAPTION,
                Pal.MUTED
            ),
            Space.XS
        )
        slider(c, "clock_sp", "C\u1EE1 ch\u1EEF gi\u1EDD", 22, 70, 46, "sp")
        slider(c, "temp_sp", "C\u1EE1 ch\u1EEF nhi\u1EC7t \u0111\u1ED9", 16, 50, 34, "sp")
        slider(c, "date_sp", "C\u1EE1 ch\u1EEF ng\u00E0y th\u00E1ng", 9, 22, 15, "sp")
        slider(c, "scale", "T\u1EF7 l\u1EC7 c\u00E1c ch\u1EEF c\u00F2n l\u1EA1i", 80, 130, 100, "%")
    }

    private fun buildFxGroup(root: LinearLayout) {
        val c = panelCard(root)
        ui.put(c, ui.tv("Hi\u1EC7u \u1EE9ng Th\u1EDDi Ti\u1EBFt Tr\u00EAn Widget", Type.BODY, Pal.DARK, true))
        check(
            c,
            "fx_on",
            "B\u1EADt hi\u1EC7u \u1EE9ng (m\u01B0a r\u01A1i, tuy\u1EBFt r\u01A1i, m\u00E2y tr\u00F4i, s\u01B0\u01A1ng m\u00F9)",
            false
        )
        slider(c, "fx_alpha", "\u0110\u1ED9 \u0111\u1EADm hi\u1EC7u \u1EE9ng", 20, 100, 70, "%")
        slider(c, "fx_soft", "\u0110\u1ED9 m\u1EC1m vi\u1EC1n hi\u1EC7u \u1EE9ng", 0, 100, 50, "%")
        dropdown(c, "fx_demo", "Xem th\u1EED trong khung m\u00F4 ph\u1ECFng", Fx.NAMES, 0)
        ui.put(
            c,
            ui.tv(
                "Ch\u1EC9 ch\u1EA1y khi widget \u0111ang hi\u1EC7n tr\u00EAn m\u00E0n h\u00ECnh ch\u00EDnh; t\u1EAFt \u0111i n\u1EBFu mu\u1ED1n ti\u1EBFt ki\u1EC7m pin t\u1ED1i \u0111a.",
                Type.CAPTION,
                Pal.MUTED
            ),
            Space.SM
        )
    }

    private fun buildDisplayGroup(root: LinearLayout) {
        val c1 = panelCard(root)
        ui.put(c1, ui.tv("Th\u00F4ng Tin Hi\u1EC3n Th\u1ECB", Type.BODY, Pal.DARK, true))
        check(c1, "h24", "\u0110\u1ED3ng h\u1ED3 24 gi\u1EDD", true)
        check(c1, "show_lunar", "L\u1ECBch \u00E2m v\u00E0 Can Chi", true)
        check(c1, "show_week", "D\u1EA3i l\u1ECBch tu\u1EA7n", true)
        check(c1, "show_extra", "Ch\u1EC9 s\u1ED1 th\u1EDDi ti\u1EBFt (\u1EA9m, gi\u00F3, UV, AQI)", true)

        val c2 = panelCard(root)
        ui.put(c2, ui.tv("\u1EE8ng D\u1EE5ng M\u1EDF Khi Ch\u1EA1m Widget", Type.BODY, Pal.DARK, true))
        ui.put(
            c2,
            ui.tv(
                "Ch\u1EA1m v\u00E0o ng\u00E0y d\u01B0\u01A1ng / \u00E2m l\u1ECBch lu\u00F4n m\u1EDF Trang ch\u1EE7 L\u1ECBch. C\u00E1c v\u00F9ng kh\u00E1c \u0111\u1EC3 \"T\u1EF1 \u0111\u1ED9ng\" ph\u00F9 h\u1EE3p h\u1EA7u h\u1EBFt m\u00E1y.",
                Type.CAPTION,
                Pal.SUB
            ),
            Space.XS
        )
        appPicker(c2, "Ch\u1EA1m v\u00E0o gi\u1EDD \u2192 m\u1EDF:", "app_clock")
        appPicker(c2, "Ch\u1EA1m v\u00E0o th\u1EDDi ti\u1EBFt \u2192 m\u1EDF:", "app_weather")
        appPicker(c2, "Ch\u1EA1m v\u00E0o d\u1EA3i l\u1ECBch tu\u1EA7n (4x2) \u2192 m\u1EDF:", "app_calendar")
    }

    private fun buildGpsGroup(root: LinearLayout) {
        val c = panelCard(root)
        ui.put(c, ui.tv("V\u1ECB Tr\u00ED & T\u1EA7n Su\u1EA5t Th\u1EDDi Ti\u1EBFt", Type.BODY, Pal.DARK, true))
        check(
            c,
            "auto_gps",
            "T\u1EF1 \u0111\u1ED9ng l\u1EA5y v\u1ECB tr\u00ED GPS \u0111\u1EC3 c\u1EADp nh\u1EADt th\u1EDDi ti\u1EBFt",
            false
        )
        gpsBtn = ui.btn("L\u1EA5y v\u1ECB tr\u00ED hi\u1EC7n t\u1EA1i ngay", Pal.INDIGO) { fetchGps() }
        ui.put(c, gpsBtn, Space.SM)
        ui.put(
            c,
            ui.btn(
                "Cho ph\u00E9p c\u1EADp nh\u1EADt v\u1ECB tr\u00ED n\u1EC1n (Lu\u00F4n cho ph\u00E9p)",
                Pal.INDIGO_L,
                Pal.INDIGO
            ) { askBackground() },
            Space.SM
        )
        ui.put(
            c,
            ui.tv(
                "Ch\u1ECDn \"Lu\u00F4n cho ph\u00E9p\" \u0111\u1EC3 widget t\u1EF1 \u0111\u1ED5i th\u1EDDi ti\u1EBFt khi di chuy\u1EC3n. N\u1EBFu kh\u00F4ng, v\u1ECB tr\u00ED s\u1EBD c\u1EADp nh\u1EADt m\u1ED7i khi b\u1EA1n m\u1EDF app.",
                Type.CAPTION,
                Pal.MUTED
            ),
            Space.SM
        )

        val locWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, ct: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, bf: Int, ct: Int) {}
            override fun afterTextChanged(s: Editable?) {
                markDirty()
            }
        }
        nameEdit = ui.input(prefs.getString("name", Weather.DEFAULT_NAME) ?: Weather.DEFAULT_NAME, false).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            addTextChangedListener(locWatcher)
        }
        latEdit = ui.input(prefs.getString("lat", Weather.DEFAULT_LAT) ?: Weather.DEFAULT_LAT, false).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
            fontFeatureSettings = "tnum"
            addTextChangedListener(locWatcher)
        }
        lonEdit = ui.input(prefs.getString("lon", Weather.DEFAULT_LON) ?: Weather.DEFAULT_LON, false).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
            fontFeatureSettings = "tnum"
            addTextChangedListener(locWatcher)
        }

        ui.put(c, ui.tv("T\u00EAn \u0111\u1ECBa \u0111i\u1EC3m", Type.CAPTION, Pal.SUB), Space.MD)
        ui.put(c, nameEdit, Space.XS)

        val coordRow = ui.row()
        val latCol = ui.col().apply {
            addView(ui.tv("V\u0129 \u0111\u1ED9 (Lat)", Type.CAPTION, Pal.SUB))
            addView(latEdit, ui.params(ui.MATCH, ui.WRAP, top = Space.XS))
        }
        val lonCol = ui.col().apply {
            addView(ui.tv("Kinh \u0111\u1ED9 (Lon)", Type.CAPTION, Pal.SUB))
            addView(lonEdit, ui.params(ui.MATCH, ui.WRAP, top = Space.XS))
        }
        coordRow.addView(latCol, ui.params(0, ui.WRAP, 1f, right = Space.SM))
        coordRow.addView(lonCol, ui.params(0, ui.WRAP, 1f))
        ui.put(c, coordRow, Space.SM)

        dropdown(c, "refresh_idx", "T\u1EA7n su\u1EA5t c\u1EADp nh\u1EADt widget", Weather.REFRESH_NAMES, Weather.DEFAULT_REFRESH_IDX)
        ui.put(
            c,
            ui.tv(
                "L\u1ECBch tu\u1EA7n v\u00E0 ng\u00E0y \u00E2m/d\u01B0\u01A1ng lu\u00F4n t\u1EF1 l\u1EADt qua n\u1EEDa \u0111\u00EAm v\u00E0 d\u1EF1 ph\u00F2ng m\u1ED7i 30 ph\u00FAt. Ch\u1EBF \u0111\u1ED9 Auto d\u00F9ng l\u1ECBch m\u1EB7c \u0111\u1ECBnh c\u1EE7a h\u1EC7 th\u1ED1ng.",
                Type.CAPTION,
                Pal.MUTED
            ),
            Space.XS
        )

        buildBatteryCard(root)
    }

    private fun buildBatteryCard(parent: LinearLayout) {
        val card = ui.col()
        card.background = ui.rect(Pal.AMBER_L, Radius.LG, Pal.AMBER_B, 1)
        val p = ui.dp(Space.LG)
        card.setPadding(p, p, p, p)
        ui.put(
            card,
            ui.tv(
                "Gi\u1EEF widget c\u1EADp nh\u1EADt \u1ED5n \u0111\u1ECBnh",
                Type.BODY,
                Pal.AMBER,
                true
            )
        )
        ui.put(
            card,
            ui.tv(
                "M\u1ED9t s\u1ED1 m\u00E1y (Realme, OPPO, Xiaomi, vivo...) hay \u0111\u00F3ng b\u0103ng app n\u1EC1n l\u00E0m l\u1ECBch tu\u1EA7n kh\u00F4ng nh\u1EA3y qua ng\u00E0y m\u1EDBi. H\u00E3y b\u1EADt \"Cho ph\u00E9p ch\u1EA1y n\u1EC1n\" v\u00E0 \"T\u1EF1 kh\u1EDFi ch\u1EA1y\" (Kh\u00F4ng h\u1EA1n ch\u1EBF pin) trong C\u00E0i \u0111\u1EB7t \u1EE9ng d\u1EE5ng.",
                Type.CAPTION,
                Pal.BODY
            ),
            Space.XS
        )
        val openBtn = ui.btn(
            "M\u1EDF c\u00E0i \u0111\u1EB7t pin & ch\u1EA1y n\u1EC1n",
            Pal.AMBER,
            Color.WHITE
        ) {
            BaseWidget.openAppSettings(ctx)
        }.apply {
            minimumHeight = ui.dp(Space.TOUCH_MIN)
        }
        ui.put(card, openBtn, Space.SM)
        batteryCard = card
        parent.addView(card, ui.params(ui.MATCH, ui.WRAP, bottom = Space.MD))
        refreshBatteryCard()
    }

    fun refreshBatteryCard() {
        if (!::batteryCard.isInitialized) return
        val ignoring = BaseWidget.isIgnoringBatteryOptimizations(ctx)
        batteryCard.visibility = if (ignoring) View.GONE else View.VISIBLE
    }

    private fun panelCard(parent: LinearLayout): LinearLayout {
        val c = ui.col()
        c.background = ui.rect(Pal.CARD, Radius.LG)
        val p = ui.dp(Space.LG)
        c.setPadding(p, p, p, p)
        ui.applyCardElevation(c, 1)
        parent.addView(c, ui.params(ui.MATCH, ui.WRAP, bottom = Space.MD))
        return c
    }

    private fun colorPairRow(
        c: LinearLayout,
        keyA: String,
        labelA: String,
        keyB: String,
        labelB: String
    ) {
        val row = ui.row()
        row.addView(colorTile(keyA, labelA), ui.params(0, ui.WRAP, weight = 1f, right = Space.SM))
        row.addView(colorTile(keyB, labelB), ui.params(0, ui.WRAP, weight = 1f))
        ui.put(c, row, Space.SM)
    }

    private fun colorTile(key: String, label: String): View {
        val init = prefs.getString(key, defaults[key]) ?: (defaults[key] ?: "#FFFFFF")
        colorValues[key] = init

        val tile = ui.row().apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = ui.dp(48)
            setPadding(ui.dp(10), ui.dp(Space.SM), ui.dp(10), ui.dp(Space.SM))
            background = ui.ripple(ui.rect(Pal.FIELD, Radius.SM, Pal.BORDER, 1), Radius.SM)
        }

        val sw = View(ctx)
        val txtCol = ui.col()
        val lblTv = ui.tv(label, Type.CAPTION, Pal.BODY, bold = true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val codeTv = ui.tv(init, Type.MICRO, Pal.SUB, tabular = true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        txtCol.addView(lblTv, ui.params(ui.MATCH, ui.WRAP))
        txtCol.addView(codeTv, ui.params(ui.MATCH, ui.WRAP, top = 1))

        val refresh = {
            val cur = colorValues[key] ?: (defaults[key] ?: "#FFFFFF")
            codeTv.text = cur
            sw.background = ui.rect(
                Renderer.hexColor(cur, 0xFF888888.toInt()),
                Radius.XS,
                Pal.BORDER,
                1
            )
        }
        refresh()
        colorRefreshers[key] = refresh

        tile.addView(sw, ui.params(ui.dp(26), ui.dp(26), right = Space.SM))
        tile.addView(txtCol, ui.params(0, ui.WRAP, weight = 1f))
        tile.setOnClickListener { pickColor(label, key) }
        return tile
    }

    private fun pickColor(title: String, key: String) {
        val cur = colorValues[key] ?: (defaults[key] ?: "#FFFFFF")
        ColorPickerDialog.show(ui, prefs, title, cur, palette) { chosen ->
            colorValues[key] = chosen
            colorRefreshers[key]?.invoke()
            markDirty()
            renderPreview()
        }
    }

    private fun slider(
        c: LinearLayout,
        key: String,
        label: String,
        min: Int,
        max: Int,
        def: Int,
        unit: String
    ) {
        val cur = prefs.getInt(key, def).coerceIn(min, max)
        val row = ui.row()
        row.gravity = Gravity.CENTER_VERTICAL
        val lblTv = ui.tv(label, Type.CAPTION, Pal.SUB)
        val valTv = ui.tv("$cur$unit", Type.CAPTION, Pal.INDIGO, true, tabular = true).apply {
            minWidth = ui.dp(46)
            gravity = Gravity.END
        }
        row.addView(lblTv, ui.params(0, ui.WRAP, weight = 1f))
        row.addView(valTv, ui.params(ui.WRAP, ui.WRAP))

        val sb = ui.seekBar(max - min, cur - min).apply {
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                    valTv.text = "${min + p}$unit"
                    if (u) markDirty()
                    schedulePreviewRender()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        sliders[key] = Slider(min, def, sb)
        ui.put(c, row, Space.MD)
        ui.put(c, sb, Space.XS)
    }

    private fun check(c: LinearLayout, key: String, label: String, def: Boolean) {
        val cb = ui.checkbox(label, prefs.getBoolean(key, def)).apply {
            setOnCheckedChangeListener { _, _ ->
                markDirty()
                renderPreview()
            }
        }
        checks[key] = Pair(cb, def)
        ui.put(c, cb, Space.XS)
    }

    private fun dropdown(
        c: LinearLayout,
        key: String,
        label: String,
        items: List<String>,
        def: Int,
        dotColors: List<Int>? = null
    ) {
        ui.put(c, ui.tv(label, Type.CAPTION, Pal.SUB), Space.MD)
        val dd = ui.dropdown(items, title = label, dotColors = dotColors)
        dd.setSelection(prefs.getInt(key, def).coerceIn(0, items.size - 1))
        dd.onItemSelected = {
            markDirty()
            renderPreview()
        }
        dropdowns[key] = Pair(dd, def)
        ui.put(c, dd, Space.XS)
    }

    private fun appPicker(c: LinearLayout, label: String, key: String) {
        ui.put(c, ui.tv(label, Type.CAPTION, Pal.SUB), Space.MD)
        val saved = prefs.getString(key, "") ?: ""
        val placeholder = if (saved.isNotEmpty()) {
            "\u0110ang t\u1EA3i danh s\u00E1ch\u2026"
        } else {
            autoAppLabel
        }
        val dd = ui.dropdown(listOf(placeholder), title = label, searchable = true)
        dd.onItemSelected = {
            if (appsLoaded) markDirty()
        }
        appPickerDropdowns[key] = dd
        ui.put(c, dd, Space.XS)
    }

    // Query PackageManager once on a worker thread and share results across all 3 app pickers
    private fun loadInstalledAppsIfNeeded() {
        if (appsLoaded || appsLoading || appPickerDropdowns.isEmpty()) return
        appsLoading = true
        val appCtx = ctx.applicationContext
        Thread {
            val apps = try {
                Links.launcherApps(appCtx)
            } catch (_: Throwable) {
                emptyList()
            }
            val names = listOf(autoAppLabel) + apps.map { it.first }
            mainHandler.post {
                appsLoading = false
                val act = ctx as? android.app.Activity
                if (act != null && (act.isFinishing || act.isDestroyed)) return@post
                for ((key, dd) in appPickerDropdowns) {
                    val saved = prefs.getString(key, "") ?: ""
                    val idx = apps.indexOfFirst { it.second == saved }
                    dd.setOptions(names, if (idx >= 0) idx + 1 else 0)
                    pickers[key] = Pair(dd, apps)
                }
                appsLoaded = true
            }
        }.start()
    }

    private fun preset(row: LinearLayout, cols: List<String>, liquidGlass: Boolean = false) {
        val swatchColors = if (liquidGlass) {
            intArrayOf(Color.WHITE, Color.parseColor("#DCE8F7"))
        } else {
            intArrayOf(Color.parseColor(cols[0]), Color.parseColor(cols[1]))
        }
        val g = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            swatchColors
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(ui.dp(2), if (liquidGlass) Color.parseColor("#CBD5E1") else Pal.BORDER)
        }
        val v = View(ctx)
        v.background = ui.rippleOval(g)
        v.setOnClickListener {
            ui.hapticTick(v)
            val prevReady = ready
            ready = false
            val keys = listOf("col_bg1", "col_bg2", "col_clock", "col_temp", "col_date")
            for (i in keys.indices) {
                colorValues[keys[i]] = cols[i]
                colorRefreshers[keys[i]]?.invoke()
            }
            if (liquidGlass) {
                colorValues["col_border"] = Renderer.DEFAULT_BORDER
                colorRefreshers["col_border"]?.invoke()
                colorValues["col_foot"] = Renderer.DEFAULT_FOOT
                colorRefreshers["col_foot"]?.invoke()
                dropdowns["border_style"]?.first?.setSelection(Renderer.DEFAULT_BORDER_STYLE)
                sliders["bgop"]?.let { it.sb.progress = (Renderer.DEFAULT_OPACITY - it.min).coerceIn(0, it.sb.max) }
                sliders["foot_alpha"]?.let { it.sb.progress = (Renderer.DEFAULT_FOOT_ALPHA - it.min).coerceIn(0, it.sb.max) }
                sliders["radius"]?.let { it.sb.progress = (Renderer.DEFAULT_RADIUS - it.min).coerceIn(0, it.sb.max) }
                sliders["border_w"]?.let { it.sb.progress = (Renderer.DEFAULT_BORDER_W - it.min).coerceIn(0, it.sb.max) }
                sliders["border_alpha"]?.let { it.sb.progress = (Renderer.DEFAULT_BORDER_ALPHA - it.min).coerceIn(0, it.sb.max) }
                sliders["border_glow"]?.let { it.sb.progress = (Renderer.DEFAULT_BORDER_GLOW - it.min).coerceIn(0, it.sb.max) }
            }
            ready = prevReady
            markDirty()
            renderPreview()
        }
        row.addView(v, ui.params(ui.dp(Space.TOUCH_MIN), ui.dp(Space.TOUCH_MIN), right = Space.SM))
    }

    private fun hex(key: String): Int {
        val d = defaults[key] ?: "#FFFFFF"
        val raw = colorValues[key]
        return Renderer.hexColor(raw, Color.parseColor(d))
    }

    private fun sv(key: String, def: Int): Int = sliders[key]?.value() ?: def

    private fun chk(key: String, def: Boolean): Boolean = checks[key]?.first?.isChecked ?: def

    private fun ddVal(key: String, def: Int): Int = dropdowns[key]?.first?.selectedItemPosition ?: def

    private fun styleNow(): Renderer.Style = Renderer.Style(
        bg1 = hex("col_bg1"),
        bg2 = hex("col_bg2"),
        clock = hex("col_clock"),
        temp = hex("col_temp"),
        text = hex("col_date"),
        opacity = sv("bgop", Renderer.DEFAULT_OPACITY),
        radius = max(sv("radius", Renderer.DEFAULT_RADIUS), Renderer.minRadiusDp(ctx)),
        borderStyle = ddVal("border_style", Renderer.DEFAULT_BORDER_STYLE),
        borderW = sv("border_w", Renderer.DEFAULT_BORDER_W),
        borderColor = hex("col_border"),
        borderAlpha = sv("border_alpha", Renderer.DEFAULT_BORDER_ALPHA),
        glow = sv("border_glow", Renderer.DEFAULT_BORDER_GLOW),
        clockSp = sv("clock_sp", 46),
        tempSp = sv("temp_sp", 34),
        dateSp = sv("date_sp", 15),
        scale = sv("scale", 100),
        footColor = hex("col_foot"),
        footAlpha = sv("foot_alpha", Renderer.DEFAULT_FOOT_ALPHA)
    )

    private fun previewOptionsNow(): Renderer.PreviewOptions {
        val locName = if (::nameEdit.isInitialized) {
            nameEdit.text.toString().trim().ifEmpty { Weather.DEFAULT_NAME }
        } else {
            prefs.getString("name", Weather.DEFAULT_NAME) ?: Weather.DEFAULT_NAME
        }
        val demoOverride = Fx.demoKind(ddVal("fx_demo", 0))
        return Renderer.PreviewOptions(
            style = styleNow(),
            accIdx = ddVal("acc", 0),
            h24 = chk("h24", true),
            showLunar = chk("show_lunar", true),
            showWeek = chk("show_week", true),
            showExtra = chk("show_extra", true),
            locName = locName,
            fxOn = chk("fx_on", false),
            fxKindOverride = demoOverride,
            fxAlpha = sv("fx_alpha", 70),
            fxSoft = sv("fx_soft", 50)
        )
    }

    private fun previewSizeDp(kind: String, maxWidthDp: Float): Pair<Int, Int> {
        val bw = if (kind == "2x1") {
            (maxWidthDp * 0.54f).coerceIn(160f, 192f)
        } else {
            maxWidthDp
        }
        val bh = when (kind) {
            "4x2" -> (bw * 0.52f).coerceIn(170f, 186f)
            "4x1" -> max(82f, bw * 0.25f)
            else -> max(82f, bw * 0.48f)
        }
        return Pair(bw.toInt(), bh.toInt())
    }

    private fun mountLiveWidget(host: FrameLayout, kind: String, opts: Renderer.PreviewOptions) {
        val dm = ctx.resources.displayMetrics
        val d = dm.density
        val maxWDp = min(332f, dm.widthPixels / d - 48f)
        val (wDp, hDp) = previewSizeDp(kind, maxWDp)
        val wPx = ui.dp(wDp)
        val hPx = ui.dp(hDp)

        host.removeAllViews()
        val widgetView = Renderer.buildPreviewView(ctx, kind, opts, host, wPx, hPx)
        host.addView(widgetView, FrameLayout.LayoutParams(wPx, hPx, Gravity.CENTER))
        if (host === previewHost) {
            lastBaseW = wPx
            lastBaseH = hPx
            applyPreviewScale(animate = false)
        }
    }

    private fun updateKindButtons() {
        for ((k, b) in kindButtons) {
            val sel = k == previewKind
            b.setTextColor(if (sel) Color.WHITE else Pal.SUB)
            b.background = if (sel) ui.rect(Pal.INDIGO, Radius.PILL) else null
        }
        onPreviewKindChanged()
    }

    private fun schedulePreviewRender() {
        if (!ready) return
        previewRenderRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            previewRenderRunnable = null
            renderPreview()
        }
        previewRenderRunnable = r
        mainHandler.postDelayed(r, 60L)
    }

    private fun renderPreview() {
        if (!ready) return
        val opts = previewOptionsNow()
        mountLiveWidget(previewHost, previewKind, opts)
    }

    private fun save(): Boolean {
        val rawLat = latEdit.text.toString().trim()
        val rawLon = lonEdit.text.toString().trim()
        val parsedLat = if (rawLat.isEmpty()) Weather.DEFAULT_LAT.toDouble() else Weather.parseCoord(rawLat, -90.0, 90.0)
        val parsedLon = if (rawLon.isEmpty()) Weather.DEFAULT_LON.toDouble() else Weather.parseCoord(rawLon, -180.0, 180.0)
        if (parsedLat == null || parsedLon == null) {
            ui.toast("V\u0129 \u0111\u1ED9 (-90..90) ho\u1EB7c kinh \u0111\u1ED9 (-180..180) kh\u00F4ng h\u1EE3p l\u1EC7")
            return false
        }
        val nextName = nameEdit.text.toString().trim().ifEmpty { Weather.DEFAULT_NAME }
        val nextLat = Gps.fmt(parsedLat)
        val nextLon = Gps.fmt(parsedLon)
        val locChanged = nextName != prefs.getString("name", Weather.DEFAULT_NAME) ||
            nextLat != prefs.getString("lat", Weather.DEFAULT_LAT) ||
            nextLon != prefs.getString("lon", Weather.DEFAULT_LON)

        val ed = prefs.edit()
        for ((k, v) in colorValues) {
            ed.putString(k, v.trim())
        }
        for ((k, s) in sliders) {
            ed.putInt(k, s.value())
        }
        for ((k, pair) in checks) {
            ed.putBoolean(k, pair.first.isChecked)
        }
        for ((k, pair) in dropdowns) {
            ed.putInt(k, pair.first.selectedItemPosition)
        }
        ed.putString("name", nextName)
        ed.putString("lat", nextLat)
        ed.putString("lon", nextLon)
        if (locChanged) {
            ed.putLong("last", 0L)
        }
        for ((k, pair) in pickers) {
            val pos = pair.first.selectedItemPosition
            ed.putString(k, if (pos > 0) pair.second[pos - 1].second else "")
        }
        ed.apply()
        val prevReady = ready
        ready = false
        try {
            latEdit.setText(nextLat)
            lonEdit.setText(nextLon)
        } finally {
            ready = prevReady
        }
        val appCtx = ctx.applicationContext
        Thread {
            Weather.schedule(appCtx, forceReset = true)
            if (locChanged) {
                try {
                    Weather.fetch(appCtx, force = true)
                } catch (_: Throwable) {
                }
            }
            Renderer.updateAll(appCtx, refreshPreviews = true)
        }.start()

        dirty = false
        showingSavedToastBar = true
        bottomBar.visibility = View.VISIBLE
        discardBtn.visibility = View.GONE
        ui.hapticTick(saveBtn)

        // Peak-End feedback directly on the primary CTA button, then auto-hide bar
        resetSaveBtnRunnable?.let { mainHandler.removeCallbacks(it) }
        saveBtn.text = "\u2713 \u0110\u00E3 l\u01B0u & c\u1EADp nh\u1EADt Widget"
        saveBtn.background = ui.ripple(ui.rect(Pal.GREEN, Radius.SM), Radius.SM, Pal.RIPPLE_LIGHT)
        val reset = Runnable {
            showingSavedToastBar = false
            updateSaveBarUi()
        }
        resetSaveBtnRunnable = reset
        mainHandler.postDelayed(reset, 1400L)
        return true
    }

    private fun pin(cls: Class<*>) {
        if (dirty && !save()) {
            return
        }
        val mgr = AppWidgetManager.getInstance(ctx)
        if (mgr.isRequestPinAppWidgetSupported) {
            val provider = ComponentName(ctx, cls)
            val kind = kindForClass(cls)
            val previewRv = Renderer.buildPinPreview(ctx, kind, previewOptionsNow())
            if (Build.VERSION.SDK_INT >= 35) {
                try {
                    mgr.setWidgetPreview(
                        provider,
                        AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                        previewRv
                    )
                } catch (_: Throwable) {
                }
            }
            val extras = Bundle().apply {
                putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, previewRv)
            }
            mgr.requestPinAppWidget(provider, extras, null)
        } else {
            val appName = ctx.getString(R.string.app_name)
            ui.toast("Launcher ch\u01B0a h\u1ED7 tr\u1EE3 th\u00EAm tr\u1EF1c ti\u1EBFp. H\u00E3y nh\u1EA5n gi\u1EEF m\u00E0n h\u00ECnh ch\u00EDnh \u2192 Ti\u1EC7n \u00EDch \u2192 $appName.")
        }
    }

    private fun setGpsLoading(loading: Boolean) {
        gpsLoading = loading
        if (!::gpsBtn.isInitialized) return
        gpsBtn.isEnabled = !loading
        gpsBtn.alpha = if (loading) 0.65f else 1f
        gpsBtn.text = if (loading) {
            "\u0110ang \u0111\u1ECBnh v\u1ECB\u2026"
        } else {
            "L\u1EA5y v\u1ECB tr\u00ED hi\u1EC7n t\u1EA1i ngay"
        }
    }

    private fun fetchGps() {
        if (gpsLoading) return
        askPerms(
            arrayOf(
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.ACCESS_FINE_LOCATION"
            )
        ) {
            if (!Gps.hasForeground(ctx)) {
                ui.toast("Ch\u01B0a \u0111\u01B0\u1EE3c c\u1EA5p quy\u1EC1n v\u1ECB tr\u00ED")
                return@askPerms
            }
            setGpsLoading(true)
            Gps.current(ctx) { loc ->
                if (loc == null) {
                    setGpsLoading(false)
                    ui.toast("Kh\u00F4ng l\u1EA5y \u0111\u01B0\u1EE3c v\u1ECB tr\u00ED. H\u00E3y b\u1EADt V\u1ECB tr\u00ED (GPS) trong c\u00E0i \u0111\u1EB7t m\u00E1y.")
                    return@current
                }
                val appCtx = ctx.applicationContext
                Thread {
                    Gps.applyLocation(appCtx, loc, true)
                    try {
                        Weather.fetch(appCtx, force = true)
                    } catch (_: Throwable) {
                    }
                    Renderer.updateAll(appCtx)
                    mainHandler.post {
                        reloadLocation()
                        setGpsLoading(false)
                        ui.toast("\u0110\u00E3 c\u1EADp nh\u1EADt th\u1EDDi ti\u1EBFt theo v\u1ECB tr\u00ED hi\u1EC7n t\u1EA1i")
                    }
                }.start()
            }
        }
    }

    private fun askBackground() {
        askPerms(
            arrayOf(
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.ACCESS_FINE_LOCATION"
            )
        ) {
            if (!Gps.hasForeground(ctx)) {
                ui.toast("C\u1EA7n c\u1EA5p quy\u1EC1n v\u1ECB tr\u00ED tr\u01B0\u1EDBc")
                return@askPerms
            }
            if (Build.VERSION.SDK_INT >= 29) {
                askPerms(arrayOf("android.permission.ACCESS_BACKGROUND_LOCATION")) {
                    if (Gps.hasBackground(ctx)) {
                        ui.toast("\u0110\u00E3 cho ph\u00E9p c\u1EADp nh\u1EADt v\u1ECB tr\u00ED n\u1EC1n")
                    } else {
                        val appName = ctx.getString(R.string.app_name)
                        ui.toast("H\u00E3y v\u00E0o C\u00E0i \u0111\u1EB7t > \u1EE8ng d\u1EE5ng > $appName > Quy\u1EC1n > V\u1ECB tr\u00ED > ch\u1ECDn \"Lu\u00F4n cho ph\u00E9p\"")
                    }
                }
            } else {
                ui.toast("Thi\u1EBFt b\u1ECB n\u00E0y kh\u00F4ng c\u1EA7n c\u1EA5p quy\u1EC1n n\u1EC1n")
            }
        }
    }
}
