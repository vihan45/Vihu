package com.freefall.android.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.freefall.android.Prefs
import com.freefall.android.R
import com.freefall.android.accessibility.AgentAccessibilityService
import com.freefall.android.agent.AgentBrain
import com.freefall.android.agent.LlmClient
import com.freefall.android.agent.SafetyGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

class FloatingOverlayService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val CHANNEL_ID = "freefall_agent_channel"
        var onLog: ((String) -> Unit)? = null
    }

    private lateinit var wm: WindowManager
    private lateinit var bubble: TextView
    private var params: WindowManager.LayoutParams? = null
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var runJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
        createNotificationChannel()
        startForeground(1, buildNotification())
        showFloatingBubble()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("en", "IN")
            ttsReady = true
        }
    }

    private fun speak(text: String) {
        if (ttsReady) {
            mainHandler.post {
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "princess_tts")
            }
        }
    }

    override fun onDestroy() {
        runJob?.cancel()
        scope.cancel()
        recognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        if (::bubble.isInitialized) {
            runCatching { wm.removeView(bubble) }
        }
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val mgr = getSystemService(NotificationManager::class.java)
        mgr.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
        )
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_princess)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setOngoing(true)
            .build()

    private fun showFloatingBubble() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#0E1324"))
            setStroke(6, Color.parseColor("#E89A8A"))
        }
        bubble = TextView(this).apply {
            text = "👑"
            textSize = 24f
            gravity = Gravity.CENTER
            background = bg
            setPadding(28, 22, 28, 22)
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 300
        }
        params = lp

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        bubble.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    touchX = e.rawX
                    touchY = e.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - touchX).toInt()
                    val dy = (e.rawY - touchY).toInt()
                    if (kotlin.math.abs(dx) > 10 || kotlin.math.abs(dy) > 10) moved = true
                    lp.x = startX + dx
                    lp.y = startY + dy
                    wm.updateViewLayout(bubble, lp)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) onBubbleTap()
                    true
                }
                else -> false
            }
        }
        wm.addView(bubble, lp)
    }

    private fun onBubbleTap() {
        if (runJob?.isActive == true) {
            runJob?.cancel()
            log("Stopped active task.")
            speak("Stopped")
            toast("Stopped")
            return
        }
        startListening()
    }

    private fun startListening() {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                toast("Speech recognizer not available")
                return@post
            }
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = log("Listening...")
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) = log("Speech error: $error")
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                    override fun onResults(results: Bundle?) {
                        val spoken = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        if (spoken.isNotBlank()) {
                            log("You: $spoken")
                            runAgentLoop(spoken)
                        }
                    }
                })
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            recognizer?.startListening(intent)
        }
    }

    private fun runAgentLoop(goal: String) {
        val svc = AgentAccessibilityService.instance
        if (svc == null) {
            log("Accessibility Service is OFF. Enable it in Settings.")
            speak("Please enable accessibility service")
            toast("Enable Accessibility Service first")
            return
        }
        val prefs = Prefs(this)
        log("Running (dryRun=${prefs.dryRun}, model=${prefs.modelId})")
        val brain = AgentBrain(LlmClient(prefs.provider, prefs.apiKey, prefs.modelId))
        val history = mutableListOf<String>()

        runJob = scope.launch {
            try {
                for (step in 1..12) {
                    val snap = svc.captureSnapshot()
                    val act = brain.decide(goal, snap, history)
                    val target = act.elementId?.let { id -> snap.elements.firstOrNull { it.id == id } }

                    log("Step $step: ${act.action} — ${act.reason}")

                    SafetyGuard.isRisky(act, target)?.let { warning ->
                        log("PAUSED (Safety): $warning")
                        speak(warning)
                        toast(warning)
                        return@launch
                    }

                    if (prefs.dryRun && act.action !in listOf("done", "fail", "ask_user")) {
                        log("DRY-RUN: would run ${act.action} on ${target?.text ?: act.packageHint ?: "(coords)"}")
                        toast("Dry-run: ${act.action}")
                        return@launch
                    }

                    val ok = when (act.action) {
                        "tap" -> {
                            val tx = target?.centerX ?: act.x
                            val ty = target?.centerY ?: act.y
                            if (tx != null && ty != null) svc.performTap(tx, ty) else false
                        }
                        "type" -> {
                            if (target != null) {
                                svc.performTap(target.centerX, target.centerY)
                                delay(250)
                            }
                            !act.text.isNullOrBlank() && svc.performType(act.text)
                        }
                        "scroll" -> svc.performScroll(act.direction ?: "down")
                        "back" -> svc.pressBack()
                        "home" -> svc.pressHome()
                        "open_app" -> {
                            val hint = act.packageHint.orEmpty()
                            val launched = hint.isNotBlank() && svc.openAppByHint(hint)
                            log("open_app($hint) -> ok=$launched")
                            if (launched) {
                                speak("Opening $hint")
                                toast("Opening $hint")
                                return@launch
                            }
                            false
                        }
                        "ask_user" -> {
                            speak(act.reason.ifBlank { "Need your confirmation" })
                            toast(act.reason.ifBlank { "Need confirmation" })
                            return@launch
                        }
                        "done" -> {
                            speak(act.reason.ifBlank { "Done" })
                            toast("Done: ${act.reason}")
                            return@launch
                        }
                        else -> {
                            toast("Stopped: ${act.reason}")
                            return@launch
                        }
                    }

                    log("Step $step ok=$ok")
                    history.add("step $step ${act.action} (ok=$ok): ${act.reason}")
                    delay(700)
                }
                log("Reached max step limit (12).")
            } catch (t: Throwable) {
                log("Error: ${t.message}")
                toast("Error: ${t.message}")
            }
        }
    }

    private fun log(msg: String) {
        mainHandler.post { onLog?.invoke(msg) }
    }

    private fun toast(msg: String) {
        mainHandler.post { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }
    }
}
