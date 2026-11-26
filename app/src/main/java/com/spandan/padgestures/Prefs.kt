package com.spandan.padgestures

import android.content.Context
import android.content.SharedPreferences
import com.spandan.padgestures.core.Action
import com.spandan.padgestures.core.Defaults
import com.spandan.padgestures.core.Gesture
import org.json.JSONObject

object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(context: Context) {
        sp = context.getSharedPreferences("config", Context.MODE_PRIVATE)
    }

    var enabled: Boolean
        get() = sp.getBoolean("enabled", false)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    /** Swipe distance as a fraction of the screen's short side. */
    var swipeFraction: Float
        get() = sp.getFloat("swipeFraction", 0.10f)
        set(v) = sp.edit().putFloat("swipeFraction", v).apply()

    var rotationOffset: Int
        get() = sp.getInt("rotationOffset", 0)
        set(v) = sp.edit().putInt("rotationOffset", v).apply()

    fun action(g: Gesture): Action =
        sp.getString("map_${g.key}", null)?.let(Action::parse) ?: Defaults.MAPPINGS[g.key] ?: Action.NONE

    fun setAction(g: Gesture, a: Action) = sp.edit().putString("map_${g.key}", a.name).apply()

    fun resetMappings() {
        val e = sp.edit()
        Gesture.all().forEach { e.remove("map_${it.key}") }
        e.apply()
    }

    fun toJson(): String = JSONObject().apply {
        put("swipeFraction", swipeFraction.toDouble())
        put("rotationOffset", rotationOffset)
        put("mappings", JSONObject().apply {
            Gesture.all().forEach { put(it.key, action(it).name) }
        })
    }.toString()
}
