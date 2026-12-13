package com.example.vnwidget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class ForecastMode {
    CONDITIONS,
    AIR,
    WIND
}

class DailyForecastChartView(ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private var items: List<DailyPoint> = emptyList()
    private var mode: ForecastMode = ForecastMode.CONDITIONS
    private val iconCache = HashMap<Int, Drawable?>()

    private val linePath = Path()
    private val linePath2 = Path()
    private val bandPath = Path()
    private val barRect = RectF()
    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#144F46E5")
    }

    private val dayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 12f * d
        color = Pal.DARK
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 11f * d
        color = Pal.SUB
    }
    private val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 12f * d
        color = Pal.DARK
    }
    private val valSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 11f * d
        color = Pal.SUB
    }
    private val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 10.5f * d
        color = Pal.INDIGO
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * d
        color = Pal.DIVIDER
    }
    private val maxLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * d
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Pal.INDIGO
    }
    private val minLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * d
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.parseColor("#94A3B8")
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * d
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Pal.INDIGO
    }

    fun setData(list: List<DailyPoint>, newMode: ForecastMode) {
        items = list
        mode = newMode
        requestLayout()
        invalidate()
    }

    private fun colWidthPx(): Float = 66f * d

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val count = items.size.coerceAtLeast(1)
        val desiredW = (count * colWidthPx() + 16f * d).roundToInt()
        val minW = MeasureSpec.getSize(widthMeasureSpec)
        val h = (246f * d).roundToInt()
        setMeasuredDimension(max(desiredW, minW), h)
    }

    private fun drawableFor(resId: Int): Drawable? =
        iconCache.getOrPut(resId) { context.getDrawable(resId)?.mutate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (items.isEmpty()) return

        val n = items.size
        val colW = max(colWidthPx(), (width - 16f * d) / n)
        val startX = 8f * d

        for (i in 0 until n) {
            val item = items[i]
            val cx = startX + colW * (i + 0.5f)
            dayPaint.color = if (i == 0) Pal.INDIGO else Pal.DARK
            canvas.drawText(item.dayLabel, cx, 18f * d, dayPaint)
            canvas.drawText(item.dateLabel, cx, 34f * d, subPaint)
            if (i > 0) {
                val sepX = startX + colW * i
                canvas.drawLine(sepX, 44f * d, sepX, height - 10f * d, gridPaint)
            }
        }

        when (mode) {
            ForecastMode.CONDITIONS -> drawConditions(canvas, colW, startX)
            ForecastMode.AIR -> drawAir(canvas, colW, startX)
            ForecastMode.WIND -> drawWind(canvas, colW, startX)
        }
    }

    private fun drawConditions(canvas: Canvas, colW: Float, startX: Float) {
        val n = items.size
        val dayIconSize = (24f * d).roundToInt()
        val dayIconTop = (44f * d).roundToInt()
        val nightIconSize = (22f * d).roundToInt()
        val nightIconTop = (height - 28f * d).roundToInt()

        var minT = Double.MAX_VALUE
        var maxT = -Double.MAX_VALUE
        for (it in items) {
            minT = min(minT, it.tempMin)
            maxT = max(maxT, it.tempMax)
        }
        val span = (maxT - minT).coerceAtLeast(4.0)
        val chartTop = 94f * d
        val chartBottom = 158f * d

        fun yFor(t: Double): Float {
            val ratio = ((maxT - t) / span).toFloat().coerceIn(0f, 1f)
            return chartTop + ratio * (chartBottom - chartTop)
        }

        // Subtle horizontal reference line at average
        val midY = (chartTop + chartBottom) * 0.5f
        canvas.drawLine(startX, midY, startX + colW * n, midY, gridPaint)

        linePath.reset()
        linePath2.reset()

        val maxPts = FloatArray(n * 2)
        val minPts = FloatArray(n * 2)

        for (i in 0 until n) {
            val item = items[i]
            val cx = startX + colW * (i + 0.5f)
            val yHi = yFor(item.tempMax)
            val yLo = yFor(item.tempMin)
            maxPts[i * 2] = cx
            maxPts[i * 2 + 1] = yHi
            minPts[i * 2] = cx
            minPts[i * 2 + 1] = yLo

            // Daytime weather icon (top)
            drawableFor(Weather.iconRes(item.weatherCode, isDay = true))?.let { dr ->
                val l = (cx - dayIconSize / 2f).roundToInt()
                dr.setBounds(l, dayIconTop, l + dayIconSize, dayIconTop + dayIconSize)
                dr.draw(canvas)
            }

            // Rain probability bar + text (only when > 0%)
            if (item.precipProbMax > 0) {
                val barBottom = nightIconTop - 22f * d
                val barH = (item.precipProbMax / 100f) * 14f * d
                barPaint.color = Pal.INDIGO_L
                barRect.set(cx - 8f * d, barBottom - barH, cx + 8f * d, barBottom)
                canvas.drawRoundRect(barRect, 4f * d, 4f * d, barPaint)
                canvas.drawText("${item.precipProbMax}%", cx, nightIconTop - 8f * d, rainPaint)
            }

            // Nighttime weather icon (bottom)
            drawableFor(Weather.iconRes(item.nightWeatherCode, isDay = false))?.let { dr ->
                val l = (cx - nightIconSize / 2f).roundToInt()
                dr.setBounds(l, nightIconTop, l + nightIconSize, nightIconTop + nightIconSize)
                dr.draw(canvas)
            }
        }

        buildSmoothPath(linePath, maxPts, n)
        buildSmoothPath(linePath2, minPts, n)

        // Soft translucent band between day & night curves
        if (n >= 2) {
            bandPath.reset()
            bandPath.moveTo(maxPts[0], maxPts[1])
            for (i in 0 until n - 1) {
                val midX = (maxPts[i * 2] + maxPts[(i + 1) * 2]) * 0.5f
                bandPath.cubicTo(midX, maxPts[i * 2 + 1], midX, maxPts[(i + 1) * 2 + 1], maxPts[(i + 1) * 2], maxPts[(i + 1) * 2 + 1])
            }
            bandPath.lineTo(minPts[(n - 1) * 2], minPts[(n - 1) * 2 + 1])
            for (i in n - 1 downTo 1) {
                val midX = (minPts[i * 2] + minPts[(i - 1) * 2]) * 0.5f
                bandPath.cubicTo(midX, minPts[i * 2 + 1], midX, minPts[(i - 1) * 2 + 1], minPts[(i - 1) * 2], minPts[(i - 1) * 2 + 1])
            }
            bandPath.close()
            canvas.drawPath(bandPath, bandPaint)
        }

        canvas.drawPath(linePath, maxLinePaint)
        canvas.drawPath(linePath2, minLinePaint)

        for (i in 0 until n) {
            val item = items[i]
            val cx = maxPts[i * 2]
            val yHi = maxPts[i * 2 + 1]
            val yLo = minPts[i * 2 + 1]

            dotPaint.color = Color.WHITE
            canvas.drawCircle(cx, yHi, 4.2f * d, dotPaint)
            dotPaint.color = Pal.INDIGO
            canvas.drawCircle(cx, yHi, 2.8f * d, dotPaint)

            dotPaint.color = Color.WHITE
            canvas.drawCircle(cx, yLo, 4.0f * d, dotPaint)
            dotPaint.color = Color.parseColor("#94A3B8")
            canvas.drawCircle(cx, yLo, 2.5f * d, dotPaint)

            canvas.drawText("${item.tempMax.roundToInt()}\u00B0", cx, yHi - 8f * d, valPaint)
            canvas.drawText("${item.tempMin.roundToInt()}\u00B0", cx, yLo + 15f * d, valSubPaint)
        }
    }

    private fun drawAir(canvas: Canvas, colW: Float, startX: Float) {
        val maxAqi = items.mapNotNull { it.aqiMax }.maxOrNull()?.coerceAtLeast(100) ?: 150
        val barBottom = height - 28f * d
        val maxBarH = 96f * d

        for (i in items.indices) {
            val item = items[i]
            val cx = startX + colW * (i + 0.5f)
            val aqi = item.aqiMax
            if (aqi != null) {
                val (lbl, col) = WeatherData.aqiInfo(aqi)
                val barH = ((aqi.toFloat() / maxAqi) * maxBarH).coerceAtLeast(12f * d)
                barPaint.color = col
                barRect.set(cx - 10f * d, barBottom - barH, cx + 10f * d, barBottom)
                canvas.drawRoundRect(barRect, 6f * d, 6f * d, barPaint)
                valPaint.color = Pal.DARK
                canvas.drawText(aqi.toString(), cx, barBottom - barH - 8f * d, valPaint)
                canvas.drawText(lbl, cx, height - 10f * d, subPaint)
            } else {
                canvas.drawText("\u2014", cx, barBottom - 20f * d, subPaint)
            }
        }
    }

    private fun drawWind(canvas: Canvas, colW: Float, startX: Float) {
        val maxW = items.maxOfOrNull { it.windSpeedMax }?.coerceAtLeast(20.0) ?: 30.0
        val barBottom = height - 38f * d
        val maxBarH = 74f * d

        for (i in items.indices) {
            val item = items[i]
            val cx = startX + colW * (i + 0.5f)
            val barH = ((item.windSpeedMax / maxW).toFloat() * maxBarH).coerceAtLeast(10f * d)
            barPaint.color = Pal.INDIGO_L
            barRect.set(cx - 10f * d, barBottom - barH, cx + 10f * d, barBottom)
            canvas.drawRoundRect(barRect, 6f * d, 6f * d, barPaint)

            valPaint.color = Pal.DARK
            canvas.drawText("${item.windSpeedMax.roundToInt()}", cx, barBottom - barH - 7f * d, valPaint)
            drawWindArrow(canvas, cx, height - 18f * d, 7f * d, item.windDirDom, arrowPaint)
        }
    }
}

class HourlyForecastChartView(ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private var items: List<HourlyPoint> = emptyList()
    private var mode: ForecastMode = ForecastMode.CONDITIONS
    private val iconCache = HashMap<Int, Drawable?>()

    private val linePath = Path()
    private val barRect = RectF()

    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 11.5f * d
        color = Pal.DARK
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 10.5f * d
        color = Pal.SUB
    }
    private val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 12f * d
        color = Pal.DARK
    }
    private val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 10.5f * d
        color = Pal.INDIGO
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * d
        color = Pal.DIVIDER
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * d
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Pal.INDIGO
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * d
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Pal.INDIGO
    }

    fun setData(list: List<HourlyPoint>, newMode: ForecastMode) {
        items = list
        mode = newMode
        requestLayout()
        invalidate()
    }

    private fun colWidthPx(): Float = 58f * d

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val count = items.size.coerceAtLeast(1)
        val desiredW = (count * colWidthPx() + 16f * d).roundToInt()
        val minW = MeasureSpec.getSize(widthMeasureSpec)
        val h = (168f * d).roundToInt()
        setMeasuredDimension(max(desiredW, minW), h)
    }

    private fun drawableFor(resId: Int): Drawable? =
        iconCache.getOrPut(resId) { context.getDrawable(resId)?.mutate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (items.isEmpty()) return

        val n = items.size
        val colW = max(colWidthPx(), (width - 16f * d) / n)
        val startX = 8f * d

        for (i in 0 until n) {
            val item = items[i]
            val cx = startX + colW * (i + 0.5f)
            timePaint.color = if (i == 0) Pal.INDIGO else Pal.DARK
            canvas.drawText(if (i == 0) "B\u00E2y gi\u1EDD" else item.hourLabel, cx, 18f * d, timePaint)
            if (i > 0) {
                val sepX = startX + colW * i
                canvas.drawLine(sepX, 28f * d, sepX, height - 10f * d, gridPaint)
            }
        }

        when (mode) {
            ForecastMode.CONDITIONS -> drawConditions(canvas, colW, startX)
            ForecastMode.AIR -> drawAir(canvas, colW, startX)
            ForecastMode.WIND -> drawWind(canvas, colW, startX)
        }
    }

    private fun drawConditions(canvas: Canvas, colW: Float, startX: Float) {
        val n = items.size
        val iconSize = (22f * d).roundToInt()
        val iconTop = (28f * d).roundToInt()

        var minT = Double.MAX_VALUE
        var maxT = -Double.MAX_VALUE
        for (it in items) {
            minT = min(minT, it.temp)
            maxT = max(maxT, it.temp)
        }
        val span = (maxT - minT).coerceAtLeast(3.0)
        val chartTop = 78f * d
        val chartBottom = 128f * d

        fun yFor(t: Double): Float {
            val ratio = ((maxT - t) / span).toFloat().coerceIn(0f, 1f)
            return chartTop + ratio * (chartBottom - chartTop)
        }

        linePath.reset()
        val pts = FloatArray(n * 2)

        for (i in 0 until n) {
            val item = items[i]
            val cx = startX + colW * (i + 0.5f)
            val y = yFor(item.temp)
            pts[i * 2] = cx
            pts[i * 2 + 1] = y

            drawableFor(Weather.iconRes(item.weatherCode, isDay = item.isDay))?.let { dr ->
                val l = (cx - iconSize / 2f).roundToInt()
                dr.setBounds(l, iconTop, l + iconSize, iconTop + iconSize)
                dr.draw(canvas)
            }
        }

        buildSmoothPath(linePath, pts, n)
        canvas.drawPath(linePath, linePaint)

        for (i in 0 until n) {
            val item = items[i]
            val cx = pts[i * 2]
            val y = pts[i * 2 + 1]

            dotPaint.color = Color.WHITE
            canvas.drawCircle(cx, y, 4f * d, dotPaint)
            dotPaint.color = Pal.INDIGO
            canvas.drawCircle(cx, y, 2.6f * d, dotPaint)

            canvas.drawText("${item.temp.roundToInt()}\u00B0", cx, y - 8f * d, valPaint)
            if (item.precipProb > 0) {
                canvas.drawText("${item.precipProb}%", cx, height - 10f * d, rainPaint)
            }
        }
    }

    private fun drawAir(canvas: Canvas, colW: Float, startX: Float) {
        val maxAqi = items.mapNotNull { it.aqi }.maxOrNull()?.coerceAtLeast(100) ?: 150
        val barBottom = height - 18f * d
        val maxBarH = 78f * d

        for (i in items.indices) {
            val item = items[i]
            val cx = startX + colW * (i + 0.5f)
            val aqi = item.aqi
            if (aqi != null) {
                val (_, col) = WeatherData.aqiInfo(aqi)
                val barH = ((aqi.toFloat() / maxAqi) * maxBarH).coerceAtLeast(10f * d)
                barPaint.color = col
                barRect.set(cx - 8f * d, barBottom - barH, cx + 8f * d, barBottom)
                canvas.drawRoundRect(barRect, 5f * d, 5f * d, barPaint)
                canvas.drawText(aqi.toString(), cx, barBottom - barH - 7f * d, valPaint)
            } else {
                canvas.drawText("\u2014", cx, barBottom - 20f * d, subPaint)
            }
        }
    }

    private fun drawWind(canvas: Canvas, colW: Float, startX: Float) {
        val maxW = items.maxOfOrNull { it.windSpeed }?.coerceAtLeast(20.0) ?: 30.0
        val barBottom = height - 34f * d
        val maxBarH = 60f * d

        for (i in items.indices) {
            val item = items[i]
            val cx = startX + colW * (i + 0.5f)
            val barH = ((item.windSpeed / maxW).toFloat() * maxBarH).coerceAtLeast(8f * d)
            barPaint.color = Pal.INDIGO_L
            barRect.set(cx - 8f * d, barBottom - barH, cx + 8f * d, barBottom)
            canvas.drawRoundRect(barRect, 5f * d, 5f * d, barPaint)

            canvas.drawText("${item.windSpeed.roundToInt()}", cx, barBottom - barH - 6f * d, valPaint)
            drawWindArrow(canvas, cx, height - 16f * d, 6.5f * d, item.windDir, arrowPaint)
        }
    }
}

private fun buildSmoothPath(path: Path, pts: FloatArray, count: Int) {
    if (count <= 0) return
    path.moveTo(pts[0], pts[1])
    if (count == 1) return
    for (i in 0 until count - 1) {
        val x0 = pts[i * 2]
        val y0 = pts[i * 2 + 1]
        val x1 = pts[(i + 1) * 2]
        val y1 = pts[(i + 1) * 2 + 1]
        val midX = (x0 + x1) * 0.5f
        path.cubicTo(midX, y0, midX, y1, x1, y1)
    }
}

private fun drawWindArrow(canvas: Canvas, cx: Float, cy: Float, radius: Float, fromDeg: Double, paint: Paint) {
    // Wind direction in Open-Meteo is "from" angle; arrow points where wind blows (+180 deg)
    val rad = Math.toRadians(fromDeg + 90.0)
    val tipX = cx + (radius * cos(rad)).toFloat()
    val tipY = cy + (radius * sin(rad)).toFloat()
    val tailX = cx - (radius * cos(rad)).toFloat()
    val tailY = cy - (radius * sin(rad)).toFloat()
    canvas.drawLine(tailX, tailY, tipX, tipY, paint)
    val wing1 = rad + Math.toRadians(145.0)
    val wing2 = rad - Math.toRadians(145.0)
    val wingR = radius * 0.58f
    canvas.drawLine(tipX, tipY, tipX + (wingR * cos(wing1)).toFloat(), tipY + (wingR * sin(wing1)).toFloat(), paint)
    canvas.drawLine(tipX, tipY, tipX + (wingR * cos(wing2)).toFloat(), tipY + (wingR * sin(wing2)).toFloat(), paint)
}
