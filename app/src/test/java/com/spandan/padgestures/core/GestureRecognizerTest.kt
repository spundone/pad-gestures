package com.spandan.padgestures.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GestureRecognizerTest {

    private fun hand(n: Int, cx: Float = 800f, cy: Float = 800f, spread: Float = 150f) =
        (0 until n).map { i -> Touch(i, cx - spread + i * (2 * spread / (n - 1)), cy) }

    /** Moves every finger from [start] by (dx, dy) over [steps] frames. */
    private fun drag(r: GestureRecognizer, start: List<Touch>, dx: Float, dy: Float, steps: Int = 10): Gesture? {
        var t = 0L
        r.onFrame(t, start)?.let { return it }
        for (s in 1..steps) {
            t += 16
            val f = s / steps.toFloat()
            r.onFrame(t, start.map { it.copy(x = it.x + dx * f, y = it.y + dy * f) })?.let { return it }
        }
        return null
    }

    private fun scale(r: GestureRecognizer, start: List<Touch>, factor: Float): Gesture? {
        val cx = start.map { it.x }.average().toFloat()
        val cy = start.map { it.y }.average().toFloat()
        var t = 0L
        r.onFrame(t, start)
        for (s in 1..10) {
            t += 16
            val k = 1 + (factor - 1) * s / 10f
            r.onFrame(t, start.map { it.copy(x = cx + (it.x - cx) * k, y = cy + (it.y - cy) * k) })?.let { return it }
        }
        return null
    }

    @Test fun fourFingerSwipeUp() {
        assertEquals(Gesture(4, GestureType.SWIPE_UP), drag(GestureRecognizer(), hand(4), 0f, -300f))
    }

    @Test fun threeFingerSwipeLeft() {
        assertEquals(Gesture(3, GestureType.SWIPE_LEFT), drag(GestureRecognizer(), hand(3), -300f, 10f))
    }

    @Test fun twoFingersIgnored() {
        assertNull(drag(GestureRecognizer(), hand(2), 0f, -400f))
    }

    @Test fun shortMoveIsNotSwipe() {
        assertNull(drag(GestureRecognizer(), hand(4), 0f, -60f))
    }

    @Test fun fiveFingerPinchIn() {
        assertEquals(Gesture(5, GestureType.PINCH_IN), scale(GestureRecognizer(), hand(5, spread = 250f), 0.4f))
    }

    @Test fun threeFingerSpread() {
        assertEquals(Gesture(3, GestureType.PINCH_OUT), scale(GestureRecognizer(), hand(3, spread = 100f), 2.2f))
    }

    @Test fun threeFingerTap() {
        val r = GestureRecognizer()
        assertNull(r.onFrame(0, hand(3)))
        assertNull(r.onFrame(80, hand(3)))
        assertEquals(Gesture(3, GestureType.TAP), r.onFrame(150, emptyList()))
    }

    @Test fun slowHoldIsNotTap() {
        val r = GestureRecognizer()
        r.onFrame(0, hand(3))
        assertNull(r.onFrame(900, emptyList()))
    }

    @Test fun firesOncePerSession() {
        val r = GestureRecognizer()
        assertEquals(Gesture(4, GestureType.SWIPE_UP), drag(r, hand(4), 0f, -300f))
        // Keep moving without lifting: nothing else fires, and lifting is not a tap.
        assertNull(r.onFrame(500, hand(4).map { it.copy(y = it.y - 600f) }))
        assertNull(r.onFrame(510, emptyList()))
    }

    @Test fun staggeredLandingCountsAllFingers() {
        val r = GestureRecognizer()
        val four = hand(4)
        r.onFrame(0, four.take(1))
        r.onFrame(20, four.take(3))
        assertEquals(Gesture(4, GestureType.SWIPE_DOWN), drag(r, four, 0f, 300f))
    }

    @Test fun rotationMapsDirection() {
        // Device turned 90° CCW: moving toward natural +y appears as a swipe to the right.
        val r = GestureRecognizer(rotationProvider = { 1 })
        assertEquals(Gesture(4, GestureType.SWIPE_RIGHT), drag(r, hand(4), 0f, 300f))
    }
}
