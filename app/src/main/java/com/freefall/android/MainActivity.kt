package com.freefall.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.freefall.android.accessibility.AgentAccessibilityService
import com.freefall.android.databinding.ActivityMainBinding
import com.freefall.android.overlay.FloatingOverlayService

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: Prefs
    private var serviceRunning = false

    private val micPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshStatus() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = Prefs(this)

        loadSettings()
        bindClicks()

        FloatingOverlayService.onLog = { line ->
            val current = binding.tvLog.text.toString()
            val lines = (current.lines().takeLast(12) + line).joinToString("\n")
            binding.tvLog.text = lines
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onDestroy() {
        FloatingOverlayService.onLog = null
        super.onDestroy()
    }

    private fun loadSettings() {
        if (prefs.provider == Provider.GEMINI) {
            binding.rbGemini.isChecked = true
        } else {
            binding.rbOpenRouter.isChecked = true
        }
        binding.etApiKey.setText(prefs.apiKey)
        binding.etModel.setText(prefs.modelId)
        binding.swDryRun.isChecked = prefs.dryRun
    }

    private fun bindClicks() {
        binding.rgProvider.setOnCheckedChangeListener { _, checkedId ->
            val p = if (checkedId == R.id.rbOpenRouter) Provider.OPENROUTER else Provider.GEMINI
            binding.etModel.setText(p.defaultModel)
        }

        binding.btnAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.btnOverlay.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            }
        }

        binding.btnMic.setOnClickListener {
            val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                perms.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            micPermLauncher.launch(perms.toTypedArray())
        }

        binding.btnSave.setOnClickListener {
            val provider = if (binding.rbOpenRouter.isChecked) Provider.OPENROUTER else Provider.GEMINI
            prefs.provider = provider
            prefs.apiKey = binding.etApiKey.text.toString()
            prefs.modelId = binding.etModel.text.toString()
            prefs.dryRun = binding.swDryRun.isChecked
            Toast.makeText(this, "Saved (${provider.id} / ${prefs.modelId})", Toast.LENGTH_SHORT).show()
        }

        binding.btnToggleAgent.setOnClickListener {
            if (serviceRunning) {
                stopService(Intent(this, FloatingOverlayService::class.java))
                serviceRunning = false
                binding.btnToggleAgent.text = "Start Floating Mic"
            } else {
                if (!Settings.canDrawOverlays(this)) {
                    Toast.makeText(this, "Allow Draw Over Apps first", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val hasMic = ContextCompat.checkSelfPermission(
                    this, Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasMic) {
                    Toast.makeText(this, "Allow Microphone permission first", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val intent = Intent(this, FloatingOverlayService::class.java)
                ContextCompat.startForegroundService(this, intent)
                serviceRunning = true
                binding.btnToggleAgent.text = "Stop Floating Mic"
            }
        }
    }

    private fun refreshStatus() {
        val axOk = AgentAccessibilityService.isEnabled()
        val ovOk = Settings.canDrawOverlays(this)
        val micOk = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        binding.tvPermStatus.text =
            "Accessibility: ${if (axOk) "ON" else "OFF"}  |  Overlay: ${if (ovOk) "ON" else "OFF"}  |  Mic: ${if (micOk) "ON" else "OFF"}"
    }
}
