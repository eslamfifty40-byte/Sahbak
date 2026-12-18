package com.eslam.sahbak

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat

/**
 * خدمة أمامية بإشعار ظاهر: بتسمع كلمة «يا رفيق» طول ما المستخدم مشغّلها بنفسه.
 * دي مش بصمة صوت أمنية، ومش بتشتغل لو النظام قتلها أو الشاشة مقفولة تمامًا
 * على بعض أجهزة ColorOS — الحد ده من أندرويد نفسه.
 */
class WakeService : Service() {
    private var recognizer: SpeechRecognizer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var stopped = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel("wake", "النداء الصوتي لرفيق", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val openPi = PendingIntent.getActivity(
            this, 9001, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getService(
            this, 9002,
            Intent(this, WakeService::class.java).setAction("STOP"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, "wake")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("رفيق بيسمعك")
            .setContentText("قول «يا رفيق» وبعدها طلبك. دوس هنا عشان توقّف النداء.")
            .setContentIntent(openPi)
            .addAction(android.R.drawable.ic_media_pause, "وقّف النداء", stopPi)
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(9001, notif, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else startForeground(9001, notif)
        } catch (e: Exception) { stopSelf(); return }
        listen()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            getSharedPreferences("sahbak", MODE_PRIVATE).edit().putBoolean("wake_on", false).apply()
            stopped = true
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun listen() {
        if (stopped) return
        // إيقاف السمع أثناء نطق البرنامج وبعده بمهلة، عشان ما يسمعش صوته
        if (EchoGuard.isMuted()) { restartLater(EchoGuard.muteRemainingMs() + 300); return }
        handler.post {
            try {
                recognizer?.destroy()
                recognizer = SpeechRecognizer.createSpeechRecognizer(this)
                recognizer?.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(p: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(r: Float) {}
                    override fun onBufferReceived(b: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) { restartLater(1200) }
                    override fun onResults(results: Bundle?) {
                        val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull().orEmpty()
                        // تجاهل صدى صوت البرنامج نفسه، ولا تنفيذ إلا بعد «يا رفيق» واضحة
                        val command = if (EchoGuard.shouldIgnore(heard)) null
                            else EchoGuard.extractWakeCommand(heard)
                        if (command != null) {
                            val open = Intent(this@WakeService, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                if (command.length >= 3) putExtra("voice_command", command)
                                else putExtra("start_listening", true)
                            }
                            try { startActivity(open) } catch (e: Exception) { }
                            restartLater(4000)
                        } else restartLater(400)
                    }
                    override fun onPartialResults(p: Bundle?) {}
                    override fun onEvent(t: Int, p: Bundle?) {}
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                }
                recognizer?.startListening(intent)
            } catch (e: Exception) { restartLater(3000) }
        }
    }

    private fun restartLater(delayMs: Long) {
        if (stopped) return
        handler.postDelayed({ listen() }, delayMs)
    }

    override fun onDestroy() {
        stopped = true
        handler.removeCallbacksAndMessages(null)
        try { recognizer?.destroy() } catch (e: Exception) { }
        super.onDestroy()
    }
}
