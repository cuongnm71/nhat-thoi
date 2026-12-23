package com.example.vnwidget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class CompassView(ctx: Context) : View(ctx) {
    private class Sector(
        val dirCode: String,
        val dirFull: String,
        var starName: String = "",
        var good: Boolean = true,
        var topGood: Boolean = false
    )

    private val sectors = listOf(
        Sector("B", "B\u1EAFc"),
        Sector("\u0110B", "\u0110\u00F4ng B\u1EAFc"),
        Sector("\u0110", "\u0110\u00F4ng"),
        Sector("\u0110N", "\u0110\u00F4ng Nam"),
        Sector("N", "Nam"),
        Sector("TN", "T\u00E2y Nam"),
        Sector("T", "T\u00E2y"),
        Sector("TB", "T\u00E2y B\u1EAFc")
    )

    private val starNames = listOf(
        "Sinh Kh\u00ED",
        "Thi\u00EAn Y",
        "Di\u00EAn Ni\u00EAn",
        "Ph\u1EE5c V\u1ECB",
        "Tuy\u1EC7t M\u1EC7nh",
        "Ng\u0169 Qu\u1EF7",
        "L\u1EE5c S\u00E1t",
        "H\u1ECDa H\u1EA1i"
    )

    private var centerTitle: String = ""
    private var centerSub: String = ""

    private val d = ctx.resources.displayMetrics.density
    private val rect = RectF()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * d
    }
    private val dirPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 11f * d
    }
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 11f * d
    }
    private val centerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = Pal.INDIGO_D
        textSize = 16f * d
    }
    private val centerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Pal.SUB
        textSize = 11f * d
    }

    fun setData(cungName: String, groupName: String, directions: Array<String>) {
        centerTitle = cungName
        centerSub = groupName
        for (s in sectors) {
            val idx = directions.indexOf(s.dirFull)
            if (idx in 0..7) {
                s.starName = starNames[idx]
                s.good = idx < 4
                s.topGood = idx == 0
            } else {
                s.starName = ""
                s.good = true
                s.topGood = false
            }
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val availW = MeasureSpec.getSize(widthMeasureSpec)
        val size = min(availW, (288f * d).toInt()).coerceAtLeast((220f * d).toInt())
        setMeasuredDimension(size, size)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val outerR = min(cx, cy) - 22f * d
        val innerR = outerR * 0.38f
        val labelR = (outerR + innerR) * 0.52f
        val dirR = outerR + 13f * d

        rect.set(cx - outerR, cy - outerR, cx + outerR, cy + outerR)

        for (i in sectors.indices) {
            val s = sectors[i]
            val startAngle = -112.5f + i * 45f
            val midRad = Math.toRadians((-90.0 + i * 45.0))

            fillPaint.color = when {
                s.topGood -> Color.parseColor("#BBF7D0")
                s.good -> Color.parseColor("#DCFCE7")
                else -> Color.parseColor("#FFE4E6")
            }
            canvas.drawArc(rect, startAngle, 45f, true, fillPaint)

            strokePaint.color = Color.WHITE
            strokePaint.strokeWidth = 2f * d
            canvas.drawArc(rect, startAngle, 45f, true, strokePaint)

            // Direction code on outer ring
            val dx = cx + (dirR * cos(midRad)).toFloat()
            val dy = cy + (dirR * sin(midRad)).toFloat() + 4f * d
            dirPaint.color = if (s.good) Pal.GREEN else Pal.RED
            canvas.drawText(s.dirCode, dx, dy, dirPaint)

            // Star name inside sector (split 2 lines so it stays crisp and never clips)
            val lx = cx + (labelR * cos(midRad)).toFloat()
            val ly = cy + (labelR * sin(midRad)).toFloat()
            starPaint.color = if (s.good) Pal.GREEN else Color.parseColor("#BE123C")
            val parts = s.starName.split(" ")
            if (parts.size == 2) {
                canvas.drawText(parts[0], lx, ly - 1.5f * d, starPaint)
                canvas.drawText(parts[1], lx, ly + 10f * d, starPaint)
            } else {
                canvas.drawText(s.starName, lx, ly + 3.5f * d, starPaint)
            }
        }

        // Outer subtle border ring
        strokePaint.color = Pal.BORDER
        strokePaint.strokeWidth = 1.5f * d
        canvas.drawCircle(cx, cy, outerR, strokePaint)

        // Center white hub
        fillPaint.color = Color.WHITE
        canvas.drawCircle(cx, cy, innerR, fillPaint)
        strokePaint.color = Pal.INDIGO
        strokePaint.strokeWidth = 2f * d
        canvas.drawCircle(cx, cy, innerR, strokePaint)

        canvas.drawText(centerTitle, cx, cy - 2f * d, centerTitlePaint)
        canvas.drawText(centerSub, cx, cy + 13f * d, centerSubPaint)
    }
}

class ScoreRingView(ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val rect = RectF()
    private var targetScore: Int = 75
    private var animatedScore: Float = 75f
    private var ringColor: Int = Pal.INDIGO
    private var animator: ValueAnimator? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 8f * d
        color = Pal.BORDER
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 8f * d
        strokeCap = Paint.Cap.ROUND
    }
    private val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 22f * d
    }
    private val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Pal.SUB
        textSize = 11f * d
    }

    fun setScore(score: Int, color: Int, animate: Boolean = true) {
        targetScore = score.coerceIn(0, 100)
        ringColor = color
        animator?.cancel()
        if (animate) {
            animator = ValueAnimator.ofFloat(0f, targetScore.toFloat()).apply {
                duration = 520L
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    animatedScore = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            animatedScore = targetScore.toFloat()
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val sz = (88f * d).toInt()
        setMeasuredDimension(sz, sz)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val pad = 7f * d
        rect.set(pad, pad, width - pad, height - pad)
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)

        arcPaint.color = ringColor
        val sweep = (animatedScore / 100f) * 360f
        canvas.drawArc(rect, -90f, sweep, false, arcPaint)

        val cx = width / 2f
        val cy = height / 2f
        scorePaint.color = ringColor
        canvas.drawText(animatedScore.toInt().toString(), cx, cy + 4f * d, scorePaint)
        canvas.drawText("/100", cx, cy + 17f * d, unitPaint)
    }
}
