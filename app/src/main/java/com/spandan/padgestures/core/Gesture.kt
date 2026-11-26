package com.spandan.padgestures.core

enum class GestureType(val label: String) {
    TAP("Tap"),
    SWIPE_UP("Swipe up"),
    SWIPE_DOWN("Swipe down"),
    SWIPE_LEFT("Swipe left"),
    SWIPE_RIGHT("Swipe right"),
    PINCH_IN("Pinch in"),
    PINCH_OUT("Spread out"),
}

data class Gesture(val fingers: Int, val type: GestureType) {
    val key: String get() = keyOf(fingers, type)
    val label: String get() = "$fingers-finger ${type.label.lowercase()}"

    companion object {
        val FINGER_COUNTS = listOf(3, 4, 5)
        const val MAX_FINGERS = 5

        fun keyOf(fingers: Int, type: GestureType) = "${fingers}F_${type.name}"

        fun all(): List<Gesture> =
            FINGER_COUNTS.flatMap { n -> GestureType.entries.map { Gesture(n, it) } }

        fun fromKey(key: String): Gesture? = all().firstOrNull { it.key == key }
    }
}

enum class Action(val label: String) {
    NONE("Do nothing"),
    HOME("Go home"),
    BACK("Back"),
    RECENTS("Recent apps"),
    PREVIOUS_APP("Previous app"),
    NEXT_APP("Next app"),
    NOTIFICATIONS("Notification panel"),
    QUICK_SETTINGS("Quick settings"),
    CLOSE_PANELS("Close panels"),
    SCREENSHOT("Screenshot"),
    COPY("Copy (Ctrl+C)"),
    CUT("Cut (Ctrl+X)"),
    PASTE("Paste (Ctrl+V)"),
    UNDO("Undo (Ctrl+Z)"),
    REDO("Redo (Ctrl+Shift+Z)"),
    SELECT_ALL("Select all (Ctrl+A)"),
    PLAY_PAUSE("Play / pause media"),
    ASSISTANT("Assistant"),
    LOCK("Lock screen");

    companion object {
        fun parse(name: String?): Action =
            entries.firstOrNull { it.name == name } ?: NONE
    }
}

/** iPadOS-style defaults. Anything not listed maps to NONE. */
object Defaults {
    val MAPPINGS: Map<String, Action> = buildMap {
        // Three fingers: editing, like iPadOS.
        put(Gesture.keyOf(3, GestureType.PINCH_IN), Action.COPY)
        put(Gesture.keyOf(3, GestureType.PINCH_OUT), Action.PASTE)
        put(Gesture.keyOf(3, GestureType.SWIPE_LEFT), Action.UNDO)
        put(Gesture.keyOf(3, GestureType.SWIPE_RIGHT), Action.REDO)
        // Four and five fingers: multitasking.
        for (n in listOf(4, 5)) {
            put(Gesture.keyOf(n, GestureType.SWIPE_UP), Action.RECENTS)
            put(Gesture.keyOf(n, GestureType.PINCH_IN), Action.HOME)
            put(Gesture.keyOf(n, GestureType.SWIPE_RIGHT), Action.PREVIOUS_APP)
            put(Gesture.keyOf(n, GestureType.SWIPE_LEFT), Action.NEXT_APP)
        }
        put(Gesture.keyOf(4, GestureType.SWIPE_DOWN), Action.NOTIFICATIONS)
        put(Gesture.keyOf(5, GestureType.SWIPE_DOWN), Action.QUICK_SETTINGS)
    }
}
