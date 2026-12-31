package com.faheem.empireclicker

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.view.accessibility.AccessibilityEvent

class ClickerAccessibilityService : AccessibilityService() {
    companion object {
        const val ACTION_EDIT = "com.faheem.empireclicker.EDIT"
        const val ACTION_START = "com.faheem.empireclicker.START"
        const val ACTION_TOGGLE = "com.faheem.empireclicker.TOGGLE"
        const val ACTION_STOP = "com.faheem.empireclicker.STOP"
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var windowManager: WindowManager
    private var editor: TargetEditorView? = null
    private var statusBubble: TextView? = null
    private var running = false
    private var paused = false
    private var startedAt = 0L
    private var endsAt = 0L
    private var pauseStartedAt = 0L
    private var cps = 10
    private var targets: List<Pair<Float, Float>> = emptyList()
    private val prefs by lazy { getSharedPreferences("empire_clicker", Context.MODE_PRIVATE) }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_EDIT -> showEditor()
                ACTION_START -> startRun()
                ACTION_TOGGLE -> toggleRun()
                ACTION_STOP -> stopRun()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val filter = IntentFilter().apply {
            addAction(ACTION_EDIT); addAction(ACTION_START); addAction(ACTION_TOGGLE); addAction(ACTION_STOP)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else {
            @Suppress("DEPRECATION")
            registerReceiver(receiver, filter)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() { stopRun() }

    private fun readTargets(): MutableList<Pair<Float, Float>> {
        return prefs.getString("points", "").orEmpty().split(";").mapNotNull { item ->
            val xy = item.split(",")
            if (xy.size != 2) null else {
                val x = xy[0].toFloatOrNull(); val y = xy[1].toFloatOrNull()
                if (x == null || y == null) null else Pair(x, y)
            }
        }.toMutableList()
    }

    private fun saveTargets(points: List<Pair<Float, Float>>) {
        val value = points.joinToString(";") { "${it.first},${it.second}" }
        prefs.edit().putString("points", value).apply()
    }

    private fun showEditor() {
        if (editor != null) return
        val view = TargetEditorView(this, readTargets()) { points ->
            saveTargets(points)
            removeEditor()
        }
        editor = view
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        windowManager.addView(view, params)
    }

    private fun removeEditor() {
        editor?.let { try { windowManager.removeView(it) } catch (_: Exception) { } }
        editor = null
    }

    private fun startRun() {
        if (running) return
        val all = readTargets()
        if (all.isEmpty()) return
        val multi = prefs.getBoolean("multi", true)
        targets = if (multi) all.take(10) else listOf(all.first())
        cps = prefs.getInt("cps", 10).coerceIn(1, 30)
        val duration = prefs.getInt("duration", 30).coerceIn(1, 3600)
        startedAt = SystemClock.uptimeMillis()
        endsAt = startedAt + duration * 1000L
        running = true
        paused = false
        showBubble()
        scheduleTick(0L)
    }

    private fun scheduleTick(delay: Long) {
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, delay)
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!running || paused) return
            val now = SystemClock.uptimeMillis()
            if (now >= endsAt) {
                stopRun()
                return
            }
            val builder = GestureDescription.Builder()
            targets.forEach { point ->
                val path = android.graphics.Path().apply { moveTo(point.first, point.second) }
                builder.addStroke(GestureDescription.StrokeDescription(path, 0, 1))
            }
            dispatchGesture(builder.build(), null, null)
            scheduleTick((1000L / cps).coerceAtLeast(1L))
        }
    }

    private fun toggleRun() {
        if (!running) return
        if (!paused) {
            paused = true
            pauseStartedAt = SystemClock.uptimeMillis()
            handler.removeCallbacks(tick)
        } else {
            endsAt += SystemClock.uptimeMillis() - pauseStartedAt
            paused = false
            scheduleTick(0L)
        }
        updateBubble()
    }

    private fun stopRun() {
        running = false
        paused = false
        handler.removeCallbacks(tick)
        statusBubble?.let { try { windowManager.removeView(it) } catch (_: Exception) { } }
        statusBubble = null
    }

    private fun showBubble() {
        if (statusBubble != null) return
        val bubble = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(18, 12, 18, 12)
            background = GradientDrawable().apply {
                setColor(0xE6222938.toInt())
                cornerRadius = 36f
                setStroke(2, 0xFF8DB6FF.toInt())
            }
            setOnClickListener { toggleRun() }
            setOnLongClickListener { stopRun(); true }
        }
        statusBubble = bubble
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 60
        }
        windowManager.addView(bubble, params)
        updateBubble()
    }

    private fun updateBubble() {
        statusBubble?.text = if (paused) "CLICKER • PAUSED (tap to resume)" else "CLICKER • RUNNING (tap pause, hold stop)"
    }

    override fun onDestroy() {
        stopRun()
        removeEditor()
        try { unregisterReceiver(receiver) } catch (_: Exception) { }
        super.onDestroy()
    }

    private class TargetEditorView(
        context: Context,
        initial: List<Pair<Float, Float>>,
        private val onDone: (List<Pair<Float, Float>>) -> Unit
    ) : View(context) {
        private val points = initial.toMutableList()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var dragging = -1
        private var downY = 0f
        private var startRawX = 0f
        private var startRawY = 0f
        private var moved = false
        private val density = resources.displayMetrics.density

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawColor(0x55000000)
            paint.color = 0xEE182235.toInt()
            canvas.drawRoundRect(16f, 16f, width - 16f, 112f, 18f, 18f, paint)
            paint.color = Color.WHITE
            paint.textSize = 17f * density
            canvas.drawText("Tap to add • drag circles to move • Done to return", 34f, 54f, paint)
            paint.textSize = 15f * density
            canvas.drawText("Targets: ${points.size}/10", 34f, 86f, paint)
            paint.color = 0xFF2F80ED.toInt()
            canvas.drawRoundRect(width - 130f, 30f, width - 28f, 96f, 14f, 14f, paint)
            paint.color = Color.WHITE
            canvas.drawText("DONE", width - 105f, 72f, paint)
            points.forEachIndexed { index, p ->
                paint.color = 0xAAFFFFFF.toInt()
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3f
                canvas.drawCircle(p.first, p.second, 27f * density, paint)
                paint.style = Paint.Style.FILL
                paint.color = 0xDD1976D2.toInt()
                canvas.drawCircle(p.first, p.second, 20f * density, paint)
                paint.color = Color.WHITE
                paint.textSize = 14f * density
                canvas.drawText((index + 1).toString(), p.first - 4f, p.second + 5f, paint)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = event.y
                    startRawX = event.rawX; startRawY = event.rawY
                    moved = false
                    if (event.y < 120f && event.x > width - 150f) {
                        onDone(points); return true
                    }
                    dragging = points.indexOfFirst {
                        val dx = it.first - event.rawX; val dy = it.second - event.rawY
                        dx * dx + dy * dy < (35f * density * 35f * density)
                    }
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (dragging >= 0) {
                        val dx = event.rawX - startRawX
                        val dy = event.rawY - startRawY
                        if (dx * dx + dy * dy > 12f * density * 12f * density) moved = true
                        if (moved) {
                            points[dragging] = Pair(event.rawX, event.rawY)
                            invalidate()
                        }
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging < 0 && downY > 120f && points.size < 10) {
                        points.add(Pair(event.rawX, event.rawY))
                    } else if (dragging >= 0) {
                        if (moved) points[dragging] = Pair(event.rawX, event.rawY)
                        else if (event.eventTime - event.downTime >= 650L) points.removeAt(dragging)
                    }
                    dragging = -1
                    invalidate()
                    return true
                }
            }
            return true
        }
    }
}
