package com.spandan.padgestures.shell

import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.spandan.padgestures.core.Touch
import com.spandan.padgestures.core.TouchscreenInfo
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reads raw evdev events (multitouch protocol B) from the touchscreen and emits a frame of
 * active touches on every SYN_REPORT. Read-only: the screen keeps delivering touches to apps.
 */
internal class TouchReader(
    private val info: TouchscreenInfo,
    /** Multiplies raw X/Y into natural-orientation pixels. */
    private val scaleX: Float,
    private val scaleY: Float,
    private val onFrame: (Long, List<Touch>) -> Unit,
    private val onError: (Throwable) -> Unit,
) : Thread("touch-reader") {

    @Volatile private var running = true
    private var stream: FileInputStream? = null

    fun shutdown() {
        running = false
        runCatching { stream?.close() }
        interrupt()
    }

    override fun run() {
        val slots = (info.maxSlot + 1).coerceIn(2, 64)
        val ids = IntArray(slots) { -1 }
        // The kernel only reports values that changed, so a slot's position is unknown until we
        // see it once. Fingers with unknown positions are left out of frames.
        val xs = IntArray(slots) { UNKNOWN }
        val ys = IntArray(slots) { UNKNOWN }
        var slot = 0
        var dropping = false

        // struct input_event: timeval (2 longs) + u16 type + u16 code + s32 value.
        val eventSize = if (Process.is64Bit()) 24 else 16
        val timeSize = eventSize - 8
        val buf = ByteArray(eventSize * 64)
        val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)

        try {
            FileInputStream(info.path).use { input ->
                stream = input
                while (running) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    var off = 0
                    while (off + eventSize <= n) {
                        val type = bb.getShort(off + timeSize).toInt() and 0xffff
                        val code = bb.getShort(off + timeSize + 2).toInt() and 0xffff
                        val value = bb.getInt(off + timeSize + 4)
                        off += eventSize

                        if (type == EV_SYN) {
                            when (code) {
                                SYN_DROPPED -> {
                                    // Kernel buffer overflowed; state is unknown until fingers lift.
                                    dropping = true
                                    ids.fill(-1)
                                }
                                SYN_REPORT -> {
                                    if (dropping) { dropping = false; continue }
                                    val frame = ArrayList<Touch>(5)
                                    var active = 0
                                    for (i in 0 until slots) {
                                        if (ids[i] >= 0) active++
                                        if (ids[i] >= 0 && xs[i] != UNKNOWN && ys[i] != UNKNOWN) {
                                            frame += Touch(
                                                ids[i],
                                                (xs[i] - info.minX) * scaleX,
                                                (ys[i] - info.minY) * scaleY,
                                            )
                                        }
                                    }
                                    // An empty frame means "all fingers up", so don't send one
                                    // while fingers are down but not yet located.
                                    if (frame.isNotEmpty() || active == 0) {
                                        onFrame(SystemClock.uptimeMillis(), frame)
                                    }
                                }
                            }
                        } else if (type == EV_ABS && !dropping) {
                            when (code) {
                                ABS_MT_SLOT -> slot = value.coerceIn(0, slots - 1)
                                ABS_MT_TRACKING_ID -> ids[slot] = if (value < 0) -1 else value
                                ABS_MT_POSITION_X -> xs[slot] = value
                                ABS_MT_POSITION_Y -> ys[slot] = value
                            }
                        }
                    }
                }
            }
        } catch (e: Throwable) {
            if (running) {
                Log.e(TAG, "touch reader died", e)
                onError(e)
            }
        }
    }

    private companion object {
        const val EV_SYN = 0x00
        const val EV_ABS = 0x03
        const val SYN_REPORT = 0
        const val SYN_DROPPED = 3
        const val ABS_MT_SLOT = 0x2f
        const val ABS_MT_POSITION_X = 0x35
        const val ABS_MT_POSITION_Y = 0x36
        const val ABS_MT_TRACKING_ID = 0x39
        const val UNKNOWN = Int.MIN_VALUE
    }
}
