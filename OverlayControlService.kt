package com.memorypuzzle.autosolver.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import com.memorypuzzle.autosolver.R
import com.memorypuzzle.autosolver.model.GridConfig
import com.memorypuzzle.autosolver.model.LogCategory
import com.memorypuzzle.autosolver.solver.MemorySolverEngine
import com.memorypuzzle.autosolver.util.LogBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class OverlayControlService : Service() {

    companion object {
        const val EXTRA_COLS = "cols"
        const val EXTRA_ROWS = "rows"
        const val EXTRA_TAP_DELAY = "tap_delay"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var solverJob: Job? = null
    private var currentConfig = GridConfig()

    @SuppressLint("ClickableViewAccessibility", "InflateParams")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val cols = intent?.getIntExtra(EXTRA_COLS, 4) ?: 4
        val rows = intent?.getIntExtra(EXTRA_ROWS, 4) ?: 4
        val delay = intent?.getLongExtra(EXTRA_TAP_DELAY, 450L) ?: 450L
        currentConfig = GridConfig(cols = cols, rows = rows, tapDelayMs = delay)

        if (overlayView == null) {
            attachOverlay()
        }
        return START_NOT_STICKY
    }

    @SuppressLint("ClickableViewAccessibility", "InflateParams")
    private fun attachOverlay() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_controls, null)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 140
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - touchX).toInt()
                    params.y = initialY + (event.rawY - touchY).toInt()
                    windowManager?.updateViewLayout(view, params)
                    true
                }
                else -> false
            }
        }

        val tvProgress = view.findViewById<TextView>(R.id.tvOverlayProgress)
        val btnToggle = view.findViewById<Button>(R.id.btnOverlayToggle)
        val btnClose = view.findViewById<TextView>(R.id.btnOverlayClose)

        btnToggle.setOnClickListener {
            if (solverJob?.isActive == true) {
                stopSolver()
            } else {
                startSolver()
            }
        }

        btnClose.setOnClickListener {
            stopSolver()
            stopSelf()
        }

        scope.launch {
            LogBus.snapshot.collectLatest { snap ->
                tvProgress.text = "${snap.pairsCompleted}/${snap.totalPairs}"
                btnToggle.text = if (snap.isRunning) "Stop" else "Start"
            }
        }

        windowManager?.addView(view, params)
        overlayView = view
    }

    private fun startSolver() {
        val capture = ScreenCaptureService.instance
        val tapper = AutoTapAccessibilityService.instance
        if (capture == null || !ScreenCaptureService.isReady()) {
            LogBus.emit(LogCategory.SYSTEM, "Grant screen capture permission before starting.")
            return
        }
        if (tapper == null) {
            LogBus.emit(LogCategory.SYSTEM, "Enable Accessibility Service before starting.")
            return
        }

        solverJob = scope.launch(Dispatchers.Default) {
            val engine = MemorySolverEngine(
                captureFrame = { capture.captureLatestBitmap() },
                performTap = { x, y -> tapper.tapAt(x, y) },
                isStillRunning = { solverJob?.isActive == true }
            )
            engine.solve(currentConfig)
        }
    }

    private fun stopSolver() {
        solverJob?.cancel()
        solverJob = null
    }

    override fun onDestroy() {
        stopSolver()
        overlayView?.let { windowManager?.removeView(it) }
        overlayView = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
