package com.floatingfriends.overlay

import com.floatingfriends.data.MovementStyle
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Frame-rate independent wandering. Each character style has its own personality;
 * positions are centres so the friend can never be lost under an edge.
 */
class MovementEngine(
    private val style: MovementStyle,
    speedMultiplier: Float
) {
    private val speed = speedMultiplier.coerceIn(0.2f, 3f)
    private val random = Random(System.nanoTime())
    private var width = 1080f
    private var height = 1920f
    private var size = 140f

    var x = 540f
    var y = 1200f
    var vx = 0f
    var vy = 0f
    var facingLeft = false
        private set

    private var phase = random.nextFloat() * 6.28f
    private var nextTurnAt = 0L
    private var restUntil = 0L
    private val homeX = 0.5f
    private val homeY = 0.62f

    fun setViewport(width: Int, height: Int, sizePx: Float) {
        this.width = width.toFloat().coerceAtLeast(sizePx)
        this.height = height.toFloat().coerceAtLeast(sizePx)
        this.size = sizePx
        x = x.coerceIn(halfW(), this.width - halfW())
        y = y.coerceIn(halfH(), this.height - halfH())
    }

    private fun halfW() = size / 2f
    private fun halfH() = size / 2f

    fun placeAt(px: Float, py: Float) {
        x = px.coerceIn(halfW(), width - halfW())
        y = py.coerceIn(halfH(), height - halfH())
    }

    fun currentPosition(): Pair<Float, Float> = x to y

    fun update(dtMs: Long, nowMs: Long) {
        if (dtMs <= 0L || dtMs > 120L) return
        if (nowMs < restUntil) return
        val dt = dtMs / 1000f
        phase += dt * (1.2f + speed)
        when (style) {
            MovementStyle.FLOAT -> updateFloat(dt)
            MovementStyle.FLUTTER -> updateFlutter(dt)
            MovementStyle.ZIGZAG -> updateZigzag(dt, nowMs)
            MovementStyle.CRAWL -> updateCrawl(dt)
            MovementStyle.HOVER -> updateHover(dt)
        }
        x += vx * dt
        y += vy * dt
        bounce()
    }

    private fun updateFloat(dt: Float) {
        vx += (sin(phase * 0.5f) * 6f - vx) * dt * 0.8f
        vy += ((sin(phase) * 14f + 6f) - vy) * dt
        if (random.nextFloat() < 0.004f * dt * 60f) vx = -vx
    }

    private fun updateFlutter(dt: Float) {
        vx += (sin(phase * 1.7f) * 46f - vx) * dt * 2.4f
        vy += (sin(phase * 2.3f) * 34f - vy) * dt * 2.2f
        if (vx > 0.2f) facingLeft = false
        if (vx < -0.2f) facingLeft = true
    }

    private fun updateZigzag(dt: Float, nowMs: Long) {
        if (nowMs > nextTurnAt) {
            nextTurnAt = nowMs + 500L + random.nextLong(500L)
            vy = if (vy >= 0f) -70f * speed else 70f * speed
            if (random.nextInt(4) == 0) vx = -vx
        }
        vx += ((if (random.nextBoolean()) 40f else -40f) - vx) * dt * 0.6f
    }

    private fun updateCrawl(dt: Float) {
        val baseY = height * 0.82f
        vy += ((baseY - y) * 1.4f - vy * 1.2f) * dt
        if (abs(y - baseY) < height * 0.06f) {
            if (abs(vx) < 8f) vx = if (random.nextBoolean()) 32f * speed else -32f * speed
            if (x < width * 0.15f) vx = abs(vx)
            if (x > width * 0.85f) vx = -abs(vx)
        }
        if (abs(vx) > 0.5f) facingLeft = vx < 0
    }

    private fun updateHover(dt: Float) {
        val targetX = width * homeX
        val targetY = height * homeY + sin(phase) * 40f
        vx += ((targetX - x) * 0.35f - vx) * dt * 1.6f
        vy += ((targetY - y) * 0.35f - vy) * dt * 1.6f
    }

    private fun bounce() {
        val hw = halfW()
        val hh = halfH()
        if (x < hw) { x = hw; vx = abs(vx) * 0.9f; facingLeft = false }
        if (x > width - hw) { x = width - hw; vx = -abs(vx) * 0.9f; facingLeft = true }
        if (y < hh) { y = hh; vy = abs(vy) * 0.85f }
        if (y > height - hh) { y = height - hh; vy = -abs(vy) * 0.85f }
        if (vx > 0.4f) facingLeft = false
        if (vx < -0.4f) facingLeft = true
    }

    /** Tap reaction: a small hop, kept inside the screen. */
    fun hop() {
        vy = -80f * speed
        restUntil = 0L
    }

    fun spin() {
        vx = if (facingLeft) 70f else -70f
    }
}
