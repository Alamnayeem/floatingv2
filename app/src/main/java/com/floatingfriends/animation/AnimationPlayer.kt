package com.floatingfriends.animation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.Rect

/** Draws the current animation frame for a given elapsed time. */
interface AnimationPlayer {
    val width: Int
    val height: Int
    fun draw(canvas: Canvas, elapsedMs: Long, paint: Paint?)
    fun recycle()
}

class FramePlayer(
    private val frames: List<Bitmap>,
    private val fps: Int,
    private val loop: Boolean = true
) : AnimationPlayer {
    override val width: Int get() = frames.firstOrNull()?.width ?: 0
    override val height: Int get() = frames.firstOrNull()?.height ?: 0

    override fun draw(canvas: Canvas, elapsedMs: Long, paint: Paint?) {
        if (frames.isEmpty()) return
        var index = ((elapsedMs.coerceAtLeast(0) * fps / 1000L) % frames.size).toInt()
        if (!loop) index = index.coerceAtMost(frames.size - 1)
        canvas.drawBitmap(frames[index], 0f, 0f, paint)
    }

    override fun recycle() {
        frames.forEach { if (!it.isRecycled) it.recycle() }
    }
}

class SheetPlayer(
    private val sheet: Bitmap,
    private val frameWidth: Int,
    private val frameHeight: Int,
    private val columns: Int,
    private val rows: Int,
    private val frameCount: Int,
    private val fps: Int,
    private val loop: Boolean = true
) : AnimationPlayer {
    private val src = Rect()
    override val width: Int get() = frameWidth
    override val height: Int get() = frameHeight

    override fun draw(canvas: Canvas, elapsedMs: Long, paint: Paint?) {
        if (sheet.isRecycled) return
        var index = ((elapsedMs.coerceAtLeast(0) * fps / 1000L) % frameCount).toInt()
        if (!loop) index = index.coerceAtMost(frameCount - 1)
        val col = index % columns
        val row = index / columns
        src.set(col * frameWidth, row * frameHeight, (col + 1) * frameWidth, (row + 1) * frameHeight)
        val dst = Rect(0, 0, frameWidth, frameHeight)
        canvas.drawBitmap(sheet, src, dst, paint)
    }

    override fun recycle() {
        if (!sheet.isRecycled) sheet.recycle()
    }
}

/** Real GIF playback with the GIF's own timing, not a still first frame. */
class GifPlayer(private val movie: Movie) : AnimationPlayer {
    override val width: Int get() = movie.width()
    override val height: Int get() = movie.height()

    override fun draw(canvas: Canvas, elapsedMs: Long, paint: Paint?) {
        val duration = movie.duration().coerceAtLeast(1)
        movie.setTime((elapsedMs.coerceAtLeast(0) % duration).toInt())
        val scaleX = canvas.width.toFloat() / width.coerceAtLeast(1)
        val scaleY = canvas.height.toFloat() / height.coerceAtLeast(1)
        val save = canvas.save()
        canvas.scale(scaleX, scaleY)
        movie.draw(canvas, 0f, 0f, paint)
        canvas.restoreToCount(save)
    }

    override fun recycle() = Unit
}
