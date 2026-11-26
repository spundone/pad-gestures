package com.spandan.padgestures.core

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** One finger on the glass, in natural-orientation pixels. [id] is the kernel tracking id. */
data class Touch(val id: Int, val x: Float, val y: Float)

data class RecognizerConfig(
    /** Centroid travel needed for a swipe, as a fraction of the screen's short side. */
    val swipeFraction: Float = 0.10f,
    /** Finger spread must shrink to this ratio of the start for a pinch in. */
    val pinchInRatio: Float = 0.65f,
    /** ...or grow to this ratio for a spread out. */
    val pinchOutRatio: Float = 1.5f,
    val tapMaxMs: Long = 300,
    val tapMoveFraction: Float = 0.03f,
)

/**
 * Turns multitouch frames into discrete 3/4/5-finger gestures.
 *
 * One gesture fires per touch session (first finger down to last finger up). The baseline is
 * re-taken whenever more fingers land, so staggered placement still counts as an N-finger
 * gesture. If some fingers lift early, the remaining baseline fingers keep being tracked.
 */
class GestureRecognizer(
    @Volatile var config: RecognizerConfig = RecognizerConfig(),
    /** Current display rotation in quarter turns (Surface.ROTATION_*), read when a gesture starts. */
    private val rotationProvider: () -> Int = { 0 },
) {
    /** Short side of the screen in the same units as [Touch] coordinates. */
    @Volatile var shortSide: Float = 1600f

    private val baseline = HashMap<Int, Touch>()
    private var baseCount = 0
    private var sessionStart = -1L
    private var rotation = 0
    private var fired = false
    private var maxMove = 0f

    fun reset() {
        baseline.clear()
        baseCount = 0
        sessionStart = -1L
        fired = false
        maxMove = 0f
    }

    fun onFrame(timeMs: Long, touches: List<Touch>): Gesture? {
        val cfg = config
        if (touches.isEmpty()) {
            val isTap = sessionStart >= 0 && !fired && baseCount >= 3 &&
                timeMs - sessionStart <= cfg.tapMaxMs &&
                maxMove <= cfg.tapMoveFraction * shortSide
            val fingers = min(baseCount, Gesture.MAX_FINGERS)
            reset()
            return if (isTap) Gesture(fingers, GestureType.TAP) else null
        }
        if (sessionStart < 0) sessionStart = timeMs
        if (fired) return null

        if (touches.size > baseCount) {
            baseline.clear()
            for (t in touches) baseline[t.id] = t
            baseCount = touches.size
            rotation = rotationProvider() and 3
        }
        if (baseCount < 3) return null

        // Centroid and mean spread over the baseline fingers that are still down.
        var k = 0
        var cx0 = 0f; var cy0 = 0f; var cx = 0f; var cy = 0f
        for (t in touches) {
            val b = baseline[t.id] ?: continue
            cx0 += b.x; cy0 += b.y; cx += t.x; cy += t.y
            maxMove = max(maxMove, hypot(t.x - b.x, t.y - b.y))
            k++
        }
        if (k < 2) return null
        cx0 /= k; cy0 /= k; cx /= k; cy /= k

        var s0 = 0f; var s = 0f
        for (t in touches) {
            val b = baseline[t.id] ?: continue
            s0 += hypot(b.x - cx0, b.y - cy0)
            s += hypot(t.x - cx, t.y - cy)
        }
        s0 /= k; s /= k

        val dx = cx - cx0
        val dy = cy - cy0
        val travel = hypot(dx, dy)
        val spreadChange = abs(s - s0)
        val fingers = min(baseCount, Gesture.MAX_FINGERS)

        var type: GestureType? = null
        if (s0 >= 0.03f * shortSide && spreadChange > 0.7f * travel) {
            val ratio = s / s0
            if (ratio <= cfg.pinchInRatio) type = GestureType.PINCH_IN
            else if (ratio >= cfg.pinchOutRatio) type = GestureType.PINCH_OUT
        }
        if (type == null && travel >= cfg.swipeFraction * shortSide && spreadChange < 0.6f * travel) {
            val (sx, sy) = toScreen(dx, dy, rotation)
            type = if (abs(sx) > abs(sy)) {
                if (sx > 0) GestureType.SWIPE_RIGHT else GestureType.SWIPE_LEFT
            } else {
                if (sy > 0) GestureType.SWIPE_DOWN else GestureType.SWIPE_UP
            }
        }
        if (type != null) {
            fired = true
            return Gesture(fingers, type)
        }
        return null
    }

    companion object {
        /**
         * Maps a movement in the panel's natural orientation to what the user sees on screen.
         * ROTATION_90 means the device is turned 90° counter-clockwise.
         */
        fun toScreen(dx: Float, dy: Float, rotation: Int): Pair<Float, Float> = when (rotation and 3) {
            0 -> dx to dy
            1 -> dy to -dx
            2 -> -dx to -dy
            else -> -dy to dx
        }
    }
}
