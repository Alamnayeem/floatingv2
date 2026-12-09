package com.floatingfriends.overlay

import com.floatingfriends.data.MovementStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementEngineTest {

    private val width = 1080
    private val height = 1920
    private val size = 200f

    private fun engine(style: MovementStyle) = MovementEngine(style, 1f).apply {
        setViewport(width, height, size)
        placeAt(width / 2f, height / 2f)
    }

    @Test
    fun everyStyleStaysFullyOnScreen() {
        MovementStyle.values().forEach { style ->
            val engine = engine(style)
            var now = 0L
            repeat(600) {
                now += 16
                engine.update(16, now)
                val (x, y) = engine.currentPosition()
                assertTrue("$style x=$x", x >= size / 2f - 0.5f && x <= width - size / 2f + 0.5f)
                assertTrue("$style y=$y", y >= size / 2f - 0.5f && y <= height - size / 2f + 0.5f)
            }
        }
    }

    @Test
    fun placeAtClampsToViewport() {
        val engine = engine(MovementStyle.FLOAT)
        engine.placeAt(-500f, -500f)
        val (x, y) = engine.currentPosition()
        assertEquals(size / 2f, x, 0.01f)
        assertEquals(size / 2f, y, 0.01f)

        engine.placeAt(99999f, 99999f)
        val (x2, y2) = engine.currentPosition()
        assertEquals(width - size / 2f, x2, 0.01f)
        assertEquals(height - size / 2f, y2, 0.01f)
    }

    @Test
    fun crawlStyleStaysNearTheBottomEdge() {
        val engine = engine(MovementStyle.CRAWL)
        var now = 0L
        repeat(900) {
            now += 16
            engine.update(16, now)
        }
        val (_, y) = engine.currentPosition()
        assertTrue("crawl should settle low, was $y", y > height * 0.6f)
    }

    @Test
    fun hugeOrZeroFrameDeltasAreIgnored() {
        val engine = engine(MovementStyle.FLOAT)
        val before = engine.currentPosition()
        engine.update(0, 16)
        engine.update(5_000, 5_000)
        assertEquals(before, engine.currentPosition())
    }

    @Test
    fun hopMovesUpward() {
        val engine = engine(MovementStyle.FLOAT)
        engine.hop()
        engine.update(16, 100)
        val (_, y) = engine.currentPosition()
        assertTrue("hop should rise, y=$y", y < height / 2f)
    }

    @Test
    fun facingFollowsTravelDirection() {
        val engine = engine(MovementStyle.CRAWL)
        var now = 0L
        var sawLeft = false
        var sawRight = false
        repeat(1200) {
            now += 16
            engine.update(16, now)
            if (engine.facingLeft) sawLeft = true else sawRight = true
        }
        assertTrue("crawl should walk both ways (left=$sawLeft right=$sawRight)", sawLeft && sawRight)
    }
}
