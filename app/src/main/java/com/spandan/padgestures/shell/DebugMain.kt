package com.spandan.padgestures.shell

import com.spandan.padgestures.IGestureListener
import com.spandan.padgestures.core.Defaults
import com.spandan.padgestures.core.Gesture
import org.json.JSONObject

/**
 * Runs the gesture service without Shizuku, straight from adb:
 *   adb push app-debug.apk /data/local/tmp/pg.apk
 *   adb shell CLASSPATH=/data/local/tmp/pg.apk app_process /system/bin \
 *       com.spandan.padgestures.shell.DebugMain
 */
object DebugMain {
    @JvmStatic
    fun main(args: Array<String>) {
        if (args.contains("frames")) {
            GestureUserService.frameLogger = { t, touches ->
                println("FRAME $t " + touches.joinToString(" ") { "${it.id}:(${it.x.toInt()},${it.y.toInt()})" })
            }
        }
        val svc = GestureUserService()
        svc.setListener(object : IGestureListener.Stub() {
            override fun onGesture(gestureKey: String, actionName: String) {
                println("GESTURE ${Gesture.fromKey(gestureKey)?.label ?: gestureKey} -> $actionName")
            }
        })
        val config = JSONObject().put("mappings", JSONObject().apply {
            Gesture.all().forEach { put(it.key, (Defaults.MAPPINGS[it.key]?.name ?: "NONE")) }
        })
        // Pass "dry" to only log gestures without performing actions.
        if (args.contains("dry")) config.put("mappings", JSONObject())
        println(svc.start(config.toString()))
        while (true) Thread.sleep(60_000)
    }
}
