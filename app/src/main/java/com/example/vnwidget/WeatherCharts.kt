package com.example.vnwidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class ForecastMode {
    CONDITIONS,
    AIR,
    WIND
}

private object WeatherIconBitmapCache {
    private val cache = HashMap<Long, Bitmap>()

    fun get(ctx: Context, resId: Int, sizePx: Int): Bitmap? {
        if (sizePx <= 0) return null
        val key = (resId.toLong() shl 16) or (sizePx.toLong() and 0xFFFFL)
        cache[key]?.let { if (!it.isRecycled) return it }
        val dr = ctx.getDrawable(resId)?.mutate() ?: return null
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        dr.setBounds(0, 0, sizePx, sizePx)
        dr.draw(c)
        cache[key] = bmp
        return bmp
    }
}

class DailyForecastChartView(ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private var items: List<DailyPoint> = emptyList()
    private var visible: List<DailyPoint> = emptyList()
    private var mode: ForecastMode = ForecastMode.CONDITIONS
    private val fontScale: Float = ctx.resources.configuration.fontScale.coerceIn(1f, 1.2f)

    // Reusable drawing primitives (no allocations in onDraw)
    private val clipRect = Rect()
    private val linePath = Path()
    private val linePath2 = Path()
    private val bandPath = Path()
    private val barRect = RectF()
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    // Cached geometry & formatted labels
    private var cacheW = 0
    private var cacheH = 0
    private var cacheColW = 0f
    private var maxPts = FloatArray(0)
    private var minPts = FloatArray(0)
    private var dayLabels: Array<String> = emptyArray()
    private var hiLabels: Array<String> = emptyArray()
    private var loLabels: Array<String> = emptyArray()
    private var rainLabels: Array<String> = emptyArray()
    private var aqiLabels: Array<String> = emptyArray()
    private var aqiSubLabels: Array<String> = emptyArray()
    private var aqiColors: IntArray = IntArray(0)
    private var windLabels: Array<String> = emptyArray()
    private var cachedMaxAqi = 150
    private var cachedMaxW = 30.0
    private var cachedMidY = 0f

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
    private val subtleGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * d
        color = Color.argb(110, Color.red(Pal.DIVIDER), Color.green(Pal.DIVIDER), Color.blue(Pal.DIVIDER))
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
        visible = computeVisibleItems()
        cacheW = 0
        requestLayout()
        invalidate()
    }

    private fun computeVisibleItems(): List<DailyPoint> {
        if (mode == ForecastMode.AIR) {
            val withAqi = items.filter { it.aqiMax != null }
            if (withAqi.isNotEmpty()) return withAqi
        }
        return items
    }

    private fun viewportWidthPx(): Float {
        val parentView = parent as? View
        val pw = parentView?.width ?: 0
        if (pw > 0) return pw.toFloat()
        return (resources.displayMetrics.widthPixels - 32f * d).coerceAtLeast(240f * d)
    }

    private fun colWidthPx(): Float {
        val vw = viewportWidthPx()
        val raw = (vw - 8f * d) / 7.3f
        return raw.coerceIn(48f * d * fontScale, 68f * d)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val count = visible.size.coerceAtLeast(1)
        val desiredW = (count * colWidthPx() + 8f * d).roundToInt()
        val minW = MeasureSpec.getSize(widthMeasureSpec)
        val h = (242f * d).roundToInt()
        setMeasuredDimension(max(desiredW, minW), h)
    }

    private fun shortDayLabel(label: String): String =
        if (label == "H\u00F4m nay") "Nay" else label

    private fun shortAqiLabel(aqi: Int): String = when {
        aqi <= 50 -> "T\u1ED1t"
        aqi <= 100 -> "TB"
        aqi <= 150 -> "K\u00E9m"
        aqi <= 200 -> "X\u1EA5u"
        aqi <= 300 -> "R.x\u1EA5u"
        else -> "Nguy"
    }

    private fun ensureCache(w: Int, h: Int) {
        val list = visible
        val n = list.size
        if (n == 0) return
        val colW = max(colWidthPx(), (w - 8f * d) / n)
        if (cacheW == w && cacheH == h && cacheColW == colW && dayLabels.size == n) return

        cacheW = w
        cacheH = h
        cacheColW = colW
        val startX = 4f * d

        dayLabels = Array(n) { i -> shortDayLabel(list[i].dayLabel) }
        hiLabels = Array(n) { i -> "${list[i].tempMax.roundToInt()}\u00B0" }
        loLabels = Array(n) { i -> "${list[i].tempMin.roundToInt()}\u00B0" }
        rainLabels = Array(n) { i -> if (list[i].precipProbMax > 0) "${list[i].precipProbMax}%" else "" }
        windLabels = Array(n) { i -> list[i].windSpeedMax.roundToInt().toString() }

        var maxAqiVal = 100
        var maxWVal = 20.0
        aqiLabels = Array(n) { i ->
            val aqi = list[i].aqiMax
            if (aqi != null) {
                if (aqi > maxAqiVal) maxAqiVal = aqi
                aqi.toString()
            } else {
                "\u2014"
            }
        }
        aqiSubLabels = Array(n) { i ->
            val aqi = list[i].aqiMax
            if (aqi != null) shortAqiLabel(aqi) else ""
        }
        aqiColors = IntArray(n) { i ->
            val aqi = list[i].aqiMax
            if (aqi != null) WeatherData.aqiInfo(aqi).second else Pal.SUB
        }
        for (i in 0 until n) {
            if (list[i].windSpeedMax > maxWVal) maxWVal = list[i].windSpeedMax
        }
        cachedMaxAqi = maxAqiVal
        cachedMaxW = maxWVal

        var minT = Double.MAX_VALUE
        var maxT = -Double.MAX_VALUE
        for (it in list) {
            minT = min(minT, it.tempMin)
            maxT = max(maxT, it.tempMax)
        }
        val span = (maxT - minT).coerceAtLeast(4.0)
        val chartTop = 94f * d
        val chartBottom = 158f * d
        cachedMidY = (chartTop + chartBottom) * 0.5f

        if (maxPts.size != n * 2) {
            maxPts = FloatArray(n * 2)
            minPts = FloatArray(n * 2)
        }
        for (i in 0 until n) {
            val item = list[i]
            val cx = startX + colW * (i + 0.5f)
            val rHi = ((maxT - item.tempMax) / span).toFloat().coerceIn(0f, 1f)
            val rLo = ((maxT - item.tempMin) / span).toFloat().coerceIn(0f, 1f)
            maxPts[i * 2] = cx
            maxPts[i * 2 + 1] = chartTop + rHi * (chartBottom - chartTop)
            minPts[i * 2] = cx
            minPts[i * 2 + 1] = chartTop + rLo * (chartBottom - chartTop)
        }

        linePath.reset()
        linePath2.reset()
        buildSmoothPath(linePath, maxPts, n)
        buildSmoothPath(linePath2, minPts, n)

        bandPath.reset()
        if (n >= 2) {
            bandPath.moveTo(maxPts[0], maxPts[1])
            for (i in 0 until n - 1) {
                val midX = (maxPts[i * 2] + maxPts[(i + 1) * 2]) * 0.5f
                bandPath.cubicTo(
                    midX,
                    maxPts[i * 2 + 1],
                    midX,
                    maxPts[(i + 1) * 2 + 1],
                    maxPts[(i + 1) * 2],
                    maxPts[(i + 1) * 2 + 1]
                )
            }
            bandPath.lineTo(minPts[(n - 1) * 2], minPts[(n - 1) * 2 + 1])
            for (i in n - 1 downTo 1) {
                val midX = (minPts[i * 2] + minPts[(i - 1) * 2]) * 0.5f
                bandPath.cubicTo(
                    midX,
                    minPts[i * 2 + 1],
                    midX,
                    minPts[(i - 1) * 2 + 1],
                    minPts[(i - 1) * 2],
                    minPts[(i - 1) * 2 + 1]
                )
            }
            bandPath.close()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val list = visible
        val n = list.size
        if (n == 0) return

        ensureCache(width, height)
        val colW = cacheColW
        val startX = 4f * d
        val showVerticalSep = mode != ForecastMode.CONDITIONS

        // Viewport culling: only draw columns overlapping clip bounds (+1 margin each side)
        val hasClip = canvas.getClipBounds(clipRect)
        val firstIdx = if (hasClip) {
            (floor((clipRect.left - startX) / colW).toInt() - 1).coerceIn(0, n - 1)
        } else {
            0
        }
        val lastIdx = if (hasClip) {
            (floor((clipRect.right - startX) / colW).toInt() + 1).coerceIn(0, n - 1)
        } else {
            n - 1
        }

        for (i in firstIdx..lastIdx) {
            val cx = startX + colW * (i + 0.5f)
            dayPaint.color = if (i == 0) Pal.INDIGO else Pal.DARK
            canvas.drawText(dayLabels[i], cx, 18f * d, dayPaint)
            canvas.drawText(list[i].dateLabel, cx, 34f * d, subPaint)
            if (showVerticalSep && i > 0) {
                val sepX = startX + colW * i
                canvas.drawLine(sepX, 44f * d, sepX, height - 10f * d, subtleGridPaint)
            }
        }

        when (mode) {
            ForecastMode.CONDITIONS -> drawConditions(canvas, list, colW, startX, firstIdx, lastIdx)
            ForecastMode.AIR -> drawAir(canvas, list, colW, startX, firstIdx, lastIdx)
            ForecastMode.WIND -> drawWind(canvas, list, colW, startX, firstIdx, lastIdx)
        }
    }

    private fun drawConditions(
        canvas: Canvas,
        list: List<DailyPoint>,
        colW: Float,
        startX: Float,
        firstIdx: Int,
        lastIdx: Int
    ) {
        val n = list.size
        val dayIconSize = (22f * d).roundToInt()
        val dayIconTop = (44f * d)
        val nightIconSize = (20f * d).roundToInt()
        val nightIconTop = (height - 26f * d)

        canvas.drawLine(startX, cachedMidY, startX + colW * n, cachedMidY, subtleGridPaint)

        // Draw translucent band & smooth curves once from cached Path
        if (n >= 2) {
            canvas.drawPath(bandPath, bandPaint)
        }
        canvas.drawPath(linePath, maxLinePaint)
        canvas.drawPath(linePath2, minLinePaint)

        for (i in firstIdx..lastIdx) {
            val item = list[i]
            val cx = maxPts[i * 2]
            val yHi = maxPts[i * 2 + 1]
            val yLo = minPts[i * 2 + 1]

            WeatherIconBitmapCache.get(context, Weather.iconRes(item.weatherCode, isDay = true), dayIconSize)?.let { bmp ->
                canvas.drawBitmap(bmp, cx - dayIconSize * 0.5f, dayIconTop, bitmapPaint)
            }

            if (item.precipProbMax > 0) {
                val barBottom = nightIconTop - 20f * d
                val barH = (item.precipProbMax / 100f) * 14f * d
                barPaint.color = Pal.INDIGO_L
                barRect.set(cx - 7f * d, barBottom - barH, cx + 7f * d, barBottom)
                canvas.drawRoundRect(barRect, 4f * d, 4f * d, barPaint)
                canvas.drawText(rainLabels[i], cx, nightIconTop - 7f * d, rainPaint)
            }

            WeatherIconBitmapCache.get(context, Weather.iconRes(item.nightWeatherCode, isDay = false), nightIconSize)?.let { bmp ->
                canvas.drawBitmap(bmp, cx - nightIconSize * 0.5f, nightIconTop, bitmapPaint)
            }

            dotPaint.color = Color.WHITE
            canvas.drawCircle(cx, yHi, 4.0f * d, dotPaint)
            dotPaint.color = Pal.INDIGO
            canvas.drawCircle(cx, yHi, 2.6f * d, dotPaint)

            dotPaint.color = Color.WHITE
            canvas.drawCircle(cx, yLo, 3.8f * d, dotPaint)
            dotPaint.color = Color.parseColor("#94A3B8")
            canvas.drawCircle(cx, yLo, 2.4f * d, dotPaint)

            canvas.drawText(hiLabels[i], cx, yHi - 8f * d, valPaint)
            canvas.drawText(loLabels[i], cx, yLo + 15f * d, valSubPaint)
        }
    }

    private fun drawAir(
        canvas: Canvas,
        list: List<DailyPoint>,
        colW: Float,
        startX: Float,
        firstIdx: Int,
        lastIdx: Int
    ) {
        val maxAqi = cachedMaxAqi
        val barBottom = height - 28f * d
        val maxBarH = 96f * d

        for (i in firstIdx..lastIdx) {
            val cx = startX + colW * (i + 0.5f)
            val aqi = list[i].aqiMax
            if (aqi != null) {
                val barH = ((aqi.toFloat() / maxAqi) * maxBarH).coerceAtLeast(12f * d)
                barPaint.color = aqiColors[i]
                barRect.set(cx - 9f * d, barBottom - barH, cx + 9f * d, barBottom)
                canvas.drawRoundRect(barRect, 5f * d, 5f * d, barPaint)
                valPaint.color = Pal.DARK
                canvas.drawText(aqiLabels[i], cx, barBottom - barH - 8f * d, valPaint)
                canvas.drawText(aqiSubLabels[i], cx, height - 10f * d, subPaint)
            } else {
                canvas.drawText("\u2014", cx, barBottom - 20f * d, subPaint)
            }
        }
    }

    private fun drawWind(
        canvas: Canvas,
        list: List<DailyPoint>,
        colW: Float,
        startX: Float,
        firstIdx: Int,
        lastIdx: Int
    ) {
        val maxW = cachedMaxW
        val barBottom = height - 38f * d
        val maxBarH = 74f * d

        for (i in firstIdx..lastIdx) {
            val item = list[i]
            val cx = startX + colW * (i + 0.5f)
            val barH = ((item.windSpeedMax / maxW).toFloat() * maxBarH).coerceAtLeast(10f * d)
            barPaint.color = Pal.INDIGO_L
            barRect.set(cx - 9f * d, barBottom - barH, cx + 9f * d, barBottom)
            canvas.drawRoundRect(barRect, 5f * d, 5f * d, barPaint)

            valPaint.color = Pal.DARK
            canvas.drawText(windLabels[i], cx, barBottom - barH - 7f * d, valPaint)
            drawWindArrow(canvas, cx, height - 18f * d, 6.5f * d, item.windDirDom, arrowPaint)
        }
    }
}

class HourlyForecastChartView(ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private var items: List<HourlyPoint> = emptyList()
    private var mode: ForecastMode = ForecastMode.CONDITIONS
    private val fontScale: Float = ctx.resources.configuration.fontScale.coerceIn(1f, 1.2f)

    // Reusable drawing primitives (no allocations in onDraw)
    private val clipRect = Rect()
    private val linePath = Path()
    private val barRect = RectF()
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    // Cached geometry & formatted labels
    private var cacheW = 0
    private var cacheH = 0
    private var cacheColW = 0f
    private var pts = FloatArray(0)
    private var hourLabels: Array<String> = emptyArray()
    private var tempLabels: Array<String> = emptyArray()
    private var rainLabels: Array<String> = emptyArray()
    private var aqiLabels: Array<String> = emptyArray()
    private var aqiColors: IntArray = IntArray(0)
    private var windLabels: Array<String> = emptyArray()
    private var cachedMaxAqi = 150
    private var cachedMaxW = 30.0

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
    private val subtleGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * d
        color = Color.argb(110, Color.red(Pal.DIVIDER), Color.green(Pal.DIVIDER), Color.blue(Pal.DIVIDER))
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
        cacheW = 0
        requestLayout()
        invalidate()
    }

    private fun viewportWidthPx(): Float {
        val parentView = parent as? View
        val pw = parentView?.width ?: 0
        if (pw > 0) return pw.toFloat()
        return (resources.displayMetrics.widthPixels - 32f * d).coerceAtLeast(240f * d)
    }

    private fun colWidthPx(): Float {
        val vw = viewportWidthPx()
        val raw = (vw - 8f * d) / 8.2f
        return raw.coerceIn(44f * d * fontScale, 60f * d)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val count = items.size.coerceAtLeast(1)
        val desiredW = (count * colWidthPx() + 8f * d).roundToInt()
        val minW = MeasureSpec.getSize(widthMeasureSpec)
        val h = (164f * d).roundToInt()
        setMeasuredDimension(max(desiredW, minW), h)
    }

    private fun shortHourLabel(label: String): String =
        if (label.endsWith(":00") && label.length == 5) "${label.substring(0, 2)}h" else label

    private fun ensureCache(w: Int, h: Int) {
        val list = items
        val n = list.size
        if (n == 0) return
        val colW = max(colWidthPx(), (w - 8f * d) / n)
        if (cacheW == w && cacheH == h && cacheColW == colW && hourLabels.size == n) return

        cacheW = w
        cacheH = h
        cacheColW = colW
        val startX = 4f * d

        hourLabels = Array(n) { i -> if (i == 0) "Nay" else shortHourLabel(list[i].hourLabel) }
        tempLabels = Array(n) { i -> "${list[i].temp.roundToInt()}\u00B0" }
        rainLabels = Array(n) { i -> if (list[i].precipProb > 0) "${list[i].precipProb}%" else "" }
        windLabels = Array(n) { i -> list[i].windSpeed.roundToInt().toString() }

        var maxAqiVal = 100
        var maxWVal = 20.0
        aqiLabels = Array(n) { i ->
            val aqi = list[i].aqi
            if (aqi != null) {
                if (aqi > maxAqiVal) maxAqiVal = aqi
                aqi.toString()
            } else {
                "\u2014"
            }
        }
        aqiColors = IntArray(n) { i ->
            val aqi = list[i].aqi
            if (aqi != null) WeatherData.aqiInfo(aqi).second else Pal.SUB
        }
        for (i in 0 until n) {
            if (list[i].windSpeed > maxWVal) maxWVal = list[i].windSpeed
        }
        cachedMaxAqi = maxAqiVal
        cachedMaxW = maxWVal

        var minT = Double.MAX_VALUE
        var maxT = -Double.MAX_VALUE
        for (it in list) {
            minT = min(minT, it.temp)
            maxT = max(maxT, it.temp)
        }
        val span = (maxT - minT).coerceAtLeast(3.0)
        val chartTop = 78f * d
        val chartBottom = 128f * d

        if (pts.size != n * 2) {
            pts = FloatArray(n * 2)
        }
        for (i in 0 until n) {
            val item = list[i]
            val cx = startX + colW * (i + 0.5f)
            val ratio = ((maxT - item.temp) / span).toFloat().coerceIn(0f, 1f)
            pts[i * 2] = cx
            pts[i * 2 + 1] = chartTop + ratio * (chartBottom - chartTop)
        }

        linePath.reset()
        buildSmoothPath(linePath, pts, n)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val n = items.size
        if (n == 0) return

        ensureCache(width, height)
        val colW = cacheColW
        val startX = 4f * d
        val showVerticalSep = mode != ForecastMode.CONDITIONS

        val hasClip = canvas.getClipBounds(clipRect)
        val firstIdx = if (hasClip) {
            (floor((clipRect.left - startX) / colW).toInt() - 1).coerceIn(0, n - 1)
        } else {
            0
        }
        val lastIdx = if (hasClip) {
            (floor((clipRect.right - startX) / colW).toInt() + 1).coerceIn(0, n - 1)
        } else {
            n - 1
        }

        for (i in firstIdx..lastIdx) {
            val cx = startX + colW * (i + 0.5f)
            timePaint.color = if (i == 0) Pal.INDIGO else Pal.DARK
            canvas.drawText(hourLabels[i], cx, 18f * d, timePaint)
            if (showVerticalSep && i > 0) {
                val sepX = startX + colW * i
                canvas.drawLine(sepX, 28f * d, sepX, height - 10f * d, subtleGridPaint)
            }
        }

        when (mode) {
            ForecastMode.CONDITIONS -> drawConditions(canvas, firstIdx, lastIdx)
            ForecastMode.AIR -> drawAir(canvas, colW, startX, firstIdx, lastIdx)
            ForecastMode.WIND -> drawWind(canvas, colW, startX, firstIdx, lastIdx)
        }
    }

    private fun drawConditions(
        canvas: Canvas,
        firstIdx: Int,
        lastIdx: Int
    ) {
        val iconSize = (20f * d).roundToInt()
        val iconTop = 28f * d

        canvas.drawPath(linePath, linePaint)

        for (i in firstIdx..lastIdx) {
            val item = items[i]
            val cx = pts[i * 2]
            val y = pts[i * 2 + 1]

            WeatherIconBitmapCache.get(context, Weather.iconRes(item.weatherCode, isDay = item.isDay), iconSize)?.let { bmp ->
                canvas.drawBitmap(bmp, cx - iconSize * 0.5f, iconTop, bitmapPaint)
            }

            dotPaint.color = Color.WHITE
            canvas.drawCircle(cx, y, 4f * d, dotPaint)
            dotPaint.color = Pal.INDIGO
            canvas.drawCircle(cx, y, 2.6f * d, dotPaint)

            canvas.drawText(tempLabels[i], cx, y - 8f * d, valPaint)
            if (item.precipProb > 0) {
                canvas.drawText(rainLabels[i], cx, height - 10f * d, rainPaint)
            }
        }
    }

    private fun drawAir(
        canvas: Canvas,
        colW: Float,
        startX: Float,
        firstIdx: Int,
        lastIdx: Int
    ) {
        val maxAqi = cachedMaxAqi
        val barBottom = height - 18f * d
        val maxBarH = 78f * d

        for (i in firstIdx..lastIdx) {
            val cx = startX + colW * (i + 0.5f)
            val aqi = items[i].aqi
            if (aqi != null) {
                val barH = ((aqi.toFloat() / maxAqi) * maxBarH).coerceAtLeast(10f * d)
                barPaint.color = aqiColors[i]
                barRect.set(cx - 8f * d, barBottom - barH, cx + 8f * d, barBottom)
                canvas.drawRoundRect(barRect, 5f * d, 5f * d, barPaint)
                canvas.drawText(aqiLabels[i], cx, barBottom - barH - 7f * d, valPaint)
            } else {
                canvas.drawText("\u2014", cx, barBottom - 20f * d, subPaint)
            }
        }
    }

    private fun drawWind(
        canvas: Canvas,
        colW: Float,
        startX: Float,
        firstIdx: Int,
        lastIdx: Int
    ) {
        val maxW = cachedMaxW
        val barBottom = height - 34f * d
        val maxBarH = 60f * d

        for (i in firstIdx..lastIdx) {
            val item = items[i]
            val cx = startX + colW * (i + 0.5f)
            val barH = ((item.windSpeed / maxW).toFloat() * maxBarH).coerceAtLeast(8f * d)
            barPaint.color = Pal.INDIGO_L
            barRect.set(cx - 8f * d, barBottom - barH, cx + 8f * d, barBottom)
            canvas.drawRoundRect(barRect, 5f * d, 5f * d, barPaint)

            canvas.drawText(windLabels[i], cx, barBottom - barH - 6f * d, valPaint)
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
