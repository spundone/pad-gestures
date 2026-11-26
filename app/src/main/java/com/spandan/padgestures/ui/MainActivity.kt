package com.spandan.padgestures.ui

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import com.spandan.padgestures.GestureController
import com.spandan.padgestures.GestureController.ShizukuState
import com.spandan.padgestures.Prefs
import com.spandan.padgestures.core.Action
import com.spandan.padgestures.core.Gesture
import com.spandan.padgestures.core.GestureType

class MainActivity : AppCompatActivity(), GestureController.Listener {

    private lateinit var shizukuText: TextView
    private lateinit var shizukuButton: MaterialButton
    private lateinit var enableSwitch: MaterialSwitch
    private lateinit var statusText: TextView
    private lateinit var lastGestureText: TextView
    private val spinners = mutableMapOf<String, Spinner>()

    private val dp get() = resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(24), px(20), px(32))
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(root, MATCH_PARENT, WRAP_CONTENT)
        })

        root.addView(text("Pad Gestures", 26f, bold = true))
        root.addView(text("iPad-style 3, 4 and 5-finger gestures anywhere on screen.", 15f).apply {
            setPadding(0, px(4), 0, px(16))
        })

        // Status card
        root.addView(card {
            shizukuText = text("", 15f)
            shizukuButton = MaterialButton(this@MainActivity).apply { setOnClickListener { onShizukuButton() } }
            enableSwitch = MaterialSwitch(this@MainActivity).apply {
                text = "Enable gestures"
                textSize = 17f
                setOnCheckedChangeListener { _, on ->
                    if (on == Prefs.enabled) return@setOnCheckedChangeListener
                    Prefs.enabled = on
                    if (on) GestureController.enable() else GestureController.disable()
                }
            }
            statusText = text("", 13f).apply { alpha = 0.7f }
            lastGestureText = text("Last gesture: none yet", 15f, bold = true).apply {
                setPadding(0, px(8), 0, 0)
            }
            listOf(shizukuText, shizukuButton, enableSwitch, statusText, lastGestureText)
        })

        // Sensitivity
        root.addView(card {
            val label = text("", 15f)
            fun refresh() { label.text = "Swipe distance: ${(Prefs.swipeFraction * 100).toInt()}% of screen" }
            refresh()
            val bar = SeekBar(this).apply {
                max = 20 // 5%..25%
                progress = (Prefs.swipeFraction * 100).toInt() - 5
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        Prefs.swipeFraction = (p + 5) / 100f
                        refresh()
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) = GestureController.pushConfig()
                })
            }
            val rotationLabel = text("Swipe directions wrong? Rotate the touch axis:", 13f).apply {
                setPadding(0, px(12), 0, 0)
            }
            val rotation = Spinner(this).apply {
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                    listOf("0° (default)", "90°", "180°", "270°"))
                setSelection(Prefs.rotationOffset)
                onItemSelectedListener = onSelect { pos ->
                    if (pos != Prefs.rotationOffset) { Prefs.rotationOffset = pos; GestureController.pushConfig() }
                }
            }
            listOf(label, bar, rotationLabel, rotation)
        })

        // Mappings
        val actions = Action.entries
        for (fingers in Gesture.FINGER_COUNTS) {
            root.addView(text("$fingers fingers", 18f, bold = true).apply { setPadding(px(4), px(20), 0, px(4)) })
            root.addView(card {
                GestureType.entries.map { type ->
                    val g = Gesture(fingers, type)
                    LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        addView(text(type.label, 15f), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                        val sp = Spinner(this@MainActivity).apply {
                            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                                actions.map { it.label })
                            setSelection(Prefs.action(g).ordinal)
                            onItemSelectedListener = onSelect { pos ->
                                if (actions[pos] != Prefs.action(g)) {
                                    Prefs.setAction(g, actions[pos]); GestureController.pushConfig()
                                }
                            }
                        }
                        spinners[g.key] = sp
                        addView(sp, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.3f))
                    }
                }
            })
        }

        root.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Reset to iPad defaults"
            setOnClickListener {
                Prefs.resetMappings()
                Gesture.all().forEach { g -> spinners[g.key]?.setSelection(Prefs.action(g).ordinal) }
                GestureController.pushConfig()
            }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = px(20) })
    }

    override fun onStart() {
        super.onStart()
        GestureController.addListener(this)
        if (Prefs.enabled && GestureController.service == null) GestureController.enable()
        onStatusChanged()
    }

    override fun onStop() {
        GestureController.removeListener(this)
        super.onStop()
    }

    override fun onStatusChanged() {
        val state = GestureController.shizukuState()
        shizukuText.text = when (state) {
            ShizukuState.NOT_RUNNING -> "Shizuku isn't running. Install Shizuku and start it (wireless debugging), then come back."
            ShizukuState.NEEDS_PERMISSION -> "Shizuku is running. Allow this app to use it."
            ShizukuState.READY -> "Shizuku connected ✓"
        }
        shizukuButton.visibility = if (state == ShizukuState.READY) View.GONE else View.VISIBLE
        shizukuButton.text = if (state == ShizukuState.NOT_RUNNING) "Open Shizuku" else "Grant permission"
        enableSwitch.isEnabled = state == ShizukuState.READY
        enableSwitch.isChecked = Prefs.enabled
        statusText.text = GestureController.status
    }

    override fun onGesture(gestureKey: String, actionName: String) {
        val g = Gesture.fromKey(gestureKey)
        lastGestureText.text = "Last gesture: ${g?.label ?: gestureKey} → ${Action.parse(actionName).label}"
    }

    private fun onShizukuButton() {
        when (GestureController.shizukuState()) {
            ShizukuState.NOT_RUNNING -> {
                val launch = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                    ?: Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://shizuku.rikka.app/download/"))
                startActivity(launch)
            }
            ShizukuState.NEEDS_PERMISSION -> GestureController.requestPermission()
            ShizukuState.READY -> Unit
        }
    }

    // --- tiny view helpers -----------------------------------------------------------------

    private fun text(s: String, size: Float, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun card(content: () -> List<View>) = MaterialCardView(this).apply {
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = px(12) }
        radius = 16 * dp
        cardElevation = 0f
        strokeWidth = px(1)
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(12), px(16), px(12))
            content().forEach { addView(it) }
        })
    }

    private fun onSelect(block: (Int) -> Unit) = object : AdapterView.OnItemSelectedListener {
        override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) = block(pos)
        override fun onNothingSelected(p: AdapterView<*>?) {}
    }
}
