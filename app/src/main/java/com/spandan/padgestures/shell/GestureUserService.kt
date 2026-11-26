package com.spandan.padgestures.shell

import android.os.RemoteException
import android.util.Log
import com.spandan.padgestures.IGestureListener
import com.spandan.padgestures.IGestureService
import com.spandan.padgestures.core.Action
import com.spandan.padgestures.core.Gesture
import com.spandan.padgestures.core.GestureRecognizer
import com.spandan.padgestures.core.GeteventParser
import com.spandan.padgestures.core.RecognizerConfig
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.math.min
import kotlin.system.exitProcess

/**
 * Runs inside Shizuku's shell-uid process (started with app_process), so it can read
 * /dev/input and inject key events. Kept alive as a daemon while Shizuku runs.
 */
class GestureUserService : IGestureService.Stub() {

    @Volatile private var mappings: Map<String, Action> = emptyMap()
    @Volatile private var rotationOffset = 0
    @Volatile private var listener: IGestureListener? = null
    @Volatile private var statusLine = "Not started"

    private val recognizer = GestureRecognizer(
        rotationProvider = { DisplayInfo.rotation() + rotationOffset },
    )
    private val actions = Executors.newSingleThreadExecutor()
    private var reader: TouchReader? = null

    override fun destroy() {
        stop()
        exitProcess(0)
    }

    @Synchronized
    override fun start(configJson: String): String {
        updateConfig(configJson)
        if (reader?.isAlive == true) return statusLine

        val devices = GeteventParser.parse(Shell.run("getevent", "-lp"))
        val info = GeteventParser.pickTouchscreen(devices)
            ?: return "ERROR: no multitouch screen found (${devices.size} candidates)".also { statusLine = it }

        // Map raw panel units to natural-orientation pixels so swipe distances are physical.
        val size = DisplayInfo.naturalSize()
        var w = info.rangeX.toFloat()
        var h = info.rangeY.toFloat()
        if (size != null) {
            val panelLandscape = info.rangeX >= info.rangeY
            val screenLandscape = size.x >= size.y
            if (info.rangeX == info.rangeY || panelLandscape == screenLandscape) {
                w = size.x.toFloat(); h = size.y.toFloat()
            } else {
                w = size.y.toFloat(); h = size.x.toFloat()
            }
        }
        recognizer.shortSide = min(w, h)
        recognizer.reset()

        val r = TouchReader(
            info,
            scaleX = w / info.rangeX,
            scaleY = h / info.rangeY,
            onFrame = { t, touches ->
                frameLogger?.invoke(t, touches)
                recognizer.onFrame(t, touches)?.let(::dispatch)
            },
            onError = { e -> statusLine = "ERROR: ${e.javaClass.simpleName}: ${e.message}" },
        )
        reader = r
        r.start()
        statusLine = "Listening on ${info.name} (${info.path}, ${info.rangeX}x${info.rangeY} → ${w.toInt()}x${h.toInt()}px)"
        Log.i(TAG, statusLine)
        return statusLine
    }

    private fun dispatch(g: Gesture) {
        val action = mappings[g.key] ?: Action.NONE
        Log.i(TAG, "${g.label} → $action")
        if (action != Action.NONE) actions.execute { runCatching { ActionExecutor.perform(action) } }
        val l = listener ?: return
        try {
            l.onGesture(g.key, action.name)
        } catch (e: RemoteException) {
            listener = null // app went away; keep running
        }
    }

    @Synchronized
    override fun stop() {
        reader?.shutdown()
        reader = null
        statusLine = "Stopped"
    }

    override fun updateConfig(configJson: String) {
        val o = JSONObject(configJson)
        val m = o.optJSONObject("mappings")
        mappings = buildMap {
            m?.keys()?.forEach { k -> put(k, Action.parse(m.optString(k))) }
        }
        rotationOffset = o.optInt("rotationOffset", 0)
        val d = RecognizerConfig()
        recognizer.config = RecognizerConfig(
            swipeFraction = o.optDouble("swipeFraction", d.swipeFraction.toDouble()).toFloat(),
            pinchInRatio = o.optDouble("pinchInRatio", d.pinchInRatio.toDouble()).toFloat(),
            pinchOutRatio = o.optDouble("pinchOutRatio", d.pinchOutRatio.toDouble()).toFloat(),
        )
    }

    override fun setListener(listener: IGestureListener?) {
        this.listener = listener
    }

    override fun isRunning(): Boolean = reader?.isAlive == true

    override fun status(): String = statusLine

    override fun performAction(actionName: String) {
        val a = Action.parse(actionName)
        actions.execute { runCatching { ActionExecutor.perform(a) } }
    }

    internal companion object {
        /** Debug hook used by [DebugMain] to dump raw frames. */
        @Volatile var frameLogger: ((Long, List<com.spandan.padgestures.core.Touch>) -> Unit)? = null
    }
}
