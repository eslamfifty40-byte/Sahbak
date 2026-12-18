package com.eslam.sahbak

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.widget.ImageView
import kotlin.math.sin

enum class Mood { IDLE, LISTENING, THINKING, SPEAKING, HAPPY }

/** «رفيق»: الروبوت الأزرق القاعد، بيتحرك حسب الحالة، وقاعد على لابتوب وهو بيفكر وبيعمل المطلوب. */
class CharacterView(context: Context) : ImageView(context) {

    var mood: Mood = Mood.IDLE

    private var tick = 0L
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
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
                    rotation = sin(t).toFloat() * 3f
                    translationY = sin(t).toFloat() * 3f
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
            invalidate()
            postDelayed(this, 50)
        }
    }

    init {
        setImageResource(R.drawable.rafiq)
        scaleType = ScaleType.FIT_CENTER
        contentDescription = "رفيق"
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (mood != Mood.THINKING || width < 120) return
        val w = width.toFloat(); val h = height.toFloat()
        // لابتوب قدام رفيق: شاشة + قاعدة، وسطور شغل بتتحرك
        val lapW = w * 0.52f; val lapH = h * 0.30f
        val left = (w - lapW) / 2f; val top = h - lapH - h * 0.04f
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(16, 42, 74)
        canvas.drawRoundRect(RectF(left, top, left + lapW, top + lapH * 0.82f), 14f, 14f, paint)
        paint.color = Color.rgb(10, 25, 47)
        canvas.drawRoundRect(RectF(left - lapW * 0.06f, top + lapH * 0.82f,
            left + lapW * 1.06f, top + lapH), 10f, 10f, paint)
        // سطور كود/شغل على الشاشة
        val lineColors = intArrayOf(
            Color.rgb(0, 220, 255), Color.rgb(120, 255, 170),
            Color.rgb(255, 200, 80), Color.rgb(180, 160, 255))
        for (i in 0 until 4) {
            val phase = ((tick / 3 + i) % 4).toFloat()
            val lineW = lapW * (0.35f + 0.13f * phase)
            paint.color = lineColors[i]
            val ly = top + lapH * (0.16f + i * 0.17f)
            canvas.drawRoundRect(RectF(left + lapW * 0.12f, ly,
                left + lapW * 0.12f + lineW, ly + lapH * 0.07f), 6f, 6f, paint)
        }
        // فقاعة تفكير فوق على الجنب فيها نقط بتتحرك
        val bx = w * 0.78f; val by = h * 0.14f; val br = w * 0.11f
        paint.color = Color.WHITE
        canvas.drawCircle(bx, by, br, paint)
        canvas.drawCircle(bx - br * 0.9f, by + br * 0.9f, br * 0.35f, paint)
        paint.color = Color.rgb(8, 92, 168)
        for (i in 0 until 3) {
            val bounce = kotlin.math.abs(sin(tick / 2.5 + i * 0.9)).toFloat() * br * 0.35f
            canvas.drawCircle(bx + (i - 1) * br * 0.55f, by - bounce, br * 0.16f, paint)
        }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(loop) }
    override fun onDetachedFromWindow() { removeCallbacks(loop); super.onDetachedFromWindow() }
}
