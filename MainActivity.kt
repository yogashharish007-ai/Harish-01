package com.memorypuzzle.autosolver.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.SeekBar
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.memorypuzzle.autosolver.R
import com.memorypuzzle.autosolver.databinding.ActivityMainBinding
import com.memorypuzzle.autosolver.model.GridConfig
import com.memorypuzzle.autosolver.model.LogCategory
import com.memorypuzzle.autosolver.service.AutoTapAccessibilityService
import com.memorypuzzle.autosolver.service.OverlayControlService
import com.memorypuzzle.autosolver.service.ScreenCaptureService
import com.memorypuzzle.autosolver.solver.MemorySolverEngine
import com.memorypuzzle.autosolver.util.LogBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val logAdapter = LogAdapter()
    private var solverJob: Job? = null
    private var currentConfig = GridConfig()

    private val capturePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, result.data)
            }
            ContextCompat.startForegroundService(this, serviceIntent)
            LogBus.emit(LogCategory.SYSTEM, "Screen capture permission granted.")
            refreshPermissionButtons()
        } else {
            LogBus.emit(LogCategory.SYSTEM, "Screen capture permission denied by user.")
        }
    }

    private val notificationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Optional notification visibility */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setupLogList()
        setupControls()
        observeState()

        LogBus.emit(LogCategory.SYSTEM, "Ready. Grant permissions and open the Practice Board.")
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionButtons()
    }

    private fun setupLogList() {
        binding.rvLogs.layoutManager = LinearLayoutManager(this).apply {
            stackFromEnd = true
        }
        binding.rvLogs.adapter = logAdapter
    }

    private fun setupControls() {
        binding.rgGridPreset.setOnCheckedChangeListener { _, checkedId ->
            currentConfig = when (checkedId) {
                R.id.rb5x4 -> currentConfig.copy(cols = 5, rows = 4)
                R.id.rb6x4 -> currentConfig.copy(cols = 6, rows = 4)
                else -> currentConfig.copy(cols = 4, rows = 4)
            }
            LogBus.emit(LogCategory.SYSTEM, "Grid preset set to ${currentConfig.cols}×${currentConfig.rows}.")
        }

        binding.seekTapDelay.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val delayMs = (150 + progress).toLong()
                currentConfig = currentConfig.copy(tapDelayMs = delayMs)
                binding.tvTapDelay.text = "${delayMs} ms"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        binding.btnAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.btnOverlay.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        binding.btnCapturePermission.setOnClickListener {
            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            capturePermissionLauncher.launch(mpm.createScreenCaptureIntent())
        }

        binding.btnPracticeBoard.setOnClickListener {
            if (Settings.canDrawOverlays(this)) {
                val overlayIntent = Intent(this, OverlayControlService::class.java).apply {
                    putExtra(OverlayControlService.EXTRA_COLS, currentConfig.cols)
                    putExtra(OverlayControlService.EXTRA_ROWS, currentConfig.rows)
                    putExtra(OverlayControlService.EXTRA_TAP_DELAY, currentConfig.tapDelayMs)
                }
                startService(overlayIntent)
            }
            startActivity(Intent(this, PracticeBoardActivity::class.java))
        }

        binding.btnStart.setOnClickListener {
            startAutomation()
        }

        binding.btnStop.setOnClickListener {
            stopAutomation()
        }

        binding.btnClearLog.setOnClickListener {
            LogBus.clearLogs()
        }
    }

    private fun startAutomation() {
        val capture = ScreenCaptureService.instance
        val tapper = AutoTapAccessibilityService.instance
        if (capture == null || !ScreenCaptureService.isReady()) {
            LogBus.emit(LogCategory.SYSTEM, "Grant Screen Capture permission first.")
            return
        }
        if (tapper == null) {
            LogBus.emit(LogCategory.SYSTEM, "Enable Accessibility Service first.")
            return
        }

        solverJob?.cancel()
        solverJob = lifecycleScope.launch(Dispatchers.Default) {
            val engine = MemorySolverEngine(
                captureFrame = { capture.captureLatestBitmap() },
                performTap = { x, y -> tapper.tapAt(x, y) },
                isStillRunning = { solverJob?.isActive == true }
            )
            engine.solve(currentConfig)
        }
    }

    private fun stopAutomation() {
        solverJob?.cancel()
        solverJob = null
    }

    private fun observeState() {
        lifecycleScope.launch {
            LogBus.logs.collectLatest { entries ->
                logAdapter.submitList(entries)
                if (entries.isNotEmpty()) {
                    binding.rvLogs.scrollToPosition(entries.size - 1)
                }
            }
        }

        lifecycleScope.launch {
            LogBus.snapshot.collectLatest { snap ->
                binding.tvPairsCount.text = "${snap.pairsCompleted} / ${snap.totalPairs}"
                binding.tvProgressPercent.text = "${snap.progressPercent}%"
                binding.progressBar.progress = snap.progressPercent
                binding.tvStatusLine.text =
                    "State: ${snap.statusText} · Memorized: ${snap.memorizedCount} · Taps: ${snap.tapsExecuted}"
                binding.btnStart.isEnabled = !snap.isRunning
                binding.btnStop.isEnabled = snap.isRunning
            }
        }
    }

    private fun refreshPermissionButtons() {
        binding.btnAccessibility.text = if (AutoTapAccessibilityService.isEnabled()) {
            "Accessibility Service: Enabled"
        } else {
            "Accessibility Service: Tap to Enable"
        }
        binding.btnOverlay.text = if (Settings.canDrawOverlays(this)) {
            "Floating Overlay: Granted"
        } else {
            "Floating Overlay: Tap to Grant"
        }
        binding.btnCapturePermission.text = if (ScreenCaptureService.isReady()) {
            "Screen Capture: Active"
        } else {
            "Screen Capture: Tap to Grant"
        }
    }
}
