package com.floatingfriends.animation

import org.junit.Assert.assertEquals
import org.junit.Test

class AnimationTimingTest {

    @Test
    fun firstFrameStartsAtIndexZero() {
        assertEquals(0, AnimationTiming.indexAt(0, 12, 8))
    }

    @Test
    fun advancesOneFramePerFpsStep() {
        // 12 fps => one frame every ~83.3 ms
        assertEquals(0, AnimationTiming.indexAt(83, 12, 8))
        assertEquals(1, AnimationTiming.indexAt(84, 12, 8))
        assertEquals(3, AnimationTiming.indexAt(250, 12, 8))
    }

    @Test
    fun loopsBackToStart() {
        assertEquals(0, AnimationTiming.indexAt(667, 12, 8))
        assertEquals(1, AnimationTiming.indexAt(750, 12, 8))
        assertEquals(0, AnimationTiming.indexAt(8 * 1000L, 12, 8))
    }

    @Test
    fun nonLoopingClampsToLastFrame() {
        val last = AnimationTiming.indexAt(10_000, 12, 8, loop = false)
        assertEquals(7, last)
    }

    @Test
    fun negativeElapsedIsTreatedAsStart() {
        assertEquals(0, AnimationTiming.indexAt(-500, 12, 8))
    }

    @Test
    fun fpsIsClampedToSupportedRange() {
        assertEquals(AnimationTiming.indexAt(1000, 1, 8), AnimationTiming.indexAt(1000, 0, 8))
        assertEquals(AnimationTiming.indexAt(1000, 60, 8), AnimationTiming.indexAt(1000, 500, 8))
    }

    @Test
    fun emptyAnimationIsSafe() {
        assertEquals(0, AnimationTiming.indexAt(1234, 12, 0))
    }

    @Test
    fun resultIsAlwaysInsideTheFrameRange() {
        for (elapsed in 0L..2000L step 7) {
            val index = AnimationTiming.indexAt(elapsed, 12, 8)
            assert(index in 0..7) { "index $index out of range at $elapsed ms" }
        }
    }
}
