package com.eslam.sahbak

import android.content.Context
import android.widget.ImageView
import kotlin.math.sin

enum class Mood { IDLE, LISTENING, THINKING, SPEAKING, HAPPY }

/** «رفيق»: الروبوت الأزرق القاعد، بيتحرك حسب الحالة (بيسمع/بيفكر/بيتكلم/مبسوط). */
class CharacterView(context: Context) : ImageView(context) {

    var mood: Mood = Mood.IDLE

    private var tick = 0L
    private val loop = object : Runnable {
        override fun run() {
            tick++
            val t = tick / 6.0
            when (mood) {
                Mood.IDLE -> {
                    translationY = sin(t).toFloat() * 6f
                    scaleX = 1f; scaleY = 1f; rotation = 0f
                }
                Mood.LISTENING -> {
                    val p = 1f + sin(tick / 2.5).toFloat() * 0.035f
                    scaleX = p; scaleY = p; translationY = 0f; rotation = 0f
                }
                Mood.THINKING -> {
                    rotation = sin(t).toFloat() * 4f
                    translationY = sin(t).toFloat() * 4f
                    scaleX = 1f; scaleY = 1f
                }
                Mood.SPEAKING -> {
                    translationY = sin(tick / 1.8).toFloat() * 9f
                    scaleX = 1f; scaleY = 1f; rotation = 0f
                }
                Mood.HAPPY -> {
                    translationY = -kotlin.math.abs(sin(tick / 2.2)).toFloat() * 22f
                    rotation = sin(tick / 2.2).toFloat() * 3f
                    scaleX = 1.03f; scaleY = 1.03f
                }
            }
            postDelayed(this, 50)
        }
    }

    init {
        setImageResource(R.drawable.rafiq)
        scaleType = ScaleType.FIT_CENTER
        contentDescription = "رفيق"
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(loop) }
    override fun onDetachedFromWindow() { removeCallbacks(loop); super.onDetachedFromWindow() }
}
