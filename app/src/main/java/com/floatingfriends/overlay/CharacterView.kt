package com.floatingfriends.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import com.floatingfriends.animation.AnimationPlayer
import com.floatingfriends.settings.VisualEffect
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight drawing surface for the floating friend. No layouts, no allocations
 * per frame beyond a reused Paint, so the overlay stays cheap while floating.
 */
open class CharacterView(context: Context) : View(context) {

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val effectPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var startedAt = SystemClock.elapsedRealtime()

    var player: AnimationPlayer? = null
        set(value) {
            field?.recycle()
            field = value
            startedAt = SystemClock.elapsedRealtime()
            invalidate()
        }

    var tintColor: Int = 0
        set(value) {
            field = value
            paint.colorFilter = if (value != 0) PorterDuffColorFilter(value, PorterDuff.Mode.SRC_ATOP) else null
            invalidate()
        }

    var effect: VisualEffect = VisualEffect.NONE
        set(value) {
            field = value
            invalidate()
        }

    var facingLeft: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    fun restartAnimation() {
        startedAt = SystemClock.elapsedRealtime()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val now = SystemClock.elapsedRealtime()
        val elapsed = now - startedAt

        if (effect == VisualEffect.GLOW) drawGlow(canvas, w, h)
        if (effect == VisualEffect.SPARKLE) drawSparkles(canvas, w, h, now)
        if (effect == VisualEffect.HEARTS) drawHearts(canvas, w, h, now)

        val active = player
        if (active == null || active.width <= 0 || active.height <= 0) {
            drawPlaceholder(canvas, w, h)
            return
        }
        val scale = minOf(w / active.width, h / active.height)
        val drawW = active.width * scale
        val drawH = active.height * scale
        val save = canvas.save()
        canvas.translate(w / 2f, h / 2f)
        if (facingLeft) canvas.scale(-1f, 1f)
        canvas.translate(-drawW / 2f, -drawH / 2f)
        canvas.scale(scale, scale)
        active.draw(canvas, elapsed, paint)
        canvas.restoreToCount(save)
    }

    private fun drawGlow(canvas: Canvas, w: Float, h: Float) {
        effectPaint.shader = RadialGradient(
            w / 2f, h / 2f, w / 2f,
            intArrayOf(0x55FFD6F5.toInt(), 0x227C5CFF, 0x00000000),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(w / 2f, h / 2f, w / 2f, effectPaint)
        effectPaint.shader = null
    }

    private fun drawSparkles(canvas: Canvas, w: Float, h: Float, now: Long) {
        effectPaint.color = 0xFFFFE082.toInt()
        for (i in 0 until 5) {
            val t = ((now % 2400L) / 2400f + i * 0.21f) % 1f
            val x = w * (0.2f + 0.6f * ((i * 37 % 10) / 10f)) + sin((now / 300f) + i) * 6f
            val y = h * (0.9f - t * 0.8f)
            effectPaint.alpha = (255 * (1f - t)).toInt().coerceIn(0, 255)
            canvas.drawCircle(x, y, 3f + 2f * (1f - t), effectPaint)
        }
        effectPaint.alpha = 255
    }

    private fun drawHearts(canvas: Canvas, w: Float, h: Float, now: Long) {
        effectPaint.color = 0xFFFF7BB5.toInt()
        for (i in 0 until 3) {
            val t = ((now % 3200L) / 3200f + i * 0.33f) % 1f
            val x = w * (0.3f + 0.4f * i) + sin((now / 400f) + i * 2f) * 5f
            val y = h * (0.85f - t * 0.7f)
            effectPaint.alpha = (200 * (1f - t)).toInt().coerceIn(0, 255)
            val r = 5f + 3f * (1f - t)
            canvas.drawCircle(x - r * 0.5f, y, r * 0.6f, effectPaint)
            canvas.drawCircle(x + r * 0.5f, y, r * 0.6f, effectPaint)
            val path = android.graphics.Path()
            path.moveTo(x - r, y + r * 0.1f)
            path.lineTo(x, y + r * 1.5f)
            path.lineTo(x + r, y + r * 0.1f)
            path.close()
            canvas.drawPath(path, effectPaint)
        }
        effectPaint.alpha = 255
    }

    private fun drawPlaceholder(canvas: Canvas, w: Float, h: Float) {
        effectPaint.color = 0xFF7C5CFF.toInt()
        canvas.drawCircle(w / 2f, h / 2f, minOf(w, h) * 0.32f, effectPaint)
        effectPaint.color = Color.WHITE
        canvas.drawCircle(w * 0.42f, h * 0.45f, 4f, effectPaint)
        canvas.drawCircle(w * 0.58f, h * 0.45f, 4f, effectPaint)
    }
}
