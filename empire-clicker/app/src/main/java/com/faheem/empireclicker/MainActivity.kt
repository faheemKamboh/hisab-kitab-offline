package com.faheem.empireclicker

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.content.ComponentName
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup\nimport android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var countView: TextView
    private lateinit var cpsInput: EditText
    private lateinit var durationInput: EditText
    private lateinit var modeGroup: RadioGroup

    private fun prefs() = getSharedPreferences("empire_clicker", Context.MODE_PRIVATE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            setBackgroundColor(0xFFF5F6FA.toInt())
        }
        root.addView(TextView(this).apply {
            text = "EMPIRE CLICKER"
            textSize = 25f
            setTextColor(0xFF172033.toInt())
        })
        root.addView(TextView(this).apply {
            text = "Offline multi-point tap controller"
            textSize = 14f
            setTextColor(0xFF5C667A.toInt())
            setPadding(0, 4, 0, 20)
        })
        countView = TextView(this).apply { textSize = 16f; setTextColor(0xFF172033.toInt()) }
        root.addView(countView)
        root.addView(Button(this).apply {
            text = "Edit target points on screen"
            setOnClickListener { sendAction(ClickerAccessibilityService.ACTION_EDIT) }
        })
        root.addView(Button(this).apply {
            text = "Clear all target points"
            setOnClickListener {
                prefs().edit().remove("points").apply()
                refreshCount()
            }
        })
        root.addView(TextView(this).apply {
            text = "Tap rate per point (CPS)"
            textSize = 14f
            setTextColor(0xFF344054.toInt())
            setPadding(0, 16, 0, 4)
        })
        cpsInput = EditText(this).apply {
            hint = "10"
            inputType = 2
            setText(prefs().getInt("cps", 10).toString())
        }
        root.addView(cpsInput)
        root.addView(TextView(this).apply {
            text = "Run duration (seconds)"
            textSize = 14f
            setTextColor(0xFF344054.toInt())
            setPadding(0, 10, 0, 4)
        })
        durationInput = EditText(this).apply {
            hint = "30"
            inputType = 2
            setText(prefs().getInt("duration", 30).toString())
        }
        root.addView(durationInput)
        root.addView(TextView(this).apply {
            text = "Target mode"
            textSize = 14f
            setTextColor(0xFF344054.toInt())
            setPadding(0, 14, 0, 4)
        })
        modeGroup = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            val single = RadioButton(this@MainActivity).apply { id = View.generateViewId(); text = "Single point" }
            val multi = RadioButton(this@MainActivity).apply { id = View.generateViewId(); text = "All points" }
            addView(single); addView(multi)
            check(if (prefs().getBoolean("multi", true)) multi.id else single.id)
            setOnCheckedChangeListener { _, checked ->
                prefs().edit().putBoolean("multi", checked == multi.id).apply()
            }
        }
        root.addView(modeGroup)
        root.addView(Button(this).apply {
            text = "Enable accessibility service"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        root.addView(Button(this).apply {
            text = "Start"
            setOnClickListener {
                val cps = cpsInput.text.toString().toIntOrNull()?.coerceIn(1, 30) ?: 10
                val seconds = durationInput.text.toString().toIntOrNull()?.coerceIn(1, 3600) ?: 30
                prefs().edit().putInt("cps", cps).putInt("duration", seconds).apply()
                if (readPoints().isEmpty()) {
                    Toast.makeText(this@MainActivity, "Add at least one target point first.", Toast.LENGTH_LONG).show()
                } else if (!isAccessibilityEnabled()) {
                    Toast.makeText(this@MainActivity, "Enable Empire Clicker in Android Accessibility settings first.", Toast.LENGTH_LONG).show()
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } else {
                    sendAction(ClickerAccessibilityService.ACTION_START)
                }
            }
        })
        root.addView(Button(this).apply {
            text = "Pause / Resume"
            setOnClickListener { sendAction(ClickerAccessibilityService.ACTION_TOGGLE) }
        })
        root.addView(Button(this).apply {
            text = "Stop"
            setOnClickListener { sendAction(ClickerAccessibilityService.ACTION_STOP) }
        })
        root.addView(TextView(this).apply {
            text = "How it works: edit points over the game screen. Tap empty areas to add points, drag circles to reposition them, then tap Done. CPS is applied to each selected point; 3 points at 10 CPS means up to 30 taps per second total. Android requires the accessibility service to perform taps."
            textSize = 13f
            setTextColor(0xFF5C667A.toInt())
            setPadding(0, 18, 0, 0)
        })
        setContentView(ScrollView(this).apply { addView(root) })
        refreshCount()
    }

    override fun onResume() {
        super.onResume()
        if (::countView.isInitialized) refreshCount()
    }

    private fun readPoints(): List<Pair<Float, Float>> =
        prefs().getString("points", "").orEmpty().split(";").mapNotNull {
            val p = it.split(",")
            if (p.size != 2) null else (p[0].toFloatOrNull() to p[1].toFloatOrNull()).let { pair ->
                if (pair.first == null || pair.second == null) null else Pair(pair.first!!, pair.second!!)
            }
        }

    private fun refreshCount() {
        countView.text = "Saved target points: ${readPoints().size} / 10"
    }

    private fun sendAction(action: String) {
        sendBroadcast(Intent(action).setPackage(packageName))
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = ComponentName(this, ClickerAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }
}
