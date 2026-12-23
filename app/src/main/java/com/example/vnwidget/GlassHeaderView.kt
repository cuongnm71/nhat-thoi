package com.example.vnwidget

import android.graphics.Color
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

class GlassHeaderView(private val ui: Ui) : LinearLayout(ui.ctx) {
    private val titleWrap: LinearLayout
    private val titleTv: TextView
    private val subTv: TextView
    private val actionWrap: LinearLayout
    private val subBarSlot: FrameLayout

    private var topInsetPx: Int = 0
    private var isScrolled: Boolean = false
    var onSurfaceColorChanged: ((Int) -> Unit)? = null

    init {
        orientation = VERTICAL
        setBackgroundColor(Pal.BG)

        val topRow = ui.row().apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = ui.dp(64)
            setPadding(ui.dp(Space.LG), ui.dp(6), ui.dp(Space.LG), ui.dp(6))
        }

        titleWrap = ui.col().apply {
            minimumHeight = ui.dp(40)
            gravity = Gravity.CENTER_VERTICAL
        }
        titleTv = ui.tv("", 22f, Pal.DARK, bold = true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
        }
        subTv = ui.tv("", Type.CAPTION, Pal.SUB).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            visibility = View.GONE
        }
        titleWrap.addView(titleTv, ui.params(ui.MATCH, ui.WRAP))
        titleWrap.addView(subTv, ui.params(ui.MATCH, ui.WRAP, top = 2))
        topRow.addView(titleWrap, ui.params(0, ui.WRAP, weight = 1f, right = Space.SM))

        actionWrap = ui.row().apply {
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(actionWrap, ui.params(ui.WRAP, ui.WRAP))
        addView(topRow, ui.params(ui.MATCH, ui.WRAP))

        subBarSlot = FrameLayout(ui.ctx).apply {
            visibility = View.GONE
        }
        addView(subBarSlot, ui.params(ui.MATCH, ui.WRAP))
    }

    fun setTopInset(insetPx: Int) {
        if (topInsetPx == insetPx) return
        topInsetPx = insetPx
        setPadding(0, topInsetPx, 0, 0)
    }

    fun setHeader(title: String, subtitle: String = "", onTitleClick: (() -> Unit)? = null) {
        titleTv.text = title
        if (subtitle.isBlank()) {
            subTv.visibility = View.GONE
        } else {
            subTv.visibility = View.VISIBLE
            subTv.text = subtitle
        }
        if (onTitleClick != null) {
            titleWrap.isClickable = true
            titleWrap.background = ui.ripple(null, Radius.SM)
            titleWrap.setOnClickListener {
                ui.hapticTick(titleWrap)
                onTitleClick()
            }
        } else {
            titleWrap.isClickable = false
            titleWrap.background = null
            titleWrap.setOnClickListener(null)
        }
    }

    fun setAction(label: String?, filled: Boolean = false, onClick: (() -> Unit)? = null) {
        actionWrap.removeAllViews()
        if (label.isNullOrBlank() || onClick == null) return
        val bg = if (filled) Pal.INDIGO else Pal.INDIGO_L
        val fg = if (filled) Color.WHITE else Pal.ON_PRIMARY_CONTAINER
        val rippleCol = if (filled) Color.parseColor("#3DFFFFFF") else Pal.INDIGO_15
        val btn = ui.tv(label, Type.CAPTION, fg, bold = true, center = true).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            minimumHeight = ui.dp(48)
            minHeight = ui.dp(48)
            setPadding(ui.dp(14), ui.dp(6), ui.dp(14), ui.dp(6))
            background = ui.ripple(ui.rect(bg, Radius.PILL), Radius.PILL, rippleCol)
            setOnClickListener {
                ui.hapticTick(this)
                onClick()
            }
        }
        actionWrap.addView(btn, ui.params(ui.WRAP, ui.dp(48)))
    }

    fun setSubBar(view: View?) {
        subBarSlot.removeAllViews()
        if (view == null) {
            subBarSlot.visibility = View.GONE
            return
        }
        (view.parent as? ViewGroup)?.removeView(view)
        subBarSlot.addView(view, FrameLayout.LayoutParams(ui.MATCH, ui.WRAP))
        subBarSlot.visibility = View.VISIBLE
    }

    fun onScrollChanged(scrollY: Int) {
        val scrolled = scrollY > ui.dp(4)
        if (scrolled != isScrolled) {
            isScrolled = scrolled
            val col = if (scrolled) Pal.SURFACE_CONTAINER else Pal.BG
            setBackgroundColor(col)
            onSurfaceColorChanged?.invoke(col)
        }
    }

    fun currentSurfaceColor(): Int = if (isScrolled) Pal.SURFACE_CONTAINER else Pal.BG
}
