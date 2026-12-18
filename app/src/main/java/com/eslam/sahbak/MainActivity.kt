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
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.ImageView
import android.widget.ArrayAdapter
import android.widget.ListView
import android.text.Editable
import android.text.TextWatcher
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
    private lateinit var drawer: LinearLayout
    private lateinit var scrim: View
    private var currentChatId: Long = 0
    private var recording = true
    private val lang: String get() = prefs.getString("app_lang", "ar") ?: "ar"
    private fun t(ar: String, en: String) = if (lang == "en") en else ar

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var voiceOn = true
    private var pendingSpeech: String? = null
    private var updateShown = false
    private var recognizer: SpeechRecognizer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("sahbak", MODE_PRIVATE) }
    private val versionName = "1.0.18"
    private val OTP_URL = "https://wqfoeyxwofkabcpdvzzb.supabase.co/functions/v1/raseel-otp"
    private var uiReady = false
    private var callMode = false
    private var captionView: TextView? = null
    private var ccOn = true
    private var videoCharacter: CharacterView? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int = 16): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    // مظهر داكن أزرق افتراضي، وقابل للتبديل من الإعدادات
    private fun isDark() = prefs.getBoolean("dark_mode", true)
    private fun bgColor() = if (isDark()) Color.rgb(4, 24, 56) else cream
    private fun cardColor() = if (isDark()) Color.rgb(10, 44, 92) else Color.WHITE
    private fun mainText() = if (isDark()) Color.WHITE else ink
    private fun subText() = if (isDark()) Color.rgb(170, 205, 240) else Color.GRAY
    private fun fontScale() = prefs.getFloat("font_scale", 1f)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        voiceOn = prefs.getBoolean("voice_on", true)
        tts = TextToSpeech(this, this)
        if (!prefs.getBoolean("logged_in", false) || !prefs.getBoolean("verified", false)) { showLoginGate(); checkUpdate(); return }
        startMain()
    }

    private fun startMain() {
        buildUi()
        uiReady = true
        requestPermissionsIfNeeded()
        refreshGreeting()
        refreshRemindersCard()
        fetchTemperatureChip()
        loadCurrentChat()
        if (chatBox.childCount == 0) {
            val name = prefs.getString("name", null)
            val hello = if (name != null) "أهلًا بيك يا $name، أنا رفيق. قولّي أقدر أساعدك في ايه؟"
                else "أهلًا بيك، أنا رفيق. قولّي اسمك الأول، وبعدين اطلب اللي انت عاوزه."
            say(hello, speak = false)
        }
        checkUpdate()
        handleWakeIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (prefs.getBoolean("logged_in", false) && prefs.getBoolean("verified", false)) handleWakeIntent(intent)
    }

    private fun handleWakeIntent(intent: Intent?) {
        val command = intent?.getStringExtra("voice_command")
        if (!command.isNullOrBlank()) {
            handler.postDelayed({ handle(command) }, 600)
        } else if (intent?.getBooleanExtra("start_listening", false) == true) {
            handler.postDelayed({
                say("أيوه، أنا سامعك. قول طلبك.", speak = true)
                handler.postDelayed({ startListening() }, 1400)
            }, 500)
        }
    }

    private fun toggleWake(on: Boolean) {
        if (on) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 7)
                say("وافق على الميكروفون الأول، وبعدين شغّل النداء من القائمة تاني.", speak = false)
                return
            }
            ensureReminderPermissions()
            prefs.edit().putBoolean("wake_on", true).apply()
            val svc = Intent(this, WakeService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc) else startService(svc)
                say("شغّلت النداء. هتلاقي إشعار ظاهر إن رفيق بيسمع، وقول «يا رفيق» وبعدها طلبك. " +
                    "دي مش بصمة صوت أمنية، ولو الشاشة مقفولة تمامًا أندرويد ممكن يوقف السمع على بعض الأجهزة.")
            } catch (e: Exception) {
                prefs.edit().putBoolean("wake_on", false).apply()
                say("مش قادر أشغّل النداء دلوقتي، جرّب تاني.", speak = false)
            }
        } else {
            prefs.edit().putBoolean("wake_on", false).apply()
            try { stopService(Intent(this, WakeService::class.java)) } catch (e: Exception) { }
            say("قفلت النداء الصوتي.", speak = false)
        }
    }

    private var pendingCallName: String? = null

    private fun callContact(name: String) {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            pendingCallName = name
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 21)
            say("وافق على إذن جهات الاتصال الأول، وبعدين قولّي اتصل بمين تاني.", speak = false)
            return
        }
        var foundName: String? = null
        var foundNumber: String? = null
        try {
            val cursor = contentResolver.query(
                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER
                ), null, null, null
            )
            cursor?.use {
                while (it.moveToNext()) {
                    val display = it.getString(0) ?: continue
                    if (Brain.normalize(display).contains(Brain.normalize(name))) {
                        foundName = display; foundNumber = it.getString(1); break
                    }
                }
            }
        } catch (e: Exception) { }
        if (foundName == null || foundNumber.isNullOrBlank()) {
            say("مش لاقي جهة اتصال اسمها «$name» على موبايلك. اتأكد من الاسم وقولّي تاني.")
            return
        }
        val targetName = foundName!!
        val targetNumber = foundNumber!!
        AlertDialog.Builder(this)
            .setTitle("اتصل بـ$targetName؟")
            .setMessage("الرقم: $targetNumber\nأتصل دلوقتي؟")
            .setPositiveButton("اتصل") { _, _ -> placeCall(targetName, targetNumber) }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun placeCall(name: String, number: String) {
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            try {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
                say("فتحتلك رقم $name، دوس اتصال بنفسك عشان إذن الاتصال مش مفعّل.")
            } catch (e: Exception) { say("مش قادر أفتح الاتصال دلوقتي.", speak = false) }
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), 22)
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")))
            say("بتصل بـ$name دلوقتي.")
        } catch (e: Exception) { say("الاتصال مكملش، جرّب تاني.", speak = false) }
    }

    // ---------- الواجهة: شاشة نضيفة + قائمة ☰ جانبية ----------
    private fun buildUi() {
        val frame = FrameLayout(this).apply {
            setBackgroundColor(bgColor())
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        // تصميم مرجعي بهوية رفيق: هيدر أزرق غامق (روبوت + رفيق مساعدك الذكي دائمًا + ترس)
        // و☰ على الحرف شمال، وكارت ترحيب تحته فيه الطقس — بدون فقدان أي وظيفة
        val navy = Color.rgb(6, 52, 110)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.rgb(4, 42, 92), Color.rgb(10, 92, 168)))
        }
        character = CharacterView(this).apply { background = rounded(Color.WHITE, 14) }
        topBar.addView(character, LinearLayout.LayoutParams(dp(54), dp(54)))
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(8), 0)
        }
        titleCol.addView(TextView(this).apply {
            text = t("رفيق", "Rafiq")
            textSize = 21f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }, LinearLayout.LayoutParams(-1, -2))
        titleCol.addView(TextView(this).apply {
            text = t("مساعدك الذكي دائمًا", "Your smart assistant, always")
            textSize = 13f; setTextColor(Color.rgb(190, 220, 248))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(-1, -2))
        statusLine = TextView(this).apply {
            text = t("أنا سامعك", "I'm listening")
            textSize = 12f; setTextColor(Color.rgb(140, 220, 190))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        titleCol.addView(statusLine, LinearLayout.LayoutParams(-1, -2))
        topBar.addView(titleCol, LinearLayout.LayoutParams(0, -2, 1f))
        fun headerBtn(label: String, desc: String, action: () -> Unit) {
            topBar.addView(Button(this).apply {
                text = label; textSize = 17f; setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                background = rounded(Color.argb(70, 255, 255, 255), 14)
                contentDescription = desc
                setOnClickListener { action() }
            }, LinearLayout.LayoutParams(dp(42), dp(44)).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        headerBtn("📹", t("مكالمة فيديو مع رفيق", "Video call with Rafiq")) { showVideoCall() }
        headerBtn("⚙", t("إعدادات الصوت", "Voice settings")) { showVoiceSettings() }
        // الثلاث شرط على الحرف شمال
        headerBtn("☰", t("القائمة", "Menu")) { openDrawer() }
        root.addView(topBar)

        // كارت الترحيب: صباح الخير يا <الاسم> + طقس القاهرة
        val welcomeCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(cardColor(), 20)
            elevation = dp(2).toFloat()
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        greeting = TextView(this).apply {
            setTextColor(if (isDark()) Color.WHITE else navy); typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setAutoSizeTextTypeUniformWithConfiguration(13, 20, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        welcomeCard.addView(greeting, LinearLayout.LayoutParams(0, -2, 1f))
        tempChip = TextView(this).apply {
            text = t("القاهرة …", "Cairo …")
            textSize = 14f; setTextColor(green); typeface = Typeface.DEFAULT_BOLD
            background = rounded(Color.rgb(234, 246, 255), 18)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            maxLines = 1
        }
        welcomeCard.addView(tempChip, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) })
        root.addView(welcomeCard, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(dp(14), dp(12), dp(14), dp(6))
        })

        replyCard = TextView(this).apply {
            textSize = 17f; setTextColor(ink)
            background = rounded(Color.WHITE, 16)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setLineSpacing(0f, 1.3f)
        }
        val contentBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        remindersCard = TextView(this).apply {
            textSize = 16f; setTextColor(if (isDark()) Color.rgb(140, 240, 210) else green)
            background = rounded(if (isDark()) Color.rgb(8, 60, 70) else Color.rgb(232, 243, 238), 16)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            setOnClickListener { showReminders() }
        }
        contentBox.addView(remindersCard, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(dp(14), dp(2), dp(14), dp(4))
        })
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

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(12), dp(4))
        }
        input = EditText(this).apply {
            hint = t("اكتب هنا… زي: فكرني بعد ١٠ دقايق اشرب ميه", "Type here… e.g. remind me in 10 minutes")
            textSize = 18f * fontScale()
            setTextColor(mainText()); setHintTextColor(subText())
            background = rounded(cardColor(), 26)
            setPadding(dp(18), dp(14), dp(18), dp(14))
            minLines = 2
            maxLines = 5
            gravity = Gravity.TOP or Gravity.START
            setOnFocusChangeListener { _, has ->
                if (has) chatScroll.postDelayed({ chatScroll.fullScroll(View.FOCUS_DOWN) }, 350)
            }
        }
        inputRow.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        inputRow.addView(Button(this).apply {
            text = "🎤"; textSize = 19f; setTextColor(Color.WHITE)
            contentDescription = t("اتكلم", "Talk")
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(orange, 26)
            setOnClickListener { startListening() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(6) })
        inputRow.addView(Button(this).apply {
            text = "➤"; textSize = 19f; setTextColor(Color.WHITE)
            contentDescription = t("ابعت", "Send")
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(green, 26)
            setOnClickListener {
                val txt = input.text.toString().trim()
                if (txt.isNotEmpty()) { input.setText(""); handle(txt) }
            }
        }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(6) })
        root.addView(inputRow)

        root.addView(TextView(this).apply {
            text = t("رفيق — الإصدار $versionName", "Rafiq — version $versionName")
            textSize = 12f; setTextColor(Color.GRAY); gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(4))
        })
        // شريط سفلي: الرئيسية / السجل / الأمان / المزيد
        val bottomNav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(if (isDark()) Color.rgb(6, 34, 74) else Color.WHITE)
            elevation = dp(6).toFloat()
            setPadding(dp(6), dp(6), dp(6), dp(8))
        }
        fun navItem(icon: String, label: String, active: Boolean, action: () -> Unit) {
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, dp(2))
                if (active) background = rounded(if (isDark()) Color.rgb(12, 70, 140) else Color.rgb(234, 246, 255), 16)
                contentDescription = label
                setOnClickListener { action() }
            }
            col.addView(TextView(this).apply {
                text = icon; textSize = 20f; gravity = Gravity.CENTER
            })
            col.addView(TextView(this).apply {
                text = label; textSize = 13f; gravity = Gravity.CENTER
                setTextColor(if (active) Color.rgb(0, 200, 255) else subText())
                if (active) typeface = Typeface.DEFAULT_BOLD
            })
            bottomNav.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        }
        navItem("🏠", t("الرئيسية", "Home"), true) {
            closeDrawer(); chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
        }
        navItem("🕘", t("السجل", "History"), false) { openDrawer() }
        navItem("🛡", t("الأمان", "Security"), false) { showProfile() }
        navItem("⋯", t("المزيد", "More"), false) { openDrawer() }
        root.addView(bottomNav)
        frame.addView(root, FrameLayout.LayoutParams(-1, -1))
        // الشاشة تتقلص مع الكيبورد: خانة الكتابة والشات يفضلوا ظاهرين فوقه
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            frame.setOnApplyWindowInsetsListener { v, insets ->
                val ime = insets.getInsets(android.view.WindowInsets.Type.ime()).bottom
                val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                v.setPadding(0, bars.top, 0, maxOf(ime, bars.bottom))
                if (ime > 0) chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
                insets
            }
        }

        // ستارة + قائمة جانبية من اليمين (بداية RTL)
        scrim = View(this).apply {
            setBackgroundColor(Color.argb(120, 0, 0, 0))
            visibility = View.GONE
            setOnClickListener { closeDrawer() }
        }
        frame.addView(scrim, FrameLayout.LayoutParams(-1, -1))
        drawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(if (isDark()) Color.rgb(6, 30, 68) else Color.WHITE)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            visibility = View.GONE
            elevation = dp(8).toFloat()
        }
        val drawerScroll = ScrollView(this).apply { addView(drawer) }
        drawerScroll.visibility = View.GONE
        drawerScroll.setBackgroundColor(if (isDark()) Color.rgb(6, 30, 68) else Color.WHITE)
        drawerScroll.elevation = dp(8).toFloat()
        drawer.tag = drawerScroll
        frame.addView(drawerScroll, FrameLayout.LayoutParams(dp(290), -1, Gravity.START))
        setContentView(frame)
    }

    private fun drawerScrollView(): ScrollView = drawer.tag as ScrollView
    private fun openDrawer() {
        buildDrawer()
        scrim.visibility = View.VISIBLE
        drawer.visibility = View.VISIBLE
        drawerScrollView().visibility = View.VISIBLE
    }
    private fun closeDrawer() {
        scrim.visibility = View.GONE
        drawer.visibility = View.GONE
        drawerScrollView().visibility = View.GONE
    }

    private fun drawerItem(label: String, action: () -> Unit) {
        drawer.addView(Button(this).apply {
            text = label; textSize = 17f; setTextColor(mainText())
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            background = rounded(if (isDark()) Color.rgb(12, 56, 116) else Color.rgb(234, 246, 255), 12)
            setPadding(dp(16), 0, dp(16), 0)
            setOnClickListener { closeDrawer(); action() }
        }, LinearLayout.LayoutParams(-1, dp(52)).apply { setMargins(dp(12), dp(4), dp(12), dp(4)) })
    }

    private fun drawerHeader(text: String) {
        drawer.addView(TextView(this).apply {
            this.text = text; textSize = 15f; setTextColor(green)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(16), dp(16), dp(4))
        })
    }

    private fun buildDrawer() {
        drawer.removeAllViews()
        // رأس القائمة: الصورة والاسم والرقم
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(10))
            setOnClickListener { closeDrawer(); showProfile() }
        }
        val photo = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            val f = File(filesDir, "profile.jpg")
            if (f.exists()) setImageBitmap(BitmapFactory.decodeFile(f.path))
            else setImageResource(R.drawable.rafiq)
        }
        head.addView(photo, LinearLayout.LayoutParams(dp(58), dp(58)))
        val headTexts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        headTexts.addView(TextView(this).apply {
            text = prefs.getString("name", null) ?: t("رفيق", "Rafiq")
            textSize = 19f; setTextColor(ink); typeface = Typeface.DEFAULT_BOLD
        })
        headTexts.addView(TextView(this).apply {
            text = prefs.getString("phone", null) ?: t("الصفحة الشخصية", "Profile")
            textSize = 14f; setTextColor(Color.GRAY)
        })
        head.addView(headTexts)
        drawer.addView(head)

        drawerItem(t("＋ محادثة جديدة", "＋ New chat")) { newChat() }
        drawerHeader(t("محادثاتي", "My chats"))
        val chats = loadChats()
        if (chats.length() == 0) {
            drawer.addView(TextView(this).apply {
                text = t("لسه مفيش محادثات محفوظة", "No saved chats yet")
                textSize = 14f; setTextColor(Color.GRAY); setPadding(dp(16), dp(2), dp(16), dp(6))
            })
        }
        for (i in chats.length() - 1 downTo 0) {
            val c = chats.getJSONObject(i)
            val mark = if (c.optLong("id") == currentChatId) "● " else ""
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(Button(this).apply {
                text = mark + c.optString("title", t("محادثة", "Chat"))
                textSize = 16f; setTextColor(ink)
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                background = rounded(Color.rgb(234, 246, 255), 12)
                setPadding(dp(14), 0, dp(10), 0)
                maxLines = 1
                setOnClickListener { closeDrawer(); openChat(c.optLong("id")) }
            }, LinearLayout.LayoutParams(0, dp(50), 1f))
            row.addView(Button(this).apply {
                text = "🗑"; textSize = 17f
                background = rounded(Color.rgb(255, 235, 235), 12)
                contentDescription = t("امسح المحادثة", "Delete chat")
                setOnClickListener { confirmDeleteChat(c.optLong("id"), c.optString("title", t("محادثة", "Chat"))) }
            }, LinearLayout.LayoutParams(dp(52), dp(50)).apply { marginStart = dp(6) })
            drawer.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
                setMargins(dp(12), dp(4), dp(12), dp(4))
            })
        }
        if (chats.length() > 0) {
            drawerItem(t("🗑 مسح كل المحادثات", "🗑 Delete all chats")) { confirmDeleteAllChats() }
        }

        drawerHeader(t("الأدوات", "Tools"))
        drawerItem(t("اتكلم", "Talk")) { startListening() }
        drawerItem(if (callMode) t("📞 اقفل المكالمة الصوتية", "📞 End voice call") else t("📞 مكالمة صوتية مع رفيق", "📞 Voice call with Rafiq")) { toggleCallMode() }
        drawerItem(t("📹 مكالمة فيديو مع رفيق", "📹 Video call with Rafiq")) { showVideoCall() }
        drawerItem(t("الصلاة", "Prayer times")) { handle("مواقيت الصلاة") }
        drawerItem(t("الطقس", "Weather")) { handle("الطقس") }
        drawerItem(t("الدولار", "Dollar rate")) { handle("سعر الدولار") }
        drawerItem(t("حاسبة", "Calculator")) { showCalculator() }
        drawerItem(t("ملاحظات", "Notes")) { showNotes() }
        drawerItem(t("صحة", "Health")) { startActivity(Intent(this, HealthActivity::class.java)) }
        drawerItem(t("صور", "Images")) { showImages() }
        drawerItem(t("فيديو", "Video")) { pickVideo() }
        drawerItem(t("🎬 مونتاج صور وفيديو", "🎬 Photo & video montage")) { showMontage() }
        drawerItem(t("التذكيرات", "Reminders")) { showReminders() }

        drawerHeader(t("الملف الشخصي", "Profile"))
        drawerItem(t("👤 الملف الشخصي", "👤 Profile")) { showProfile() }
        drawerHeader(t("الإعدادات", "Settings"))
        drawerItem(t("⚙ الإعدادات", "⚙ Settings")) { showSettings() }
        drawerItem(t("إعدادات الصوت", "Voice settings")) { showVoiceSettings() }
        drawerItem(t("🔊 تجربة الصوت", "🔊 Test voice")) { testVoice() }
        drawerItem(if (voiceOn) t("الصوت: شغال", "Sound: on") else t("الصوت: ساكت", "Sound: off")) {
            voiceOn = !voiceOn
            prefs.edit().putBoolean("voice_on", voiceOn).apply()
            if (!voiceOn) tts?.stop()
            say(if (voiceOn) "الصوت بقى شغال." else "الصوت بقى ساكت.", speak = false)
        }
        drawerHeader(t("الأدوات الذكية", "Smart tools"))
        drawerItem(t("🧰 الأدوات الذكية", "🧰 Smart tools")) { showSmartTools() }
        drawerHeader(t("الذكاء الاصطناعي", "AI"))
        drawerItem(t("🤖 رفيق AI Agent — النماذج والإبداعات", "🤖 Rafiq AI Agent — models & creations")) { showModels() }
        drawerHeader(t("اللغة والمظهر", "Language & appearance"))
        drawerItem(t("لغة التطبيق", "App language")) { showLanguage() }
        drawerItem(if (isDark()) t("🌙 الوضع الليلي: شغال", "🌙 Dark mode: on") else t("☀ الوضع الليلي: مقفول", "☀ Dark mode: off")) {
            prefs.edit().putBoolean("dark_mode", !isDark()).apply(); recreate()
        }
        drawerHeader(t("الإشعارات", "Notifications"))
        drawerItem(t("🔔 إعدادات الإشعارات", "🔔 Notification settings")) { openNotificationSettings() }
        val wakeOn = prefs.getBoolean("wake_on", false)
        drawerItem(if (wakeOn) t("النداء «يا رفيق»: شغال", "Wake word: on") else t("النداء «يا رفيق»: مقفول", "Wake word: off")) {
            toggleWake(!wakeOn)
        }
        drawerHeader(t("حول والمساعدة", "About & help"))
        drawerItem(t("ℹ حول رفيق", "ℹ About Rafiq")) { showAbout() }
        drawerItem(t("❓ المساعدة", "❓ Help")) { showHelp() }
        drawerItem(t("تسجيل الخروج", "Log out")) { logout() }
        drawer.addView(TextView(this).apply {
            text = t("رفيق — الإصدار $versionName", "Rafiq — version $versionName")
            textSize = 13f; setTextColor(Color.GRAY); gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(18))
        })
    }

    // ---------- محادثات متعددة محفوظة ----------
    private fun loadChats(): JSONArray = try {
        JSONArray(prefs.getString("chats", "[]"))
    } catch (e: Exception) { JSONArray() }

    private fun saveChats(chats: JSONArray) {
        prefs.edit().putString("chats", chats.toString()).apply()
    }

    private fun ensureChat(): JSONObject {
        val chats = loadChats()
        for (i in 0 until chats.length()) {
            val c = chats.getJSONObject(i)
            if (c.optLong("id") == currentChatId) return c
        }
        val c = JSONObject().put("id", System.currentTimeMillis())
            .put("title", t("محادثة جديدة", "New chat")).put("msgs", JSONArray())
        chats.put(c)
        currentChatId = c.optLong("id")
        prefs.edit().putLong("current_chat", currentChatId).apply()
        saveChats(chats)
        return c
    }

    private fun recordMessage(text: String, mine: Boolean) {
        if (!recording) return
        ensureChat()
        val chats = loadChats()
        for (i in 0 until chats.length()) {
            val c = chats.getJSONObject(i)
            if (c.optLong("id") == currentChatId) {
                c.getJSONArray("msgs").put(JSONObject().put("t", text).put("mine", mine))
                if (mine && c.optString("title") in listOf("محادثة جديدة", "New chat")) {
                    c.put("title", Brain.chatTitle(text))
                }
                break
            }
        }
        saveChats(chats)
    }

    private fun renderChat(c: JSONObject) {
        recording = false
        chatBox.removeAllViews()
        val msgs = c.optJSONArray("msgs") ?: JSONArray()
        var lastReply = ""
        for (i in 0 until msgs.length()) {
            val m = msgs.getJSONObject(i)
            bubble(m.optString("t"), m.optBoolean("mine"))
            if (!m.optBoolean("mine")) lastReply = m.optString("t")
        }
        if (lastReply.isNotEmpty()) replyCard.text = lastReply
        recording = true
    }

    private fun loadCurrentChat() {
        currentChatId = prefs.getLong("current_chat", 0)
        val chats = loadChats()
        for (i in 0 until chats.length()) {
            val c = chats.getJSONObject(i)
            if (c.optLong("id") == currentChatId) { renderChat(c); return }
        }
        currentChatId = 0
        ensureChat()
    }

    private fun openChat(id: Long) {
        val chats = loadChats()
        for (i in 0 until chats.length()) {
            val c = chats.getJSONObject(i)
            if (c.optLong("id") == id) {
                currentChatId = id
                prefs.edit().putLong("current_chat", id).apply()
                renderChat(c)
                setMood(Mood.IDLE, t("أنا سامعك", "I'm listening"))
                return
            }
        }
    }

    private fun confirmDeleteChat(id: Long, title: String) {
        AlertDialog.Builder(this)
            .setTitle(t("امسح المحادثة دي؟", "Delete this chat?"))
            .setMessage(t("«$title» هتتمسح ومش هترجع.", "“$title” will be deleted permanently."))
            .setPositiveButton(t("امسح", "Delete")) { _, _ -> deleteChat(id) }
            .setNegativeButton(t("إلغاء", "Cancel"), null)
            .show()
    }

    private fun deleteChat(id: Long) {
        val chats = loadChats()
        val kept = JSONArray()
        for (i in 0 until chats.length()) {
            val c = chats.getJSONObject(i)
            if (c.optLong("id") != id) kept.put(c)
        }
        saveChats(kept)
        if (id == currentChatId) {
            currentChatId = 0
            chatBox.removeAllViews()
            if (kept.length() > 0) openChat(kept.getJSONObject(kept.length() - 1).optLong("id"))
            else { ensureChat(); say(t("مسحت المحادثة، وبدأنا محادثة جديدة.", "Chat deleted; started a new one."), speak = false) }
        }
        buildDrawer()
    }

    private fun confirmDeleteAllChats() {
        AlertDialog.Builder(this)
            .setTitle(t("مسح كل المحادثات؟", "Delete all chats?"))
            .setMessage(t("كل محادثاتك المحفوظة هتتمسح ومش هترجع. التذكيرات واسمك ورقمك مش هيتمسحوا.",
                "All saved chats will be deleted permanently. Reminders, name and number stay."))
            .setPositiveButton(t("امسح الكل", "Delete all")) { _, _ ->
                saveChats(JSONArray())
                currentChatId = 0
                chatBox.removeAllViews()
                ensureChat()
                buildDrawer()
                closeDrawer()
                say(t("مسحت كل المحادثات، وبدأنا من جديد.", "All chats deleted; fresh start."), speak = false)
            }
            .setNegativeButton(t("إلغاء", "Cancel"), null)
            .show()
    }

    // ---------- تسجيل الدخول والصفحة الشخصية واللغة ----------

    /** شاشة تسجيل دخول/إنشاء حساب: رقم + كل البلاد، كود على تليجرام من بوت رسيل، جلسة ثابتة. */
    private fun showLoginGate() {
        var country = Countries.byIso(prefs.getString("country_iso", "EG"))
        var pendingPhone: String? = null
        var startUrl: String? = null
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(cream)
            setPadding(dp(28), dp(36), dp(28), dp(28))
        }
        root.addView(ImageView(this).apply {
            setImageResource(R.drawable.rafiq)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(dp(140), dp(140)))
        root.addView(TextView(this).apply {
            text = t("أهلًا بيك في رفيق", "Welcome to Rafiq")
            textSize = 26f; setTextColor(ink); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(4))
        })
        root.addView(TextView(this).apply {
            text = t("سجّل دخولك أو اعمل حساب جديد برقم موبايلك، والكود هيوصلك على تليجرام",
                "Log in or create an account; the code arrives on Telegram")
            textSize = 16f; setTextColor(Color.GRAY); gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(16))
        })
        val totalMsgs = loadChats().let { chats ->
            var n = 0
            for (i in 0 until chats.length()) n += chats.getJSONObject(i).optJSONArray("msgs")?.length() ?: 0
            n
        }
        val (level, levelName) = Brain.levelFor(totalMsgs)
        box.addView(TextView(this).apply {
            text = t("المعرّف: ${Brain.profileId(prefs.getString("phone", null))}\nالمستوى $level — $levelName ($totalMsgs رسالة حقيقية)",
                "ID: ${Brain.profileId(prefs.getString("phone", null))}\nLevel $level — $levelName ($totalMsgs real messages)")
            textSize = 16f; gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(10))
        })
        val nameField = EditText(this).apply {
            hint = t("اسمك", "Your name"); textSize = 18f
            background = rounded(Color.WHITE, 14); setPadding(dp(16), dp(14), dp(16), dp(14))
            setText(prefs.getString("name", "") ?: "")
        }
        root.addView(nameField, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(6), 0, dp(6)) })
        val countryBtn = Button(this).apply {
            textSize = 17f; setTextColor(ink)
            background = rounded(Color.WHITE, 14)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
        }
        fun refreshCountry() {
            countryBtn.text = (if (lang == "en") country.nameEn else country.nameAr) +
                "  ${country.dial}  ▾"
        }
        refreshCountry()
        countryBtn.setOnClickListener {
            showCountryPicker(country) { picked ->
                country = picked
                prefs.edit().putString("country_iso", picked.iso).apply()
                refreshCountry()
            }
        }
        root.addView(countryBtn, LinearLayout.LayoutParams(-1, dp(56)).apply { setMargins(0, dp(6), 0, dp(6)) })
        val phoneField = EditText(this).apply {
            hint = t("رقم الموبايل بدون كود الدولة", "Mobile number without country code")
            textSize = 18f; inputType = android.text.InputType.TYPE_CLASS_PHONE
            background = rounded(Color.WHITE, 14); setPadding(dp(16), dp(14), dp(16), dp(14))
            val saved = prefs.getString("phone", "") ?: ""
            setText(if (saved.startsWith(country.dial)) saved.removePrefix(country.dial) else saved)
        }
        root.addView(phoneField, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(6), 0, dp(6)) })
        val status = TextView(this).apply {
            textSize = 15f; setTextColor(green); gravity = Gravity.CENTER
            setLineSpacing(0f, 1.3f)
        }
        root.addView(status)
        val codeField = EditText(this).apply {
            hint = t("كود التحقق (6 أرقام)", "Verification code (6 digits)")
            textSize = 20f; gravity = Gravity.CENTER
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            background = rounded(Color.WHITE, 14); setPadding(dp(16), dp(14), dp(16), dp(14))
            visibility = View.GONE
        }
        root.addView(codeField, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(10), 0, dp(6)) })
        val verifyBtn = Button(this).apply {
            text = t("تأكيد الكود ودخول", "Verify code and enter")
            textSize = 19f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            background = rounded(green, 16)
            visibility = View.GONE
        }
        root.addView(verifyBtn, LinearLayout.LayoutParams(-1, dp(60)).apply { setMargins(0, dp(8), 0, dp(8)) })
        val openBotBtn = Button(this).apply {
            text = t("افتح بوت رسيل على تليجرام وابعت «ابدأ»", "Open the Raseel bot on Telegram and send Start")
            textSize = 17f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            background = rounded(orange, 26)
            visibility = View.GONE
            setOnClickListener {
                val url = startUrl ?: "https://t.me/MqaswBot"
                val token = url.substringAfter("start=", "")
                // بدائل فتح تليجرام: رابط التطبيق المباشر، ثم t.me، ثم أي متصفح
                val candidates = mutableListOf<String>()
                if (token.isNotEmpty() && token != url)
                    candidates.add("tg://resolve?domain=MqaswBot&start=$token")
                else candidates.add("tg://resolve?domain=MqaswBot")
                candidates.add(url)
                candidates.add("https://telegram.me/MqaswBot" +
                    if (token.isNotEmpty() && token != url) "?start=$token" else "")
                var opened = false
                for (c in candidates) {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        opened = true; break
                    } catch (e: Exception) { }
                }
                if (!opened) {
                    status.setTextColor(Color.rgb(200, 40, 40))
                    status.text = t(
                        "مش قادر أفتح تليجرام من هنا. افتح تليجرام بنفسك ودوّر على MqaswBot وابعت «ابدأ»، والكود هيوصلك هناك.",
                        "Open Telegram yourself, search MqaswBot and send Start.")
                } else {
                    status.setTextColor(green)
                    status.text = t(
                        "فتحتلك بوت رسيل على تليجرام، دوس Start / ابدأ وهيوصلك الكود هناك. ارجع هنا واكتبه.",
                        "Press Start in the bot, then enter the code here.")
                }
            }
        }
        root.addView(openBotBtn, LinearLayout.LayoutParams(-1, dp(56)).apply { setMargins(0, dp(4), 0, dp(8)) })
        val sendBtn = Button(this).apply {
            text = t("ابعت الكود على تليجرام", "Send the code on Telegram")
            textSize = 19f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            background = rounded(green, 16)
        }
        root.addView(sendBtn, LinearLayout.LayoutParams(-1, dp(60)).apply { setMargins(0, dp(10), 0, dp(10)) })
        sendBtn.setOnClickListener {
            val phone = Countries.toE164(country, phoneField.text.toString())
            if (phone == null) {
                status.setTextColor(Color.rgb(200, 40, 40))
                status.text = t("اكتب رقم موبايل كامل واتأكد من الدولة، وجرّب تاني.", "Enter a full mobile number.")
                return@setOnClickListener
            }
            pendingPhone = phone
            sendBtn.isEnabled = false
            status.setTextColor(green)
            status.text = t("ثانية واحدة، بجهّز الكود…", "Preparing your code…")
            postJson(OTP_URL, JSONObject().put("action", "tg_prepare").put("phone", phone),
                { json ->
                    sendBtn.isEnabled = true
                    startUrl = json.optString("start_url").ifEmpty { null }
                    codeField.visibility = View.VISIBLE
                    verifyBtn.visibility = View.VISIBLE
                    openBotBtn.visibility = View.VISIBLE
                    sendBtn.text = t("ابعت كود جديد", "Send a new code")
                    status.text = t(
                        "دوس الزرار البرتقاني، هيفتح بوت رسيل على تليجرام، دوس Start / ابدأ وهيوصلك الكود هناك. ارجع هنا واكتبه. الكود صالح 10 دقايق.",
                        "Tap the orange button, press Start in the bot, then enter the code here. Valid 10 minutes.")
                    openBotBtn.performClick()
                },
                { err ->
                    sendBtn.isEnabled = true
                    status.setTextColor(Color.rgb(200, 40, 40))
                    status.text = when (err) {
                        "rate_limited" -> t("استنى دقيقة قبل ما تطلب كود جديد.", "Wait a minute before requesting a new code.")
                        "invalid_phone" -> t("الرقم مش مظبوط، راجعه وجرّب تاني.", "Check the number and try again.")
                        else -> t("مش قادر أوصل للسيرفر دلوقتي، اتأكد من النت وجرّب تاني.", "Could not reach the server.")
                    }
                })
        }
        verifyBtn.setOnClickListener {
            val phone = pendingPhone ?: Countries.toE164(country, phoneField.text.toString())
            val code = codeField.text.toString().trim().filter { it.isDigit() }
            if (phone == null || code.length != 6) {
                status.setTextColor(Color.rgb(200, 40, 40))
                status.text = t("اكتب الكود 6 أرقام زي ما وصلك على تليجرام.", "Enter the 6-digit code.")
                return@setOnClickListener
            }
            verifyBtn.isEnabled = false
            status.setTextColor(green)
            status.text = t("ثانية واحدة، بتأكد من الكود…", "Verifying…")
            val nm = nameField.text.toString().trim()
            postJson(OTP_URL,
                JSONObject().put("action", "verify").put("phone", phone)
                    .put("code", code).put("name", nm),
                { json ->
                    prefs.edit()
                        .putString("phone", phone)
                        .putString("country_iso", country.iso)
                        .apply { if (nm.isNotEmpty()) putString("name", nm) }
                        .putString("session_token", json.optString("session_token"))
                        .putString("own_code", json.optString("own_code"))
                        .putBoolean("logged_in", true)
                        .putBoolean("verified", true)
                        .apply()
                    startMain()
                },
                { err ->
                    verifyBtn.isEnabled = true
                    status.setTextColor(Color.rgb(200, 40, 40))
                    status.text = when (err) {
                        "wrong_code" -> t("الكود غلط، راجعه من تليجرام وجرّب تاني.", "Wrong code.")
                        "code_expired" -> t("الكود انتهى، دوس «ابعت كود جديد».", "Code expired; request a new one.")
                        "too_many_attempts" -> t("محاولات كتير، استنى واطلب كود جديد.", "Too many attempts.")
                        else -> t("مش قادر أوصل للسيرفر دلوقتي، اتأكد من النت وجرّب تاني.", "Could not reach the server.")
                    }
                })
        }
        root.addView(TextView(this).apply {
            text = t("الكود بيوصلك من بوت رسيل على تليجرام، والبرنامج مجاني تماماً ومحدش هيطلب منك فلوس. جلستك هتفضل ثابتة ومش هتخرج غير لو دوست تسجيل خروج بنفسك.",
                "The code comes from the Raseel bot on Telegram. Rafiq is completely free; your session stays until you log out.")
            textSize = 14f; setTextColor(Color.GRAY); gravity = Gravity.CENTER
            setLineSpacing(0f, 1.3f)
        })
        root.addView(TextView(this).apply {
            text = t("رفيق — الإصدار $versionName", "Rafiq — version $versionName")
            textSize = 13f; setTextColor(Color.GRAY); gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
        })
        setContentView(ScrollView(this).apply { setBackgroundColor(cream); addView(root) })
    }

    private fun showCountryPicker(current: Country, onPick: (Country) -> Unit) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        val search = EditText(this).apply {
            hint = t("دوّر باسم البلد أو الكود… مثال: مصر أو +20", "Search by country or code…")
            textSize = 17f
        }
        box.addView(search)
        var shown = Countries.all
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1,
            shown.map { it.label(lang != "en") }.toMutableList())
        val list = ListView(this).apply { this.adapter = adapter }
        box.addView(list, LinearLayout.LayoutParams(-1, dp(420)))
        val dialog = AlertDialog.Builder(this)
            .setTitle(t("اختار الدولة", "Choose country"))
            .setView(box)
            .setNegativeButton(t("إلغاء", "Cancel"), null)
            .create()
        list.setOnItemClickListener { _, _, pos, _ ->
            onPick(shown[pos]); dialog.dismiss()
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                shown = Countries.search(s?.toString() ?: "")
                adapter.clear()
                adapter.addAll(shown.map { it.label(lang != "en") })
                adapter.notifyDataSetChanged()
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        dialog.show()
        val idx = shown.indexOfFirst { it.iso == current.iso }
        if (idx >= 0) list.setSelection(idx)
    }

    private fun postJson(url: String, body: JSONObject,
                         onOk: (JSONObject) -> Unit, onErr: (String) -> Unit) {
        Thread {
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 15000; conn.readTimeout = 20000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("User-Agent", "Rafiq/$versionName")
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.readText() ?: ""
                val json = try { JSONObject(text) } catch (e: Exception) { JSONObject() }
                handler.post {
                    if (conn.responseCode in 200..299 && json.optBoolean("ok", false)) onOk(json)
                    else onErr(json.optString("error", "server_error"))
                }
            } catch (e: Exception) {
                handler.post { onErr("network") }
            }
        }.start()
    }

    private fun logout() {
        prefs.edit().putBoolean("logged_in", false).putBoolean("verified", false).remove("session_token").apply()
        try { stopService(Intent(this, WakeService::class.java)) } catch (e: Exception) { }
        prefs.edit().putBoolean("wake_on", false).apply()
        recreate()
    }

    private fun showLogin() {
        val phoneField = EditText(this).apply {
            hint = t("رقم موبايلك (مثال: 01xxxxxxxxx)", "Your mobile number")
            textSize = 18f
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            setText(prefs.getString("phone", "") ?: "")
        }
        AlertDialog.Builder(this)
            .setTitle(t("تسجيل الدخول برقم التليفون", "Log in with phone number"))
            .setMessage(t(
                "اكتب رقمك واحفظه هنا، وكود التحقق هيوصلك على تليجرام من بوت رسيل من شاشة تسجيل الدخول.",
                "Save your number here; the verification code will arrive on Telegram from the Rafiq bot once it is ready. Until then your data stays on your phone — no fake login."))
            .setView(phoneField)
            .setPositiveButton(t("احفظ الرقم", "Save number")) { _, _ ->
                val phone = phoneField.text.toString().trim()
                if (phone.length >= 10) {
                    prefs.edit().putString("phone", phone).apply()
                    say("حفظت رقمك يا ${prefs.getString("name", "صاحبي")}، والكود هيوصلك على تليجرام من بوت رسيل.")
                } else say("الرقم قصير، اكتبه كامل وجرّب تاني.", speak = false)
            }
            .setNeutralButton(t("الصفحة الشخصية", "Profile")) { _, _ -> showProfile() }
            .setNegativeButton(t("إلغاء", "Cancel"), null)
            .show()
    }

    private fun showProfile() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(10), dp(20), dp(10))
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val photo = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            val f = File(filesDir, "profile.jpg")
            if (f.exists()) setImageBitmap(BitmapFactory.decodeFile(f.path))
            else setImageResource(R.drawable.rafiq)
            setOnClickListener { pickProfilePhoto() }
        }
        box.addView(photo, LinearLayout.LayoutParams(dp(110), dp(110)))
        box.addView(Button(this).apply {
            text = t("غيّر الصورة", "Change photo"); textSize = 15f
            setTextColor(Color.WHITE); background = rounded(green, 12)
            setOnClickListener { pickProfilePhoto() }
        }, LinearLayout.LayoutParams(-1, dp(46)).apply { setMargins(0, dp(8), 0, dp(8)) })
        val nameField = EditText(this).apply {
            hint = t("اسمك", "Your name"); textSize = 18f
            setText(prefs.getString("name", "") ?: "")
        }
        box.addView(nameField)
        val phoneField = EditText(this).apply {
            hint = t("رقم الموبايل", "Mobile number"); textSize = 18f
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            setText(prefs.getString("phone", "") ?: "")
        }
        box.addView(phoneField)
        AlertDialog.Builder(this)
            .setTitle(t("الصفحة الشخصية", "Profile"))
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton(t("احفظ", "Save")) { _, _ ->
                val nm = nameField.text.toString().trim()
                val ph = phoneField.text.toString().trim()
                prefs.edit().apply {
                    if (nm.isNotEmpty()) putString("name", nm)
                    if (ph.isNotEmpty()) putString("phone", ph)
                }.apply()
                refreshGreeting()
                say("حفظت صفحتك الشخصية${if (nm.isNotEmpty()) " يا $nm" else ""}.")
            }
            .setNegativeButton(t("إلغاء", "Cancel"), null)
            .show()
    }

    private fun pickProfilePhoto() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }
        try { startActivityForResult(intent, 43) } catch (e: Exception) { say("مش قادر أفتح الصور دلوقتي.") }
    }

    private fun openNotificationSettings() {
        try {
            val i = if (Build.VERSION.SDK_INT >= 26)
                Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
            else Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName"))
            startActivity(i)
        } catch (e: Exception) { say("مش قادر أفتح إعدادات الإشعارات دلوقتي.", speak = false) }
    }

    private fun showAbout() {
        AlertDialog.Builder(this)
            .setTitle(t("حول رفيق", "About Rafiq"))
            .setMessage(t("رفيق — مساعدك الذكي دائمًا. الإصدار $versionName.\nبرنامج مجاني تمامًا، محدش يطلب منك فلوس أبدًا.",
                "Rafiq — your smart assistant, always. Version $versionName. Completely free."))
            .setPositiveButton(t("تمام", "OK"), null).show()
    }

    private fun showHelp() {
        AlertDialog.Builder(this)
            .setTitle(t("المساعدة", "Help"))
            .setMessage(t("جرّب تقول: «فكرني بعد ساعة اشرب ميه»، «مواقيت الصلاة»، «ارسملي قطة»، «يا رفيق افتح يوتيوب»، أو افتح الأدوات الذكية من القائمة.",
                "Try: remind me, prayer times, draw a cat, open YouTube, or open Smart tools from the menu."))
            .setPositiveButton(t("تمام", "OK"), null).show()
    }

    private fun showSettings() {
        val items = arrayOf(
            if (isDark()) t("🌙 الوضع الليلي: شغال", "🌙 Dark mode: on") else t("☀ الوضع الليلي: مقفول", "☀ Dark mode: off"),
            t("🌐 اللغة", "🌐 Language"),
            t("🔤 حجم الخط", "🔤 Font size"),
            t("🔔 الإشعارات", "🔔 Notifications"),
            t("🔒 الخصوصية", "🔒 Privacy"),
            t("💾 نسخ احتياطي للمحادثات", "💾 Back up chats"),
            t("⬆ التحديث — الإصدار $versionName", "⬆ Update — version $versionName")
        )
        AlertDialog.Builder(this)
            .setTitle(t("الإعدادات", "Settings"))
            .setItems(items) { _, which ->
                when (which) {
                    0 -> { prefs.edit().putBoolean("dark_mode", !isDark()).apply(); recreate() }
                    1 -> showLanguage()
                    2 -> showFontSize()
                    3 -> openNotificationSettings()
                    4 -> AlertDialog.Builder(this)
                        .setTitle(t("الخصوصية", "Privacy"))
                        .setMessage(t("محادثاتك وتذكيراتك محفوظة على موبايلك. رقمك مش بيظهر لحد، وكود الدخول بيوصلك على تليجرام من بوت رسيل. البرنامج مجاني تمامًا.",
                            "Your chats and reminders stay on your phone. Your number is never shown to anyone. Completely free."))
                        .setPositiveButton(t("تمام", "OK"), null).show()
                    5 -> backupChats()
                    6 -> { updateShown = false; checkUpdate(); say("بدوّر على تحديث جديد دلوقتي.", speak = false) }
                }
            }.show()
    }

    private fun showFontSize() {
        val options = arrayOf(t("صغير", "Small"), t("عادي", "Normal"), t("كبير", "Large"))
        AlertDialog.Builder(this)
            .setTitle(t("حجم الخط", "Font size"))
            .setItems(options) { _, which ->
                prefs.edit().putFloat("font_scale", listOf(0.9f, 1f, 1.18f)[which]).apply()
                recreate()
            }.show()
    }

    private fun backupChats() {
        val text = prefs.getString("chats", "[]") ?: "[]"
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, t("نسخة احتياطية — محادثات رفيق", "Rafiq chats backup"))
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try { startActivity(Intent.createChooser(send, t("احفظ النسخة الاحتياطية", "Save backup"))) }
        catch (e: Exception) { say("مش قادر أفتح المشاركة دلوقتي.", speak = false) }
    }

    private fun toolPrompt(title: String, hint: String, action: (String) -> Unit) {
        val field = EditText(this).apply {
            this.hint = hint; textSize = 17f; minLines = 3; gravity = Gravity.TOP or Gravity.START
        }
        AlertDialog.Builder(this)
            .setTitle(title).setView(field)
            .setPositiveButton(t("نفّذ", "Run")) { _, _ ->
                val v = field.text.toString().trim()
                if (v.isNotEmpty()) action(v) else say("اكتب النص الأول.", speak = false)
            }
            .setNegativeButton(t("إلغاء", "Cancel"), null).show()
    }

    private fun showSmartTools() {
        val items = arrayOf(
            t("📝 تلخيص", "📝 Summarize"),
            t("✍ مساعد كتابة", "✍ Writing assistant"),
            t("🌐 ترجمة فورية", "🌐 Instant translate"),
            t("💡 مولد أفكار", "💡 Idea generator"),
            t("🔎 بحث ذكي", "🔎 Smart search"),
            t("🎙 تحويل كلام لنص", "🎙 Speech to text")
        )
        AlertDialog.Builder(this)
            .setTitle(t("الأدوات الذكية", "Smart tools"))
            .setItems(items) { _, which ->
                when (which) {
                    0 -> toolPrompt(items[0], t("الصق النص الطويل هنا", "Paste long text")) {
                        say("الملخص:\n" + Brain.summarize(it), speak = false)
                    }
                    1 -> toolPrompt(items[1], t("اكتب الموضوع", "Topic")) {
                        say(Brain.writingHelp(it), speak = false)
                    }
                    2 -> toolPrompt(items[2], t("اكتب الجملة عربي أو إنجليزي", "Arabic or English sentence")) { txt ->
                        say("بترجم دلوقتي…", speak = false)
                        Thread {
                            val out = translateAuto(txt)
                            handler.post { say(out, speak = false) }
                        }.start()
                    }
                    3 -> toolPrompt(items[3], t("اكتب فكرتك أو مجالك", "Your idea or field")) {
                        say("أفكار لـ$it:\n" + Brain.ideas(it), speak = false)
                    }
                    4 -> toolPrompt(items[4], t("ابحث عن إيه؟", "Search for what?")) { handle("ابحث عن $it") }
                    5 -> startListening()
                }
            }.show()
    }

    private fun translateAuto(text: String): String {
        val arabic = text.any { it in '؀'..'ۿ' }
        return try {
            val pair = if (arabic) "ar|en" else "en|ar"
            val url = "https://api.mymemory.translated.net/get?q=" +
                java.net.URLEncoder.encode(text, "UTF-8") + "&langpair=" + pair
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000; conn.readTimeout = 8000
            val body = conn.inputStream.bufferedReader().readText()
            val out = JSONObject(body).optJSONObject("responseData")?.optString("translatedText").orEmpty()
            if (out.isBlank()) "الترجمة مش متاحة دلوقتي، جرّب تاني بعد دقيقة." else out
        } catch (e: Exception) { "الترجمة مش متاحة دلوقتي، اتأكد من النت وجرّب تاني." }
    }

    /** شبكة نماذج: روابط رسمية خارجية، مش النماذج نفسها من جوه بدون مفاتيح. */
    private fun showModels() {
        val models = listOf(
            "ChatGPT" to "https://chatgpt.com",
            "Gemini" to "https://gemini.google.com",
            "Claude" to "https://claude.ai",
            "Grok" to "https://grok.com",
            "Mistral" to "https://chat.mistral.ai",
            "DeepSeek" to "https://chat.deepseek.com",
            "Copilot" to "https://copilot.microsoft.com",
            "Meta AI" to "https://www.meta.ai",
            "Perplexity" to "https://www.perplexity.ai"
        )
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        box.addView(TextView(this).apply {
            text = t("دي روابط المواقع الرسمية للنماذج وبتفتح بره رفيق، مش النماذج نفسها من جوه (دي محتاجة مفاتيح مدفوعة). أدوات رفيق وإبداعاته تحت.",
                "Official external links — not the models inside Rafiq (that needs paid keys). Rafiq tools and creations below.")
            textSize = 14f; setPadding(0, 0, 0, dp(10))
        })
        var row: LinearLayout? = null
        models.forEachIndexed { i, (name, url) ->
            if (i % 3 == 0) {
                row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                box.addView(row)
            }
            row!!.addView(Button(this).apply {
                text = name; textSize = 14f; setTextColor(Color.WHITE)
                background = rounded(green, 14)
                setOnClickListener {
                    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    catch (e: Exception) { say("مش قادر أفتح الرابط دلوقتي.", speak = false) }
                }
            }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
        }
        box.addView(TextView(this).apply {
            text = t("أدوات وإبداعات رفيق", "Rafiq tools & creations")
            textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(14), 0, dp(6))
        })
        val creations = listOf(
            t("🎨 إنشاء صورة", "🎨 Create image") to { showImages() },
            t("🖼 تحليل صورة", "🖼 Analyze image") to { showImages() },
            t("📝 تلخيص وكتابة وترجمة وبحث", "📝 Summarize, write, translate, search") to { showSmartTools() },
            t("💻 أكواد", "💻 Code") to { toolPrompt(t("أكواد", "Code"), t("اكتب طلب الكود", "Code request")) { handle("ابحث عن $it") } },
            t("🎬 فيديو ومونتاج", "🎬 Video & montage") to { showMontage() },
            t("💡 أفكار", "💡 Ideas") to { toolPrompt(t("مولد أفكار", "Idea generator"), t("مجالك أو فكرتك", "Field or idea")) { say(Brain.ideas(it), speak = false) } },
            t("🎵 موسيقى", "🎵 Music") to {
                say("توليد موسيقى بالذكاء مش متاح مجانًا بشكل موثوق دلوقتي، فمش هعملك حاجة وهمية. أقدر أعملك مونتاج فيديو بصورك.", speak = false)
            }
        )
        creations.forEach { (label, action) ->
            box.addView(Button(this).apply {
                text = label; textSize = 16f; setTextColor(mainText())
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                background = rounded(cardColor(), 12)
                setPadding(dp(14), 0, dp(14), 0)
                setOnClickListener { action() }
            }, LinearLayout.LayoutParams(-1, dp(50)).apply { setMargins(0, dp(4), 0, dp(4)) })
        }
        AlertDialog.Builder(this)
            .setTitle(t("رفيق AI Agent", "Rafiq AI Agent"))
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton(t("تمام", "OK"), null).show()
    }

    private fun showLanguage() {
        val options = arrayOf("العربية (مصري)", "English")
        AlertDialog.Builder(this)
            .setTitle(t("لغة التطبيق", "App language"))
            .setItems(options) { _, which ->
                prefs.edit().putString("app_lang", if (which == 1) "en" else "ar").apply()
                recreate()
            }
            .show()
    }

    private fun refreshGreeting() {
        if (!Brain.shouldRefreshUi(uiReady)) return
        val name = prefs.getString("name", null)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val salutation = if (hour < 12) "صباح الخير" else "مساء الخير"
        greeting.text = Brain.greetingText(salutation, name)
    }

    private fun refreshRemindersCard() {
        if (!Brain.shouldRefreshUi(uiReady)) return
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

    private fun notificationsAllowed(): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    private fun batteryExempt(): Boolean {
        val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    private fun showReminders() {
        refreshRemindersCard()
        val exact = Reminders.exactAlarmAllowed(this)
        val notif = notificationsAllowed()
        val battery = batteryExempt()
        val nextAt = Reminders.nextAlarmAt(this)
        val fmt = SimpleDateFormat("h:mm a", Locale("ar", "EG"))
        val status = buildString {
            append(remindersCard.text)
            append("\n\nحالة المنبهات:\n")
            append(if (exact) "✓ المنبه الدقيق مسموح\n" else "✗ المنبه الدقيق مش مسموح — لازم تسمح بيه\n")
            append(if (notif) "✓ الإشعارات مسموحة\n" else "✗ الإشعارات مقفولة — لازم تسمح بيها\n")
            append(if (battery) "✓ البرنامج مستثنى من توفير البطارية\n" else "✗ توفير البطارية ممكن يقتل المنبه — استثني رفيق\n")
            append(if (nextAt != null) "✓ المنبه الجاي مضبوط عند النظام: ${fmt.format(nextAt)}" else "مفيش منبه مضبوط عند النظام دلوقتي")
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        box.addView(TextView(this).apply { text = status; textSize = 16f; setTextColor(ink); setLineSpacing(0f, 1.35f) })
        fun actionBtn(label: String, action: () -> Unit) {
            box.addView(Button(this).apply {
                text = label; textSize = 16f; setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD; background = rounded(green, 12)
                setOnClickListener { action() }
            }, LinearLayout.LayoutParams(-1, dp(50)).apply { setMargins(0, dp(8), 0, 0) })
        }
        actionBtn("جرّب تذكير بعد دقيقة") {
            val at = System.currentTimeMillis() + 60_000
            Reminders.schedule(this, at, "ده تذكير تجريبي من رفيق، المنبه شغال")
            refreshRemindersCard()
            val ok = Reminders.nextAlarmAt(this)
            say("ضبطت تذكير تجريبي بعد دقيقة، الساعة ${fmt.format(at)}." +
                if (ok != null) " واتأكدت إن المنبه مضبوط عند النظام. اقفل البرنامج واستنى الرنة." 
                else " بس النظام مش مأكد المنبه، راجع الأذونات اللي فوق.")
            ensureReminderPermissions()
        }
        if (!exact) actionBtn("اسمح بالمنبه الدقيق") {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:$packageName")))
            } catch (e: Exception) { }
        }
        if (!notif) actionBtn("اسمح بالإشعارات") {
            if (Build.VERSION.SDK_INT >= 33)
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }
        if (!battery) actionBtn("استثني رفيق من توفير البطارية") {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")))
            } catch (e: Exception) {
                try { startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                catch (e2: Exception) { }
            }
        }
        AlertDialog.Builder(this)
            .setTitle("التذكيرات")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("تمام", null)
            .show()
    }

    private fun ensureReminderPermissions() {
        if (!notificationsAllowed() && Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }
    }

    private fun bubble(text: String, mine: Boolean) {
        val tv = TextView(this).apply {
            this.text = text; textSize = 17f * fontScale()
            setTextColor(if (mine) Color.WHITE else mainText())
            background = rounded(if (mine) green else cardColor(), 18)
            setPadding(dp(14), dp(9), dp(14), dp(9))
        }
        if (mine) {
            tv.layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
                gravity = Gravity.START
                setMargins(dp(4), dp(3), dp(4), dp(3))
            }
            chatBox.addView(tv)
        } else {
            // فقاعة رفيق بأيقونة روبوت صغيرة جنبها
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                gravity = Gravity.BOTTOM
            }
            row.addView(ImageView(this).apply {
                setImageResource(R.drawable.rafiq)
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = rounded(Color.WHITE, 16)
                contentDescription = t("رفيق", "Rafiq")
            }, LinearLayout.LayoutParams(dp(34), dp(34)).apply { setMargins(dp(2), dp(3), dp(2), dp(3)) })
            tv.layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
                setMargins(dp(4), dp(3), dp(4), dp(3))
            }
            row.addView(tv)
            row.layoutParams = LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.END }
            chatBox.addView(row)
        }
        recordMessage(text, mine)
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun setMood(mood: Mood, status: String) {
        if (!uiReady) return
        character.mood = mood
        videoCharacter?.mood = mood
        statusLine.text = status
    }

    private fun say(text: String, speak: Boolean = true, mood: Mood = Mood.HAPPY) {
        if (!uiReady) { if (speak && voiceOn) pendingSpeech = text; return }
        replyCard.text = text
        captionView?.text = if (ccOn) text else ""
        bubble(text, mine = false)
        setMood(mood, "بيتكلم معاك")
        if (speak && voiceOn && !ttsReady) {
            pendingSpeech = text
            handler.postDelayed({ setMood(Mood.IDLE, "أنا سامعك") }, 1800)
        } else if (speak && voiceOn && ttsReady) {
            setMood(Mood.SPEAKING, "بيتكلم معاك")
            EchoGuard.markSpeaking(text)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, speechParams(), "reply")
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
            tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { EchoGuard.markSpeechDone(); if (callMode) handler.postDelayed({ if (callMode) startListening() }, 700) }
                @Deprecated("deprecated") override fun onError(id: String?) { EchoGuard.markSpeechDone() }
            })
            ttsReady = true
            pendingSpeech?.let { txt ->
                pendingSpeech = null
                if (voiceOn) { EchoGuard.markSpeaking(txt); tts?.speak(txt, TextToSpeech.QUEUE_FLUSH, speechParams(), "reply") }
            }
        }
    }

    private fun speechParams(): Bundle = Bundle().apply {
        putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, android.media.AudioManager.STREAM_MUSIC)
    }

    /** تجربة صوت واضحة: تشغّل الصوت وتقول حالته لو المحرك مش جاهز. */
    private fun testVoice() {
        voiceOn = true
        prefs.edit().putBoolean("voice_on", true).apply()
        if (!ttsReady) {
            say(t("محرك الصوت لسه بيجهز، استنى ثواني وجرّب تجربة الصوت تاني. لو فضل كده، فعّل خدمة تحويل النص لكلام من إعدادات الموبايل.",
                "Voice engine is still starting; wait a few seconds and test again."), speak = false)
            tts = TextToSpeech(this, this)
            return
        }
        applyVoiceSettings()
        val am = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
        if (am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) == 0) {
            say("صوت الميديا مكتوم على موبايلك يا ${prefs.getString("name", "صاحبي")}، علّيه من زرار الصوت وجرّب تجربة الصوت تاني.", speak = false)
            return
        }
        val phrase = "أهلًا بيك يا ${prefs.getString("name", "صاحبي")}، أنا رفيق وده صوتي بالمصري. لو سامعني يبقى الصوت شغال تمام."
        EchoGuard.markSpeaking(phrase)
        val r = tts?.speak(phrase, TextToSpeech.QUEUE_FLUSH, speechParams(), "test")
        if (r != TextToSpeech.SUCCESS) {
            say(t("الصوت مش راضي يشتغل على الموبايل ده. جرّب تختار صوت تاني من إعدادات الصوت، واتأكد إن صوت الميديا مش مكتوم.",
                "Voice failed to start. Try another voice and check media volume."), speak = false)
        }
    }


    private fun applyVoiceSettings() {
        val t = tts ?: return
        val eg = Locale("ar", "EG")
        t.language = if (t.isLanguageAvailable(eg) >= 0) eg else Locale("ar")
        try {
            t.setAudioAttributes(android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
        } catch (e: Exception) { }
        var savedVoice = prefs.getString("voice_name", null)
        if (savedVoice == null) {
            // الصوت المصري الشعبي هو الافتراضي لو موجود على الموبايل
            try {
                t.voices?.firstOrNull { Brain.isEgyptianVoice(it.name, it.locale.country) }?.let {
                    savedVoice = it.name
                    prefs.edit().putString("voice_name", it.name).apply()
                }
            } catch (e: Exception) { }
        }
        if (savedVoice != null) {
            try {
                val v = t.voices?.firstOrNull { it.name == savedVoice && it.locale.language == "ar" }
                if (v != null) t.voice = v else prefs.edit().remove("voice_name").apply()
            } catch (e: Exception) { prefs.edit().remove("voice_name").apply() }
        }
        t.setPitch(prefs.getInt("voice_pitch", 100) / 100f)
        t.setSpeechRate(prefs.getInt("voice_rate", 95) / 100f)
    }

    /** اختيار صوت النطق ودرجته وسرعته، والاختيار محفوظ. الرد دايمًا بالمصري. */
    private fun showVoiceSettings() {
        val voices = try {
            tts?.voices?.filter { it.locale.language == "ar" }?.sortedWith(compareByDescending<android.speech.tts.Voice> { Brain.isEgyptianVoice(it.name, it.locale.country) }.thenBy { it.name }) ?: emptyList()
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
        val status = TextView(this).apply {
            textSize = 14f; setTextColor(Color.GRAY); setPadding(0, dp(8), 0, dp(2))
            setLineSpacing(0f, 1.3f)
        }
        fun preview(phrase: String = "أهلًا بيك، أنا رفيق، وده صوتي بالمصري الشعبي.") {
            prefs.edit()
                .putInt("voice_pitch", pitchBar.progress + 50)
                .putInt("voice_rate", rateBar.progress + 50)
                .putBoolean("voice_on", true).apply()
            applyVoiceSettings()
            voiceOn = true
            if (!ttsReady) {
                status.text = "محرك النطق مش جاهز على الموبايل. دوس «تثبيت بيانات الصوت» تحت واختار العربية، وبعدين ارجع جرّب."
                return
            }
            val am = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
            if (am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) == 0) {
                status.text = "صوت الميديا مكتوم على الموبايل، علّيه من زرار الصوت وجرّب تاني."
            }
            EchoGuard.markSpeaking(phrase)
            val r = tts?.speak(phrase, TextToSpeech.QUEUE_FLUSH, speechParams(), "preview")
            if (r != TextToSpeech.SUCCESS) {
                status.text = "النطق ما اشتغلش. دوس «تثبيت بيانات الصوت» واختار العربية (مصر) لو موجودة، وبعدين جرّب تاني."
            }
        }
        val egAvail = try { (tts?.isLanguageAvailable(Locale("ar", "EG")) ?: -2) >= 0 } catch (e: Exception) { false }
        val egVoices = voices.filter { Brain.isEgyptianVoice(it.name, it.locale.country) }
        val hasEgVoice = egVoices.isNotEmpty()
        val egMale = egVoices.any { Brain.voiceGender(it.name) == "راجل" }
        val egFemale = egVoices.any { Brain.voiceGender(it.name) == "ست" }
        status.text = when {
            !ttsReady -> "حالة الصوت: محرك النطق مش جاهز. دوس «تثبيت بيانات الصوت» تحت."
            hasEgVoice -> "حالة الصوت: عندك ${voices.size} صوت عربي، منهم ${egVoices.size} مصري شعبي (راجل: ${if (egMale) "موجود" else "مش باين"}، ست: ${if (egFemale) "موجودة" else "مش باينة"}). المصري هو الافتراضي ✓ ولو عايز راجل وست مصريين أكيد، دوس «تثبيت بيانات الصوت» واختار العربية (مصر) ونزّل كل أصواتها."
            egAvail -> "حالة الصوت: العربية متاحة، بس مفيش صوت مصري على الموبايل ده لحد دلوقتي. دوس «تثبيت بيانات الصوت» واختار العربية (مصر) لو ظهرت."
            else -> "حالة الصوت: بيانات العربية ناقصة على الموبايل. دوس «تثبيت بيانات الصوت» واختار العربية."
        }
        box.addView(status)
        if (voices.isEmpty()) {
            box.addView(label("مفيش أصوات عربي على الموبايل ده. دوس «تثبيت بيانات الصوت» تحت واختار العربية (مصر)."))
        } else {
            box.addView(label("اختار الصوت (${voices.size} صوت، المصري الأول):"))
            val saved = prefs.getString("voice_name", null)
            val perDialect = mutableMapOf<String, Int>()
            voices.forEach { v ->
                val dialect = Brain.voiceLabel(v.name, v.locale.country)
                val num = (perDialect[dialect] ?: 0) + 1
                perDialect[dialect] = num
                box.addView(Button(this).apply {
                    text = "صوت $dialect — $num" + if (v.name == saved) " ✓" else ""
                    textSize = 15f; setTextColor(Color.WHITE)
                    background = rounded(green, 12)
                    setOnClickListener {
                        prefs.edit().putString("voice_name", v.name).apply()
                        preview("أهلًا بيك، أنا رفيق، وده صوت $dialect. لو عجبك سيبه، ولو لا اختار غيره.")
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
        box.addView(Button(this).apply {
            text = "تثبيت بيانات الصوت (العربية / مصر)"; textSize = 16f; setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD; background = rounded(green, 12)
            setOnClickListener {
                try {
                    startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
                } catch (e: Exception) {
                    try {
                        startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                    } catch (e2: Exception) {
                        status.text = "افتح إعدادات الموبايل ← إمكانية الوصول ← تحويل النص إلى كلام، واختار العربية (مصر)."
                    }
                }
            }
        }, LinearLayout.LayoutParams(-1, dp(48)).apply { setMargins(0, dp(10), 0, 0) })
        box.addView(Button(this).apply {
            text = "إعادة تعيين الصوت والسرعة"; textSize = 16f; setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD; background = rounded(Color.rgb(120, 120, 120), 12)
            setOnClickListener {
                prefs.edit().remove("voice_name")
                    .putInt("voice_pitch", 100).putInt("voice_rate", 95).apply()
                pitchBar.progress = 50
                rateBar.progress = 45
                applyVoiceSettings()
                voiceOn = true
                preview("رجّعت الصوت المصري الافتراضي والسرعة للأصلي.")
            }
        }, LinearLayout.LayoutParams(-1, dp(48)).apply { setMargins(0, dp(10), 0, 0) })
        AlertDialog.Builder(this)
            .setTitle("إعدادات الصوت")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("تمام") { _, _ -> preview() }
            .show()
    }

    /** محادثة جديدة: يفضي الشات ويبدأ من الأول، التذكيرات والاسم محفوظين. */
    private fun newChat() {
        currentChatId = 0
        ensureChat()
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

    /** شاشة مكالمة فيديو: روبوت متحرك مع النطق + ترجمة نصية + مايك/قفل/CC. */
    private fun showVideoCall() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.rgb(10, 25, 47)); setPadding(dp(20), dp(24), dp(20), dp(20))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        root.addView(TextView(this).apply {
            text = "رفيق"; textSize = 26f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        })
        val vc = CharacterView(this); videoCharacter = vc
        root.addView(vc, LinearLayout.LayoutParams(dp(300), dp(300)).apply { setMargins(0, dp(16), 0, dp(8)) })
        val caption = TextView(this).apply {
            textSize = 19f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = rounded(Color.argb(160, 0, 0, 0), 14); setPadding(dp(16), dp(12), dp(16), dp(12))
            text = "أهلًا بيك، أنا رفيق. دوس المايك واتكلم."
        }
        captionView = caption
        root.addView(caption, LinearLayout.LayoutParams(-1, -2))
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, dp(20), 0, 0)
        }
        lateinit var dialog: AlertDialog
        row.addView(Button(this).apply {
            text = "🎤"; textSize = 24f; setTextColor(Color.WHITE); background = rounded(green, 40)
            contentDescription = "المايك"
            setOnClickListener { if (!callMode) toggleCallMode() else startListening() }
        }, LinearLayout.LayoutParams(dp(76), dp(76)).apply { setMargins(dp(10), 0, dp(10), 0) })
        row.addView(Button(this).apply {
            text = "CC"; textSize = 20f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; background = rounded(Color.DKGRAY, 40)
            contentDescription = "الترجمة النصية"
            setOnClickListener { ccOn = !ccOn; caption.visibility = if (ccOn) View.VISIBLE else View.INVISIBLE }
        }, LinearLayout.LayoutParams(dp(76), dp(76)).apply { setMargins(dp(10), 0, dp(10), 0) })
        row.addView(Button(this).apply {
            text = "📞"; textSize = 24f; setTextColor(Color.WHITE); background = rounded(Color.rgb(200, 40, 40), 40)
            contentDescription = "اقفل المكالمة"
            setOnClickListener { endCallNow(); dialog.dismiss() }
        }, LinearLayout.LayoutParams(dp(76), dp(76)).apply { setMargins(dp(10), 0, dp(10), 0) })
        root.addView(row)
        dialog = AlertDialog.Builder(this).setView(root).create()
        dialog.setOnDismissListener { if (callMode) endCallNow(); captionView = null; videoCharacter = null }
        dialog.show()
        if (!callMode) toggleCallMode()
    }

    /** قفل المكالمة يوقف النطق والسمع فورًا، ويلغي أي رد أو سمع متأجل. */
    private fun endCallNow() {
        callMode = false
        tts?.stop()
        pendingSpeech = null
        try { recognizer?.cancel() } catch (e: Exception) { }
        recognizer?.destroy(); recognizer = null
        handler.removeCallbacksAndMessages(null)
        EchoGuard.markSpeechDone()
        setMood(Mood.IDLE, "أنا سامعك")
    }

    /** مكالمة صوتية مستمرة: يسمع ويرد صوت بالمصري رايح جاي لحد ما يقفل. */
    private fun toggleCallMode() {
        callMode = !callMode
        if (callMode) {
            voiceOn = true; prefs.edit().putBoolean("voice_on", true).apply()
            say("أهلًا بيك يا ${prefs.getString("name", "صاحبي")}، أنا معاك في المكالمة. اتكلم وأنا هرد عليك على طول، وقول اقفل المكالمة لما تخلص.")
            handler.postDelayed({ if (callMode) startListening() }, 3500)
        } else {
            endCallNow()
            say("قفلنا المكالمة، أنا موجود وقت ما تحتاجني.", speak = false)
        }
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
                if (callMode) handler.postDelayed({ if (callMode) startListening() }, 900)
                else say("مسمعتكش كويس، جرّب تاني وقرّب الموبايل منك.", speak = false)
            }
            override fun onResults(results: Bundle?) {
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val heard = list?.firstOrNull()
                if (heard.isNullOrBlank()) {
                    setMood(Mood.IDLE, "أنا سامعك")
                    say("مسمعتش حاجة، جرّب تاني.", speak = false)
                } else if (EchoGuard.isEcho(heard)) {
                    setMood(Mood.IDLE, "أنا سامعك")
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
    private fun handle(rawIn: String) {
        val raw = rawIn.replace("يا رفيق", "").replace("ياسطى رفيق", "").trim().ifEmpty { rawIn }
        if (callMode && Brain.isEndCall(raw)) { toggleCallMode(); return }
        bubble(rawIn, mine = true)
        setMood(Mood.THINKING, "بيفكر…")
        val n = Brain.normalize(raw)
        val name = prefs.getString("name", null)
        val call = if (name != null) " يا $name" else ""

        handler.postDelayed({
            when {
                Brain.extractCallTarget(raw) != null -> callContact(Brain.extractCallTarget(raw)!!)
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
                Brain.isSearchQuestion(raw) -> fetchSearch(Brain.searchQuery(raw))
                else -> say(Brain.chatReply(raw, name, prefs.getString("likes", null)))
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
        ensureReminderPermissions()
        val armedAt = Reminders.nextAlarmAt(this)
        val fmt = SimpleDateFormat("h:mm a", Locale("ar", "EG"))
        val today = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }
        val dayWord = if (trigger < today.timeInMillis + 86_400_000L) "النهاردة" else "بكرة"
        say("تمام، هرن عليك $dayWord الساعة ${fmt.format(trigger)} وأفكّرك بـ: ${spec.text}." +
            if (armedAt != null) " واتأكدت إن المنبه مضبوط عند النظام." else " خلي صوت الموبايل شغال، ولو مرنش راجع أذونات التذكيرات من القائمة.")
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

    /** بحث حقيقي مجاني: ويكيبيديا العربية أولًا، وDuckDuckGo احتياطي. */
    private fun fetchSearch(query: String) {
        say("ثانية واحدة، بدورلك على «$query»…", speak = false, mood = Mood.THINKING)
        val enc = URLEncoder.encode(query.replace(" ", "_"), "UTF-8")
        fetchJson("https://ar.wikipedia.org/api/rest_v1/page/summary/$enc",
            { json ->
                val extract = json.optString("extract").trim()
                if (extract.isNotEmpty()) {
                    say(extract.take(700) + if (extract.length > 700) "…" else "")
                } else fetchSearchFallback(query)
            },
            { fetchSearchFallback(query) })
    }

    private fun fetchSearchFallback(query: String) {
        val enc = URLEncoder.encode(query, "UTF-8")
        fetchJson("https://api.duckduckgo.com/?q=$enc&format=json&no_html=1&skip_disambig=1",
            { json ->
                val abs = json.optString("AbstractText").trim()
                val ans = json.optString("Answer").trim()
                when {
                    abs.isNotEmpty() -> say(abs.take(700))
                    ans.isNotEmpty() -> say(ans.take(700))
                    else -> say("دورت على «$query» وملقيتش معلومة واضحة من مصدر موثوق. جرّب تكتبها بكلمات أبسط، أو اسألني في التذكيرات والصلاة والطقس والدولار.")
                }
            },
            { say("مش قادر أوصل للبحث دلوقتي، اتأكد من النت وجرّب تاني.") })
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

    // ---------- مونتاج صور وفيديو ----------
    private fun showMontage() {
        val options = arrayOf(
            t("مونتاج صور: اختار صور واعملها فيديو", "Photo montage: pick photos, make a video"),
            t("قص فيديو: اختار فيديو وحدد البداية والنهاية", "Trim video: pick a video, set start/end")
        )
        AlertDialog.Builder(this)
            .setTitle(t("🎬 مونتاج", "🎬 Montage"))
            .setMessage(t("تجميع وقص لصورك وفيديوهاتك انت، والنتيجة تتحفظ في معرض الموبايل وتقدر تشاركها.",
                "Assemble and trim your own photos and videos; result saved to gallery, shareable."))
            .setItems(options) { _, which ->
                if (which == 0) {
                    val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        type = "image/*"
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                    try { startActivityForResult(intent, 51) }
                    catch (e: Exception) { say("مش قادر أفتح الصور دلوقتي.", speak = false) }
                } else {
                    val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "video/*" }
                    try { startActivityForResult(intent, 52) }
                    catch (e: Exception) { say("مش قادر أفتح الفيديوهات دلوقتي.", speak = false) }
                }
            }.show()
    }

    private fun exportSlideshow(uris: List<Uri>) {
        val captionField = EditText(this).apply {
            hint = t("نص يظهر على الفيديو (اختياري)", "Caption on video (optional)")
            textSize = 17f
        }
        AlertDialog.Builder(this)
            .setTitle(t("مونتاج ${uris.size} صورة", "Montage of ${uris.size} photos"))
            .setMessage(t("كل صورة هتظهر ٣ ثواني بالترتيب اللي اخترته، والفيديو هيتحفظ في المعرض.",
                "Each photo shows 3 seconds in your chosen order; video saved to gallery."))
            .setView(captionField)
            .setPositiveButton(t("اعمل الفيديو", "Make video")) { _, _ ->
                val caption = captionField.text.toString().trim()
                say("بعملك المونتاج دلوقتي، ثواني على حسب عدد الصور…", speak = false, mood = Mood.THINKING)
                Thread {
                    val bitmaps = uris.mapNotNull { uri ->
                        try {
                            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                        } catch (e: Exception) { null }
                    }
                    val out = File(cacheDir, "rafiq-montage-${System.currentTimeMillis()}.mp4")
                    val result = if (bitmaps.isNotEmpty())
                        Montage.slideshow(this, bitmaps, caption, 3, out) else null
                    runOnUiThread {
                        if (result != null) {
                            val saved = Montage.saveToGallery(this, result, result.name)
                            say("خلص المونتاج وحفظته في معرض موبايلك في مجلد Rafiq. تقدر تشاركه من هنا.")
                            shareVideo(saved, result)
                        } else say("المونتاج مكملش، جرّب صور أقل أو صور تانية.", speak = false)
                    }
                }.start()
            }
            .setNegativeButton(t("إلغاء", "Cancel"), null)
            .show()
    }

    private fun exportTrim(uri: Uri) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        val startField = EditText(this).apply {
            hint = t("البداية بالثواني (مثال: 5)", "Start second (e.g. 5)")
            inputType = android.text.InputType.TYPE_CLASS_NUMBER; textSize = 17f
        }
        val endField = EditText(this).apply {
            hint = t("النهاية بالثواني (مثال: 20)", "End second (e.g. 20)")
            inputType = android.text.InputType.TYPE_CLASS_NUMBER; textSize = 17f
        }
        box.addView(startField); box.addView(endField)
        AlertDialog.Builder(this)
            .setTitle(t("قص الفيديو", "Trim video"))
            .setView(box)
            .setPositiveButton(t("قص واحفظ", "Trim & save")) { _, _ ->
                val start = startField.text.toString().toIntOrNull() ?: 0
                val end = endField.text.toString().toIntOrNull() ?: 0
                say("بقصلك الفيديو دلوقتي…", speak = false, mood = Mood.THINKING)
                Thread {
                    val out = File(cacheDir, "rafiq-trim-${System.currentTimeMillis()}.mp4")
                    val result = Montage.trimVideo(this, uri, start, end, out)
                    runOnUiThread {
                        if (result != null) {
                            val saved = Montage.saveToGallery(this, result, result.name)
                            say("خلص القص وحفظته في معرض موبايلك في مجلد Rafiq.")
                            shareVideo(saved, result)
                        } else say("القص مكملش، اتأكد من الثواني وجرّب فيديو تاني.", speak = false)
                    }
                }.start()
            }
            .setNegativeButton(t("إلغاء", "Cancel"), null)
            .show()
    }

    private fun shareVideo(saved: Uri?, file: File) {
        val uri = saved ?: try {
            androidx.core.content.FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        } catch (e: Exception) { null } ?: return
        AlertDialog.Builder(this)
            .setTitle(t("الفيديو جاهز 🎬", "Video ready 🎬"))
            .setMessage(t("اتحفظ في المعرض. تشاركه دلوقتي؟", "Saved to gallery. Share now?"))
            .setPositiveButton(t("شارك", "Share")) { _, _ ->
                try {
                    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "video/mp4"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }, t("شارك الفيديو", "Share video")))
                } catch (e: Exception) { }
            }
            .setNegativeButton(t("تمام", "OK"), null)
            .show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        if (requestCode == 51) {
            val uris = mutableListOf<Uri>()
            val clip = data?.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { uris.add(it) }
            } else data?.data?.let { uris.add(it) }
            if (uris.isNotEmpty()) exportSlideshow(uris)
            else say("مختارتش صور، جرّب تاني.", speak = false)
            return
        }
        val uri = data?.data ?: return
        if (requestCode == 52) { exportTrim(uri); return }
        if (requestCode == 41) {
            val iv = ImageView(this).apply {
                setImageURI(uri); adjustViewBounds = true
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            AlertDialog.Builder(this).setTitle("الصورة").setView(iv)
                .setPositiveButton("تمام", null).show()
            say("دي صورتك، معروضة جوه البرنامج.", mood = Mood.HAPPY)
        } else if (requestCode == 43) {
            try {
                contentResolver.openInputStream(uri)?.use { inputStream ->
                    File(filesDir, "profile.jpg").outputStream().use { out -> inputStream.copyTo(out) }
                }
                say("غيّرت صورتك في الصفحة الشخصية.", mood = Mood.HAPPY)
                showProfile()
            } catch (e: Exception) { say("مش قادر أحفظ الصورة، جرّب صورة تانية.", speak = false) }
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
                                handler.post { if (uiReady) statusLine.text = "بيحمّل التحديث: $pct%" }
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
