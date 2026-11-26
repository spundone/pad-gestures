package com.spandan.padgestures.core

data class TouchscreenInfo(
    val path: String,
    val name: String,
    val minX: Int,
    val maxX: Int,
    val minY: Int,
    val maxY: Int,
    val maxSlot: Int,
    val direct: Boolean,
) {
    val rangeX get() = (maxX - minX).coerceAtLeast(1)
    val rangeY get() = (maxY - minY).coerceAtLeast(1)
}

/** Parses `getevent -lp` output and picks the built-in multitouch screen. */
object GeteventParser {
    private val deviceRe = Regex("""^add device \d+:\s+(\S+)""")
    private val nameRe = Regex("""^\s*name:\s+"(.*)"""")
    private fun absRe(code: String) =
        Regex("""\b$code\s*:\s*value -?\d+, min (-?\d+), max (-?\d+)""")
    private val xRe = absRe("ABS_MT_POSITION_X")
    private val yRe = absRe("ABS_MT_POSITION_Y")
    private val slotRe = absRe("ABS_MT_SLOT")

    fun parse(text: String): List<TouchscreenInfo> {
        val out = mutableListOf<TouchscreenInfo>()
        var path: String? = null
        var name = ""
        var x: Pair<Int, Int>? = null
        var y: Pair<Int, Int>? = null
        var slots = 9
        var direct = false

        fun flush() {
            val p = path
            val xx = x
            val yy = y
            if (p != null && xx != null && yy != null) {
                out += TouchscreenInfo(p, name, xx.first, xx.second, yy.first, yy.second, slots, direct)
            }
            path = null; name = ""; x = null; y = null; slots = 9; direct = false
        }

        for (line in text.lineSequence()) {
            deviceRe.find(line)?.let { flush(); path = it.groupValues[1]; return@let }
            nameRe.find(line)?.let { name = it.groupValues[1] }
            xRe.find(line)?.let { x = it.groupValues[1].toInt() to it.groupValues[2].toInt() }
            yRe.find(line)?.let { y = it.groupValues[1].toInt() to it.groupValues[2].toInt() }
            slotRe.find(line)?.let { slots = it.groupValues[2].toInt() }
            if (line.contains("INPUT_PROP_DIRECT")) direct = true
        }
        flush()
        return out
    }

    fun pickTouchscreen(candidates: List<TouchscreenInfo>): TouchscreenInfo? =
        candidates.maxByOrNull { score(it) }?.takeIf { score(it) > 0 }

    private fun score(d: TouchscreenInfo): Int {
        val n = d.name.lowercase()
        var s = 1
        if (d.direct) s += 10 // a screen, not a touchpad
        if ("touch" in n || "_ts" in n || "tsp" in n) s += 5
        if (listOf("pen", "stylus", "wacom", "pad", "keyboard", "mouse").any { it in n }) s -= 20
        return s
    }
}
