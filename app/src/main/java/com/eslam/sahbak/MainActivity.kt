package com.eslam.sahbak

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.ImageView
import android.widget.VideoView
import android.widget.MediaController
import android.graphics.BitmapFactory
import java.net.URLEncoder
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private val green = Color.rgb(8, 92, 168)
    private val cream = Color.rgb(234, 246, 255)
    private val ink = Color.rgb(34, 48, 58)
    private val orange = Color.rgb(0, 170, 220)

    private lateinit var character: CharacterView
    private lateinit var greeting: TextView
    private lateinit var statusLine: TextView
    private lateinit var tempChip: TextView
    private lateinit var replyCard: TextView
    private lateinit var remindersCard: TextView
    private lateinit var chatBox: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var input: EditText

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var voiceOn = true
    private var updateShown = false
    private var recognizer: SpeechRecognizer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("sahbak", MODE_PRIVATE) }
    private val versionName = "1.0.2"

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int = 16): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        tts = TextToSpeech(this, this)
        requestPermissionsIfNeeded()
        refreshGreeting()
        refreshRemindersCard()
        fetchTemperatureChip()
        val name = prefs.getString("name", null)
        val hello = if (name != null) "أهلًا بيك يا $name، أنا رفيق. قولّي أقدر أساعدك في ايه؟"
            else "أهلًا بيك، أنا رفيق. قولّي اسمك الأول، وبعدين اطلب اللي انت عاوزه."
        say(hello, speak = false)
        checkUpdate()
    }

    // ---------- الواجهة: نفس ترتيب الوظائف بهويتنا ----------
    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(cream)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        // شريط فوق: حرارة + جرس تذكيرات + صوت
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(2))
        }
        tempChip = TextView(this).apply {
            text = "القاهرة …"
            textSize = 15f; setTextColor(green); typeface = Typeface.DEFAULT_BOLD
            background = rounded(Color.WHITE, 20)
            setPadding(dp(14), dp(6), dp(14), dp(6))
        }
        topBar.addView(tempChip)
        topBar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val bell = Button(this).apply {
            text = "التذكيرات"
            textSize = 15f; setTextColor(green)
            background = rounded(Color.WHITE, 20)
            setOnClickListener { showReminders() }
        }
        topBar.addView(bell, LinearLayout.LayoutParams(-2, dp(42)))
        val soundBtn = Button(this).apply {
            text = "الصوت: شغال"
            textSize = 15f; setTextColor(green)
            background = rounded(Color.WHITE, 20)
            setOnClickListener {
                voiceOn = !voiceOn
                text = if (voiceOn) "الصوت: شغال" else "الصوت: ساكت"
                if (!voiceOn) tts?.stop()
            }
        }
        topBar.addView(soundBtn, LinearLayout.LayoutParams(-2, dp(42)).apply { marginStart = dp(8) })
        root.addView(topBar)

        // ترحيب بالاسم
        greeting = TextView(this).apply {
            textSize = 22f; setTextColor(ink); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(4), dp(16), 0)
        }
        root.addView(greeting)
        statusLine = TextView(this).apply {
            text = "أنا سامعك"
            textSize = 15f; setTextColor(green); gravity = Gravity.CENTER
        }
        root.addView(statusLine)

        // الشخصية الكبيرة في النص
        character = CharacterView(this)
        root.addView(character, LinearLayout.LayoutParams(-1, dp(150)))

        // شريط أدوات سريع: صفين كاملين بدون قص
        fun toolRow(items: List<Pair<String, () -> Unit>>) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(10), dp(2), dp(10), dp(2))
            }
            for ((label, action) in items) {
                row.addView(Button(this).apply {
                    text = label; textSize = 15f; setTextColor(Color.WHITE)
                    typeface = Typeface.DEFAULT_BOLD
                    background = rounded(green, 14)
                    setPadding(dp(2), 0, dp(2), 0)
                    setOnClickListener { action() }
                }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(6) })
            }
            root.addView(row)
        }
        toolRow(listOf(
            "اتكلم" to { startListening() },
            "الصلاة" to { handle("مواقيت الصلاة") },
            "الطقس" to { handle("الطقس") },
            "الدولار" to { handle("سعر الدولار") },
            "حاسبة" to { showCalculator() }
        ))
        toolRow(listOf(
            "محادثة جديدة" to { newChat() },
            "إعدادات الصوت" to { showVoiceSettings() }
        ))
        toolRow(listOf(
            "ملاحظات" to { showNotes() },
            "صحة" to { startActivity(Intent(this, HealthActivity::class.java)) },
            "صور" to { showImages() },
            "فيديو" to { pickVideo() }
        ))

        // كارت رد المساعد
        replyCard = TextView(this).apply {
            textSize = 17f; setTextColor(ink)
            background = rounded(Color.WHITE, 16)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setLineSpacing(0f, 1.3f)
        }
        val contentBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contentBox.addView(replyCard, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(dp(14), dp(6), dp(14), dp(4))
        })

        // كارت التذكيرات الجاية
        remindersCard = TextView(this).apply {
            textSize = 16f; setTextColor(green)
            background = rounded(Color.rgb(232, 243, 238), 16)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            setOnClickListener { showReminders() }
        }
        contentBox.addView(remindersCard, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(dp(14), dp(2), dp(14), dp(4))
        })

        // المحادثة
        chatBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(4))
        }
        contentBox.addView(chatBox)
        chatScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = true
            addView(contentBox)
        }
        root.addView(chatScroll, LinearLayout.LayoutParams(-1, 0, 1f))

        // خانة كتابة + مايك + ابعت
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(12), dp(4))
        }
        input = EditText(this).apply {
            hint = "اكتب هنا… زي: فكرني بعد ١٠ دقايق اشرب ميه"
            textSize = 17f
            background = rounded(Color.WHITE, 16)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            maxLines = 3
        }
        inputRow.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        inputRow.addView(Button(this).apply {
            text = "اتكلم"; textSize = 16f; setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(orange, 16)
            setOnClickListener { startListening() }
        }, LinearLayout.LayoutParams(-2, dp(54)).apply { marginStart = dp(8) })
        inputRow.addView(Button(this).apply {
            text = "ابعت"; textSize = 16f; setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(green, 16)
            setOnClickListener {
                val t = input.text.toString().trim()
                if (t.isNotEmpty()) { input.setText(""); handle(t) }
            }
        }, LinearLayout.LayoutParams(-2, dp(54)).apply { marginStart = dp(8) })
        root.addView(inputRow)

        root.addView(TextView(this).apply {
            text = "رفيق — الإصدار $versionName"
            textSize = 13f; setTextColor(Color.GRAY); gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        })

        setContentView(root)
    }

    private fun refreshGreeting() {
        val name = prefs.getString("name", null)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val salutation = if (hour < 12) "صباح الخير" else "مساء الخير"
        greeting.text = if (name != null) "$salutation يا $name" else "$salutation، أنا رفيق"
    }

    private fun refreshRemindersCard() {
        val arr = JSONArray(prefs.getString("reminders", "[]"))
        val now = System.currentTimeMillis()
        val upcoming = mutableListOf<Pair<Long, String>>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optLong("at") > now) upcoming.add(o.optLong("at") to o.optString("text"))
        }
        remindersCard.text = if (upcoming.isEmpty()) {
            "مفيش تذكيرات جاية. قولّي: فكرني بعد ساعة بـ…"
        } else {
            val fmt = SimpleDateFormat("h:mm a", Locale("ar", "EG"))
            "التذكيرات الجاية:\n" + upcoming.sortedBy { it.first }.take(3)
                .joinToString("\n") { "• ${fmt.format(it.first)} — ${it.second}" }
        }
    }

    private fun showReminders() {
        refreshRemindersCard()
        AlertDialog.Builder(this)
            .setTitle("التذكيرات الجاية")
            .setMessage(remindersCard.text)
            .setPositiveButton("تمام", null)
            .show()
    }

    private fun bubble(text: String, mine: Boolean) {
        val tv = TextView(this).apply {
            this.text = text; textSize = 17f
            setTextColor(if (mine) Color.WHITE else ink)
            background = rounded(if (mine) green else Color.WHITE, 16)
            setPadding(dp(14), dp(9), dp(14), dp(9))
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
                gravity = if (mine) Gravity.START else Gravity.END
                setMargins(dp(4), dp(3), dp(4), dp(3))
            }
        }
        chatBox.addView(tv)
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun setMood(mood: Mood, status: String) {
        character.mood = mood
        statusLine.text = status
    }

    private fun say(text: String, speak: Boolean = true, mood: Mood = Mood.HAPPY) {
        replyCard.text = text
        bubble(text, mine = false)
        setMood(mood, "بيتكلم معاك")
        if (speak && voiceOn && ttsReady) {
            setMood(Mood.SPEAKING, "بيتكلم معاك")
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "reply")
            handler.postDelayed({ setMood(Mood.IDLE, "أنا سامعك") }, (text.length * 90L).coerceIn(1500, 9000))
        } else {
            handler.postDelayed({ setMood(Mood.IDLE, "أنا سامعك") }, 1800)
        }
    }

    // ---------- الصوت ----------
    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val eg = Locale("ar", "EG")
            tts?.language = if ((tts?.isLanguageAvailable(eg) ?: -1) >= 0) eg else Locale("ar")
            applyVoiceSettings()
            ttsReady = true
        }
    }


    private fun applyVoiceSettings() {
        val t = tts ?: return
        val eg = Locale("ar", "EG")
        t.language = if (t.isLanguageAvailable(eg) >= 0) eg else Locale("ar")
        val savedVoice = prefs.getString("voice_name", null)
        if (savedVoice != null) {
            try {
                t.voices?.firstOrNull { it.name == savedVoice }?.let { t.voice = it }
            } catch (e: Exception) { }
        }
        t.setPitch(prefs.getInt("voice_pitch", 100) / 100f)
        t.setSpeechRate(prefs.getInt("voice_rate", 95) / 100f)
    }

    /** اختيار صوت النطق ودرجته وسرعته، والاختيار محفوظ. الرد دايمًا بالمصري. */
    private fun showVoiceSettings() {
        val voices = try {
            tts?.voices?.filter { it.locale.language == "ar" }?.sortedBy { it.name } ?: emptyList()
        } catch (e: Exception) { emptyList() }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        fun label(text: String) = TextView(this).apply {
            this.text = text; textSize = 16f; setTextColor(ink)
            typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(12), 0, dp(2))
        }
        val pitchBar = SeekBar(this).apply {
            max = 150; progress = prefs.getInt("voice_pitch", 100) - 50
        }
        val rateBar = SeekBar(this).apply {
            max = 100; progress = prefs.getInt("voice_rate", 95) - 50
        }
        fun preview() {
            prefs.edit()
                .putInt("voice_pitch", pitchBar.progress + 50)
                .putInt("voice_rate", rateBar.progress + 50).apply()
            applyVoiceSettings()
            voiceOn = true
            tts?.speak("أهلًا بيك، أنا رفيق، وده صوتي بالمصري.", TextToSpeech.QUEUE_FLUSH, null, "preview")
        }
        if (voices.isEmpty()) {
            box.addView(label("مفيش أصوات عربي إضافية على الموبايل ده، هنستخدم الصوت المصري الافتراضي."))
        } else {
            box.addView(label("اختار الصوت:"))
            val saved = prefs.getString("voice_name", null)
            voices.forEachIndexed { i, v ->
                val egMark = if (v.locale.country == "EG") " (مصري)" else ""
                box.addView(Button(this).apply {
                    text = "صوت ${i + 1}$egMark" + if (v.name == saved) " ✓" else ""
                    textSize = 15f; setTextColor(Color.WHITE)
                    background = rounded(green, 12)
                    setOnClickListener {
                        prefs.edit().putString("voice_name", v.name).apply()
                        preview()
                    }
                }, LinearLayout.LayoutParams(-1, dp(44)).apply { setMargins(0, dp(3), 0, dp(3)) })
            }
        }
        box.addView(label("درجة الصوت (تخين ↔ رفيع):"))
        box.addView(pitchBar)
        box.addView(label("سرعة الكلام:"))
        box.addView(rateBar)
        box.addView(Button(this).apply {
            text = "جرّب الصوت"; textSize = 16f; setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD; background = rounded(orange, 12)
            setOnClickListener { preview() }
        }, LinearLayout.LayoutParams(-1, dp(48)).apply { setMargins(0, dp(10), 0, 0) })
        AlertDialog.Builder(this)
            .setTitle("إعدادات الصوت")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("تمام") { _, _ -> preview() }
            .show()
    }

    /** محادثة جديدة: يفضي الشات ويبدأ من الأول، التذكيرات والاسم محفوظين. */
    private fun newChat() {
        chatBox.removeAllViews()
        input.setText("")
        refreshRemindersCard()
        val name = prefs.getString("name", null)
        val hello = if (name != null) "محادثة جديدة يا $name، أنا رفيق ومعاك. قولّي أقدر أساعدك في ايه؟"
            else "محادثة جديدة، أنا رفيق ومعاك. قولّي أقدر أساعدك في ايه؟"
        say(hello, speak = false)
    }

    private fun requestPermissionsIfNeeded() {
        val needed = mutableListOf<String>()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        if (needed.isNotEmpty()) requestPermissions(needed.toTypedArray(), 7)
    }

    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 7)
            say("وافق على إذن الميكروفون الأول، وبعدين دوس اتكلم تاني.", speak = false)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            say("التعرف على الصوت مش متاح على الموبايل ده، اكتبلي بدل ما تتكلم.", speak = false)
            return
        }
        tts?.stop()
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = setMood(Mood.LISTENING, "بيسمعك… اتكلم")
            override fun onBeginningOfSpeech() = setMood(Mood.LISTENING, "بيسمعك…")
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() = setMood(Mood.THINKING, "بيفكر…")
            override fun onError(error: Int) {
                setMood(Mood.IDLE, "أنا سامعك")
                say("مسمعتكش كويس، جرّب تاني وقرّب الموبايل منك.", speak = false)
            }
            override fun onResults(results: Bundle?) {
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val heard = list?.firstOrNull()
                if (heard.isNullOrBlank()) {
                    setMood(Mood.IDLE, "أنا سامعك")
                    say("مسمعتش حاجة، جرّب تاني.", speak = false)
                } else handle(heard)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                list?.firstOrNull()?.let { statusLine.text = "بيسمعك: $it" }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        try { recognizer?.startListening(intent) } catch (e: Exception) {
            say("مش قادر أشغّل الميكروفون دلوقتي، اكتبلي.", speak = false)
        }
    }

    // ---------- فهم الطلب والرد ----------
    private fun handle(raw: String) {
        bubble(raw, mine = true)
        setMood(Mood.THINKING, "بيفكر…")
        val n = Brain.normalize(raw)
        val name = prefs.getString("name", null)
        val call = if (name != null) " يا $name" else ""

        handler.postDelayed({
            when {
                Brain.isReminderCommand(raw) -> setReminder(raw)
                Brain.containsAny(n, "مواقيت الصلاه", "الصلاه", "اصلي", "الاذان", "الفجر", "المغرب امتى") -> fetchPrayer()
                Brain.containsAny(n, "الطقس", "الجو", "الحراره", "هتمطر") -> fetchWeather()
                Brain.containsAny(n, "الدولار", "سعر الدولار") -> fetchDollar()
                Brain.containsAny(n, "ارسم", "اعمل صوره", "صوره", "صور") -> askImagePrompt(raw)
                Brain.containsAny(n, "فيديو", "شغل فيديو") -> { say("اختار فيديو من موبايلك وهشغلهولك جوه البرنامج$call."); pickVideo() }
                Brain.containsAny(n, "صحه", "اسعافات", "اختناق", "نزيف", "حروق", "اغماء", "تشنج", "كسر", "عقرب", "تسمم", "ضربه شمس", "جفاف", "حساسيه", "انعاش") -> {
                    say("فتحتلك سكشن الصحة$call، اختار الحالة وهتلاقي الخطوات. ولو طارئ اتصل بـ123 فورًا.")
                    startActivity(Intent(this, HealthActivity::class.java))
                }
                Brain.containsAny(n, "حاسبه", "احسب") -> { say("فتحتلك الحاسبة$call."); showCalculator() }
                Brain.containsAny(n, "ملاحظات", "ملحوظه", "اكتب ملحوظه") -> { say("دي ملاحظاتك$call."); showNotes() }
                n.startsWith("افتح") || n.startsWith("شغل") -> openAppByName(raw)
                Brain.extractName(raw) != null && Brain.containsAny(n, "اسمي") -> {
                    val newName = Brain.extractName(raw)!!
                    prefs.edit().putString("name", newName).apply()
                    refreshGreeting()
                    say("اتشرفت بيك يا $newName، حفظت اسمك وهندهلك بيه على طول.")
                }
                Brain.extractLiking(raw) != null -> {
                    val like = Brain.extractLiking(raw)!!
                    prefs.edit().putString("likes", like).apply()
                    say("حفظتها$call: انت بتحب $like. هفكرك بيها وقت ما تحتاج.")
                }
                Brain.containsAny(n, "ازيك", "عامل ايه", "اخبارك", "السلام عليكم", "صباح الخير", "مساء الخير") -> {
                    val like = prefs.getString("likes", null)
                    say("أنا تمام$call، مبسوط إني بكلمك." + if (like != null) " لسه بتحب $like؟" else " قولّي أقدر أساعدك في ايه النهاردة؟")
                }
                Brain.containsAny(n, "انت مين", "اسمك ايه") ->
                    say("أنا رفيق$call، مساعدك الشخصي على موبايلك. بفكرك في الميعاد، وبقولك الصلاة والطقس والدولار، وبفتحلك التطبيقات، وعندي سكشن صحة للإسعافات الأولية.")
                Brain.containsAny(n, "تقدر تعمل ايه", "بتعمل ايه", "ساعدني", "مساعده") ->
                    say("جرّب تقولّي$call: فكرني بعد ١٠ دقايق اشرب ميه، أو مواقيت الصلاة، أو الطقس، أو سعر الدولار، أو افتح واتساب، أو افتح الصحة. وتقدر تكلمني بصوتك من زرار اتكلم.")
                Brain.containsAny(n, "الساعه كام", "الساعه دلوقتي", "الوقت") -> {
                    val fmt = SimpleDateFormat("h:mm a", Locale("ar", "EG"))
                    say("الساعة دلوقتي ${fmt.format(System.currentTimeMillis())}$call.")
                }
                Brain.containsAny(n, "النهارده ايه", "التاريخ", "يوم ايه") -> {
                    val fmt = SimpleDateFormat("EEEE d MMMM yyyy", Locale("ar", "EG"))
                    say("النهاردة ${fmt.format(System.currentTimeMillis())}$call.")
                }
                Brain.containsAny(n, "نكته", "ضحكني") -> say(Brain.jokes.random(), mood = Mood.HAPPY)
                Brain.containsAny(n, "شكرا", "تسلم", "حبيبي") -> say("العفو$call، أنا موجود على طول.", mood = Mood.HAPPY)
                Brain.containsAny(n, "مع السلامه", "باي", "تصبح على خير") -> say("مع السلامة$call، ندهلي في أي وقت.")
                else -> say(
                    "سمعتك$call. أنا لسه بتعلم، وأقوى حاجة عندي دلوقتي: التذكيرات، الصلاة، الطقس، الدولار، فتح التطبيقات، وسكشن الصحة. " +
                    "جرّب تقولّي واحدة من دول وهعملهالك على طول."
                )
            }
        }, 450)
    }

    private fun setReminder(raw: String) {
        val spec = Brain.parseReminder(raw)
        if (spec == null) {
            say("قولّي الميعاد واضح، زي: فكرني بعد ١٠ دقايق اشرب ميه، أو فكرني الساعة ٧ بالليل اصلي.")
            return
        }
        val trigger: Long = if (spec.delayMinutes != null) {
            System.currentTimeMillis() + spec.delayMinutes * 60_000
        } else {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, spec.hour ?: 9)
                set(Calendar.MINUTE, spec.minute)
                set(Calendar.SECOND, 0)
            }
            if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
            cal.timeInMillis
        }
        Reminders.schedule(this, trigger, spec.text)
        refreshRemindersCard()
        val fmt = SimpleDateFormat("h:mm a", Locale("ar", "EG"))
        val today = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }
        val dayWord = if (trigger < today.timeInMillis + 86_400_000L) "النهاردة" else "بكرة"
        say("تمام، هرن عليك $dayWord الساعة ${fmt.format(trigger)} وأفكّرك بـ: ${spec.text}. خلي صوت الموبايل شغال.")
        if (Build.VERSION.SDK_INT >= 31) {
            val am = getSystemService(ALARM_SERVICE) as android.app.AlarmManager
            if (!am.canScheduleExactAlarms()) {
                AlertDialog.Builder(this)
                    .setTitle("عشان التذكير يرن في ميعاده بالظبط")
                    .setMessage("اسمح لرفيق بالمنبهات الدقيقة من الإعدادات، وده مرة واحدة بس.")
                    .setPositiveButton("افتح الإعدادات") { _, _ ->
                        try {
                            startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:$packageName")))
                        } catch (e: Exception) { }
                    }
                    .setNegativeButton("بعدين", null)
                    .show()
            }
        }
    }

    private fun openAppByName(raw: String) {
        val target = Brain.extractOpenTarget(raw)
        if (target.isNullOrBlank()) {
            say("افتح ايه؟ قولّي اسم التطبيق، زي: افتح واتساب.")
            return
        }
        val aliases = mapOf(
            "واتساب" to "whatsapp", "واتس" to "whatsapp",
            "يوتيوب" to "youtube", "فيسبوك" to "facebook", "فيس" to "facebook",
            "تيليجرام" to "telegram", "تليجرام" to "telegram",
            "انستجرام" to "instagram", "انستا" to "instagram",
            "تيك توك" to "tiktok", "تيكتوك" to "tiktok",
            "جوجل" to "chrome", "المتصفح" to "chrome",
            "الكاميرا" to "camera", "الصور" to "photos", "المعرض" to "gallery",
            "الاعدادات" to "settings", "الهاتف" to "phone", "الاتصال" to "phone",
            "الرسايل" to "messages", "الخرايط" to "maps", "المنبه" to "clock", "الساعه" to "clock"
        )
        val needle = aliases[target] ?: target
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(intent, 0)
        val match = apps.firstOrNull { info ->
            val label = info.loadLabel(packageManager).toString()
            Brain.normalize(label).contains(Brain.normalize(target)) ||
                label.lowercase().contains(needle) ||
                info.activityInfo.packageName.lowercase().contains(needle)
        }
        if (match == null) {
            say("مش لاقي تطبيق اسمه «$target» على موبايلك. اتأكد من الاسم وقولّي تاني.")
            return
        }
        val label = match.loadLabel(packageManager).toString()
        val launch = packageManager.getLaunchIntentForPackage(match.activityInfo.packageName)
        if (launch == null) {
            say("لقيت «$label» بس مش قادر أفتحه من هنا.")
            return
        }
        say("حاضر، بفتحلك $label.")
        handler.postDelayed({ try { startActivity(launch) } catch (e: Exception) { } }, 700)
    }

    // ---------- بيانات حقيقية مجانية ----------
    private fun fetchJson(url: String, onOk: (JSONObject) -> Unit, onErr: () -> Unit) {
        Thread {
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 12000; conn.readTimeout = 12000
                conn.setRequestProperty("User-Agent", "Rafiq/1.0")
                val text = conn.inputStream.bufferedReader().readText()
                val json = JSONObject(text)
                handler.post { onOk(json) }
            } catch (e: Exception) {
                handler.post { onErr() }
            }
        }.start()
    }

    private fun fetchPrayer() {
        say("ثانية واحدة، بجيب مواقيت الصلاة في القاهرة…", speak = false, mood = Mood.THINKING)
        fetchJson(
            "https://api.aladhan.com/v1/timingsByCity?city=Cairo&country=Egypt&method=5",
            { json ->
                val t = json.getJSONObject("data").getJSONObject("timings")
                fun f(k: String) = t.optString(k).take(5)
                say("مواقيت الصلاة النهاردة في القاهرة: الفجر ${f("Fajr")}، الشروق ${f("Sunrise")}، " +
                    "الضهر ${f("Dhuhr")}، العصر ${f("Asr")}، المغرب ${f("Maghrib")}، العشا ${f("Isha")}.")
            },
            { say("مش قادر أوصل لمواقيت الصلاة دلوقتي، اتأكد من النت وجرّب تاني.") }
        )
    }

    private fun weatherText(code: Int): String = when (code) {
        0 -> "صافي ومشمس"
        1, 2 -> "غائم جزئيًا"
        3 -> "غائم"
        45, 48 -> "فيه شبورة"
        in 51..57 -> "رذاذ خفيف"
        in 61..67 -> "فيه مطر"
        in 71..77 -> "فيه تلج"
        in 80..82 -> "زخات مطر"
        in 95..99 -> "عواصف رعدية"
        else -> "الجو متقلب"
    }

    private fun fetchWeather() {
        say("ثانية واحدة، بشوف طقس القاهرة…", speak = false, mood = Mood.THINKING)
        fetchJson(
            "https://api.open-meteo.com/v1/forecast?latitude=30.0444&longitude=31.2357&current=temperature_2m,weather_code,wind_speed_10m&timezone=Africa%2FCairo",
            { json ->
                val cur = json.getJSONObject("current")
                val temp = cur.optDouble("temperature_2m").roundToInt()
                val wind = cur.optDouble("wind_speed_10m").roundToInt()
                tempChip.text = "القاهرة $temp°"
                say("طقس القاهرة دلوقتي: الحرارة $temp درجة، ${weatherText(cur.optInt("weather_code"))}، والهوا سرعته $wind كم في الساعة.")
            },
            { say("مش قادر أوصل للطقس دلوقتي، اتأكد من النت وجرّب تاني.") }
        )
    }

    private fun fetchTemperatureChip() {
        fetchJson(
            "https://api.open-meteo.com/v1/forecast?latitude=30.0444&longitude=31.2357&current=temperature_2m&timezone=Africa%2FCairo",
            { json ->
                val temp = json.getJSONObject("current").optDouble("temperature_2m").roundToInt()
                tempChip.text = "القاهرة $temp°"
            },
            { tempChip.text = "القاهرة" }
        )
    }

    private fun fetchDollar() {
        say("ثانية واحدة، بشوف سعر الدولار…", speak = false, mood = Mood.THINKING)
        fetchJson(
            "https://open.er-api.com/v6/latest/USD",
            { json ->
                val egp = json.getJSONObject("rates").optDouble("EGP")
                if (egp > 0) say("سعر الدولار دلوقتي حوالي ${"%.2f".format(egp)} جنيه. ده سعر السوق العالمي التقريبي، وسعر البنك ممكن يختلف حاجة بسيطة.")
                else say("مش قادر أجيب سعر الدولار دلوقتي، جرّب تاني كمان شوية.")
            },
            { say("مش قادر أوصل لسعر الدولار دلوقتي، اتأكد من النت وجرّب تاني.") }
        )
    }

    // ---------- حاسبة وملاحظات ----------
    private fun showCalculator() {
        val expr = EditText(this).apply {
            hint = "اكتب عملية زي ١٢٥+٧٥ أو ٢٠*٣"
            textSize = 20f
        }
        AlertDialog.Builder(this)
            .setTitle("الحاسبة")
            .setView(expr)
            .setPositiveButton("احسب") { _, _ ->
                val result = calc(expr.text.toString())
                if (result == null) say("مش فاهم العملية دي، اكتبها أرقام وعلامات بس زي ١٢+٣.")
                else say("النتيجة: $result")
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun calc(raw: String): String? {
        var s = Brain.normalize(raw).replace(" ", "").replace('x', '*').replace('×', '*').replace('÷', '/')
        if (s.isEmpty() || s.any { it !in "0123456789+-*/.()" }) return null
        return try {
            val value = evalExpr(s)
            if (value == value.roundToInt().toDouble()) value.roundToInt().toString()
            else "%.2f".format(value)
        } catch (e: Exception) { null }
    }

    private fun evalExpr(s: String): Double {
        var pos = 0
        fun peek(): Char? = s.getOrNull(pos)
        lateinit var parseExpr: () -> Double
        lateinit var parseTerm: () -> Double
        lateinit var parseFactor: () -> Double
        parseExpr = {
            var v = parseTerm()
            while (peek() == '+' || peek() == '-') {
                val op = s[pos++]
                val rhs = parseTerm()
                v = if (op == '+') v + rhs else v - rhs
            }
            v
        }
        parseTerm = {
            var v = parseFactor()
            while (peek() == '*' || peek() == '/') {
                val op = s[pos++]
                val rhs = parseFactor()
                v = if (op == '*') v * rhs else v / rhs
            }
            v
        }
        parseFactor = {
            when {
                peek() == '(' -> {
                    pos++; val v = parseExpr()
                    if (peek() == ')') pos++
                    v
                }
                peek() == '-' -> { pos++; -parseFactor() }
                else -> {
                    val start = pos
                    while (peek()?.let { it.isDigit() || it == '.' } == true) pos++
                    s.substring(start, pos).toDouble()
                }
            }
        }
        val result = parseExpr()
        if (pos != s.length) throw IllegalArgumentException("bad")
        return result
    }

    private fun showNotes() {
        val saved = prefs.getString("notes", "") ?: ""
        val editor = EditText(this).apply {
            setText(saved)
            hint = "اكتب ملاحظاتك هنا…"
            textSize = 17f
            minLines = 5
            gravity = Gravity.TOP
        }
        AlertDialog.Builder(this)
            .setTitle("ملاحظاتي")
            .setView(editor)
            .setPositiveButton("احفظ") { _, _ ->
                prefs.edit().putString("notes", editor.text.toString()).apply()
                say("حفظت ملاحظاتك عندي على الموبايل.")
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }


    // ---------- الصور والفيديو ----------
    private fun showImages() {
        val options = arrayOf("ارسملي صورة جديدة", "افتح صورة من موبايلي")
        AlertDialog.Builder(this).setTitle("الصور").setItems(options) { _, which ->
            if (which == 0) askImagePrompt("") else pickImage()
        }.show()
    }

    private fun askImagePrompt(raw: String) {
        val cleaned = raw.replace("ارسملي", "").replace("ارسم", "").replace("اعمل صورة", "")
            .replace("صورة", "").trim()
        if (cleaned.length >= 3) { generateImage(cleaned); return }
        val field = EditText(this).apply { hint = "عاوز صورة ايه؟ زي: قطة لابسة نضارة"; textSize = 18f }
        AlertDialog.Builder(this).setTitle("ارسملي صورة").setView(field)
            .setPositiveButton("ارسم") { _, _ ->
                val prompt = field.text.toString().trim()
                if (prompt.isNotEmpty()) generateImage(prompt)
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun translateToEnglish(text: String): String {
        // ترجمة حقيقية مجانية، ولو فشلت نرجع للقاموس المحلي
        try {
            val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=ar&tl=en&dt=t&q=" +
                URLEncoder.encode(text, "UTF-8")
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 10000; conn.readTimeout = 10000
            conn.setRequestProperty("User-Agent", "Mozilla/5.0")
            val body = conn.inputStream.bufferedReader().readText()
            val arr = JSONArray(body).getJSONArray(0)
            val sb = StringBuilder()
            for (i in 0 until arr.length()) sb.append(arr.getJSONArray(i).optString(0))
            val en = sb.toString().trim()
            if (en.isNotBlank() && en.none { it in '\u0600'..'\u06FF' }) {
                val lower = en.lowercase()
                val guard = if (lower.contains("cat")) ", a real domestic cat animal, full body, no people, no human, no anime" else ""
                return "$en$guard, detailed, high quality, no text, no watermark"
            }
        } catch (e: Exception) { }
        return Brain.imagePromptEnglish(text)
    }

    private fun generateImage(prompt: String) {
        say("برسمهالك دلوقتي، ثواني…", speak = false, mood = Mood.THINKING)
        Thread {
            val english = translateToEnglish(prompt)
            var bmp: android.graphics.Bitmap? = null
            var lastError = ""
            for (attempt in 1..3) {
                try {
                    val seed = (System.currentTimeMillis() % 100000).toInt() + attempt
                    val url = "https://image.pollinations.ai/prompt/" +
                        URLEncoder.encode(english, "UTF-8") + "?width=768&height=768&seed=$seed"
                    val conn = URL(url).openConnection() as HttpURLConnection
                    conn.connectTimeout = 20000; conn.readTimeout = 90000
                    conn.instanceFollowRedirects = true
                    conn.setRequestProperty("User-Agent", "Mozilla/5.0")
                    conn.setRequestProperty("Referer", "https://pollinations.ai/")
                    val code = conn.responseCode
                    if (code !in 200..299) { lastError = "HTTP $code"; Thread.sleep(4000); continue }
                    val bytes = conn.inputStream.readBytes()
                    bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp != null) break
                } catch (e: Exception) { lastError = e.message ?: ""; Thread.sleep(3000) }
            }
            val result = bmp
            handler.post {
                if (result == null) say("خدمة الرسم مشغولة دلوقتي، استنى دقيقة وجرّب تاني وهتطلع الصورة صح.")
                else {
                    val iv = ImageView(this).apply {
                        setImageBitmap(result); adjustViewBounds = true
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    AlertDialog.Builder(this).setTitle(prompt).setView(iv)
                        .setPositiveButton("تمام", null).show()
                    say("خلصت الصورة، شوفها قدامك.", mood = Mood.HAPPY)
                }
            }
        }.start()
    }

    private fun pickImage() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }
        try { startActivityForResult(intent, 41) } catch (e: Exception) { say("مش قادر أفتح الصور دلوقتي.") }
    }

    private fun pickVideo() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "video/*" }
        try { startActivityForResult(intent, 42) } catch (e: Exception) { say("مش قادر أفتح الفيديوهات دلوقتي.") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        if (requestCode == 41) {
            val iv = ImageView(this).apply {
                setImageURI(uri); adjustViewBounds = true
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            AlertDialog.Builder(this).setTitle("الصورة").setView(iv)
                .setPositiveButton("تمام", null).show()
            say("دي صورتك، معروضة جوه البرنامج.", mood = Mood.HAPPY)
        } else if (requestCode == 42) {
            val vv = VideoView(this)
            vv.setVideoURI(uri)
            vv.setMediaController(MediaController(this).apply { setAnchorView(vv) })
            val dialog = AlertDialog.Builder(this).setTitle("الفيديو").setView(vv)
                .setPositiveButton("اقفل") { _, _ -> vv.stopPlayback() }.create()
            dialog.setOnShowListener { vv.start() }
            dialog.show()
            say("بشغلك الفيديو جوه البرنامج.", mood = Mood.HAPPY)
        }
    }

    // ---------- التحديث من جوه البرنامج ----------
    private fun checkUpdate() {
        fetchJson(
            "https://api.github.com/repos/eslamfifty40-byte/Sahbak/releases/latest",
            { json ->
                val tag = json.optString("tag_name")
                if (tag.isNotEmpty() && Brain.versionNewer(tag, versionName)) {
                    var apkUrl = ""
                    val assets = json.optJSONArray("assets") ?: JSONArray()
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        if (a.optString("name").endsWith(".apk")) apkUrl = a.optString("browser_download_url")
                    }
                    if (apkUrl.isNotEmpty() && !updateShown) {
                        updateShown = true
                        AlertDialog.Builder(this)
                            .setTitle("يوجد تحديث جديد $tag")
                            .setMessage("في نسخة أحدث من رفيق. حدّث دلوقتي من جوه البرنامج؟")
                            .setPositiveButton("حدّث دلوقتي") { _, _ -> downloadUpdate(apkUrl) }
                            .setCancelable(false)
                            .show()
                    }
                }
            },
            { }
        )
    }

    private fun downloadUpdate(url: String) {
        say("بحمّل التحديث من جوه البرنامج…", speak = false, mood = Mood.THINKING)
        Thread {
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000; conn.readTimeout = 60000
                conn.instanceFollowRedirects = true
                val total = conn.contentLength.toLong()
                val file = File(cacheDir, "Rafiq-update.apk")
                conn.inputStream.use { inputStream ->
                    file.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val read = inputStream.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            done += read
                            if (total > 0) {
                                val pct = (done * 100 / total).toInt()
                                handler.post { statusLine.text = "بيحمّل التحديث: $pct%" }
                            }
                        }
                    }
                }
                handler.post {
                    say("التحديث اتحمّل، دوس تثبيت وهيكمل على طول.")
                    val uri = FileProvider.getUriForFile(this, "com.eslam.sahbak.fileprovider", file)
                    val install = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    try { startActivity(install) } catch (e: Exception) {
                        say("مش قادر أفتح التثبيت، جرّب تاني.")
                    }
                }
            } catch (e: Exception) {
                handler.post { say("التحديث مكملش، اتأكد من النت وجرّب تاني.") }
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        refreshGreeting()
        refreshRemindersCard()
        checkUpdate()
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.stop(); tts?.shutdown()
        super.onDestroy()
    }
}
