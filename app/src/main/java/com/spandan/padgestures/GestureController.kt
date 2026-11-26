package com.spandan.padgestures

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.spandan.padgestures.shell.GestureUserService
import rikka.shizuku.Shizuku

/** Owns the Shizuku connection and the privileged gesture service. */
object GestureController {

    enum class ShizukuState { NOT_RUNNING, NEEDS_PERMISSION, READY }

    interface Listener {
        fun onStatusChanged()
        fun onGesture(gestureKey: String, actionName: String)
    }

    private val main = Handler(Looper.getMainLooper())
    private val listeners = mutableSetOf<Listener>()

    @Volatile var service: IGestureService? = null
        private set
    var status: String = "Off"
        private set

    private val args = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, GestureUserService::class.java.name),
    )
        .daemon(true) // keep detecting after this app is closed
        .processNameSuffix("gestures")
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private val gestureCallback = object : IGestureListener.Stub() {
        override fun onGesture(gestureKey: String, actionName: String) {
            main.post { listeners.forEach { it.onGesture(gestureKey, actionName) } }
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null || !binder.pingBinder()) return
            val s = IGestureService.Stub.asInterface(binder)
            service = s
            Thread {
                val result = try {
                    s.setListener(gestureCallback)
                    s.start(Prefs.toJson())
                } catch (e: Exception) {
                    Log.e("PadGestures", "start failed", e)
                    "ERROR: ${e.message}"
                }
                setStatus(result)
            }.start()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            setStatus("Disconnected")
        }
    }

    fun init() {
        Shizuku.addBinderReceivedListenerSticky {
            if (Prefs.enabled && shizukuState() == ShizukuState.READY) enable()
            notifyStatus()
        }
        Shizuku.addBinderDeadListener {
            service = null
            setStatus("Shizuku stopped")
        }
        Shizuku.addRequestPermissionResultListener { _, result ->
            if (result == PackageManager.PERMISSION_GRANTED && Prefs.enabled) enable()
            notifyStatus()
        }
    }

    fun shizukuState(): ShizukuState = when {
        !Shizuku.pingBinder() -> ShizukuState.NOT_RUNNING
        Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> ShizukuState.NEEDS_PERMISSION
        else -> ShizukuState.READY
    }

    fun requestPermission() {
        if (Shizuku.pingBinder() && !Shizuku.shouldShowRequestPermissionRationale()) {
            Shizuku.requestPermission(1)
        }
    }

    fun enable() {
        if (shizukuState() != ShizukuState.READY) return
        val s = service
        if (s != null && s.asBinder().pingBinder()) {
            Thread { setStatus(runCatching { s.start(Prefs.toJson()) }.getOrElse { "ERROR: ${it.message}" }) }.start()
            return
        }
        setStatus("Starting…")
        Shizuku.bindUserService(args, connection)
    }

    fun disable() {
        val s = service
        Thread {
            runCatching { s?.stop() }
            runCatching { if (Shizuku.pingBinder()) Shizuku.unbindUserService(args, connection, true) }
            service = null
            setStatus("Off")
        }.start()
    }

    /** Push edited settings to the running service. */
    fun pushConfig() {
        val s = service ?: return
        val json = Prefs.toJson()
        Thread { runCatching { s.updateConfig(json) } }.start()
    }

    fun test(actionName: String) {
        val s = service ?: return
        Thread { runCatching { s.performAction(actionName) } }.start()
    }

    fun addListener(l: Listener) = listeners.add(l)
    fun removeListener(l: Listener) = listeners.remove(l)

    private fun setStatus(s: String) {
        status = s
        notifyStatus()
    }

    private fun notifyStatus() = main.post { listeners.forEach { it.onStatusChanged() } }
}
