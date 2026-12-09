package com.floatingfriends.animation

/**
 * Pure frame-index maths, kept out of the drawing classes so it can be unit tested
 * without a device. Elapsed milliseconds are converted to a frame at the given FPS.
 */
object AnimationTiming {

    fun indexAt(elapsedMs: Long, fps: Int, frameCount: Int, loop: Boolean = true): Int {
        if (frameCount <= 0) return 0
        val safeFps = fps.coerceIn(1, 60)
        val elapsed = elapsedMs.coerceAtLeast(0L)
        val step = elapsed * safeFps / 1000L
        // A non-looping animation holds its final frame instead of wrapping around.
        return if (loop) (step % frameCount).toInt() else step.coerceAtMost((frameCount - 1).toLong()).toInt()
    }
}
