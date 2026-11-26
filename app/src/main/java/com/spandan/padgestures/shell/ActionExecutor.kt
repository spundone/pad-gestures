package com.spandan.padgestures.shell

import android.app.ActivityManager
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import com.spandan.padgestures.core.Action
import java.lang.reflect.Method

/** Performs actions with shell privileges (INJECT_EVENTS, statusbar, recent tasks). */
internal object ActionExecutor {

    fun perform(action: Action) {
        Log.i(TAG, "perform $action")
        when (action) {
            Action.NONE -> Unit
            Action.HOME -> key(KeyEvent.KEYCODE_HOME)
            Action.BACK -> key(KeyEvent.KEYCODE_BACK)
            Action.RECENTS -> key(KeyEvent.KEYCODE_APP_SWITCH)
            Action.PREVIOUS_APP -> AppSwitcher.previous()
            Action.NEXT_APP -> AppSwitcher.next()
            Action.NOTIFICATIONS -> Shell.fireAndForget("cmd", "statusbar", "expand-notifications")
            Action.QUICK_SETTINGS -> Shell.fireAndForget("cmd", "statusbar", "expand-settings")
            Action.CLOSE_PANELS -> Shell.fireAndForget("cmd", "statusbar", "collapse")
            Action.SCREENSHOT -> key(KeyEvent.KEYCODE_SYSRQ)
            Action.COPY -> ctrl(KeyEvent.KEYCODE_C)
            Action.CUT -> ctrl(KeyEvent.KEYCODE_X)
            Action.PASTE -> ctrl(KeyEvent.KEYCODE_V)
            Action.UNDO -> ctrl(KeyEvent.KEYCODE_Z)
            Action.REDO -> ctrl(KeyEvent.KEYCODE_Z, shift = true)
            Action.SELECT_ALL -> ctrl(KeyEvent.KEYCODE_A)
            Action.PLAY_PAUSE -> key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            Action.ASSISTANT -> key(KeyEvent.KEYCODE_ASSIST)
            Action.LOCK -> key(KeyEvent.KEYCODE_SLEEP)
        }
    }

    // --- key injection -------------------------------------------------------------------

    private val inputManager: Any? by lazy {
        Shell.service("input")?.let { Shell.asInterface("android.hardware.input.IInputManager", it) }
    }
    private val injectMethod: Method? by lazy {
        runCatching {
            inputManager?.javaClass?.getMethod(
                "injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType,
            )
        }.getOrNull()
    }

    private fun inject(ev: InputEvent): Boolean = try {
        // mode 0 = INJECT_INPUT_EVENT_MODE_ASYNC
        injectMethod?.invoke(inputManager, ev, 0) as? Boolean ?: false
    } catch (e: Exception) {
        Log.w(TAG, "inject failed", e)
        false
    }

    private fun keyEvent(action: Int, code: Int, meta: Int, downTime: Long) = KeyEvent(
        downTime, SystemClock.uptimeMillis(), action, code, 0, meta,
        KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD,
    )

    private fun key(code: Int) {
        val t = SystemClock.uptimeMillis()
        val ok = inject(keyEvent(KeyEvent.ACTION_DOWN, code, 0, t)) &&
            inject(keyEvent(KeyEvent.ACTION_UP, code, 0, t))
        if (!ok) Shell.run("input", "keyevent", code.toString())
    }

    private fun ctrl(code: Int, shift: Boolean = false) {
        var meta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        if (shift) meta = meta or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        val t = SystemClock.uptimeMillis()
        val ctrlMeta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        val events = buildList {
            add(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_CTRL_LEFT, ctrlMeta, t))
            if (shift) add(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT, meta, t))
            add(keyEvent(KeyEvent.ACTION_DOWN, code, meta, t))
            add(keyEvent(KeyEvent.ACTION_UP, code, meta, t))
            if (shift) add(keyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT, ctrlMeta, t))
            add(keyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_CTRL_LEFT, 0, t))
        }
        if (!events.all { inject(it) }) {
            val keys = buildList {
                add(KeyEvent.KEYCODE_CTRL_LEFT.toString())
                if (shift) add(KeyEvent.KEYCODE_SHIFT_LEFT.toString())
                add(code.toString())
            }
            Shell.run("input", "keycombination", *keys.toTypedArray())
        }
    }

    // --- app switching ------------------------------------------------------------------

    /**
     * iPad-style app history. Swiping "previous" walks back through a snapshot of the recents
     * list taken when browsing starts; "next" walks forward again. Browsing ends as soon as the
     * foreground task is not the one we last switched to.
     */
    private object AppSwitcher {
        private var snapshot: List<Int> = emptyList()
        private var index = 0

        private val atm: Any? by lazy {
            runCatching {
                Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)
            }.getOrNull()
        }

        private fun recentTasks(): List<ActivityManager.RecentTaskInfo>? = try {
            val svc = atm ?: return null
            val slice = svc.javaClass.getMethod(
                "getRecentTasks",
                Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType,
            ).invoke(svc, 25, ActivityManager.RECENT_IGNORE_UNAVAILABLE, 0) ?: return null
            @Suppress("UNCHECKED_CAST")
            (slice.javaClass.getMethod("getList").invoke(slice) as List<Any?>)
                .filterIsInstance<ActivityManager.RecentTaskInfo>()
        } catch (e: Exception) {
            Log.w(TAG, "getRecentTasks failed", e)
            null
        }

        private fun isVisible(t: ActivityManager.RecentTaskInfo): Boolean = try {
            t.javaClass.getField("isVisible").getBoolean(t)
        } catch (e: Exception) {
            true
        }

        private fun launch(taskId: Int): Boolean = try {
            val svc = atm!!
            svc.javaClass.getMethod("startActivityFromRecents", Int::class.javaPrimitiveType, Bundle::class.java)
                .invoke(svc, taskId, null)
            true
        } catch (e: Exception) {
            Log.w(TAG, "startActivityFromRecents($taskId) failed", e)
            false
        }

        /** Fallback that works on most launchers: double-tap the recents key. */
        private fun toggleLastApp() {
            key(KeyEvent.KEYCODE_APP_SWITCH)
            Thread.sleep(120)
            key(KeyEvent.KEYCODE_APP_SWITCH)
        }

        @Synchronized
        fun previous() {
            val tasks = recentTasks()
            if (tasks.isNullOrEmpty()) return toggleLastApp()
            val ids = tasks.map { it.taskId }
            val browsing = index in snapshot.indices && ids.first() == snapshot[index]
            if (browsing) {
                if (index + 1 >= snapshot.size) return
                index++
            } else {
                snapshot = ids
                // On the home screen nothing is in front, so "previous" is the most recent task.
                index = if (isVisible(tasks.first())) 1 else 0
                if (index >= snapshot.size) { snapshot = emptyList(); return }
            }
            if (!launch(snapshot[index])) toggleLastApp()
        }

        @Synchronized
        fun next() {
            val ids = recentTasks()?.map { it.taskId }
            val browsing = ids != null && index in snapshot.indices && ids.firstOrNull() == snapshot[index]
            if (browsing && index > 0) {
                index--
                if (!launch(snapshot[index])) toggleLastApp()
            } else if (!browsing) {
                // Not mid-history: behave like a quick switch to the last app.
                previous()
            }
        }
    }
}
