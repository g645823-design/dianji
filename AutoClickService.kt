package com.example.autoclicker

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.graphics.Path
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
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import kotlin.math.abs

class AutoClickService : AccessibilityService() {

    companion object {
        var instance: AutoClickService? = null
        var defaultIntervalMs: Long = 100L
        var defaultLoopCount: Int = 0
        var defaultSpeedFactor: Float = 1.0f
        var pendingScript: SavedScript? = null
    }

    private lateinit var windowManager: WindowManager
    private lateinit var storageManager: ScriptStorageManager

    private val handler = Handler(Looper.getMainLooper())

    private var controlPanel: View? = null
    private var targetDot: View? = null
    private var targetParams: WindowManager.LayoutParams? = null
    private var recordOverlay: View? = null
    private var stopRedDot: View? = null

    private var steps: MutableList<ActionStep> = mutableListOf()
    private var isPlaying = false
    private var isRecording = false

    private var downTime = 0L
    private var downX = 0f
    private var downY = 0f
    private var lastActionEndTime = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        storageManager = ScriptStorageManager(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "ACTION_SHOW_OVERLAY" -> showMainOverlay()
            "ACTION_HIDE_OVERLAY" -> hideAllOverlays()
            "ACTION_LOAD_SCRIPT" -> {
                pendingScript?.let { script ->
                    steps.clear()
                    steps.addAll(script.steps)
                    defaultLoopCount = script.loopCount
                    defaultSpeedFactor = script.speedFactor
                    showMainOverlay()
                    Toast.makeText(this, "已加载存档：${script.name}", Toast.LENGTH_SHORT).show()
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun overlayParams(
        width: Int,
        height: Int,
        gravity: Int,
        x: Int = 0,
        y: Int = 0
    ): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(
            width,
            height,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            this.gravity = gravity
            this.x = x
            this.y = y
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showMainOverlay() {
        if (controlPanel != null) {
            controlPanel?.visibility = View.VISIBLE
            targetDot?.visibility = View.VISIBLE
            return
        }

        val density = resources.displayMetrics.density

        val dotSize = (42 * density).toInt()
        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#88FF5722"))
                setStroke((2 * density).toInt(), Color.WHITE)
            }
        }
        val dotParams = overlayParams(
            width = dotSize,
            height = dotSize,
            gravity = Gravity.TOP or Gravity.START,
            x = (140 * density).toInt(),
            y = (280 * density).toInt()
        )

        var initX = 0
        var initY = 0
        var rawX0 = 0f
        var rawY0 = 0f

        dot.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = dotParams.x
                    initY = dotParams.y
                    rawX0 = event.rawX
                    rawY0 = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    dotParams.x = (initX + (event.rawX - rawX0).toInt()).coerceAtLeast(0)
                    dotParams.y = (initY + (event.rawY - rawY0).toInt()).coerceAtLeast(0)
                    windowManager.updateViewLayout(v, dotParams)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val moved = abs(event.rawX - rawX0) > 10f || abs(event.rawY - rawY0) > 10f
                    if (!moved) {
                        togglePlayback()
                    }
                    true
                }
                else -> false
            }
        }

        targetDot = dot
        targetParams = dotParams
        windowManager.addView(dot, dotParams)

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#D9222222"))
            setPadding(16, 16, 16, 16)
        }

        val btnPlay = Button(this).apply {
            text = "开始"
            setOnClickListener {
                togglePlayback()
                text = if (isPlaying) "停止" else "开始"
            }
        }

        val btnRecord = Button(this).apply {
            text = "录制"
            setOnClickListener {
                startRecording()
            }
        }

        val btnSave = Button(this).apply {
            text = "存档"
            setOnClickListener {
                saveCurrentSteps()
            }
        }

        val btnExit = Button(this).apply {
            text = "退出"
            setOnClickListener {
                hideAllOverlays()
            }
        }

        panel.addView(btnPlay)
        panel.addView(btnRecord)
        panel.addView(btnSave)
        panel.addView(btnExit)

        val panelParams = overlayParams(
            width = WindowManager.LayoutParams.WRAP_CONTENT,
            height = WindowManager.LayoutParams.WRAP_CONTENT,
            gravity = Gravity.CENTER_VERTICAL or Gravity.END,
            x = (12 * density).toInt(),
            y = 0
        )

        controlPanel = panel
        windowManager.addView(panel, panelParams)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun startRecording() {
        stopPlayback()
        if (isRecording) return
        isRecording = true
        steps.clear()
        lastActionEndTime = 0L

        controlPanel?.visibility = View.GONE
        targetDot?.visibility = View.GONE

        val captureView = View(this).apply {
            setBackgroundColor(Color.parseColor("#14FF0000"))
            setOnTouchListener { _, event ->
                val now = SystemClock.uptimeMillis()
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downTime = now
                        downX = event.rawX
                        downY = event.rawY
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        val upX = event.rawX
                        val upY = event.rawY
                        val pressDuration = (now - downTime).coerceAtLeast(15L)

                        if (steps.isNotEmpty() && lastActionEndTime > 0L) {
                            val prev = steps.last()
                            steps[steps.lastIndex] = prev.copy(
                                delayAfterMs = (downTime - lastActionEndTime).coerceAtLeast(20L)
                            )
                        }

                        val dx = upX - downX
                        val dy = upY - downY
                        val isSwipe = (dx * dx + dy * dy) > 25f * 25f

                        steps.add(
                            ActionStep(
                                startX = downX,
                                startY = downY,
                                endX = upX,
                                endY = upY,
                                durationMs = pressDuration,
                                delayAfterMs = 100L,
                                type = if (isSwipe) ActionType.SWIPE else ActionType.CLICK
                            )
                        )
                        lastActionEndTime = now
                        true
                    }
                    else -> true
                }
            }
        }

        recordOverlay = captureView
        windowManager.addView(
            captureView,
            overlayParams(
                width = WindowManager.LayoutParams.MATCH_PARENT,
                height = WindowManager.LayoutParams.MATCH_PARENT,
                gravity = Gravity.TOP or Gravity.START
            )
        )

        val density = resources.displayMetrics.density
        val redSize = (48 * density).toInt()
        val redDot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E53935"))
                setStroke((3 * density).toInt(), Color.WHITE)
            }
        }
        val redParams = overlayParams(
            width = redSize,
            height = redSize,
            gravity = Gravity.TOP or Gravity.END,
            x = (20 * density).toInt(),
            y = (180 * density).toInt()
        )

        var initX = 0
        var initY = 0
        var rawX0 = 0f
        var rawY0 = 0f

        redDot.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = redParams.x
                    initY = redParams.y
                    rawX0 = event.rawX
                    rawY0 = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (rawX0 - event.rawX).toInt()
                    val dy = (event.rawY - rawY0).toInt()
                    redParams.x = (initX + dx).coerceAtLeast(0)
                    redParams.y = (initY + dy).coerceAtLeast(0)
                    windowManager.updateViewLayout(v, redParams)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val moved = abs(event.rawX - rawX0) > 12f || abs(event.rawY - rawY0) > 12f
                    if (!moved) {
                        stopRecording()
                    }
                    true
                }
                else -> false
            }
        }

        stopRedDot = redDot
        windowManager.addView(redDot, redParams)
    }

    private fun stopRecording() {
        if (!isRecording) return
        isRecording = false

        stopRedDot?.let {
            windowManager.removeView(it)
            stopRedDot = null
        }
        recordOverlay?.let {
            windowManager.removeView(it)
            recordOverlay = null
        }

        controlPanel?.visibility = View.VISIBLE
        targetDot?.visibility = View.VISIBLE

        Toast.makeText(this, "录制完成，共 ${steps.size} 步", Toast.LENGTH_SHORT).show()
    }

    private fun saveCurrentSteps() {
        val listToSave = if (steps.isNotEmpty()) {
            steps.toList()
        } else {
            val view = targetDot ?: return
            val loc = IntArray(2)
            view.getLocationOnScreen(loc)
            listOf(
                ActionStep(
                    startX = loc[0] + view.width / 2f,
                    startY = loc[1] + view.height / 2f,
                    durationMs = 25L,
                    delayAfterMs = defaultIntervalMs,
                    type = ActionType.CLICK
                )
            )
        }

        val script = SavedScript(
            id = "script_${System.currentTimeMillis()}",
            name = "存档_${listToSave.size}步",
            mode = if (steps.isNotEmpty()) "RECORD_OR_MULTI" else "SINGLE",
            loopCount = defaultLoopCount,
            speedFactor = defaultSpeedFactor,
            steps = listToSave
        )

        val ok = storageManager.saveScript(script)
        Toast.makeText(
            this,
            if (ok) "已保存到本地：${script.name}" else "保存失败",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun togglePlayback() {
        if (isPlaying) stopPlayback() else startPlayback()
    }

    private fun startPlayback() {
        if (isPlaying) return
        isPlaying = true

        val activeSteps = if (steps.isNotEmpty()) {
            steps.toList()
        } else {
            val view = targetDot ?: run {
                isPlaying = false
                return
            }
            val loc = IntArray(2)
            view.getLocationOnScreen(loc)
            listOf(
                ActionStep(
                    startX = loc[0] + view.width / 2f,
                    startY = loc[1] + view.height / 2f,
                    durationMs = 25L,
                    delayAfterMs = defaultIntervalMs,
                    type = ActionType.CLICK
                )
            )
        }

        var index = 0
        var completedLoops = 0
        val speed = defaultSpeedFactor.coerceIn(0.2f, 5.0f)

        val runner = object : Runnable {
            override fun run() {
                if (!isPlaying || activeSteps.isEmpty()) return

                if (index >= activeSteps.size) {
                    completedLoops++
                    if (defaultLoopCount > 0 && completedLoops >= defaultLoopCount) {
                        stopPlayback()
                        return
                    }
                    index = 0
                }

                val step = activeSteps[index]
                val path = Path().apply {
                    moveTo(step.startX, step.startY)
                    if (step.type == ActionType.SWIPE) {
                        lineTo(step.endX, step.endY)
                    }
                }
                val duration = (step.durationMs / speed).toLong().coerceAtLeast(10L)
                val stroke = GestureDescription.StrokeDescription(path, 0L, duration)
                dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)

                val nextDelay = (step.delayAfterMs / speed).toLong().coerceAtLeast(10L)
                index++
                handler.postDelayed(this, nextDelay)
            }
        }

        handler.post(runner)
    }

    private fun stopPlayback() {
        isPlaying = false
        handler.removeCallbacksAndMessages(null)
    }

    private fun hideAllOverlays() {
        stopPlayback()
        if (isRecording) {
            isRecording = false
            stopRedDot?.let { windowManager.removeView(it) }
            recordOverlay?.let { windowManager.removeView(it) }
            stopRedDot = null
            recordOverlay = null
        }
        targetDot?.let { windowManager.removeView(it) }
        controlPanel?.let { windowManager.removeView(it) }
        targetDot = null
        targetParams = null
        controlPanel = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {
        stopPlayback()
    }

    override fun onDestroy() {
        super.onDestroy()
        hideAllOverlays()
        instance = null
    }
}
