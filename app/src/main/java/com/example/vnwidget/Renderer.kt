package com.example.vnwidget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.RemoteViews
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToLong

object Renderer {
    const val DEFAULT_BG1 = "#FFFFFF"
    const val DEFAULT_BG2 = "#EAF2FB"
    const val DEFAULT_CLOCK = "#0F172A"
    const val DEFAULT_TEMP = "#0F172A"
    const val DEFAULT_DATE = "#1E293B"
    const val DEFAULT_FOOT = "#FFFFFF"
    const val DEFAULT_BORDER = "#FFFFFF"
    const val DEFAULT_OPACITY = 62
    const val DEFAULT_RADIUS = 28
    const val DEFAULT_BORDER_STYLE = 2
    const val DEFAULT_BORDER_W = 2
    const val DEFAULT_BORDER_ALPHA = 88
    const val DEFAULT_BORDER_GLOW = 65
    const val DEFAULT_FOOT_ALPHA = 45

    data class Style(
        val bg1: Int,
        val bg2: Int,
        val clock: Int,
        val temp: Int,
        val text: Int,
        val opacity: Int,
        val radius: Int,
        val borderStyle: Int,
        val borderW: Int,
        val borderColor: Int,
        val borderAlpha: Int,
        val glow: Int,
        val clockSp: Int,
        val tempSp: Int,
        val dateSp: Int,
        val scale: Int,
        val footColor: Int,
        val footAlpha: Int
    )

    data class PreviewOptions(
        val style: Style,
        val accIdx: Int,
        val h24: Boolean,
        val showLunar: Boolean,
        val showWeek: Boolean,
        val showExtra: Boolean,
        val locName: String,
        val fxOn: Boolean,
        val fxKindOverride: String? = null,
        val fxAlpha: Int = 70,
        val fxSoft: Int = 50
    )

    private class Target(val cls: Class<*>, val kind: String)

    private val DOW = arrayOf(
        "",
        "Ch\u1EE7 Nh\u1EADt",
        "Th\u1EE9 Hai",
        "Th\u1EE9 Ba",
        "Th\u1EE9 T\u01B0",
        "Th\u1EE9 N\u0103m",
        "Th\u1EE9 S\u00E1u",
        "Th\u1EE9 B\u1EA3y"
    )

    private val DOW_SHORT = arrayOf(
        "",
        "CN",
        "Th\u1EE9 2",
        "Th\u1EE9 3",
        "Th\u1EE9 4",
        "Th\u1EE9 5",
        "Th\u1EE9 6",
        "Th\u1EE9 7"
    )

    val ACC_NAMES: List<String> = listOf(
        "Cam",
        "\u0110\u1ECF",
        "Xanh l\u00E1",
        "Xanh d\u01B0\u01A1ng",
        "T\u00EDm",
        "H\u1ED3ng"
    )

    val ACC_COLORS: List<String> = listOf(
        "#F97316",
        "#EF4444",
        "#22C55E",
        "#3B82F6",
        "#8B5CF6",
        "#EC4899"
    )

    private val ACC: List<Int> = listOf(
        R.drawable.bg_acc0,
        R.drawable.bg_acc1,
        R.drawable.bg_acc2,
        R.drawable.bg_acc3,
        R.drawable.bg_acc4,
        R.drawable.bg_acc5
    )

    private val TARGETS: List<Target> = listOf(
        Target(Widget4x2::class.java, "4x2"),
        Target(Widget4x1::class.java, "4x1"),
        Target(Widget2x1::class.java, "2x1")
    )

    private val WEEK_CELL_IDS = intArrayOf(
        R.id.d0, R.id.d1, R.id.d2, R.id.d3, R.id.d4, R.id.d5, R.id.d6
    )
    private val WEEK_W_IDS = intArrayOf(
        R.id.d0_w, R.id.d1_w, R.id.d2_w, R.id.d3_w, R.id.d4_w, R.id.d5_w, R.id.d6_w
    )
    private val WEEK_D_IDS = intArrayOf(
        R.id.d0_d, R.id.d1_d, R.id.d2_d, R.id.d3_d, R.id.d4_d, R.id.d5_d, R.id.d6_d
    )
    private val WEEK_L_IDS = intArrayOf(
        R.id.d0_l, R.id.d1_l, R.id.d2_l, R.id.d3_l, R.id.d4_l, R.id.d5_l, R.id.d6_l
    )
    private val WEEK_T_IDS = intArrayOf(
        R.id.d0_t, R.id.d1_t, R.id.d2_t, R.id.d3_t, R.id.d4_t, R.id.d5_t, R.id.d6_t
    )
    private val FX_FLIPPER_IDS: Map<String, Int> = mapOf(
        "rain1" to R.id.fx_rain1,
        "rain2" to R.id.fx_rain2,
        "rain3" to R.id.fx_rain3,
        "snow" to R.id.fx_snow,
        "cloud" to R.id.fx_cloud,
        "fog" to R.id.fx_fog
    )
    private val FX_SLOT_IDS: Map<String, IntArray> = mapOf(
        "rain1" to intArrayOf(R.id.fx_rain1_a, R.id.fx_rain1_b),
        "rain2" to intArrayOf(R.id.fx_rain2_a, R.id.fx_rain2_b),
        "rain3" to intArrayOf(R.id.fx_rain3_a, R.id.fx_rain3_b),
        "snow" to intArrayOf(R.id.fx_snow_a, R.id.fx_snow_b),
        "cloud" to intArrayOf(R.id.fx_cloud_a, R.id.fx_cloud_b, R.id.fx_cloud_c, R.id.fx_cloud_d),
        "fog" to intArrayOf(R.id.fx_fog_a, R.id.fx_fog_b, R.id.fx_fog_c, R.id.fx_fog_d)
    )

    private fun withAlpha(color: Int, alpha: Int): Int =
        (alpha.coerceIn(0, 255) shl 24) or (color and 0x00FFFFFF)

    private fun blendColor(c1: Int, c2: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val r = (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * f).toInt().coerceIn(0, 255)
        val g = (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * f).toInt().coerceIn(0, 255)
        val b = (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * f).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private val updateLock = Any()
    private val measurePaintLocal = ThreadLocal.withInitial { Paint(Paint.ANTI_ALIAS_FLAG) }

    private fun layoutFor(kind: String, withFx: Boolean): Int = when (kind) {
        "4x2" -> if (withFx) R.layout.widget_4x2 else R.layout.widget_4x2_nofx
        "4x1" -> if (withFx) R.layout.widget_4x1 else R.layout.widget_4x1_nofx
        else -> if (withFx) R.layout.widget_2x1 else R.layout.widget_2x1_nofx
    }

    fun bgSize(kind: String): Triple<Int, Int, Float> = when (kind) {
        "4x2" -> Triple(736, 400, 1030f)
        "4x1" -> Triple(736, 200, 1030f)
        else -> Triple(520, 260, 500f)
    }

    fun kindFor(p: SharedPreferences, minW: Int, maxH: Int, fallback: String): String {
        if (minW <= 0 || maxH <= 0) return fallback
        val showWeek = p.getBoolean("show_week", true)
        val h4x2 = if (showWeek) 135 else 115
        return when {
            minW < 200 -> "2x1"
            maxH >= h4x2 -> "4x2"
            else -> "4x1"
        }
    }

    private fun lineHeightDp(
        dpSize: Float,
        bold: Boolean,
        dens: Float,
        emojiBufferDp: Float = 0f
    ): Float {
        val paint = measurePaintLocal.get()!!.apply {
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            textSize = dpSize.coerceAtLeast(7f) * dens
        }
        val fm = paint.fontMetrics
        val realDp = (fm.descent - fm.ascent) / dens
        return max(realDp, dpSize * 1.15f) + emojiBufferDp
    }

    private fun measureTextDp(
        text: String,
        dpSize: Float,
        bold: Boolean,
        dens: Float
    ): Float {
        if (text.isEmpty()) return 0f
        val paint = measurePaintLocal.get()!!.apply {
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            textSize = dpSize.coerceAtLeast(7f) * dens
        }
        return paint.measureText(text) / dens
    }

    fun hexColor(s: String?, def: Int): Int {
        val t = (s ?: "").trim()
        val fixed = if (t.startsWith("#")) t else "#$t"
        return try {
            Color.parseColor(fixed)
        } catch (_: Exception) {
            def
        }
    }

    fun minRadiusDp(c: Context): Int {
        var r = 16
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                val px = c.resources.getDimension(android.R.dimen.system_app_widget_background_radius)
                r = (px / c.resources.displayMetrics.density).toInt()
            } catch (_: Exception) {
            }
        }
        return max(r, 20)
    }

    fun styleFrom(p: SharedPreferences): Style {
        fun col(key: String, def: String): Int =
            hexColor(p.getString(key, def), Color.parseColor(def))

        return Style(
            bg1 = col("col_bg1", DEFAULT_BG1),
            bg2 = col("col_bg2", DEFAULT_BG2),
            clock = col("col_clock", DEFAULT_CLOCK),
            temp = col("col_temp", DEFAULT_TEMP),
            text = col("col_date", DEFAULT_DATE),
            opacity = p.getInt("bgop", DEFAULT_OPACITY),
            radius = p.getInt("radius", DEFAULT_RADIUS),
            borderStyle = p.getInt("border_style", DEFAULT_BORDER_STYLE),
            borderW = p.getInt("border_w", DEFAULT_BORDER_W),
            borderColor = col("col_border", DEFAULT_BORDER),
            borderAlpha = p.getInt("border_alpha", DEFAULT_BORDER_ALPHA),
            glow = p.getInt("border_glow", DEFAULT_BORDER_GLOW),
            clockSp = p.getInt("clock_sp", 46),
            tempSp = p.getInt("temp_sp", 34),
            dateSp = p.getInt("date_sp", 15),
            scale = p.getInt("scale", 100),
            footColor = col("col_foot", DEFAULT_FOOT),
            footAlpha = p.getInt("foot_alpha", DEFAULT_FOOT_ALPHA)
        )
    }

    fun makeBg(w: Int, h: Int, s: Style, refW: Float, density: Float): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val ratio = w.toFloat() / refW
        val alpha = s.opacity.coerceIn(0, 100) * 255 / 100
        val r = s.radius.toFloat() * density * ratio
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (s.borderStyle == 2) {
            val midColor = blendColor(s.bg1, s.bg2, 0.45f)
            paint.shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(
                    withAlpha(s.bg1, (alpha * 1.08f).toInt()),
                    withAlpha(midColor, (alpha * 0.90f).toInt()),
                    withAlpha(s.bg2, (alpha * 1.02f).toInt())
                ),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
            cv.drawRoundRect(rect, r, r, paint)
            drawLiquidGlassSurface(cv, rect, r, s)
        } else {
            paint.shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                withAlpha(s.bg1, alpha),
                withAlpha(s.bg2, alpha),
                Shader.TileMode.CLAMP
            )
            cv.drawRoundRect(rect, r, r, paint)
        }
        drawBorder(cv, rect, r, s, density * ratio)
        return bmp
    }

    private fun drawLiquidGlassSurface(cv: Canvas, rect: RectF, r: Float, s: Style) {
        val glow = s.glow.coerceIn(0, 100).toFloat() / 100f
        val rimA = s.borderAlpha.coerceIn(0, 100).toFloat() / 100f
        val intensity = glow * (0.45f + 0.55f * rimA)
        if (intensity <= 0.01f) return

        val w = rect.width()
        val h = rect.height()
        val sheenScale = if (s.opacity == 0) 0.55f else 1f
        val clip = Path()
        clip.addRoundRect(rect, r, r, Path.Direction.CW)

        cv.save()
        cv.clipPath(clip)

        // Domed top-left specular lens sheen
        val topLens = Paint(Paint.ANTI_ALIAS_FLAG)
        topLens.shader = RadialGradient(
            w * 0.16f,
            -h * 0.14f,
            max(1f, max(w, h) * 0.74f),
            intArrayOf(
                withAlpha(Color.WHITE, (74f * intensity * sheenScale).toInt()),
                withAlpha(Color.WHITE, (24f * intensity * sheenScale).toInt()),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        cv.drawRect(rect, topLens)

        // Curved upper meniscus highlight band
        val topMeniscus = Paint(Paint.ANTI_ALIAS_FLAG)
        topMeniscus.shader = LinearGradient(
            0f, 0f, 0f, max(1f, h * 0.24f),
            intArrayOf(
                withAlpha(Color.WHITE, (58f * intensity * sheenScale).toInt()),
                withAlpha(Color.WHITE, (14f * intensity * sheenScale).toInt()),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        cv.drawRect(0f, 0f, w, h * 0.24f, topMeniscus)

        // Internal light bounce along bottom-right curved lip
        val bottomBounce = Paint(Paint.ANTI_ALIAS_FLAG)
        bottomBounce.shader = RadialGradient(
            w * 0.88f,
            h * 1.12f,
            max(1f, max(w, h) * 0.56f),
            intArrayOf(
                withAlpha(Color.WHITE, (48f * intensity * sheenScale).toInt()),
                withAlpha(Pal.SKY_100, (16f * intensity * sheenScale).toInt()),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.50f, 1f),
            Shader.TileMode.CLAMP
        )
        cv.drawRect(rect, bottomBounce)

        cv.restore()
    }

    private fun drawBorder(cv: Canvas, rect: RectF, r: Float, s: Style, unit: Float) {
        if (s.borderStyle == 0) return
        val w = max(1f, s.borderW.toFloat() * unit)
        val alpha = s.borderAlpha.coerceIn(0, 100) * 255 / 100
        val glow = s.glow.coerceIn(0, 100).toFloat() / 100f
        val half = w / 2f
        val inset = RectF(rect.left + half, rect.top + half, rect.right - half, rect.bottom - half)
        val rInset = max(0f, r - half)
        val clip = Path()
        clip.addRoundRect(rect, r, r, Path.Direction.CW)

        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.style = Paint.Style.STROKE
        p.strokeWidth = w

        when (s.borderStyle) {
            1 -> {
                p.color = withAlpha(s.borderColor, alpha)
                cv.drawRoundRect(inset, rInset, rInset, p)
            }
            2 -> {
                // 1. Soft dual-corner inner specular bloom (curved glass depth)
                if (glow > 0.01f && alpha > 0) {
                    val gp = Paint(Paint.ANTI_ALIAS_FLAG)
                    gp.style = Paint.Style.STROKE
                    gp.strokeWidth = 3.6f * w
                    gp.shader = LinearGradient(
                        rect.left, rect.top, rect.right, rect.bottom,
                        intArrayOf(
                            withAlpha(s.borderColor, (alpha * 0.62f * glow).toInt()),
                            withAlpha(s.borderColor, (alpha * 0.14f * glow).toInt()),
                            Color.TRANSPARENT,
                            Color.TRANSPARENT,
                            withAlpha(s.borderColor, (alpha * 0.12f * glow).toInt()),
                            withAlpha(s.borderColor, (alpha * 0.42f * glow).toInt())
                        ),
                        floatArrayOf(0f, 0.26f, 0.48f, 0.62f, 0.82f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    gp.maskFilter = BlurMaskFilter(max(1f, 2.8f * w), BlurMaskFilter.Blur.NORMAL)
                    cv.save()
                    cv.clipPath(clip)
                    cv.drawRoundRect(rect, r, r, gp)
                    cv.restore()
                }

                // 2. Crisp outer hairline + subtle bottom-edge depth rim for separation on light or dark wallpapers
                val hairW = max(1f, 1.0f * unit)
                val hairHalf = hairW / 2f
                val hairRect = RectF(
                    rect.left + hairHalf,
                    rect.top + hairHalf,
                    rect.right - hairHalf,
                    rect.bottom - hairHalf
                )
                val rHair = max(0f, r - hairHalf)
                val hairP = Paint(Paint.ANTI_ALIAS_FLAG)
                hairP.style = Paint.Style.STROKE
                hairP.strokeWidth = hairW
                if (Fx.isLightBg(s.bg1, s.bg2)) {
                    hairP.shader = LinearGradient(
                        rect.left, rect.top, rect.right, rect.bottom,
                        intArrayOf(
                            withAlpha(Pal.DARK, 36),
                            withAlpha(Pal.DARK, 48),
                            withAlpha(Pal.DARK, 64)
                        ),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                } else {
                    hairP.color = withAlpha(Color.WHITE, 36)
                }
                cv.drawRoundRect(hairRect, rHair, rHair, hairP)

                // 3. Crisp 135-deg dual-corner specular rim (top-left glint + bottom-right bounce)
                val rimW = max(1.2f, 0.95f * w)
                val rimHalf = rimW / 2f
                val rimRect = RectF(
                    rect.left + rimHalf,
                    rect.top + rimHalf,
                    rect.right - rimHalf,
                    rect.bottom - rimHalf
                )
                val rRim = max(0f, r - rimHalf)
                p.strokeWidth = rimW
                p.shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(
                        withAlpha(s.borderColor, alpha),
                        withAlpha(s.borderColor, (alpha * 0.52f).toInt()),
                        withAlpha(s.borderColor, (alpha * 0.08f).toInt()),
                        withAlpha(s.borderColor, (alpha * 0.08f).toInt()),
                        withAlpha(s.borderColor, (alpha * 0.36f).toInt()),
                        withAlpha(s.borderColor, (alpha * 0.78f).toInt())
                    ),
                    floatArrayOf(0f, 0.18f, 0.40f, 0.60f, 0.82f, 1f),
                    Shader.TileMode.CLAMP
                )
                cv.drawRoundRect(rimRect, rRim, rRim, p)

                // 4. Fine secondary inner refractive bevel along top-left arc
                if (glow > 0.05f && alpha > 0) {
                    val subW = max(1f, 0.45f * w)
                    val subOff = rimW + 0.55f * unit
                    val subRect = RectF(
                        rect.left + subOff,
                        rect.top + subOff,
                        rect.right - subOff,
                        rect.bottom - subOff
                    )
                    if (subRect.width() > 4f && subRect.height() > 4f) {
                        val sp = Paint(Paint.ANTI_ALIAS_FLAG)
                        sp.style = Paint.Style.STROKE
                        sp.strokeWidth = subW
                        sp.shader = LinearGradient(
                            rect.left, rect.top, rect.right * 0.58f, rect.bottom * 0.58f,
                            intArrayOf(
                                withAlpha(Color.WHITE, (alpha * 0.58f * glow).toInt()),
                                withAlpha(Color.WHITE, (alpha * 0.14f * glow).toInt()),
                                Color.TRANSPARENT
                            ),
                            floatArrayOf(0f, 0.52f, 1f),
                            Shader.TileMode.CLAMP
                        )
                        cv.drawRoundRect(subRect, max(0f, r - subOff), max(0f, r - subOff), sp)
                    }
                }
            }
            else -> {
                val gp = Paint(Paint.ANTI_ALIAS_FLAG)
                gp.style = Paint.Style.STROKE
                gp.strokeWidth = 6f * w
                gp.color = withAlpha(s.borderColor, (alpha.toFloat() * glow).toInt())
                gp.maskFilter = BlurMaskFilter(max(1f, 5f * w), BlurMaskFilter.Blur.NORMAL)
                cv.save()
                cv.clipPath(clip)
                cv.drawRoundRect(rect, r, r, gp)
                cv.restore()

                p.color = withAlpha(s.borderColor, alpha / 2)
                p.strokeWidth = max(1f, w / 2f)
                cv.drawRoundRect(inset, rInset, rInset, p)
            }
        }
    }

    fun makeRound(
        w: Int,
        h: Int,
        color: Int,
        alphaPct: Int,
        radiusDp: Int,
        refW: Float,
        density: Float
    ): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val r = radiusDp.toFloat() * density * (w.toFloat() / refW)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val a = alphaPct.coerceIn(0, 100) * 255 / 100
        p.color = withAlpha(color, a)
        cv.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, p)
        return bmp
    }

    private fun makeGlassPill(
        w: Int,
        h: Int,
        s: Style,
        radiusDp: Int,
        refW: Float,
        density: Float
    ): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val ratio = w.toFloat() / refW
        val unit = density * ratio
        val r = radiusDp.toFloat() * unit
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val isLight = Fx.isLightBg(s.bg1, s.bg2)
        val pct = s.footAlpha.coerceIn(0, 100)
        if (pct == 0) return bmp
        val baseA = pct * 255 / 100

        val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
        fillP.shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            withAlpha(s.footColor, (baseA * 1.12f).toInt()),
            withAlpha(s.footColor, (baseA * 0.78f).toInt()),
            Shader.TileMode.CLAMP
        )
        cv.drawRoundRect(rect, r, r, fillP)

        val strokeW = max(1f, 0.9f * unit)
        val half = strokeW / 2f
        val inset = RectF(half, half, w - half, h - half)
        val rIn = max(0f, r - half)

        if (isLight) {
            val sepP = Paint(Paint.ANTI_ALIAS_FLAG)
            sepP.style = Paint.Style.STROKE
            sepP.strokeWidth = strokeW
            sepP.color = withAlpha(Pal.DARK, 34)
            cv.drawRoundRect(inset, rIn, rIn, sepP)
        }

        val rimP = Paint(Paint.ANTI_ALIAS_FLAG)
        rimP.style = Paint.Style.STROKE
        rimP.strokeWidth = strokeW
        val rimA = (s.borderAlpha.coerceIn(0, 100) * 255 / 100)
        rimP.shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(
                withAlpha(Color.WHITE, (rimA * 0.78f).toInt()),
                withAlpha(Color.WHITE, (rimA * 0.10f).toInt()),
                withAlpha(Color.WHITE, (rimA * 0.52f).toInt())
            ),
            floatArrayOf(0f, 0.50f, 1f),
            Shader.TileMode.CLAMP
        )
        cv.drawRoundRect(inset, rIn, rIn, rimP)
        return bmp
    }

    private fun aqiBadge(aqi: Int): Pair<String, String> = when {
        aqi <= 50 -> "\uD83D\uDFE2" to "T\u1ED1t"
        aqi <= 100 -> "\uD83D\uDFE1" to "TB"
        aqi <= 150 -> "\uD83D\uDFE0" to "K\u00E9m"
        aqi <= 200 -> "\uD83D\uDD34" to "X\u1EA5u"
        aqi <= 300 -> "\uD83D\uDFE3" to "R\u1EA5t x\u1EA5u"
        else -> "\uD83D\uDFE4" to "Nguy h\u1EA1i"
    }

    fun widgetSyncSignature(
        c: Context,
        p: SharedPreferences = c.getSharedPreferences("vnwidget", 0)
    ): String {
        val cal = Calendar.getInstance()
        val dayKey = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
        val last = p.getLong("last", 0L)
        val aHash = if (p.contains("ajson_hash")) {
            p.getInt("ajson_hash", -1)
        } else {
            p.getString("ajson", null)?.hashCode() ?: -1
        }
        val name = p.getString("name", Weather.DEFAULT_NAME) ?: Weather.DEFAULT_NAME
        val lat = p.getString("lat", Weather.DEFAULT_LAT) ?: Weather.DEFAULT_LAT
        val lon = p.getString("lon", Weather.DEFAULT_LON) ?: Weather.DEFAULT_LON
        return "$dayKey|$last|$aHash|$name|$lat|$lon"
    }

    private fun previewSyncSignature(
        c: Context,
        p: SharedPreferences,
        opts: PreviewOptions
    ): String {
        val base = widgetSyncSignature(c, p)
        val ver = AppUpdater.currentVersionName(c)
        val optHash = listOf(
            opts.style,
            opts.accIdx,
            opts.h24,
            opts.showLunar,
            opts.showWeek,
            opts.showExtra
        ).hashCode()
        return "$base|$ver|$optHash"
    }

    fun updateAll(c: Context, refreshPreviews: Boolean = false) {
        synchronized(updateLock) {
            val mgr = AppWidgetManager.getInstance(c)
            val p = c.getSharedPreferences("vnwidget", 0)
            val opts = defaultPreviewOptions(p)
            val hasWjson = !p.getString("wjson", null).isNullOrBlank()
            val snap = WeatherData.load(p)
            val withFx = opts.fxOn
            for (t in TARGETS) {
                val ids = mgr.getAppWidgetIds(ComponentName(c, t.cls))
                for (wid in ids) {
                    val optsBundle = mgr.getAppWidgetOptions(wid)
                    val validSizes: List<SizeF> = if (Build.VERSION.SDK_INT >= 31) {
                        val raw = if (Build.VERSION.SDK_INT >= 33) {
                            optsBundle.getParcelableArrayList(
                                AppWidgetManager.OPTION_APPWIDGET_SIZES,
                                SizeF::class.java
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            optsBundle.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                        }
                        raw?.filter { it.width > 0f && it.height > 0f }
                            ?.distinctBy { (it.width / 10f).toInt() to (it.height / 10f).toInt() }
                            ?.take(8)
                            .orEmpty()
                    } else {
                        emptyList()
                    }

                    var updated = false
                    if (Build.VERSION.SDK_INT >= 31 && validSizes.isNotEmpty()) {
                        try {
                            val mapped = validSizes.associateWith { sz ->
                                val w = sz.width.toInt()
                                val h = sz.height.toInt()
                                val kind = kindFor(p, w, h, t.kind)
                                buildInternal(
                                    c,
                                    layoutFor(kind, withFx),
                                    kind,
                                    opts,
                                    isPreview = false,
                                    previewW = 0,
                                    previewH = 0,
                                    availW = w,
                                    availH = h,
                                    isPinPreview = false,
                                    withFx = withFx,
                                    snap = snap,
                                    hasWjson = hasWjson
                                )
                            }
                            mgr.updateAppWidget(wid, RemoteViews(mapped))
                            updated = true
                        } catch (_: Throwable) {
                            // Fall back to single-size update when an OEM launcher rejects multi-size RemoteViews
                        }
                    }
                    if (!updated) {
                        try {
                            val minW = optsBundle.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
                            val maxH = optsBundle.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
                            val kind = kindFor(p, minW, maxH, t.kind)
                            mgr.updateAppWidget(
                                wid,
                                buildInternal(
                                    c,
                                    layoutFor(kind, withFx),
                                    kind,
                                    opts,
                                    isPreview = false,
                                    previewW = 0,
                                    previewH = 0,
                                    availW = minW,
                                    availH = maxH,
                                    isPinPreview = false,
                                    withFx = withFx,
                                    snap = snap,
                                    hasWjson = hasWjson
                                )
                            )
                        } catch (_: Throwable) {
                        }
                    }
                }
            }
            p.edit().putString("last_render_sig", widgetSyncSignature(c, p)).apply()
            if (refreshPreviews) {
                updateSystemPreviewsInternal(c, force = true, opts = opts, snap = snap, hasWjson = hasWjson, prefs = p)
            }
        }
    }

    private fun defaultPreviewOptions(p: SharedPreferences): PreviewOptions = PreviewOptions(
        style = styleFrom(p),
        accIdx = p.getInt("acc", 0),
        h24 = p.getBoolean("h24", true),
        showLunar = p.getBoolean("show_lunar", true),
        showWeek = p.getBoolean("show_week", true),
        showExtra = p.getBoolean("show_extra", true),
        locName = p.getString("name", Weather.DEFAULT_NAME) ?: Weather.DEFAULT_NAME,
        fxOn = p.getBoolean("fx_on", false),
        fxKindOverride = null,
        fxAlpha = p.getInt("fx_alpha", 70),
        fxSoft = p.getInt("fx_soft", 50)
    )

    fun build(c: Context, layout: Int, kind: String, availW: Int = 0, availH: Int = 0): RemoteViews {
        val p = c.getSharedPreferences("vnwidget", 0)
        val opts = defaultPreviewOptions(p)
        val hasWjson = !p.getString("wjson", null).isNullOrBlank()
        val snap = WeatherData.load(p)
        val withFx = opts.fxOn && layout == layoutFor(kind, true)
        return buildInternal(
            c,
            layout,
            kind,
            opts,
            isPreview = false,
            previewW = 0,
            previewH = 0,
            availW = availW,
            availH = availH,
            isPinPreview = false,
            withFx = withFx,
            snap = snap,
            hasWjson = hasWjson
        )
    }

    fun buildPinPreview(
        c: Context,
        kind: String,
        optsOverride: PreviewOptions? = null
    ): RemoteViews {
        val p = c.getSharedPreferences("vnwidget", 0)
        val opts = optsOverride ?: defaultPreviewOptions(p)
        val hasWjson = !p.getString("wjson", null).isNullOrBlank()
        val snap = WeatherData.load(p)
        val (wDp, hDp) = when (kind) {
            "4x2" -> Pair(336, 176)
            "4x1" -> Pair(336, 82)
            else -> Pair(170, 82)
        }
        return buildInternal(
            c,
            layoutFor(kind, withFx = false),
            kind,
            opts,
            isPreview = false,
            previewW = 0,
            previewH = 0,
            availW = wDp,
            availH = hDp,
            isPinPreview = true,
            withFx = false,
            snap = snap,
            hasWjson = hasWjson
        )
    }

    fun updateSystemPreviews(c: Context, force: Boolean = false) {
        if (Build.VERSION.SDK_INT < 35) return
        val p = c.getSharedPreferences("vnwidget", 0)
        val opts = defaultPreviewOptions(p)
        val hasWjson = !p.getString("wjson", null).isNullOrBlank()
        val snap = WeatherData.load(p)
        updateSystemPreviewsInternal(c, force, opts, snap, hasWjson, p)
    }

    private fun updateSystemPreviewsInternal(
        c: Context,
        force: Boolean,
        opts: PreviewOptions,
        snap: WeatherSnapshot?,
        hasWjson: Boolean,
        prefs: SharedPreferences
    ) {
        if (Build.VERSION.SDK_INT < 35) return
        val sig = previewSyncSignature(c, prefs, opts)
        if (!force && sig == prefs.getString("last_preview_sig", null)) return
        val mgr = AppWidgetManager.getInstance(c)
        var allOk = true
        for (t in TARGETS) {
            try {
                val (wDp, hDp) = when (t.kind) {
                    "4x2" -> Pair(336, 176)
                    "4x1" -> Pair(336, 82)
                    else -> Pair(170, 82)
                }
                val rv = buildInternal(
                    c,
                    layoutFor(t.kind, withFx = false),
                    t.kind,
                    opts,
                    isPreview = false,
                    previewW = 0,
                    previewH = 0,
                    availW = wDp,
                    availH = hDp,
                    isPinPreview = true,
                    withFx = false,
                    snap = snap,
                    hasWjson = hasWjson
                )
                mgr.setWidgetPreview(
                    ComponentName(c, t.cls),
                    AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                    rv
                )
            } catch (_: Throwable) {
                allOk = false
            }
        }
        if (allOk) {
            prefs.edit().putString("last_preview_sig", sig).apply()
        }
    }

    fun buildPreviewView(
        c: Context,
        kind: String,
        opts: PreviewOptions,
        parent: ViewGroup,
        widthPx: Int,
        heightPx: Int
    ): View {
        val p = c.getSharedPreferences("vnwidget", 0)
        val hasWjson = !p.getString("wjson", null).isNullOrBlank()
        val snap = WeatherData.load(p)
        val dens = c.resources.displayMetrics.density
        val availWDp = if (widthPx > 0 && dens > 0f) (widthPx / dens).toInt() else 0
        val availHDp = if (heightPx > 0 && dens > 0f) (heightPx / dens).toInt() else 0
        val rv = buildInternal(
            c,
            layoutFor(kind, withFx = false),
            kind,
            opts,
            isPreview = true,
            previewW = widthPx,
            previewH = heightPx,
            availW = availWDp,
            availH = availHDp,
            isPinPreview = false,
            withFx = false,
            snap = snap,
            hasWjson = hasWjson
        )
        val view = rv.apply(c, parent)
        view.setBackgroundColor(Color.TRANSPARENT)

        val st = opts.style.copy(radius = max(opts.style.radius, minRadiusDp(c)))
        val radiusPx = st.radius.toFloat() * dens

        // Attach live animated weather FX layer directly into fx_box
        val fxKind = if (!opts.fxOn) {
            "none"
        } else {
            opts.fxKindOverride ?: snap?.let { Fx.kindForCode(it.weatherCode) } ?: "none"
        }
        val fxBox = view.findViewById<FrameLayout>(R.id.fx_box)
        if (fxBox != null && fxKind != "none") {
            val fw = max(120, widthPx / 2)
            val fh = max(60, heightPx / 2)
            val rFx = radiusPx * 0.5f
            val inset = if (Fx.fade(fxKind)) 0 else (st.radius.toFloat() * 0.3f * dens + 3f * dens).toInt()
            val fxView = Fx.previewView(
                c,
                fxKind,
                fw,
                fh,
                opts.fxAlpha,
                Fx.isLightBg(st.bg1, st.bg2),
                rFx,
                opts.fxSoft,
                inset
            )
            fxBox.setPadding(0, 0, 0, 0)
            fxBox.addView(
                fxView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }

        // Shape-matched rounded outline so optional shadow hugs the widget contour with transparent exterior
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                outline.setRoundRect(0, 0, v.width, v.height, radiusPx)
            }
        }
        view.clipToOutline = false
        if (st.opacity >= 25 || st.borderStyle == 2) {
            view.elevation = if (st.borderStyle == 2) 7f * dens else 4f * dens
            if (Build.VERSION.SDK_INT >= 28) {
                val shadowCol = if (st.borderStyle == 2) Pal.SHADOW_GLASS else Pal.SHADOW_FLAT
                view.outlineAmbientShadowColor = shadowCol
                view.outlineSpotShadowColor = shadowCol
            }
        } else {
            view.elevation = 0f
        }
        return view
    }

    private fun buildInternal(
        c: Context,
        layout: Int,
        kind: String,
        opts: PreviewOptions,
        isPreview: Boolean,
        previewW: Int,
        previewH: Int,
        availW: Int,
        availH: Int,
        isPinPreview: Boolean,
        withFx: Boolean,
        snap: WeatherSnapshot?,
        hasWjson: Boolean
    ): RemoteViews {
        val useFallback = isPreview || isPinPreview
        val rv = RemoteViews(c.packageName, layout)
        val cal = Calendar.getInstance()
        val isTall = kind == "4x2"
        val dens = c.resources.displayMetrics.density

        val defW = if (kind == "2x1") 170 else 320
        val defH = if (isTall) 172 else 82
        val effW = if (availW > 0) availW else defW
        val effH = if (availH > 0) availH else defH

        val baseStyle = opts.style
        val st = baseStyle.copy(radius = max(baseStyle.radius, minRadiusDp(c)))
        val textCol = st.text
        val subCol = withAlpha(textCol, 190)
        val sc = st.scale.toFloat() / 100f
        val accRes = ACC[opts.accIdx.coerceIn(0, ACC.size - 1)]
        val sunCol = Pal.RED_600

        fun vis(viewId: Int, show: Boolean) {
            rv.setViewVisibility(viewId, if (show) View.VISIBLE else View.GONE)
        }

        fun setDpText(viewId: Int, dpVal: Float) {
            rv.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_DIP, dpVal.coerceAtLeast(7f))
        }

        fun dpPx(dpVal: Int): Int = (dpVal * dens + 0.5f).toInt()

        fun dpPxF(dpVal: Float): Int = (dpVal * dens + 0.5f).toInt()

        fun isoDate(calObj: Calendar): String = String.format(
            Locale.US,
            "%04d-%02d-%02d",
            calObj.get(Calendar.YEAR),
            calObj.get(Calendar.MONTH) + 1,
            calObj.get(Calendar.DAY_OF_MONTH)
        )

        val day = cal.get(Calendar.DAY_OF_MONTH)
        val month = cal.get(Calendar.MONTH) + 1
        val year = cal.get(Calendar.YEAR)
        val lunar = Lunar.convert(day, month, year)
        val dow = cal.get(Calendar.DAY_OF_WEEK)

        val dailyByIso = snap?.daily?.associateBy { it.isoDate }.orEmpty()
        val rawLocName = opts.locName.ifBlank { Weather.DEFAULT_NAME }.trim()
        val locShort = if (rawLocName.length > 16) rawLocName.take(15) + "\u2026" else rawLocName

        var aqiShort = ""
        var aqiBrief = ""
        val usAqi = snap?.air?.usAqi
        val pm25 = snap?.air?.pm25
        if (usAqi != null && usAqi >= 0) {
            val (aqiDot, shortLbl) = aqiBadge(usAqi)
            aqiBrief = "$aqiDot AQI $usAqi \u2022 $shortLbl"
            aqiShort = if (pm25 != null && pm25 >= 0.0 && effW >= 305) {
                "$aqiBrief \u2022 PM2.5 ${pm25.roundToLong()}"
            } else {
                aqiBrief
            }
        }

        var wIconRes = 0
        var wTempTxt = ""
        val wDescTxt: String
        var wLocTxt = "\uD83D\uDCCD $locShort"
        var extraLine1 = ""
        var extraLine2 = ""
        var humShort = ""

        if (snap != null) {
            val pop0 = snap.precipTodayProb ?: 0
            wIconRes = Weather.iconRes(snap.weatherCode, snap.isDay)
            wTempTxt = "${snap.temp.roundToLong()}\u00B0"
            wDescTxt = "${Weather.desc(snap.weatherCode)} \u2022 \uD83D\uDCA7$pop0%"

            val uv = snap.uvTodayMax
            wLocTxt = if (uv != null) {
                "\uD83D\uDCCD $locShort \u2022 UV ${uv.roundToLong()}"
            } else {
                "\uD83D\uDCCD $locShort"
            }

            val line1 = ArrayList<String>(2)
            snap.humidity?.let { hum ->
                humShort = "\u1EA8m ${hum.roundToLong()}%"
                line1.add(humShort)
            }
            snap.windSpeed?.let { wind ->
                line1.add("Gi\u00F3 ${wind.roundToLong()} km/h")
            }
            extraLine1 = line1.joinToString(" \u2022 ")
            extraLine2 = aqiShort
        } else if (hasWjson) {
            wDescTxt = "L\u1ED7i d\u1EEF li\u1EC7u th\u1EDDi ti\u1EBFt"
        } else if (useFallback) {
            wIconRes = R.drawable.ic_wx_partly
            wTempTxt = "19\u00B0"
            wDescTxt = "Nhi\u1EC1u m\u00E2y \u2022 \uD83D\uDCA745%"
            wLocTxt = "\uD83D\uDCCD $locShort \u2022 UV 3"
            humShort = "\u1EA8m 67%"
            extraLine1 = "\u1EA8m 67% \u2022 Gi\u00F3 9 km/h"
            aqiBrief = "\uD83D\uDFE2 AQI 42 \u2022 T\u1ED1t"
            extraLine2 = if (effW >= 305) {
                "$aqiBrief \u2022 PM2.5 11"
            } else {
                aqiBrief
            }
        } else {
            wDescTxt = "\u0110ang t\u1EA3i th\u1EDDi ti\u1EBFt\u2026"
        }

        // Keep fixed Mon..Sun columns while rolling past weekdays forward to the next 7 days
        val todaySlot = (dow + 5) % 7
        val weekDays = Array(7) { i ->
            val offsetDays = (i - todaySlot + 7) % 7
            (cal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_MONTH, offsetDays)
            }
        }
        var hasWeekWeather = useFallback
        if (!hasWeekWeather && dailyByIso.isNotEmpty()) {
            for (dCal in weekDays) {
                if (dailyByIso.containsKey(isoDate(dCal))) {
                    hasWeekWeather = true
                    break
                }
            }
        }

        val clockMul = when (kind) {
            "2x1" -> 0.65f
            "4x1" -> 0.75f
            "4x2" -> 0.88f
            else -> 1f
        }
        val tempMul = when (kind) {
            "2x1" -> 0.7f
            "4x1" -> 0.8f
            "4x2" -> 0.90f
            else -> 1f
        }
        val dateMul = when (kind) {
            "2x1" -> 0.7f
            "4x1" -> 0.85f
            "4x2" -> 0.92f
            else -> 1f
        }

        var extraText = if (opts.showExtra) {
            listOf(extraLine1, extraLine2).filter { it.isNotEmpty() }.joinToString("\n")
        } else {
            ""
        }

        var fitScale = 1f
        val padH = if (effW < 300) 10 else 12
        var padV = 7f
        var weekPadV = 3f
        var weekCellPadV = 2f
        var weekLineGap = 0f

        val weekTextDp = 9.0f
        val weekIconBaseDp = 25.0f
        val maxCellIconDp = (((effW - padH * 2 - 6).coerceAtLeast(154) / 7f) - 4f).coerceIn(18f, 30f)
        fun weekIconSize(scaleFactor: Float): Float =
            (weekIconBaseDp * scaleFactor).coerceIn(18f, maxCellIconDp)

        if (isTall) {
            fun estimateHeight(extraLines: Int, vertPad: Float, scaleGuess: Float): Float {
                val gSc = sc * scaleGuess
                val clockH = lineHeightDp(st.clockSp * clockMul * scaleGuess, true, dens)
                val dateH = lineHeightDp(st.dateSp * dateMul * scaleGuess, true, dens) + 2f
                val lunarH = if (opts.showLunar) {
                    lineHeightDp(11f * gSc, true, dens) + 7f
                } else {
                    0f
                }
                val leftH = clockH + dateH + lunarH

                val tempH = max(lineHeightDp(st.tempSp * tempMul * scaleGuess, true, dens), 30f * gSc)
                val descH = lineHeightDp(11.5f * gSc, true, dens, 2.5f) + 1f
                val locH = lineHeightDp(10.5f * gSc, false, dens, 2.5f) + 1f
                val extraH = if (extraLines > 0) {
                    lineHeightDp(9.5f * gSc, false, dens, 2.5f) * extraLines + 1f
                } else {
                    0f
                }
                val rightH = tempH + descH + locH + extraH

                val weekH = if (opts.showWeek) {
                    val wRowH = lineHeightDp(weekTextDp * gSc, true, dens, 0.5f)
                    val dRowH = lineHeightDp(weekTextDp * gSc, true, dens, 0.5f)
                    val tRowH = lineHeightDp(weekTextDp * gSc, true, dens, 0.5f)
                    if (hasWeekWeather) {
                        // baseMidGap(3) + weekRowPad(2*2) + cellPad(2*2) + dateTopGap(1) = 12dp
                        12f + wRowH + dRowH + tRowH + weekIconSize(gSc)
                    } else {
                        12f + wRowH + dRowH
                    }
                } else {
                    0f
                }
                return vertPad * 2f + max(leftH, rightH) + weekH
            }

            var extraLines = if (opts.showExtra) {
                (if (extraLine1.isNotEmpty()) 1 else 0) + (if (extraLine2.isNotEmpty()) 1 else 0)
            } else {
                0
            }

            val safetyMargin = when {
                effH <= 160 -> 12f
                effH <= 205 -> 10f
                else -> 8f
            }
            val usableH = (effH - safetyMargin).coerceAtLeast(108f)
            var estH = estimateHeight(extraLines, padV, 1.0f)

            if (opts.showWeek && extraLines == 2 && usableH / estH < 0.96f) {
                extraText = when {
                    humShort.isNotEmpty() && aqiBrief.isNotEmpty() -> "$humShort \u2022 $aqiBrief"
                    aqiBrief.isNotEmpty() -> aqiBrief
                    else -> extraLine1
                }
                extraLines = if (extraText.isNotEmpty()) 1 else 0
                estH = estimateHeight(extraLines, 5.5f, 1.0f)
            }

            fitScale = when {
                estH > usableH -> (usableH / estH).coerceIn(0.68f, 1.0f)
                effH >= 205 -> (usableH / max(estH, 185f)).coerceIn(1.0f, 1.12f)
                else -> 1.0f
            }

            // Re-verify using real measured font heights so OEM fonts/emojis never clip the bottom row
            val finalEst = estimateHeight(extraLines, if (fitScale < 0.9f) 4.5f else 5.5f, fitScale)
            if (finalEst > usableH && fitScale > 0.68f) {
                fitScale = (fitScale * (usableH / finalEst)).coerceIn(0.68f, 1.0f)
            }

            // Distribute spare vertical space conservatively across padding, mid gap, and week cells
            val finalSc = sc * fitScale
            val clockH = lineHeightDp(st.clockSp * clockMul * fitScale, true, dens)
            val dateH = lineHeightDp(st.dateSp * dateMul * fitScale, true, dens) + 2f
            val lunarH = if (opts.showLunar) (lineHeightDp(11f * finalSc, true, dens) + 7f) else 0f
            val leftH = clockH + dateH + lunarH

            val tempH = max(lineHeightDp(st.tempSp * tempMul * fitScale, true, dens), 30f * finalSc)
            val descH = lineHeightDp(11.5f * finalSc, true, dens, 2.5f) + 1f
            val locH = lineHeightDp(10.5f * finalSc, false, dens, 2.5f) + 1f
            val extraH = if (extraLines > 0) (lineHeightDp(9.5f * finalSc, false, dens, 2.5f) * extraLines + 1f) else 0f
            val rightH = tempH + descH + locH + extraH

            val basePadV = when {
                fitScale < 0.86f -> 4.5f
                fitScale < 0.95f -> 5.5f
                else -> 6.5f
            }
            val baseMidGap = if (opts.showWeek) (if (fitScale < 0.88f) 2.5f else 3.5f) else 0f
            val baseWeekRowPadV = if (opts.showWeek) 2f else 0f
            val baseCellPadV = if (opts.showWeek) 2f else 0f
            val baseDateTopGap = if (opts.showWeek) 1f else 0f
            val baseWeekTextH = if (opts.showWeek) {
                val wRowH = lineHeightDp(weekTextDp * finalSc, true, dens, 0.5f)
                val dRowH = lineHeightDp(weekTextDp * finalSc, true, dens, 0.5f)
                val tRowH = lineHeightDp(weekTextDp * finalSc, true, dens, 0.5f)
                if (hasWeekWeather) {
                    wRowH + dRowH + tRowH + weekIconSize(finalSc) + baseDateTopGap
                } else {
                    wRowH + dRowH + baseDateTopGap
                }
            } else {
                0f
            }
            val baseTotalH = basePadV * 2f + max(leftH, rightH) + baseMidGap +
                (if (opts.showWeek) (baseWeekTextH + baseWeekRowPadV * 2f + baseCellPadV * 2f) else 0f)
            val availSpare = (usableH - baseTotalH).coerceAtLeast(0f)

            val midGap: Float
            if (opts.showWeek) {
                padV = (basePadV + availSpare * 0.08f).coerceIn(basePadV, 11f)
                midGap = (baseMidGap + availSpare * 0.10f).coerceIn(baseMidGap, 8f)
                weekPadV = (baseWeekRowPadV + availSpare * 0.06f).coerceIn(baseWeekRowPadV, 5.5f)
                weekCellPadV = (baseCellPadV + availSpare * 0.07f).coerceIn(baseCellPadV, 5f)
                val lineFactor = if (hasWeekWeather) 0.03f else 0.06f
                val lineCap = if (hasWeekWeather) 1.5f else 2.5f
                weekLineGap = (availSpare * lineFactor).coerceIn(0f, lineCap)
            } else {
                padV = (basePadV + availSpare * 0.16f).coerceIn(basePadV, 12f)
                midGap = 0f
                weekPadV = 2f
                weekCellPadV = 2f
                weekLineGap = 0f
            }

            rv.setViewPadding(R.id.widget_content, dpPx(padH), dpPxF(padV), dpPx(padH), dpPxF(padV))
            rv.setViewPadding(R.id.week_area, 0, dpPxF(midGap), 0, 0)
            rv.setViewPadding(R.id.week_row, dpPx(3), dpPxF(weekPadV), dpPx(3), dpPxF(weekPadV))
        } else {
            val usableH = (effH - 6).coerceAtLeast(48).toFloat()
            val estH = max(lineHeightDp(st.clockSp * clockMul, true, dens), 52f * sc) + 10f
            if (estH > usableH) {
                fitScale = (usableH / estH).coerceIn(0.68f, 1.0f)
            }
            val compactPadH = if (kind == "2x1") {
                if (effW < 150) 8 else 10
            } else {
                if (effW < 300) 10 else 14
            }
            val compactPadV = if (effH < 64) 4 else 6
            rv.setViewPadding(
                R.id.widget_content,
                dpPx(compactPadH),
                dpPx(compactPadV),
                dpPx(compactPadH),
                dpPx(compactPadV)
            )
        }

        val effSc = sc * fitScale

        fun t(viewId: Int, col: Int, dpVal: Float) {
            rv.setTextColor(viewId, col)
            setDpText(viewId, dpVal * effSc)
        }

        fun setIconSize(viewId: Int, dpVal: Float) {
            if (Build.VERSION.SDK_INT >= 31) {
                rv.setViewLayoutWidth(viewId, dpVal, TypedValue.COMPLEX_UNIT_DIP)
                rv.setViewLayoutHeight(viewId, dpVal, TypedValue.COMPLEX_UNIT_DIP)
            }
        }

        val bgSpec = bgSize(kind)
        val bgW: Int
        val bgH: Int
        val bgRefW: Float
        if (isPreview && previewW > 0 && previewH > 0) {
            bgW = previewW
            bgH = previewH
            bgRefW = previewW.toFloat()
        } else if (availW > 0 && availH > 0) {
            bgW = when {
                isPinPreview && kind == "2x1" -> 420
                isPinPreview -> 560
                kind == "2x1" -> 520
                else -> 720
            }
            bgH = (bgW.toFloat() * effH / effW).toInt().coerceIn(130, 720)
            bgRefW = effW.toFloat() * dens
        } else {
            bgW = bgSpec.first
            bgH = bgSpec.second
            bgRefW = bgSpec.third
        }
        val bgBmp = makeBg(bgW, bgH, st, bgRefW, dens)
        rv.setImageViewBitmap(R.id.bg_img, bgBmp)

        if (!isPreview && !isPinPreview) {
            Links.pending(c, Links.CLOCK, 1)?.let { pi ->
                rv.setOnClickPendingIntent(R.id.clock_area, pi)
            }
            rv.setOnClickPendingIntent(R.id.weather_area, Links.pendingWeather(c, 2))
            rv.setOnClickPendingIntent(R.id.date_area, Links.pendingHome(c, 4))
            if (isTall) {
                Links.pending(c, Links.CAL, 3)?.let { pi ->
                    rv.setOnClickPendingIntent(R.id.week_area, pi)
                }
            }
        }

        val fmt = if (opts.h24) "HH:mm" else "hh:mm"
        rv.setCharSequence(R.id.clock, "setFormat24Hour", fmt)
        rv.setCharSequence(R.id.clock, "setFormat12Hour", fmt)
        rv.setTextColor(R.id.clock, st.clock)
        setDpText(R.id.clock, st.clockSp.toFloat() * clockMul * fitScale)

        var dateDp = st.dateSp.toFloat() * dateMul * fitScale
        if (kind == "2x1") {
            val dTxt = if (opts.showLunar) {
                "$day/$month \u2022 ${lunar.day}/${lunar.month} \u00C2L"
            } else {
                "$day/$month"
            }
            rv.setTextViewText(R.id.date, dTxt)
        } else {
            val fullDate = "${DOW[dow]}, $day Thg $month"
            val shortDowDate = "${DOW_SHORT[dow]}, $day Thg $month"
            val compactDate = "${DOW_SHORT[dow]}, $day/$month"
            val leftAvailW = if (isTall) {
                val descW = measureTextDp(wDescTxt, 11.5f * effSc, true, dens)
                val locW = measureTextDp(wLocTxt, 10.5f * effSc, false, dens)
                val extraW = extraText.split("\n").maxOfOrNull {
                    measureTextDp(it, 9.5f * effSc, false, dens)
                } ?: 0f
                val tempRowW = measureTextDp(wTempTxt, st.tempSp * tempMul * fitScale, true, dens) + 34f * effSc
                val rightEstW = max(max(descW, locW), max(extraW, tempRowW))
                (effW - padH * 2 - 8 - rightEstW).coerceAtLeast(92f)
            } else {
                val clockW = measureTextDp("88:88", st.clockSp * clockMul * fitScale, true, dens)
                val weatherW = measureTextDp(wTempTxt.ifEmpty { "22\u00B0" }, st.tempSp * tempMul * fitScale, true, dens) + 28f * fitScale
                val hPad = if (effW < 300) 20 else 28
                (effW - hPad - 12 - clockW - weatherW).coerceAtLeast(80f)
            }

            fun estDateW(txt: String, dpSize: Float): Float =
                measureTextDp(txt, dpSize, true, dens) * 1.03f

            val chosenDate = when {
                estDateW(fullDate, dateDp) <= leftAvailW -> fullDate
                estDateW(shortDowDate, dateDp) <= leftAvailW -> shortDowDate
                else -> compactDate
            }
            val neededW = estDateW(chosenDate, dateDp)
            if (neededW > leftAvailW) {
                dateDp = (dateDp * (leftAvailW / neededW)).coerceAtLeast(9.5f)
            }
            rv.setTextViewText(R.id.date, chosenDate)
        }
        rv.setTextColor(R.id.date, textCol)
        setDpText(R.id.date, dateDp)

        if (kind != "2x1") {
            val leapTxt = if (lunar.leap) " nhu\u1EADn" else ""
            rv.setTextViewText(
                R.id.lunar,
                "${lunar.day}/${lunar.month}$leapTxt \u00C2L \u2022 ${Lunar.yearCanChi(lunar.year)}"
            )
            setDpText(R.id.lunar, (if (isTall) 11f else 10f) * effSc)
            if (kind == "4x1") {
                rv.setTextColor(R.id.lunar, subCol)
            }
            vis(R.id.lunar, opts.showLunar)
        }

        if (isTall) {
            vis(R.id.week_area, opts.showWeek)
            if (opts.showWeek) {
                val fallbackWeekCodes = intArrayOf(3, 2, 61, 3, 2, 0, 0)
                val fallbackTemps = listOf(
                    "18-22\u00B0", "19-23\u00B0", "17-21\u00B0",
                    "18-22\u00B0", "19-24\u00B0", "20-25\u00B0", "21-26\u00B0"
                )
                val cellPadPx = dpPxF(weekCellPadV)
                val lineGapPx = dpPxF(weekLineGap)
                val dateTopGapPx = max(dpPx(1), lineGapPx)
                val weekIconDp = weekIconSize(effSc)

                for (i in 0 until 7) {
                    val dCal = weekDays[i]
                    val dNum = dCal.get(Calendar.DAY_OF_MONTH)
                    val dLun = Lunar.convert(dNum, dCal.get(Calendar.MONTH) + 1, dCal.get(Calendar.YEAR))
                    val dDow = dCal.get(Calendar.DAY_OF_WEEK)
                    val isToday = i == todaySlot

                    val wId = WEEK_W_IDS[i]
                    val dId = WEEK_D_IDS[i]
                    val lId = WEEK_L_IDS[i]
                    val tId = WEEK_T_IDS[i]

                    val dowLbl = if (dDow == 1) "CN" else "T$dDow"
                    rv.setTextViewText(wId, "$dowLbl\u00B7${dLun.day}")
                    rv.setTextViewText(dId, dNum.toString())

                    val wCol = when {
                        isToday -> Color.WHITE
                        dDow == 1 -> sunCol
                        else -> subCol
                    }
                    val dCol = when {
                        isToday -> Color.WHITE
                        dDow == 1 -> sunCol
                        else -> textCol
                    }
                    val tCol = if (isToday) Color.WHITE else subCol

                    t(wId, wCol, weekTextDp)
                    t(dId, dCol, weekTextDp)

                    val dp = dailyByIso[isoDate(dCal)]
                    if (dp != null) {
                        rv.setImageViewResource(lId, Weather.iconRes(dp.weatherCode))
                        setIconSize(lId, weekIconDp)
                        vis(lId, true)
                        val dLo = dp.tempMin.roundToLong()
                        val dHi = dp.tempMax.roundToLong()
                        rv.setTextViewText(tId, "$dLo-$dHi\u00B0")
                        t(tId, tCol, weekTextDp)
                        vis(tId, true)
                    } else if (useFallback) {
                        rv.setImageViewResource(lId, Weather.iconRes(fallbackWeekCodes[i]))
                        setIconSize(lId, weekIconDp)
                        vis(lId, true)
                        rv.setTextViewText(tId, fallbackTemps[i])
                        t(tId, tCol, weekTextDp)
                        vis(tId, true)
                    } else {
                        vis(lId, false)
                        vis(tId, false)
                    }

                    val cellId = WEEK_CELL_IDS[i]
                    rv.setInt(cellId, "setBackgroundResource", if (isToday) accRes else 0)
                    rv.setViewPadding(cellId, 0, cellPadPx, 0, cellPadPx)
                    rv.setViewPadding(dId, 0, dateTopGapPx, 0, lineGapPx)
                    rv.setViewPadding(lId, 0, 0, 0, 0)
                    rv.setViewPadding(tId, 0, lineGapPx, 0, 0)
                }

                val weekAvailW = (effW - padH * 2).coerceAtLeast(160).toFloat()
                val dateTopGapDp = max(1f, weekLineGap)
                val estWeekH = if (hasWeekWeather) {
                    val wRowH = lineHeightDp(weekTextDp * effSc, true, dens, 0.5f)
                    val dRowH = lineHeightDp(weekTextDp * effSc, true, dens, 0.5f)
                    val tRowH = lineHeightDp(weekTextDp * effSc, true, dens, 0.5f)
                    weekPadV * 2f + weekCellPadV * 2f + dateTopGapDp + weekLineGap * 2f +
                        wRowH + dRowH + tRowH + weekIconDp
                } else {
                    val wRowH = lineHeightDp(weekTextDp * effSc, true, dens, 0.5f)
                    val dRowH = lineHeightDp(weekTextDp * effSc, true, dens, 0.5f)
                    weekPadV * 2f + weekCellPadV * 2f + dateTopGapDp + wRowH + dRowH
                }
                if (st.footAlpha.coerceIn(0, 100) == 0) {
                    vis(R.id.week_bg, false)
                } else {
                    val weekBmpW = 640
                    val weekBmpH = (weekBmpW.toFloat() * estWeekH / weekAvailW).toInt().coerceIn(72, 240)
                    val weekRefW = weekAvailW * dens
                    val weekBmp = if (st.borderStyle == 2) {
                        makeGlassPill(weekBmpW, weekBmpH, st, 18, weekRefW, dens)
                    } else {
                        makeRound(weekBmpW, weekBmpH, st.footColor, st.footAlpha.coerceIn(0, 100), 16, weekRefW, dens)
                    }
                    rv.setImageViewBitmap(R.id.week_bg, weekBmp)
                    vis(R.id.week_bg, true)
                }
            }
        }

        val iconDp = when (kind) {
            "2x1" -> (18f * fitScale).coerceIn(15f, 22f)
            "4x1" -> (22f * fitScale).coerceIn(18f, 26f)
            else -> (30f * effSc).coerceIn(24f, 36f)
        }
        if (wIconRes != 0) {
            rv.setImageViewResource(R.id.w_icon, wIconRes)
            setIconSize(R.id.w_icon, iconDp)
            vis(R.id.w_icon, true)
        } else {
            vis(R.id.w_icon, false)
        }
        setDpText(R.id.w_temp, st.tempSp.toFloat() * tempMul * fitScale)
        rv.setTextColor(R.id.w_temp, st.temp)
        rv.setTextViewText(R.id.w_temp, wTempTxt)

        if (isTall) {
            t(R.id.w_desc, textCol, 11.5f)
            t(R.id.w_loc, subCol, 10.5f)
            t(R.id.w_extra, subCol, 9.5f)
            vis(R.id.w_extra, opts.showExtra && extraText.isNotEmpty())
            rv.setTextViewText(R.id.w_desc, wDescTxt)
            rv.setTextViewText(R.id.w_loc, wLocTxt)
            rv.setTextViewText(R.id.w_extra, extraText)
        }

        if (!withFx) {
            rv.setViewPadding(R.id.fx_box, 0, 0, 0, 0)
        } else {
            val fxKind = snap?.let { Fx.kindForCode(it.weatherCode) } ?: "none"
            for (k in Fx.KINDS) {
                FX_FLIPPER_IDS[k]?.let { vis(it, k == fxKind) }
            }
            var fxPad = 0
            if (fxKind != "none") {
                val fw = max(120, bgW / 2)
                val fh = max(60, bgH / 2)
                val rPx = st.radius.toFloat() * dens * (fw.toFloat() / bgRefW)
                val frames = Fx.frames(
                    fxKind,
                    fw,
                    fh,
                    opts.fxAlpha,
                    Fx.isLightBg(st.bg1, st.bg2),
                    rPx,
                    opts.fxSoft
                )
                if (!Fx.fade(fxKind)) {
                    fxPad = (st.radius.toFloat() * 0.3f * dens + 3f * dens).toInt()
                }
                val slotIds = FX_SLOT_IDS[fxKind]
                if (slotIds != null) {
                    for (i in slotIds.indices) {
                        rv.setImageViewBitmap(slotIds[i], frames[i % frames.size])
                    }
                }
            }
            rv.setViewPadding(R.id.fx_box, fxPad, fxPad, fxPad, fxPad)
        }
        return rv
    }
}
