package com.borealis.planner.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.LruCache
import com.borealis.planner.data.Priority
import com.borealis.planner.data.WidgetStyle
import com.borealis.planner.data.WidgetTheme
import kotlin.math.max

/** Colours for one widget theme, as ARGB ints. */
data class WidgetPalette(
    val baseTop: Int,
    val baseBottom: Int,
    val glowA: Int,
    val glowB: Int,
    val glowC: Int,
    val accent: Int,
    val accent2: Int,
    val text: Int,
    val muted: Int,
    val onAccent: Int,
)

private fun c(v: Long): Int = v.toInt()

object WidgetPalettes {
    /** One quiet palette for every widget: a solid dark surface, light text, the green accent. */
    private val ink = WidgetPalette(
        c(0xFF17191D), c(0xFF17191D), c(0xFF2B2E35), c(0xFF2B2E35), c(0xFF2B2E35),
        c(0xFF63D2A1), c(0xFF63D2A1), c(0xFFECEDEF), c(0xFFA3A8B1), c(0xFF0F1012),
    )

    @Suppress("UNUSED_PARAMETER")
    fun of(theme: WidgetTheme): WidgetPalette = ink

    /** The theme's palette re-lit in a list's colour, so each list's widget glows in its own hue. */
    /** A list's widget: the same surface, with the list's colour on its dot, ticks and progress. */
    fun tinted(base: WidgetPalette, argb: Int): WidgetPalette = base.copy(accent = argb, accent2 = argb)

    fun priority(p: Priority): Int = when (p) {
        Priority.HIGH -> c(0xFFF07A6A)
        Priority.MEDIUM -> Color.TRANSPARENT
        Priority.LOW -> Color.TRANSPARENT
        Priority.NONE -> Color.TRANSPARENT
    }
}

/** Draws widget backgrounds, progress rings and check marks as bitmaps (shared with the app's previews). */
object WidgetArt {
    private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        Color.argb((Color.alpha(color) * alpha.coerceIn(0f, 1f)).toInt(), Color.red(color), Color.green(color), Color.blue(color))

    fun background(
        context: Context,
        widthDp: Float,
        heightDp: Float,
        style: WidgetStyle,
        intensity: Float,
        radiusDp: Float = 26f,
        palette: WidgetPalette = WidgetPalettes.of(style.theme),
    ): Bitmap {
        val scale = (context.resources.displayMetrics.density * 0.75f).coerceIn(1f, 2.4f)
        val w = (widthDp * scale).toInt().coerceIn(8, 1400)
        val h = (heightDp * scale).toInt().coerceIn(8, 1400)
        val level = (intensity.coerceIn(0f, 1f) * 8).toInt()
        val key = "bg|${palette.hashCode()}|${(style.opacity * 100).toInt()}|$w|$h|$level|$radiusDp"
        cache.get(key)?.let { return it }

        val p = palette
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val r = radiusDp * scale
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        cv.clipPath(Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) })

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(p.baseTop, 0.97f) }
        cv.drawRect(rect, fill)
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = 1f * scale
            color = p.glowA
        }
        val inset = rim.strokeWidth / 2f
        cv.drawRoundRect(RectF(inset, inset, w - inset, h - inset), r - inset, r - inset, rim)
        cache.put(key, bmp)
        return bmp
    }

    fun ring(context: Context, sizeDp: Float, fraction: Float, theme: WidgetTheme, strokeDp: Float = 5f): Bitmap =
        ring(context, sizeDp, fraction, WidgetPalettes.of(theme), strokeDp)

    fun ring(context: Context, sizeDp: Float, fraction: Float, palette: WidgetPalette, strokeDp: Float = 5f): Bitmap {
        val d = context.resources.displayMetrics.density
        val s = (sizeDp * d).toInt().coerceIn(8, 900)
        val step = (fraction.coerceIn(0f, 1f) * 100).toInt()
        val key = "ring|${palette.hashCode()}|$s|$step|$strokeDp"
        cache.get(key)?.let { return it }
        val p = palette
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val sw = strokeDp * d
        val oval = RectF(sw / 2 + 1, sw / 2 + 1, s - sw / 2 - 1, s - sw / 2 - 1)
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sw
            color = Color.argb(44, 255, 255, 255)
        }
        cv.drawOval(oval, track)
        if (step > 0) {
            val sweep = SweepGradient(s / 2f, s / 2f, intArrayOf(p.accent, p.accent2, p.glowC, p.accent), null)
            sweep.setLocalMatrix(Matrix().apply { setRotate(-90f, s / 2f, s / 2f) })
            val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = sw
                strokeCap = Paint.Cap.ROUND
                shader = sweep
            }
            cv.drawArc(oval, -90f, 360f * step / 100f, false, arc)
        }
        cache.put(key, bmp)
        return bmp
    }

    fun check(context: Context, done: Boolean, theme: WidgetTheme, sizeDp: Float = 22f): Bitmap =
        check(context, done, WidgetPalettes.of(theme), sizeDp)

    fun check(context: Context, done: Boolean, palette: WidgetPalette, sizeDp: Float = 22f, ringArgb: Int? = null): Bitmap {
        val d = context.resources.displayMetrics.density
        val s = (sizeDp * d).toInt().coerceIn(8, 300)
        val key = "check|${palette.hashCode()}|$s|$done|$ringArgb"
        cache.get(key)?.let { return it }
        val p = palette
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val cx = s / 2f
        val r = s / 2f - 1.2f * d
        if (!done) {
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.6f * d
                color = ringArgb ?: withAlpha(p.muted, 0.9f)
            }
            cv.drawCircle(cx, cx, r, ring)
        } else {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, s.toFloat(), s.toFloat(), p.accent, p.accent2, Shader.TileMode.CLAMP)
            }
            cv.drawCircle(cx, cx, r + 0.6f * d, fill)
            val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f * d
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = p.onAccent
            }
            val path = Path().apply {
                moveTo(cx - r * 0.42f, cx + r * 0.02f)
                lineTo(cx - r * 0.12f, cx + r * 0.32f)
                lineTo(cx + r * 0.45f, cx - r * 0.30f)
            }
            cv.drawPath(path, tick)
        }
        cache.put(key, bmp)
        return bmp
    }

    fun plus(context: Context, theme: WidgetTheme, sizeDp: Float = 30f): Bitmap =
        plus(context, WidgetPalettes.of(theme), sizeDp)

    fun plus(context: Context, palette: WidgetPalette, sizeDp: Float = 30f): Bitmap {
        val d = context.resources.displayMetrics.density
        val s = (sizeDp * d).toInt().coerceIn(8, 300)
        val key = "plus|${palette.hashCode()}|$s"
        cache.get(key)?.let { return it }
        val p = palette
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, s.toFloat(), s.toFloat(), p.accent, p.accent2, Shader.TileMode.CLAMP)
        }
        cv.drawCircle(s / 2f, s / 2f, s / 2f, fill)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * d
            strokeCap = Paint.Cap.ROUND
            color = p.onAccent
        }
        val a = s * 0.28f
        cv.drawLine(s / 2f, a, s / 2f, s - a, line)
        cv.drawLine(a, s / 2f, s - a, s / 2f, line)
        cache.put(key, bmp)
        return bmp
    }

    /** A rounded progress bar: a faint track with a lit fill. */
    fun bar(context: Context, widthDp: Float, heightDp: Float, fraction: Float, palette: WidgetPalette): Bitmap {
        val d = context.resources.displayMetrics.density
        val w = (widthDp * d).toInt().coerceIn(4, 1400)
        val h = (heightDp * d).toInt().coerceIn(2, 60)
        val step = (fraction.coerceIn(0f, 1f) * 100).toInt()
        val key = "bar|${palette.hashCode()}|$w|$h|$step"
        cache.get(key)?.let { return it }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val r = h / 2f
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(40, 255, 255, 255) }
        cv.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, track)
        if (step > 0) {
            val fw = (w * step / 100f).coerceAtLeast(h.toFloat())
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, fw, 0f, palette.accent, palette.accent2, Shader.TileMode.CLAMP)
            }
            cv.drawRoundRect(RectF(0f, 0f, fw, h.toFloat()), r, r, fill)
        }
        cache.put(key, bmp)
        return bmp
    }
}
