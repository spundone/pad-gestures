package com.spandan.padgestures.core

import org.junit.Assert.assertEquals
import org.junit.Test

class GeteventParserTest {
    private val sample = """
add device 1: /dev/input/event5
  name:     "sec_e-pen"
  events:
    ABS (0003): ABS_X                 : value 0, min 0, max 20000, fuzz 0, flat 0, resolution 0
  input props:
    INPUT_PROP_DIRECT
add device 2: /dev/input/event3
  name:     "Book Cover Keyboard Touchpad"
  events:
    ABS (0003): ABS_MT_SLOT           : value 0, min 0, max 4, fuzz 0, flat 0, resolution 0
                ABS_MT_POSITION_X     : value 0, min 0, max 1200, fuzz 0, flat 0, resolution 0
                ABS_MT_POSITION_Y     : value 0, min 0, max 600, fuzz 0, flat 0, resolution 0
  input props:
    INPUT_PROP_POINTER
add device 3: /dev/input/event2
  name:     "sec_touchscreen"
  events:
    KEY (0001): BTN_TOUCH
    ABS (0003): ABS_MT_SLOT           : value 0, min 0, max 9, fuzz 0, flat 0, resolution 0
                ABS_MT_TOUCH_MAJOR    : value 0, min 0, max 255, fuzz 0, flat 0, resolution 0
                ABS_MT_POSITION_X     : value 0, min 0, max 2559, fuzz 0, flat 0, resolution 0
                ABS_MT_POSITION_Y     : value 0, min 0, max 1599, fuzz 0, flat 0, resolution 0
                ABS_MT_TRACKING_ID    : value 0, min 0, max 65535, fuzz 0, flat 0, resolution 0
  input props:
    INPUT_PROP_DIRECT
""".trimIndent()

    @Test fun picksBuiltInScreen() {
        val all = GeteventParser.parse(sample)
        assertEquals(2, all.size) // the pen has no MT axes
        val ts = GeteventParser.pickTouchscreen(all)!!
        assertEquals("/dev/input/event2", ts.path)
        assertEquals(2559, ts.maxX)
        assertEquals(1599, ts.maxY)
        assertEquals(9, ts.maxSlot)
    }
}
