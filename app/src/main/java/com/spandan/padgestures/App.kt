package com.spandan.padgestures

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        // Only the main process drives Shizuku; the gesture daemon runs in its own process.
        if (getProcessName() == packageName) GestureController.init()
    }
}
