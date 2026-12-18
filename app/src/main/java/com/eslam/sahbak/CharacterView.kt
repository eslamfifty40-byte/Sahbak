package com.eslam.sahbak

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

enum class Mood { IDLE, LISTENING, THINKING, SPEAKING, HAPPY }

/** «صاحبك»: بومة برتقالية مرسومة ومتحركة بالكود، بحالات حسب الكلام. */
class CharacterView(context: Context) : View(context) {

    var mood: Mood = Mood.IDLE
        set(value) { field = value; invalidate() }

    private var tick = 0L
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val loop = object : Runnable {
        override fun run() {
            tick++
            invalidate()
            postDelayed(this, 50)
        }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(loop) }
    override fun onDetachedFromWindow() { removeCallbacks(loop); super.onDetachedFromWindow() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w == 0f || h == 0f) return
        val cx = w / 2f
        val bounce = sin(tick / 6.0).toFloat() * h * 0.012f
        val cy = h * 0.54f + bounce
        val bodyW = minOf(w, h) * 0.62f
        val bodyH = bodyW * 1.08f

        // حلقات الاستماع
        if (mood == Mood.LISTENING) {
            paint.style = Paint.Style.STROKE
            for (i in 0..2) {
                val r = bodyW * (0.62f + i * 0.16f) + sin(tick / 3.0 + i).toFloat() * 6f
                paint.color = Color.argb(140 - i * 40, 14, 90, 76)
                paint.strokeWidth = 5f
                canvas.drawCircle(cx, cy, r, paint)
            }
            paint.style = Paint.Style.FILL
        }

        // خصال الأذن
        paint.color = Color.rgb(184, 74, 27)
        val ear = Path()
        ear.moveTo(cx - bodyW * 0.42f, cy - bodyH * 0.38f)
        ear.lineTo(cx - bodyW * 0.52f, cy - bodyH * 0.62f)
        ear.lineTo(cx - bodyW * 0.18f, cy - bodyH * 0.50f)
        ear.close(); canvas.drawPath(ear, paint)
        val ear2 = Path()
        ear2.moveTo(cx + bodyW * 0.42f, cy - bodyH * 0.38f)
        ear2.lineTo(cx + bodyW * 0.52f, cy - bodyH * 0.62f)
        ear2.lineTo(cx + bodyW * 0.18f, cy - bodyH * 0.50f)
        ear2.close(); canvas.drawPath(ear2, paint)

        // الجناحات
        val flap = if (mood == Mood.HAPPY) sin(tick / 2.0).toFloat() * bodyH * 0.10f else 0f
        paint.color = Color.rgb(201, 103, 32)
        canvas.drawOval(RectF(cx - bodyW * 0.62f, cy - bodyH * 0.05f - flap, cx - bodyW * 0.34f, cy + bodyH * 0.38f - flap), paint)
        canvas.drawOval(RectF(cx + bodyW * 0.34f, cy - bodyH * 0.05f - flap, cx + bodyW * 0.62f, cy + bodyH * 0.38f - flap), paint)

        // الجسم والبطن
        paint.color = Color.rgb(232, 134, 46)
        canvas.drawOval(RectF(cx - bodyW / 2, cy - bodyH / 2, cx + bodyW / 2, cy + bodyH / 2), paint)
        paint.color = Color.rgb(255, 243, 220)
        canvas.drawOval(RectF(cx - bodyW * 0.30f, cy + bodyH * 0.02f, cx + bodyW * 0.30f, cy + bodyH * 0.48f), paint)

        // العينين
        val eyeY = cy - bodyH * 0.20f
        val eyeDx = bodyW * 0.20f
        val eyeR = bodyW * 0.145f
        val blink = (tick % 70L) in 0L..3L && mood != Mood.LISTENING
        paint.color = Color.WHITE
        canvas.drawCircle(cx - eyeDx, eyeY, eyeR, paint)
        canvas.drawCircle(cx + eyeDx, eyeY, eyeR, paint)
        if (blink || mood == Mood.HAPPY) {
            paint.color = Color.rgb(34, 48, 58)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = eyeR * 0.22f
            paint.strokeCap = Paint.Cap.ROUND
            if (mood == Mood.HAPPY) {
                canvas.drawArc(RectF(cx - eyeDx - eyeR * 0.7f, eyeY - eyeR * 0.5f, cx - eyeDx + eyeR * 0.7f, eyeY + eyeR * 0.9f), 200f, 140f, false, paint)
                canvas.drawArc(RectF(cx + eyeDx - eyeR * 0.7f, eyeY - eyeR * 0.5f, cx + eyeDx + eyeR * 0.7f, eyeY + eyeR * 0.9f), 200f, 140f, false, paint)
            } else {
                canvas.drawLine(cx - eyeDx - eyeR * 0.7f, eyeY, cx - eyeDx + eyeR * 0.7f, eyeY, paint)
                canvas.drawLine(cx + eyeDx - eyeR * 0.7f, eyeY, cx + eyeDx + eyeR * 0.7f, eyeY, paint)
            }
            paint.style = Paint.Style.FILL
        } else {
            val look = when (mood) {
                Mood.THINKING -> -eyeR * 0.35f
                Mood.LISTENING -> eyeR * 0.15f
                else -> sin(tick / 18.0).toFloat() * eyeR * 0.25f
            }
            paint.color = Color.rgb(34, 48, 58)
            canvas.drawCircle(cx - eyeDx + look, eyeY, eyeR * 0.48f, paint)
            canvas.drawCircle(cx + eyeDx + look, eyeY, eyeR * 0.48f, paint)
            paint.color = Color.WHITE
            canvas.drawCircle(cx - eyeDx + look + eyeR * 0.16f, eyeY - eyeR * 0.16f, eyeR * 0.15f, paint)
            canvas.drawCircle(cx + eyeDx + look + eyeR * 0.16f, eyeY - eyeR * 0.16f, eyeR * 0.15f, paint)
        }

        // المنقار / البُق
        val beakY = cy - bodyH * 0.02f
        paint.color = Color.rgb(184, 74, 27)
        if (mood == Mood.SPEAKING) {
            val open = (0.35f + 0.65f * kotlin.math.abs(sin(tick / 2.2)).toFloat())
            canvas.drawOval(RectF(cx - bodyW * 0.09f, beakY - bodyH * 0.02f, cx + bodyW * 0.09f, beakY + bodyH * 0.11f * open), paint)
        } else {
            val beak = Path()
            beak.moveTo(cx - bodyW * 0.10f, beakY)
            beak.lineTo(cx + bodyW * 0.10f, beakY)
            beak.lineTo(cx, beakY + bodyH * 0.10f)
            beak.close(); canvas.drawPath(beak, paint)
        }

        // خدود
        paint.color = Color.argb(120, 240, 120, 110)
        canvas.drawCircle(cx - bodyW * 0.36f, cy - bodyH * 0.04f, bodyW * 0.075f, paint)
        canvas.drawCircle(cx + bodyW * 0.36f, cy - bodyH * 0.04f, bodyW * 0.075f, paint)

        // نقط التفكير
        if (mood == Mood.THINKING) {
            paint.color = Color.rgb(14, 90, 76)
            for (i in 0..2) {
                val r = bodyW * 0.035f + if ((tick / 6) % 3 == i.toLong()) bodyW * 0.025f else 0f
                canvas.drawCircle(cx + bodyW * (0.34f + i * 0.16f), cy - bodyH * (0.52f + i * 0.10f), r, paint)
            }
        }

        // قلوب المبسوط
        if (mood == Mood.HAPPY) {
            paint.color = Color.rgb(220, 60, 90)
            paint.textSize = bodyW * 0.20f
            paint.textAlign = Paint.Align.CENTER
            val rise = (tick % 30) / 30f
            canvas.drawText("♥", cx - bodyW * 0.55f, cy - bodyH * (0.35f + rise * 0.25f), paint)
            canvas.drawText("♥", cx + bodyW * 0.55f, cy - bodyH * (0.25f + rise * 0.25f), paint)
        }

        // رجلين
        paint.color = Color.rgb(184, 74, 27)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = bodyW * 0.035f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(cx - bodyW * 0.16f, cy + bodyH * 0.50f, cx - bodyW * 0.16f, cy + bodyH * 0.58f, paint)
        canvas.drawLine(cx + bodyW * 0.16f, cy + bodyH * 0.50f, cx + bodyW * 0.16f, cy + bodyH * 0.58f, paint)
        paint.style = Paint.Style.FILL
        @Suppress("UNUSED_EXPRESSION") PI
    }
}
