package com.jeff.assistant

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

class JeffWakeWordService : Service() {

    private var speechRecognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isActive = true
    private var isPausedForOverlay = false

    private val restartRunnable = Runnable { startListeningLoop() }

    private val overlayReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_OVERLAY_OPENED -> {
                    isPausedForOverlay = true
                    mainHandler.removeCallbacks(restartRunnable)
                    mainHandler.post {
                        speechRecognizer?.destroy()
                        speechRecognizer = null
                    }
                }
                ACTION_OVERLAY_CLOSED -> {
                    isPausedForOverlay = false
                    mainHandler.removeCallbacks(restartRunnable)
                    mainHandler.postDelayed(restartRunnable, 450L)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        if (!startForegroundNotification()) {
            stopSelf()
            return
        }
        val filter = IntentFilter().apply {
            addAction(ACTION_OVERLAY_OPENED)
            addAction(ACTION_OVERLAY_CLOSED)
        }
        ContextCompat.registerReceiver(
            this,
            overlayReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        mainHandler.post { startListeningLoop() }
    }

    private fun startForegroundNotification(): Boolean {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        val channelId = "jeff_wake_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "ג'ף מאזין ברקע",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }

        val summonIntent = Intent(this, JeffOverlayService::class.java)
        val pendingSummon = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                this,
                1,
                summonIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                this,
                1,
                summonIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("ג'ף פעיל ברקע")
            .setContentText("אמור \"היי ג'ף\" ממסך הבית או מכל אפליקציה")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pendingSummon)
            .setOngoing(true)
            .build()

        return try {
            ServiceCompat.startForeground(
                this,
                101,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    0
                }
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun startListeningLoop() {
        if (!isActive || isPausedForOverlay || !SpeechRecognizer.isRecognitionAvailable(this)) return
        mainHandler.removeCallbacks(restartRunnable)
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
            // ignore
        }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit

                override fun onPartialResults(partialResults: Bundle?) {
                    checkResults(partialResults)
                }

                override fun onResults(results: Bundle?) {
                    checkResults(results)
                    restartDelayed(250L)
                }

                override fun onError(error: Int) {
                    val delay = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 900L else 300L
                    restartDelayed(delay)
                }
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        }
        try {
            speechRecognizer?.startListening(intent)
        } catch (_: Exception) {
            restartDelayed(750L)
        }
    }

    private fun checkResults(bundle: Bundle?) {
        if (isPausedForOverlay) return
        val list = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
        val matched = list.any { text ->
            val compact = text.lowercase()
                .replace("'", "")
                .replace("׳", "")
                .replace("\"", "")
                .replace("-", "")
                .replace(" ", "")
            compact.contains("הייגף") ||
                compact.contains("היגף") ||
                compact.contains("הייגיף") ||
                compact.contains("היגיף") ||
                compact.contains("הייזף") ||
                compact.contains("איגף") ||
                compact.contains("heyjeff")
        }
        if (matched && Settings.canDrawOverlays(this)) {
            isPausedForOverlay = true
            mainHandler.removeCallbacks(restartRunnable)
            try {
                speechRecognizer?.destroy()
            } catch (_: Exception) {
                // ignore
            }
            speechRecognizer = null
            try {
                val svcIntent = Intent(this, JeffOverlayService::class.java).apply {
                    putExtra("active_package", JeffAccessibilityService.currentPackage)
                }
                ContextCompat.startForegroundService(this, svcIntent)
            } catch (_: Exception) {
                isPausedForOverlay = false
                restartDelayed(650L)
            }
        }
    }

    private fun restartDelayed(delayMs: Long = 450L) {
        if (!isActive || isPausedForOverlay) return
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    override fun onDestroy() {
        isActive = false
        mainHandler.removeCallbacks(restartRunnable)
        try {
            unregisterReceiver(overlayReceiver)
        } catch (_: Exception) {
            // ignore
        }
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
            // ignore
        }
        speechRecognizer = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_OVERLAY_OPENED = "com.jeff.assistant.OVERLAY_OPENED"
        const val ACTION_OVERLAY_CLOSED = "com.jeff.assistant.OVERLAY_CLOSED"
    }
}
