package com.spandan.padgestures.shell

import android.graphics.Point
import android.os.IBinder
import android.util.Log
import java.util.concurrent.TimeUnit

internal const val TAG = "PadGestures"

/** Small helpers for the shell-uid process. Hidden APIs are fine here: we run under app_process. */
internal object Shell {
    fun run(vararg cmd: String, timeoutSec: Long = 5): String = try {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        val text = p.inputStream.bufferedReader().readText()
        p.waitFor(timeoutSec, TimeUnit.SECONDS)
        text
    } catch (e: Exception) {
        Log.w(TAG, "exec ${cmd.joinToString(" ")} failed", e)
        ""
    }

    fun fireAndForget(vararg cmd: String) {
        try {
            ProcessBuilder(*cmd).redirectErrorStream(true).start()
        } catch (e: Exception) {
            Log.w(TAG, "exec ${cmd.joinToString(" ")} failed", e)
        }
    }

    fun service(name: String): IBinder? = try {
        Class.forName("android.os.ServiceManager")
            .getMethod("getService", String::class.java)
            .invoke(null, name) as IBinder?
    } catch (e: Exception) {
        Log.w(TAG, "getService($name) failed", e)
        null
    }

    fun asInterface(stubClass: String, binder: IBinder): Any? = try {
        Class.forName("$stubClass\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)
    } catch (e: Exception) {
        Log.w(TAG, "asInterface($stubClass) failed", e)
        null
    }
}

internal object DisplayInfo {
    private val windowManager: Any? by lazy {
        Shell.service("window")?.let { Shell.asInterface("android.view.IWindowManager", it) }
    }
    private val rotationMethod by lazy {
        runCatching { windowManager?.javaClass?.getMethod("getDefaultDisplayRotation") }.getOrNull()
    }

    /** Surface.ROTATION_* of the default display, or 0 if unknown. */
    fun rotation(): Int = try {
        (rotationMethod?.invoke(windowManager) as? Int) ?: 0
    } catch (e: Exception) {
        0
    }

    /** Physical display size in its natural orientation, from `wm size`. */
    fun naturalSize(): Point? {
        val m = Regex("""Physical size:\s*(\d+)x(\d+)""").find(Shell.run("wm", "size")) ?: return null
        return Point(m.groupValues[1].toInt(), m.groupValues[2].toInt())
    }
}
