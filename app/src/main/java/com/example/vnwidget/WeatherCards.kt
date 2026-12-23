package com.example.vnwidget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

abstract class SquareMetricCardView(ctx: Context) : View(ctx) {
    protected val d = ctx.resources.displayMetrics.density
    protected val cardRect = RectF()
    protected val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Pal.CARD
    }
    protected val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * d
        color = Pal.BORDER
    }
    protected val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = Pal.SUB
    }
    protected val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = Pal.DARK
    }
    protected val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Pal.SUB
    }
    protected val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Pal.SUB
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val size = if (w > 0) w else (156f * d).roundToInt()
        setMeasuredDimension(size, size)
    }

    protected fun drawRoundedCardBase(canvas: Canvas) {
        val inset = 0.5f * d
        val r = 24f * d
        cardRect.set(inset, inset, width - inset, height - inset)
        fillPaint.color = Pal.CARD
        canvas.drawRoundRect(cardRect, r, r, fillPaint)
    }

    protected fun ellipsizeToWidth(text: String, paint: Paint, maxWidthPx: Float): String {
        if (maxWidthPx <= 0f || paint.measureText(text) <= maxWidthPx) return text
        val tp = android.text.TextPaint(paint)
        return android.text.TextUtils.ellipsize(text, tp, maxWidthPx, android.text.TextUtils.TruncateAt.END).toString()
    }
}

class PrecipCardView(ctx: Context) : SquareMetricCardView(ctx) {
    private var mmText: String = "0"
    private var subText: String = "L\u01B0\u1EE3ng m\u01B0a h\u00F4m nay"
    private var prob: Int = 0
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val barRect = RectF()

    fun setData(mm: Double?, probPct: Int?) {
        mmText = when {
            mm == null -> "--"
            mm < 0.1 -> "0"
            mm < 10.0 -> "%.1f".format(mm)
            else -> "${mm.roundToInt()}"
        }
        prob = (probPct ?: 0).coerceIn(0, 100)
        subText = if (probPct != null) {
            "X\u00E1c su\u1EA5t m\u01B0a $prob%"
        } else {
            "L\u01B0\u1EE3ng m\u01B0a h\u00F4m nay"
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawRoundedCardBase(canvas)

        val pad = width * 0.10f
        titlePaint.textAlign = Paint.Align.LEFT
        titlePaint.textSize = (width * 0.082f).coerceIn(11f * d, 14f * d)
        canvas.drawText("L\u01B0\u1EE3ng m\u01B0a", pad, pad + titlePaint.textSize, titlePaint)

        valuePaint.textAlign = Paint.Align.LEFT
        valuePaint.textSize = (width * 0.24f).coerceIn(26f * d, 40f * d)
        val valY = height * 0.56f
        canvas.drawText(mmText, pad, valY, valuePaint)

        val valW = valuePaint.measureText(mmText)
        unitPaint.textAlign = Paint.Align.LEFT
        unitPaint.textSize = (width * 0.105f).coerceIn(13f * d, 17f * d)
        canvas.drawText(" mm", pad + valW, valY, unitPaint)

        // Subtle probability bar
        val barTop = height * 0.69f
        val barH = 5f * d
        val barW = width - pad * 2f
        barPaint.color = Pal.DIVIDER
        barRect.set(pad, barTop, pad + barW, barTop + barH)
        canvas.drawRoundRect(barRect, barH / 2f, barH / 2f, barPaint)
        if (prob > 0) {
            barPaint.color = Pal.INDIGO
            barRect.set(pad, barTop, pad + barW * (prob / 100f), barTop + barH)
            canvas.drawRoundRect(barRect, barH / 2f, barH / 2f, barPaint)
        }

        subPaint.textAlign = Paint.Align.LEFT
        subPaint.textSize = (width * 0.075f).coerceIn(10.5f * d, 13f * d)
        canvas.drawText(ellipsizeToWidth(subText, subPaint, width - pad * 2f), pad, height - pad, subPaint)
    }
}

class WindCardView(ctx: Context) : SquareMetricCardView(ctx) {
    private var speedText: String = "--"
    private var dirText: String = "Kh\u00F4ng r\u00F5 h\u01B0\u1EDBng"
    private var windDeg: Float = 0f
    private val ptrPath = Path()
    private val ptrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Pal.INDIGO_L
    }

    fun setData(speedKmh: Double?, dirDeg: Double?) {
        speedText = speedKmh?.roundToInt()?.toString() ?: "--"
        dirText = WeatherData.windDirFull(dirDeg)
        windDeg = (dirDeg ?: 0.0).toFloat()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = min(cx, cy) - 1.5f * d

        fillPaint.color = Pal.CARD
        canvas.drawCircle(cx, cy, r, fillPaint)
        canvas.drawCircle(cx, cy, r, borderPaint)

        // Soft directional pointer behind text
        canvas.save()
        canvas.rotate(windDeg + 180f, cx, cy)
        val pr = r * 0.62f
        ptrPath.reset()
        ptrPath.moveTo(cx, cy - pr)
        ptrPath.quadTo(cx + pr * 0.72f, cy + pr * 0.25f, cx + pr * 0.45f, cy + pr * 0.62f)
        ptrPath.quadTo(cx, cy + pr * 0.36f, cx - pr * 0.45f, cy + pr * 0.62f)
        ptrPath.quadTo(cx - pr * 0.72f, cy + pr * 0.25f, cx, cy - pr)
        ptrPath.close()
        canvas.drawPath(ptrPath, ptrPaint)
        canvas.restore()

        titlePaint.textAlign = Paint.Align.CENTER
        titlePaint.textSize = (width * 0.082f).coerceIn(11f * d, 14f * d)
        canvas.drawText("Gi\u00F3", cx, cy - r * 0.40f, titlePaint)

        valuePaint.textAlign = Paint.Align.CENTER
        valuePaint.textSize = (width * 0.22f).coerceIn(24f * d, 36f * d)
        canvas.drawText(speedText, cx, cy + valuePaint.textSize * 0.22f, valuePaint)

        unitPaint.textAlign = Paint.Align.CENTER
        unitPaint.textSize = (width * 0.082f).coerceIn(11f * d, 14f * d)
        canvas.drawText("km/h", cx, cy + valuePaint.textSize * 0.22f + 16f * d, unitPaint)

        subPaint.textAlign = Paint.Align.CENTER
        subPaint.textSize = (width * 0.072f).coerceIn(10f * d, 12.5f * d)
        canvas.drawText(ellipsizeToWidth(dirText, subPaint, r * 1.4f), cx, cy + r * 0.68f, subPaint)
    }
}

class AqiCardView(ctx: Context) : SquareMetricCardView(ctx) {
    private var aqiValue: Int? = null
    private var aqiLabel: String = "Ch\u01B0a c\u00F3"
    private var aqiColor: Int = Pal.SUB
    private val arcRect = RectF()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Pal.DIVIDER
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    fun setData(aqi: Int?) {
        aqiValue = aqi
        val info = WeatherData.aqiInfo(aqi)
        aqiLabel = info.first
        aqiColor = info.second
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = min(cx, cy) - 1.5f * d

        fillPaint.color = Pal.CARD
        canvas.drawCircle(cx, cy, r, fillPaint)
        canvas.drawCircle(cx, cy, r, borderPaint)

        val strokeW = (width * 0.048f).coerceIn(6f * d, 9f * d)
        val arcPad = strokeW * 1.4f
        arcRect.set(cx - r + arcPad, cy - r + arcPad, cx + r - arcPad, cy + r - arcPad)

        trackPaint.strokeWidth = strokeW
        canvas.drawArc(arcRect, 135f, 270f, false, trackPaint)

        val v = aqiValue
        if (v != null) {
            progressPaint.strokeWidth = strokeW
            progressPaint.color = aqiColor
            val sweep = (v.coerceIn(0, 300) / 300f) * 270f
            canvas.drawArc(arcRect, 135f, sweep.coerceAtLeast(8f), false, progressPaint)
        }

        titlePaint.textAlign = Paint.Align.CENTER
        titlePaint.textSize = (width * 0.08f).coerceIn(11f * d, 13.5f * d)
        canvas.drawText("Kh\u00F4ng kh\u00ED", cx, cy - r * 0.34f, titlePaint)

        valuePaint.textAlign = Paint.Align.CENTER
        valuePaint.textSize = (width * 0.23f).coerceIn(24f * d, 38f * d)
        canvas.drawText(v?.toString() ?: "--", cx, cy + valuePaint.textSize * 0.28f, valuePaint)

        subPaint.textAlign = Paint.Align.CENTER
        subPaint.textSize = (width * 0.08f).coerceIn(11f * d, 13.5f * d)
        subPaint.color = aqiColor
        canvas.drawText(aqiLabel, cx, cy + r * 0.56f, subPaint)
        subPaint.color = Pal.SUB
    }
}

class UvCardView(ctx: Context) : SquareMetricCardView(ctx) {
    private var uvVal: Double? = null
    private var uvLabel: String = "Ch\u01B0a c\u00F3"
    private var uvBucket: Int = 0
    private val scallopPath = Path()
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val dotColors = intArrayOf(
        Pal.GREEN,
        Color.parseColor("#D97706"),
        Pal.ORANGE,
        Pal.RED,
        Color.parseColor("#7C3AED")
    )

    fun setData(uv: Double?) {
        uvVal = uv
        val info = WeatherData.uvInfo(uv)
        uvLabel = info.first
        uvBucket = info.third
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val baseR = min(cx, cy) - 5f * d
        val amp = 3.2f * d
        val lobes = 12
        val steps = 120

        scallopPath.reset()
        for (i in 0..steps) {
            val theta = (2.0 * PI * i) / steps
            val r = baseR + amp * cos(lobes * theta).toFloat()
            val x = cx + r * cos(theta).toFloat()
            val y = cy + r * sin(theta).toFloat()
            if (i == 0) scallopPath.moveTo(x, y) else scallopPath.lineTo(x, y)
        }
        scallopPath.close()

        fillPaint.color = Pal.CARD
        canvas.drawPath(scallopPath, fillPaint)
        canvas.drawPath(scallopPath, borderPaint)

        titlePaint.textAlign = Paint.Align.CENTER
        titlePaint.textSize = (width * 0.08f).coerceIn(11f * d, 13.5f * d)
        canvas.drawText("Ch\u1EC9 s\u1ED1 UV", cx, cy - baseR * 0.36f, titlePaint)

        valuePaint.textAlign = Paint.Align.CENTER
        valuePaint.textSize = (width * 0.23f).coerceIn(24f * d, 38f * d)
        val txt = uvVal?.roundToInt()?.toString() ?: "--"
        canvas.drawText(txt, cx, cy + valuePaint.textSize * 0.22f, valuePaint)

        subPaint.textAlign = Paint.Align.CENTER
        subPaint.textSize = (width * 0.08f).coerceIn(11f * d, 13.5f * d)
        canvas.drawText(uvLabel, cx, cy + baseR * 0.34f, subPaint)

        // 5 severity dots along bottom arc
        val dotR = baseR * 0.68f
        val startDeg = 142.0
        val endDeg = 38.0
        for (i in 0 until 5) {
            val deg = startDeg + (endDeg - startDeg) * (i / 4.0)
            val rad = Math.toRadians(deg)
            val dx = cx + (dotR * cos(rad)).toFloat()
            val dy = cy + (dotR * sin(rad)).toFloat()
            val active = uvVal != null && i == uvBucket
            dotPaint.color = dotColors[i]
            dotPaint.alpha = if (active) 255 else 75
            canvas.drawCircle(dx, dy, if (active) 5.5f * d else 3.8f * d, dotPaint)
        }
        dotPaint.alpha = 255
    }
}

class HumidityCardView(ctx: Context) : SquareMetricCardView(ctx) {
    private var humPct: Int? = null
    private var dewPoint: Int? = null
    private val clipPath = Path()
    private val wavePath = Path()
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Pal.INDIGO_L
    }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Pal.INDIGO
    }
    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = Color.WHITE
    }

    fun setData(humidity: Double?, dew: Double?) {
        humPct = humidity?.roundToInt()?.coerceIn(0, 100)
        dewPoint = dew?.roundToInt()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val inset = 1f * d
        val r = 24f * d
        cardRect.set(inset, inset, width - inset, height - inset)

        fillPaint.color = Pal.CARD
        canvas.drawRoundRect(cardRect, r, r, fillPaint)

        // Gentle wavy water fill clipped inside rounded card
        val pct = humPct
        if (pct != null && pct > 0) {
            canvas.save()
            clipPath.reset()
            clipPath.addRoundRect(cardRect, r, r, Path.Direction.CW)
            canvas.clipPath(clipPath)

            val levelY = height - (height * (pct / 100f)).coerceIn(height * 0.14f, height * 0.86f)
            val amp = 4.5f * d
            wavePath.reset()
            wavePath.moveTo(0f, height.toFloat())
            wavePath.lineTo(0f, levelY)
            val segs = 24
            for (i in 0..segs) {
                val x = (width.toFloat() * i) / segs
                val y = levelY + sin(i * 0.55f) * amp
                wavePath.lineTo(x, y)
            }
            wavePath.lineTo(width.toFloat(), height.toFloat())
            wavePath.close()
            canvas.drawPath(wavePath, wavePaint)
            canvas.restore()
        }

        canvas.drawRoundRect(cardRect, r, r, borderPaint)

        val pad = width * 0.10f
        titlePaint.textAlign = Paint.Align.LEFT
        titlePaint.textSize = (width * 0.082f).coerceIn(11f * d, 14f * d)
        canvas.drawText("\u0110\u1ED9 \u1EA9m", pad, pad + titlePaint.textSize, titlePaint)

        valuePaint.textAlign = Paint.Align.LEFT
        valuePaint.textSize = (width * 0.24f).coerceIn(26f * d, 38f * d)
        canvas.drawText(if (pct != null) "$pct%" else "--", pad, height * 0.57f, valuePaint)

        // Dew point pill + label
        val badgeR = (width * 0.095f).coerceIn(12f * d, 16f * d)
        val badgeCx = pad + badgeR
        val badgeCy = height - pad - badgeR
        canvas.drawCircle(badgeCx, badgeCy, badgeR, pillPaint)

        pillTextPaint.textSize = (badgeR * 0.78f).coerceIn(9.5f * d, 12f * d)
        val dewStr = if (dewPoint != null) "${dewPoint}\u00B0" else "--"
        canvas.drawText(dewStr, badgeCx, badgeCy + pillTextPaint.textSize * 0.35f, pillTextPaint)

        subPaint.textAlign = Paint.Align.LEFT
        subPaint.textSize = (width * 0.075f).coerceIn(10.5f * d, 13f * d)
        val lblX = badgeCx + badgeR + 6f * d
        canvas.drawText(
            ellipsizeToWidth("\u0110i\u1EC3m s\u01B0\u01A1ng", subPaint, width - pad - lblX),
            lblX,
            badgeCy + subPaint.textSize * 0.35f,
            subPaint
        )
    }
}

class FeelsLikeCardView(ctx: Context) : SquareMetricCardView(ctx) {
    private var feelsText: String = "--"
    private var descText: String = "G\u1EA7n nh\u01B0 th\u1EF1c t\u1EBF"
    private var ratio: Float = 0.5f
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val barRect = RectF()

    fun setData(temp: Double, feelsLike: Double?) {
        feelsText = feelsLike?.roundToInt()?.let { "$it\u00B0" } ?: "--"
        descText = WeatherData.feelsLikeDesc(temp, feelsLike)
        val v = feelsLike ?: temp
        ratio = ((v - 5.0) / 35.0).toFloat().coerceIn(0.08f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawRoundedCardBase(canvas)

        val pad = width * 0.10f
        titlePaint.textAlign = Paint.Align.LEFT
        titlePaint.textSize = (width * 0.082f).coerceIn(11f * d, 14f * d)
        canvas.drawText("C\u1EA3m gi\u00E1c nh\u01B0", pad, pad + titlePaint.textSize, titlePaint)

        valuePaint.textAlign = Paint.Align.LEFT
        valuePaint.textSize = (width * 0.24f).coerceIn(26f * d, 40f * d)
        canvas.drawText(feelsText, pad, height * 0.56f, valuePaint)

        val barTop = height * 0.69f
        val barH = 5f * d
        val barW = width - pad * 2f
        barPaint.color = Pal.DIVIDER
        barRect.set(pad, barTop, pad + barW, barTop + barH)
        canvas.drawRoundRect(barRect, barH / 2f, barH / 2f, barPaint)

        barPaint.color = Pal.INDIGO
        barRect.set(pad, barTop, pad + barW * ratio, barTop + barH)
        canvas.drawRoundRect(barRect, barH / 2f, barH / 2f, barPaint)

        subPaint.textAlign = Paint.Align.LEFT
        subPaint.textSize = (width * 0.075f).coerceIn(10.5f * d, 13f * d)
        canvas.drawText(ellipsizeToWidth(descText, subPaint, width - pad * 2f), pad, height - pad, subPaint)
    }
}
