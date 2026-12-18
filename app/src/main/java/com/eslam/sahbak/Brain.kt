package com.eslam.sahbak

/** منطق محلي ذكي: فهم أوامر مصرية شائعة بدون أي مفتاح أو خدمة مدفوعة. */
object Brain {

    data class ReminderSpec(
        val delayMinutes: Long?,
        val hour: Int?,
        val minute: Int,
        val text: String
    )

    fun normalize(s: String): String {
        var t = s.lowercase().trim()
        val arabicDigits = "٠١٢٣٤٥٦٧٨٩"
        for (i in arabicDigits.indices) t = t.replace(arabicDigits[i], '0' + i)
        val persianDigits = "۰۱۲۳۴۵۶۷۸۹"
        for (i in persianDigits.indices) t = t.replace(persianDigits[i], '0' + i)
        t = t.replace('إ', 'ا').replace('أ', 'ا').replace('آ', 'ا')
            .replace('ة', 'ه').replace('ى', 'ي').replace('ؤ', 'و').replace('ئ', 'ي')
        t = t.replace(Regex("[ً-ٰٟـ]"), "")
        // النقطتين بين رقمين بتفضل (5:05)، غير كده علامة ترقيم
        t = t.replace(Regex("[؟?!.,،؛]"), " ")
        t = t.replace(Regex("(?<!\\d):|:(?!\\d)"), " ")
        return t.replace(Regex("\\s+"), " ").trim()
    }

    fun containsAny(t: String, vararg words: String): Boolean = words.any { t.contains(it) }

    /** استخراج اسم المستخدم من «اسمي فلان» أو «انا اسمي فلان». */
    fun extractName(raw: String): String? {
        val m = Regex("(?:اسمي|انا)\\s+([\\p{L}]{2,20})").find(raw.trim()) ?: return null
        val name = m.groupValues[1]
        if (normalize(name) in listOf("عاوز", "عايز", "بحب", "من", "هنا", "تمام")) return null
        return name
    }

    fun extractLiking(raw: String): String? {
        val m = Regex("بحب\\s+(.+)").find(raw.trim()) ?: return null
        return m.groupValues[1].trim().take(60).ifEmpty { null }
    }

    fun extractOpenTarget(raw: String): String? {
        val n = normalize(raw)
        val idx = listOf("افتح ", "شغل ", "افتحلي ").map { n.indexOf(it) }.filter { it >= 0 }.minOrNull()
            ?: return null
        val rest = n.substring(idx).substringAfter(' ').trim()
            .removePrefix("تطبيق ").removePrefix("برنامج ").trim()
        return rest.ifEmpty { null }
    }

    private val numberWords = mapOf(
        "واحد" to 1, "واحده" to 1, "اتنين" to 2, "اثنين" to 2, "اتنين" to 2,
        "تلاته" to 3, "ثلاثه" to 3, "تلات" to 3, "اربعه" to 4, "اربع" to 4, "خمسه" to 5, "خمس" to 5, "سته" to 6, "ست" to 6,
        "سبعه" to 7, "تمانيه" to 8, "ثمانيه" to 8, "تسعه" to 9, "عشره" to 10,
        "حداشر" to 11, "اتناشر" to 12, "اثناشر" to 12,
        "تلاتاشر" to 13, "اربعتاشر" to 14, "خمستاشر" to 15, "ستاشر" to 16,
        "سبعتاشر" to 17, "تمنتاشر" to 18, "تسعتاشر" to 19,
        "عشرين" to 20, "تلاتين" to 30, "ثلاثين" to 30, "اربعين" to 40,
        "خمسين" to 50
    )

    private val triggerRegex = Regex(
        "(فكرني|فكريني|فكره|فكرها|فكرنا|ذكرني|نبهني|صحيني|رن عليا|رن علي|رني عليا|كلمني|ندهلي)"
    )

    /** هل الجملة أمر تذكير؟ («فكره...» و«رن عليا» زي «فكرني») */
    fun isReminderCommand(raw: String): Boolean =
        triggerRegex.containsMatchIn(normalize(raw)) || normalize(raw).contains("المنبه")

    /** اسم جهة الاتصال من «اتصل بفلان» / «كلم فلان». */
    fun extractCallTarget(raw: String): String? {
        val n = normalize(raw)
        val m = Regex("(?:اتصل|كلم|اتصل علي|رن علي)\\s+ب?(.+)").find(n) ?: return null
        val name = m.groupValues[1].trim().removePrefix("ب").trim()
        if (name.isEmpty() || name.contains("رفيق")) return null
        return name
    }

    private fun numValue(token: String): Int? =
        token.toIntOrNull() ?: numberWords[token]

    /**
     * فهم التذكير بالمصري:
     * «فكرني بعد ١٠ دقايق اشرب ميه» / «فكره الساعه5 و5 صباحا اخد الدواء او رن عليا» /
     * «رن عليا الساعة خمسة وخمسة مساءً اخد الدواء» / «فكرني 5:05 الصبح اصلي»
     */
    fun parseReminder(raw: String): ReminderSpec? {
        var n = normalize(raw)
        if (n.contains("المنبه") && !triggerRegex.containsMatchIn(n)) n = "فكرني $n"
        if (!triggerRegex.containsMatchIn(n)) return null
        // مسافة بين الحرف والرقم: «الساعه5» تبقى «الساعه 5»، و«و5» تبقى «و 5»
        n = n.replace(Regex("(?<=[\\p{L}])(?=\\d)"), " ")
            .replace(Regex("(?<=\\d)(?=[\\p{L}])"), " ")
            .replace(Regex("\\s+"), " ").trim()

        fun cleanText(s: String): String {
            var t = s
            t = triggerRegex.replace(t, " ")
            t = t.replace(Regex("اظبط|اضبط|ظبط|المنبه|يا رفيق|رفيق"), " ")
            t = t.replace(Regex("\\b(او|و)\\s*$"), " ")
            t = t.replace(Regex("^\\s*(او|و|ب|ان|اني|عشان|علشان|لما|في)\\s+"), " ")
            t = t.replace(Regex("\\s+"), " ").trim().trim('ب').trim()
            if (t.startsWith("الدواء") || t.startsWith("دواء")) return "اخد $t".replace("اخد الدواء", "اخد الدواء")
            t = t.replace(Regex("^\\s*علي\\s+"), " ").trim()
            return t.ifEmpty { "المنبه" }
        }
        fun textAround(range: IntRange): String =
            cleanText(n.substring(0, range.first) + " " + n.substring(range.last + 1))

        // ---- بعد / كمان X دقيقة أو ساعة (أرقام أو كلمات) ----
        val numAlt = "(\\d+|${numberWords.keys.joinToString("|")})"
        val delay = Regex("(?:بعد|كمان)\\s+$numAlt\\s*(دقيقه|دقايق|دقائق|ساعه|ساعات)?").find(n)
        if (delay != null) {
            val num = numValue(delay.groupValues[1]) ?: return null
            val minutes = if (delay.groupValues[2].startsWith("ساع")) num * 60L else num.toLong()
            return ReminderSpec(minutes.coerceAtLeast(1), null, 0, textAround(delay.range))
        }
        for ((phrase, mins) in listOf(
            "بعد نص ساعه" to 30L, "كمان نص ساعه" to 30L,
            "بعد ربع ساعه" to 15L, "كمان ربع ساعه" to 15L,
            "بعد ساعه" to 60L, "كمان ساعه" to 60L, "بعد ساعتين" to 120L
        )) {
            val i = n.indexOf(phrase)
            if (i >= 0) return ReminderSpec(mins, null, 0, textAround(i until i + phrase.length))
        }

        // ---- الساعة H [و M | :MM | ونص | وربع | الا ربع] [صباحًا/مساءً...] ----
        val periodAlt = "(صباحا|الصبح|صباح|فجرا|الفجر|مساء|مساءا|بالليل|بليل|الليل|المغرب|العصر|الضهر|ظهرا|الظهر)"
        val clock = Regex(
            "(?:الساعه\\s+)?$numAlt(?:\\s*:\\s*(\\d{1,2})|\\s+و\\s*$numAlt|\\s+(ونص|وربع|وتلت|الا ربع|الا تلت|الا خمسه))?\\s*$periodAlt?"
        ).findAll(n).firstOrNull { m ->
            // لازم «الساعة» أو نقطتين أو صباحًا/مساءً، عشان رقم عابر ما يبقاش ميعاد
            val before = n.substring(0, m.range.first)
            before.trimEnd().endsWith("الساعه") || m.value.startsWith("الساعه") || m.value.contains(':') ||
                m.groupValues[5].isNotEmpty() || m.groupValues[3].isNotEmpty()
        }
        if (clock != null) {
            var hour = numValue(clock.groupValues[1]) ?: return null
            var minute = 0
            when {
                clock.groupValues[2].isNotEmpty() -> minute = clock.groupValues[2].toInt()
                clock.groupValues[3].isNotEmpty() -> minute = numValue(clock.groupValues[3]) ?: return null
                else -> when (clock.groupValues[4]) {
                    "ونص" -> minute = 30
                    "وربع" -> minute = 15
                    "وتلت" -> minute = 20
                    "الا ربع" -> { minute = 45; hour -= 1 }
                    "الا تلت" -> { minute = 40; hour -= 1 }
                    "الا خمسه" -> { minute = 55; hour -= 1 }
                }
            }
            // «خمسة وخمسة وعشرين» = 5:25
            var end = clock.range.last + 1
            val rest = n.substring(end)
            val compound = Regex("^\\s*و\\s*(عشرين|تلاتين|اربعين|خمسين)").find(rest)
            if (compound != null && minute in 1..9) {
                minute += numberWords[compound.groupValues[1]] ?: 0
                end += compound.range.last + 1
            }
            val period = clock.groupValues[5].ifEmpty {
                Regex("^\\s*$periodAlt").find(n.substring(end))?.let {
                    end += it.range.last + 1; it.groupValues[1]
                } ?: ""
            }
            when (period) {
                "صباحا", "الصبح", "صباح", "فجرا", "الفجر" -> if (hour == 12) hour = 0
                "مساء", "مساءا", "بالليل", "بليل", "الليل", "المغرب", "العصر",
                "الضهر", "ظهرا", "الظهر" -> if (hour < 12) hour += 12
            }
            if (hour !in 0..23 || minute !in 0..59) return null
            // شيل «الساعه» اللي قبل الميعاد من نص التذكير
            var start = clock.range.first
            val before = n.substring(0, start).trimEnd()
            if (before.endsWith("الساعه")) start = before.length - "الساعه".length
            return ReminderSpec(null, hour, minute, textAround(start until end))
        }
        return null
    }

    fun versionNewer(latest: String, current: String): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").split('.').map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val a = parts(latest); val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** تحويل وصف صورة عربي لبرومبت إنجليزي واضح (قاموس محلي احتياطي). */
    fun imagePromptEnglish(raw: String): String {
        val dict = linkedMapOf(
            "قطه لابسه نضاره" to "a real domestic cat animal wearing eyeglasses, sitting, full body photograph, no people, no human, no anime",
            "قطة لابسة نظارة" to "a real domestic cat animal wearing eyeglasses, sitting, full body photograph, no people, no human, no anime",
            "قطه" to "cat", "قطة" to "cat", "كلب" to "dog", "حصان" to "horse",
            "لابسه" to "wearing", "لابس" to "wearing", "نضاره" to "eyeglasses", "نظارة" to "eyeglasses",
            "اسد" to "lion", "نمر" to "tiger", "فيل" to "elephant", "عصفور" to "bird",
            "سمكه" to "fish", "شجره" to "tree", "ورده" to "rose flower", "بحر" to "sea",
            "جبل" to "mountain", "مدينه" to "city", "قريه" to "village", "عربيه" to "car",
            "طياره" to "airplane", "بيت" to "house", "قصر" to "palace", "روبوت" to "robot",
            "رجل" to "man", "ست" to "woman", "ولد" to "boy", "بنت" to "girl", "طفل" to "child",
            "احمر" to "red", "ازرق" to "blue", "اخضر" to "green", "اصفر" to "yellow",
            "ابيض" to "white", "اسود" to "black", "كبير" to "big", "صغير" to "small",
            "جميل" to "beautiful", "مضحك" to "funny", "بيضحك" to "laughing", "نايم" to "sleeping",
            "بيجري" to "running", "طاير" to "flying", "في الشارع" to "in the street",
            "في البيت" to "at home", "على البحر" to "by the sea", "بالليل" to "at night",
            "قمر" to "moon", "شمس" to "sun", "نجوم" to "stars", "سما" to "sky"
        )
        var t = normalize(raw)
        for ((ar, en) in dict) if (t == normalize(ar)) return en
        for ((ar, en) in dict) t = t.replace(normalize(ar), en)
        // شيل أي عربي متبقي عشان الخدمة ما تتلخبطش
        t = t.replace(Regex("[\u0600-\u06FF]+"), " ").replace(Regex("\\s+"), " ").trim()
        if (t.isBlank()) t = "a cute robot assistant"
        return "$t, detailed, high quality, no text, no watermark"
    }

    /** اسم اللهجة من كود الدولة، عشان كل صوت يبقى باسمه ولهجته. */
    fun voiceDialectLabel(country: String): String = when (country.uppercase()) {
        "EG" -> "مصري شعبي ١٠٠٪"
        "SA" -> "سعودي خليجي"
        "AE" -> "إماراتي خليجي"
        "KW" -> "كويتي خليجي"
        "QA" -> "قطري خليجي"
        "BH" -> "بحريني خليجي"
        "OM" -> "عُماني خليجي"
        "JO" -> "أردني"
        "LB" -> "لبناني"
        "SY" -> "سوري"
        "IQ" -> "عراقي"
        "MA" -> "مغربي"
        "DZ" -> "جزائري"
        "TN" -> "تونسي"
        "LY" -> "ليبي"
        "SD" -> "سوداني"
        "YE" -> "يمني"
        "PS" -> "فلسطيني"
        "" -> "عربي فصحى"
        else -> "عربي ($country)"
    }

    /** اسم الصوت باللهجة من بياناته الحقيقية: كود الدولة أو اسم الصوت نفسه (ar-eg-x-...). */
    fun voiceLabel(voiceName: String, country: String): String {
        val n = voiceName.lowercase()
        val code = when {
            country.isNotBlank() -> country.uppercase()
            else -> Regex("ar[-_]([a-z]{2})").find(n)?.groupValues?.get(1)?.uppercase() ?: ""
        }
        val gender = when {
            n.contains("female") || n.contains("-f-") || n.endsWith("f") -> " — ست"
            n.contains("male") || n.contains("-m-") -> " — راجل"
            else -> ""
        }
        return voiceDialectLabel(code) + gender
    }

    fun voiceGender(voiceName: String): String {
        val n = voiceName.lowercase()
        return when {
            n.contains("female") || n.contains("-f-") || n.contains("_f_") || n.endsWith("f") || n.contains("woman") -> "ست"
            n.contains("male") || n.contains("-m-") || n.contains("_m_") || n.contains("man") -> "راجل"
            else -> ""
        }
    }

    fun isEgyptianVoice(voiceName: String, country: String): Boolean =
        country.equals("EG", true) || voiceName.lowercase().contains("ar-eg") ||
            voiceName.lowercase().contains("ar_eg") || voiceName.lowercase().contains("egypt")

    /** عنوان محادثة من أول رسالة للمستخدم. */
    fun chatTitle(firstUserMessage: String?): String {
        val t = firstUserMessage?.trim().orEmpty()
        if (t.isEmpty()) return "محادثة جديدة"
        return if (t.length <= 32) t else t.take(32) + "…"
    }

    fun isEndCall(raw: String): Boolean {
        val n = normalize(raw)
        return n.contains("اقفل المكالمه") || n.contains("اقفل المكالمة") || n.contains("انهي المكالمه") || n == "سلام"
    }

    /** عناصر الشاشة الرئيسية ما تتحدّثش قبل بنائها (شاشة الدخول الأول). */
    fun shouldRefreshUi(uiReady: Boolean): Boolean = uiReady

    /** تلخيص استخراجي حقيقي: أهم جمل النص حسب تكرار كلماته. */
    fun summarize(text: String, maxSentences: Int = 3): String {
        val sentences = text.split(Regex("[.!؟?\n]+")).map { it.trim() }.filter { it.length > 12 }
        if (sentences.size <= maxSentences) return sentences.joinToString(". ")
        val freq = mutableMapOf<String, Int>()
        normalize(text).split(Regex("\\s+")).filter { it.length > 3 }.forEach { freq[it] = (freq[it] ?: 0) + 1 }
        return sentences.withIndex()
            .sortedByDescending { (_, sent) -> normalize(sent).split(Regex("\\s+")).sumOf { freq[it] ?: 0 } }
            .take(maxSentences).sortedBy { it.index }
            .joinToString(". ") { it.value }
    }

    /** مولد أفكار محلي: زوايا عملية حوالين الموضوع. */
    fun ideas(topic: String): String {
        val t = topic.trim().ifBlank { "مشروعك" }
        return listOf(
            "ابدأ بـ$t في نسخة صغيرة تتجرب في يوم واحد، وخد رأي أول 5 أشخاص.",
            "اعمل محتوى قصير يشرح فايدة $t بمثال حقيقي من يومك.",
            "قارن $t ببديلين موجودين واكتب الفرق في سطر واحد لكل بديل.",
            "حوّل $t لخدمة لشريحة محددة بسعر بداية صغير، وبعدين وسّع.",
            "اسأل 10 أشخاص: إيه أصعب حاجة في $t؟ وابنِ الحل على إجاباتهم."
        ).joinToString("\n") { "• $it" }
    }

    /** مساعد كتابة: هيكل جاهز يتعبى. */
    fun writingHelp(topic: String): String {
        val t = topic.trim().ifBlank { "الموضوع" }
        return "عنوان مقترح: كل اللي محتاج تعرفه عن $t\n\n" +
            "المقدمة: سطرين عن المشكلة وليه $t مهم دلوقتي.\n" +
            "النقط الأساسية: 3 نقط، كل نقطة بمثال عملي.\n" +
            "الخلاصة: أهم خطوة تتعمل النهاردة، ودعوة واضحة لفعل واحد."
    }

    /** مستوى حقيقي من عدد الرسائل الفعلي، بدون أرقام وهمية. */
    fun levelFor(messages: Int): Pair<Int, String> = when {
        messages >= 500 -> 5 to "خبير رفيق"
        messages >= 200 -> 4 to "محترف"
        messages >= 80 -> 3 to "متقدم"
        messages >= 25 -> 2 to "نشيط"
        else -> 1 to "مبتدئ"
    }

    /** معرّف ثابت مشتق من الرقم بدون إظهاره. */
    fun profileId(phone: String?): String {
        val digits = phone?.filter { it.isDigit() }.orEmpty()
        if (digits.isBlank()) return "RF-GUEST"
        var h = 0
        for (c in digits) h = (h * 31 + c.code) and 0xFFFFFF
        return "RF-" + h.toString(16).uppercase().padStart(6, '0')
    }

    /** ترحيب كارت الترحيب بسطر واحد بالاسم كامل (الخط بيصغر تلقائيًا). */
    fun greetingText(salutation: String, name: String?): String {
        val full = name?.trim()?.replace(Regex("\\s+"), " ")
        return if (!full.isNullOrBlank()) "$salutation يا $full" else "$salutation، أنا رفيق"
    }

    val jokes = listOf(
        "مرة واحد اشترى ساعة ضد الميه، حطها في الحوض وفضل مستنيها تعوم.",
        "مرة نملة اتجوزت فيل، وبعد سنة جابوا نملة شايلة الفيل وبتقول ده ابني بس واخد من ابوه.",
        "مرة واحد راح للدكتور قاله كل ما اشرب شاي عيني بتوجعني، قاله شيل المعلقة من الكوباية.",
        "مرة سمكة راحت للدكتور، قالها عندك ايه؟ قالتله مش عارفة، انا حاسة اني غرقانة في الشغل."
    )

    /** سؤال معلوماتي يستاهل بحث حقيقي؟ */
    fun isSearchQuestion(raw: String): Boolean {
        val n = normalize(raw)
        if (containsAny(n, "ابحث", "دور علي", "دورلى", "دورلي", "ابحثلي", "هات معلومات", "معلومات عن")) return true
        val q = listOf("مين هو", "مين هي", "ايه هو", "ايه هي", "ايه يعني", "يعني ايه",
            "امتي", "فين", "ليه", "ازاي", "كام عدد", "كام طول", "كام عمر", "اتولد", "مات امتي")
        return q.any { n.startsWith(it) || n.contains(" $it ") } && n.split(" ").size >= 3
    }

    fun searchQuery(raw: String): String {
        var q = raw.trim()
        for (pre in listOf("ابحثلي عن", "ابحث عن", "ابحثلي", "دورلي على", "دور على", "دورلي",
            "هات معلومات عن", "معلومات عن", "مين هو", "مين هي", "ايه هو", "ايه هي",
            "ايه يعني", "يعني ايه", "يا رفيق")) {
            if (q.startsWith(pre)) q = q.removePrefix(pre).trim()
        }
        return q.trim('؟', '?', '.', ' ').ifEmpty { raw.trim() }
    }

    /** ردود مصرية متنوعة للمحادثة اليومية — بدون «لسه بتعلم». */
    fun chatReply(raw: String, name: String?, likes: String?): String {
        val n = normalize(raw)
        val call = if (name != null) " يا $name" else ""
        fun pick(vararg options: String): String =
            options[(kotlin.math.abs(n.hashCode()) % options.size)]
        return when {
            containsAny(n, "تعبان", "مرهق", "مهدود", "مش قادر") -> pick(
                "سلامتك$call، خد نفس وريّح شوية. تحب أفكرك ترتاح بعد ساعة، ولا نتكلم في حاجة خفيفة؟",
                "ألف سلامة عليك$call. اشرب ميه واقعد شوية، وأنا جنبك لو احتجت أي حاجة.")
            containsAny(n, "زعلان", "حزين", "مضايق", "مخنوق", "عيط", "ببكي") -> pick(
                "أنا سامعك$call، احكيلي اللي مضايقك على مهلك. مفيش حاجة تستاهل تخليك كده لوحدك.",
                "حقك تزعل$call. قولّي حصل ايه، وهنفكر مع بعض خطوة خطوة.")
            containsAny(n, "مبسوط", "فرحان", "سعيد", "الحمد لله") -> pick(
                "يا سلام$call، فرحتلك! ربنا يديمها عليك. ايه اللي بسطك كده؟",
                "الحمد لله$call، وشك منور. احكيلي الخبر الحلو.")
            containsAny(n, "زهقان", "ملل", "مليت", "فاضي") -> pick(
                "طب ما تيجي نلعب لعبة كلام$call؟ قولّي كلمة وأنا أقولك اللي بعدها، أو أقولك نكتة.",
                "الزهق ده له حل$call: نكتة، ولا معلومة غريبة، ولا نفكر في مشروع صغير؟ اختار.")
            containsAny(n, "جعان", "اكل ايه", "هاكل", "الغدا", "العشا") -> pick(
                "لو جعان على السريع$call: ساندويتش جبنة قريش بطماطم، أو بيض مسلوق. ولو عايز أكلة تشبع: مكرونة بالصلصة وفراخ.",
                "أقترح عليك$call كشري لو مزاجك مصري أصيل، أو فتة لو عايز تدلع نفسك.")
            containsAny(n, "عايز انام", "هنام", "نعسان", "اصحي امتي") ->
                "نام وارتاح$call، ولو عايز أصحيك في ميعاد معين قولّي: فكرني الساعة كذا أصحى."
            containsAny(n, "فلوس", "ديون", "دين", "مرتب", "شغل", "وظيفه", "رزق") -> pick(
                "ربنا يرزقك من واسع$call. لو تحب نرتب أولوياتك: ايه أقرب حاجة مستعجلة، ونفكر في خطوة صغيرة النهاردة.",
                "الفلوس ضاغطة على الكل$call، بس خطوة صغيرة كل يوم بتفرق. تحب نفكر في شغل إضافي ولا ترتيب مصاريف؟")
            containsAny(n, "بحبك", "انت حبيبي", "انت صاحبي") ->
                "وأنا بحب أكلمك$call، انت صاحبي اللي بندهلي في أي وقت."
            containsAny(n, "رايك ايه", "تنصحني", "اعمل ايه", "محتار") ->
                "رأيي$call: اكتب الاختيارات قدامك، وشوف أنهي أقرب لقلبك وأخف على جيبك ووقتك. احكيلي التفاصيل وأفكر معاك."
            containsAny(n, "اه", "ايوه", "تمام", "ماشي", "اوك", "حاضر") && n.split(" ").size <= 3 -> pick(
                "تمام$call، أنا معاك. كمّل، عايز ايه بعد كده؟",
                "حلو$call. قولّي الخطوة اللي بعدها.")
            containsAny(n, "لا", "مش عايز", "لأ") && n.split(" ").size <= 3 ->
                "خلاص$call، براحتك خالص. أنا موجود لو غيرت رأيك."
            n.contains("؟") || n.contains("?") || n.split(" ").size >= 4 -> pick(
                "سؤال حلو$call. خليني أدورلك على معلومة مظبوطة، أو قولّي تفاصيل أكتر وأجاوبك على طول.",
                "فاهم قصدك$call. لو ده سؤال معلومات قولّي «ابحث عن» وأنا أجيبلك المعلومة من مصدر حقيقي.")
            else -> pick(
                "معاك$call وسامعك. احكيلي أكتر، أو اطلب مني حاجة أعملها: تذكير، صلاة، طقس، دولار، صورة، أو أفتحلك تطبيق.",
                "حاضر$call. تحب نتكلم شوية، ولا أعملك حاجة معينة دلوقتي؟",
                "تمام$call، أنا جنبك. قولّي اللي في بالك على طول.")
        } + if (likes != null && containsAny(n, "زهقان", "فاضي")) " وانت بتحب $likes، ممكن تبدأ بيها." else ""
    }
}
