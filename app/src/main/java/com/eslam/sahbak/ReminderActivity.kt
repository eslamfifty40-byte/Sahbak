package com.eslam.sahbak

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/** شاشة التذكير: بترن وتهتز وتنطق كلام المستخدم نفسه لحد ما يدوس وقّف. */
class ReminderActivity : Activity(), TextToSpeech.OnInitListener {

    private var ringtone: Ringtone? = null
    private var tts: TextToSpeech? = null
    private var spokenText: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true); setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
        spokenText = intent.getStringExtra("text") ?: "التذكير اللي طلبته"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(14, 90, 76))
            setPadding(48, 48, 48, 48)
            layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
        }
        val character = CharacterView(this).apply { mood = Mood.HAPPY }
        root.addView(character, LinearLayout.LayoutParams(-1, (260 * resources.displayMetrics.density).toInt()))

        root.addView(TextView(this).apply {
            text = "صاحبك بيفكّرك"
            textSize = 26f; setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = spokenText
            textSize = 34f; setTextColor(Color.rgb(255, 243, 220))
            typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setPadding(0, 32, 0, 48)
        })
        root.addView(Button(this).apply {
            text = "تمام، وقّف"
            textSize = 22f
            setOnClickListener { stopAll(); finish() }
        }, LinearLayout.LayoutParams(-1, (64 * resources.displayMetrics.density).toInt()))
        setContentView(root)

        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ringtone = RingtoneManager.getRingtone(this, uri)
            if (Build.VERSION.SDK_INT >= 28) ringtone?.isLooping = true
            ringtone?.play()
        } catch (e: Exception) { }

        try {
            val vib = getSystemService(VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26) {
                vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 300, 500), 0))
            } else {
                @Suppress("DEPRECATION") vib.vibrate(longArrayOf(0, 500, 300, 500), 0)
            }
        } catch (e: Exception) { }

        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val eg = Locale("ar", "EG")
            if (tts?.isLanguageAvailable(eg) ?: -1 >= 0) tts?.language = eg
            else tts?.language = Locale("ar")
            tts?.speak("تذكير يا صاحبي: $spokenText", TextToSpeech.QUEUE_FLUSH, null, "reminder")
        }
    }

    private fun stopAll() {
        try { ringtone?.stop() } catch (e: Exception) { }
        try { (getSystemService(VIBRATOR_SERVICE) as Vibrator).cancel() } catch (e: Exception) { }
        try { tts?.stop(); tts?.shutdown() } catch (e: Exception) { }
    }

    override fun onDestroy() { stopAll(); super.onDestroy() }
}
