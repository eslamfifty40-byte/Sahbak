package com.eslam.sahbak

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** سكشن صحة: قائمة حالات إسعافات أولية أوفلاين، وكل حالة في شاشة تفصيل. */
class HealthActivity : Activity() {

    private val green = Color.rgb(14, 90, 76)
    private val cream = Color.rgb(255, 246, 232)
    private val ink = Color.rgb(34, 48, 58)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(Color.WHITE); cornerRadius = dp(16).toFloat()
        }
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), dp(6), dp(14), dp(6)) }
    }

    private fun title(text: String, size: Float = 20f, color: Int = ink) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color)
        typeface = Typeface.DEFAULT_BOLD
    }

    private fun body(text: String) = TextView(this).apply {
        this.text = text; textSize = 17f; setTextColor(ink)
        setLineSpacing(0f, 1.35f); setPadding(0, dp(4), 0, dp(10))
    }

    private fun ambulanceButton() = Button(this).apply {
        text = "اتصال بالإسعاف 123"
        textSize = 19f; setTextColor(Color.WHITE)
        typeface = Typeface.DEFAULT_BOLD
        background = GradientDrawable().apply {
            setColor(Color.rgb(192, 40, 40)); cornerRadius = dp(14).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(-1, dp(58)).apply { setMargins(dp(14), dp(8), dp(14), dp(14)) }
        setOnClickListener {
            startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:123")))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val caseIndex = intent.getIntExtra("case", -1)
        val scroll = ScrollView(this).apply { setBackgroundColor(cream) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(0, dp(10), 0, dp(10))
        }
        scroll.addView(root)

        if (caseIndex in HealthData.cases.indices) {
            val c = HealthData.cases[caseIndex]
            root.addView(title("صحة — ${c.title}", 26f, green).apply {
                setPadding(dp(16), dp(6), dp(16), dp(8))
            })
            root.addView(ambulanceButton())
            val sections = listOf(
                "علامات الخطر" to c.danger,
                "تعمل ايه دلوقتي" to c.steps,
                "أخطاء شائعة متعملهاش" to c.mistakes,
                "امتى المستشفى فورًا" to c.hospital
            )
            for ((h, t) in sections) {
                root.addView(card().apply {
                    addView(title(h, 19f, green))
                    addView(body(t))
                })
            }
            root.addView(card().apply {
                addView(title("تنبيه مهم", 18f, Color.rgb(192, 40, 40)))
                addView(body(HealthData.DISCLAIMER))
            })
            root.addView(Button(this).apply {
                text = "رجوع لقائمة الحالات"
                textSize = 17f
                layoutParams = LinearLayout.LayoutParams(-1, dp(54)).apply { setMargins(dp(14), dp(6), dp(14), dp(10)) }
                setOnClickListener { finish() }
            })
        } else {
            root.addView(title("صحة — إسعافات أولية", 26f, green).apply {
                setPadding(dp(16), dp(6), dp(16), dp(4))
            })
            root.addView(body("اختار الحالة، وهتلاقي علامات الخطر والخطوات والأخطاء الشائعة وامتى تروح المستشفى فورًا. الشغل ده أوفلاين ومش محتاج نت.").apply {
                setPadding(dp(16), 0, dp(16), dp(6))
            })
            root.addView(ambulanceButton())
            for ((i, c) in HealthData.cases.withIndex()) {
                root.addView(Button(this).apply {
                    text = c.title
                    textSize = 19f; setTextColor(ink)
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply {
                        setColor(Color.WHITE); cornerRadius = dp(14).toFloat()
                        setStroke(dp(1), Color.rgb(230, 215, 190))
                    }
                    layoutParams = LinearLayout.LayoutParams(-1, dp(58)).apply { setMargins(dp(14), dp(5), dp(14), dp(5)) }
                    setOnClickListener {
                        startActivity(Intent(this@HealthActivity, HealthActivity::class.java).putExtra("case", i))
                    }
                })
            }
            root.addView(card().apply {
                addView(title("تنبيه مهم", 18f, Color.rgb(192, 40, 40)))
                addView(body(HealthData.DISCLAIMER))
            })
        }
        setContentView(scroll)
    }
}
