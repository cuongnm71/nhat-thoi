package com.example.vnwidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.view.animation.LinearInterpolator
import android.view.animation.TranslateAnimation
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ViewFlipper
import java.util.Random

object Fx {
    val KINDS: List<String> = listOf("rain1", "rain2", "rain3", "snow", "cloud", "fog")

    val NAMES: List<String> = listOf(
        "Theo th\u1EDDi ti\u1EBFt th\u1EADt",
        "M\u01B0a nh\u1ECF",
        "M\u01B0a v\u1EEBa",
        "M\u01B0a to",
        "Tuy\u1EBFt r\u01A1i",
        "M\u00E2y tr\u00F4i",
        "S\u01B0\u01A1ng m\u00F9",
        "T\u1EAFt hi\u1EC7u \u1EE9ng"
    )

    fun demoKind(idx: Int): String? = when (idx) {
        1 -> "rain1"
        2 -> "rain2"
        3 -> "rain3"
        4 -> "snow"
        5 -> "cloud"
        6 -> "fog"
        7 -> "none"
        else -> null
    }

    fun kindForCode(code: Int): String = when (code) {
        1, 2, 3 -> "cloud"
        45, 48 -> "fog"
        51, 53, 55, 56, 61, 80 -> "rain1"
        57, 63, 66, 81 -> "rain2"
        65, 67, 82, 95, 96, 99 -> "rain3"
        71, 73, 75, 77, 85, 86 -> "snow"
        else -> "none"
    }

    fun fade(kind: String): Boolean = kind == "cloud" || kind == "fog"

    fun durationMs(kind: String): Long = when (kind) {
        "rain3" -> 900L
        "rain2" -> 1500L
        "rain1" -> 2400L
        "cloud" -> 5000L
        "snow" -> 6000L
        else -> 7000L
    }

    fun isLightBg(c1: Int, c2: Int): Boolean {
        fun lum(c: Int): Double =
            Color.red(c) * 0.299 + Color.green(c) * 0.587 + Color.blue(c) * 0.114
        return (lum(c1) + lum(c2)) / 2.0 > 170.0
    }

    private fun withA(color: Int, alpha: Int): Int {
        val a = alpha.coerceIn(0, 255)
        return (a shl 24) or (color and 0x00FFFFFF)
    }

    private fun softMask(bmp: Bitmap, radius: Float, feather: Float) {
        val f = maxOf(feather, 1f)
        val w = bmp.width
        val h = bmp.height
        val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val mp = Paint(Paint.ANTI_ALIAS_FLAG)
        mp.color = Color.WHITE
        mp.maskFilter = BlurMaskFilter(f, BlurMaskFilter.Blur.NORMAL)
        val rect = RectF(f, f, w - f, h - f)
        val r = maxOf(0f, radius - f)
        Canvas(mask).drawRoundRect(rect, r, r, mp)
        val xp = Paint()
        xp.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        Canvas(bmp).drawBitmap(mask, 0f, 0f, xp)
        mask.recycle()
    }

    private fun softSides(bmp: Bitmap, feather: Float) {
        val w = bmp.width.toFloat()
        val h = bmp.height.toFloat()
        val f = minOf(maxOf(feather, 1f), w / 2.5f)
        val p = Paint()
        p.shader = LinearGradient(
            0f, 0f, w, 0f,
            intArrayOf(0x00FFFFFF, Color.WHITE, Color.WHITE, 0x00FFFFFF),
            floatArrayOf(0f, f / w, 1f - f / w, 1f),
            Shader.TileMode.CLAMP
        )
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        Canvas(bmp).drawRect(0f, 0f, w, h, p)
    }

    private fun tile(
        kind: String,
        w: Int,
        h: Int,
        opacity: Int,
        light: Boolean,
        shiftX: Float
    ): Bitmap {
        val bmp = Bitmap.createBitmap(maxOf(w, 8), maxOf(h, 8), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val fw = bmp.width.toFloat()
        val fh = bmp.height.toFloat()
        val area = fw * fh
        val rnd = Random(kind.hashCode().toLong())
        val baseAlpha = opacity.coerceIn(10, 100) * 255 / 100
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val wraps = intArrayOf(-1, 0, 1)

        when (kind) {
            "rain1", "rain2", "rain3" -> {
                val cfg = when (kind) {
                    "rain1" -> floatArrayOf(1800f, 10f, 1.2f)
                    "rain2" -> floatArrayOf(1100f, 18f, 1.8f)
                    else -> floatArrayOf(650f, 28f, 2.6f)
                }
                val col = if (light) Pal.SLATE_600 else Pal.SKY_100
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeWidth = cfg[2]
                val count = (area / cfg[0]).toInt()
                val dx = 0.25f * cfg[1]
                for (i in 0 until count) {
                    val x = rnd.nextFloat() * fw
                    val y = rnd.nextFloat() * fh
                    val a = (baseAlpha * (0.5f + rnd.nextFloat() * 0.5f)).toInt()
                    paint.color = withA(col, a)
                    for (oy in wraps) {
                        for (ox in wraps) {
                            val sx = x + ox * fw
                            val sy = y + oy * fh
                            canvas.drawLine(sx, sy, sx + dx, sy + cfg[1], paint)
                        }
                    }
                }
            }
            "snow" -> {
                val col = if (light) Pal.SLATE_500 else Color.WHITE
                paint.style = Paint.Style.FILL
                val count = (area / 1500f).toInt()
                for (i in 0 until count) {
                    val x = rnd.nextFloat() * fw
                    val y = rnd.nextFloat() * fh
                    val r = 1.4f + rnd.nextFloat() * 2.4f
                    val a = (baseAlpha * (0.6f + rnd.nextFloat() * 0.4f)).toInt()
                    paint.color = withA(col, a)
                    for (oy in wraps) {
                        for (ox in wraps) {
                            canvas.drawCircle(x + ox * fw, y + oy * fh, r, paint)
                        }
                    }
                }
            }
            else -> {
                val col = if (light) Pal.SLATE_500 else Color.WHITE
                paint.style = Paint.Style.FILL
                val isFog = kind == "fog"
                val groups = if (isFog) 6 else 4
                for (g in 0 until groups) {
                    val gx = (g + 0.5f) * fw / groups + (rnd.nextFloat() - 0.5f) * (fw / groups) * 0.4f
                    val gy = (rnd.nextFloat() * 0.5f + if (isFog) 0.45f else 0.12f) * fh
                    val baseR = (if (isFog) 0.45f else (0.22f + rnd.nextFloat() * 0.12f)) * fh
                    val puffs = if (isFog) 2 else 5
                    for (p in 0 until puffs) {
                        val rawX = gx + (p - puffs / 2) * baseR * 0.55f + shiftX
                        val cx = ((rawX % fw) + fw) % fw
                        val cy = gy + (rnd.nextFloat() - 0.5f) * baseR * 0.5f
                        val r = baseR * (0.7f + rnd.nextFloat() * 0.5f)
                        for (ox in wraps) {
                            val drawX = cx + ox * fw
                            val a = (baseAlpha * (if (isFog) 0.4f else 0.55f)).toInt()
                            paint.shader = RadialGradient(
                                drawX, cy, r,
                                withA(col, a),
                                withA(col, 0),
                                Shader.TileMode.CLAMP
                            )
                            canvas.drawCircle(drawX, cy, r, paint)
                        }
                    }
                }
                paint.shader = null
            }
        }
        return bmp
    }

    fun frames(
        kind: String,
        w: Int,
        h: Int,
        opacity: Int,
        light: Boolean,
        radius: Float,
        edgeSoft: Int
    ): List<Bitmap> {
        val feather = minOf(w, h) * 0.28f * edgeSoft.coerceIn(0, 100) / 100f
        if (fade(kind)) {
            val list = ArrayList<Bitmap>()
            for (i in 0 until 4) {
                val b = tile(kind, w, h, opacity, light, w * i / 4f)
                softMask(b, radius, feather)
                list.add(b)
            }
            return list
        }
        val b = tile(kind, w, h, opacity, light, 0f)
        softSides(b, feather)
        return listOf(b)
    }

    fun previewView(
        ctx: Context,
        kind: String,
        w: Int,
        h: Int,
        opacity: Int,
        light: Boolean,
        radius: Float,
        edgeSoft: Int,
        padPx: Int
    ): View {
        val box = FrameLayout(ctx)
        box.setPadding(padPx, padPx, padPx, padPx)
        val vf = ViewFlipper(ctx)
        val bmps = frames(kind, w, h, opacity, light, radius, edgeSoft)
        val n = if (fade(kind)) 4 else 2
        for (i in 0 until n) {
            val iv = ImageView(ctx)
            iv.scaleType = ImageView.ScaleType.FIT_XY
            iv.setImageBitmap(bmps[i % bmps.size])
            vf.addView(
                iv,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }
        val dur = durationMs(kind)
        if (fade(kind)) {
            val aIn = AlphaAnimation(0f, 1f).apply {
                duration = dur
                interpolator = LinearInterpolator()
            }
            val aOut = AlphaAnimation(1f, 0f).apply {
                duration = dur
                interpolator = LinearInterpolator()
            }
            vf.inAnimation = aIn
            vf.outAnimation = aOut
        } else {
            val tIn = TranslateAnimation(
                Animation.RELATIVE_TO_SELF, 0f,
                Animation.RELATIVE_TO_SELF, 0f,
                Animation.RELATIVE_TO_SELF, -1f,
                Animation.RELATIVE_TO_SELF, 0f
            ).apply {
                duration = dur
                interpolator = LinearInterpolator()
            }
            val tOut = TranslateAnimation(
                Animation.RELATIVE_TO_SELF, 0f,
                Animation.RELATIVE_TO_SELF, 0f,
                Animation.RELATIVE_TO_SELF, 0f,
                Animation.RELATIVE_TO_SELF, 1f
            ).apply {
                duration = dur
                interpolator = LinearInterpolator()
            }
            vf.inAnimation = tIn
            vf.outAnimation = tOut
        }
        vf.flipInterval = dur.toInt()
        vf.startFlipping()
        box.addView(
            vf,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        return box
    }
}
