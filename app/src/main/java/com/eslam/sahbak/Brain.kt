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
        t = t.replace('إ', 'ا').replace('أ', 'ا').replace('آ', 'ا')
            .replace('ة', 'ه').replace('ى', 'ي').replace('ؤ', 'و').replace('ئ', 'ي')
        t = t.replace(Regex("[ً-ٰٟ]"), "")
        t = t.replace(Regex("[؟?!.,،؛:]"), " ")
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

    /**
     * فهم التذكير: «فكرني بعد ١٠ دقايق اشرب ميه» / «فكرني كمان ساعة بالمكالمة» /
     * «فكرني الساعة ٧ ونص بالليل اصلي» / «فكرني الساعة 19:30 ...»
     */
    fun parseReminder(raw: String): ReminderSpec? {
        val n = normalize(raw)
        if (!containsAny(n, "فكرني", "ذكرني", "نبهني", "صحيني")) return null

        fun cleanText(s: String): String {
            var t = s.trim()
            t = t.removePrefix("ب").removePrefix("ان ").removePrefix("اني ").trim()
            return t.ifEmpty { "التذكير اللي طلبته" }
        }

        // بعد / كمان X دقيقة أو ساعة
        val delay = Regex("(?:بعد|كمان)\\s+(\\d+)\\s*(دقيقه|دقايق|دقائق|ساعه|ساعات|ساعتين)?").find(n)
        if (delay != null) {
            val num = delay.groupValues[1].toLongOrNull() ?: return null
            val unit = delay.groupValues[2]
            val minutes = when {
                unit.startsWith("ساع") -> num * 60
                else -> num
            }
            val after = n.substring(delay.range.last + 1)
            return ReminderSpec(minutes.coerceAtLeast(1), null, 0, cleanText(after))
        }
        if (containsAny(n, "بعد ساعه", "كمان ساعه")) {
            val after = n.substringAfter("ساعه")
            return ReminderSpec(60, null, 0, cleanText(after))
        }
        if (containsAny(n, "بعد نص ساعه", "كمان نص ساعه")) {
            val after = n.substringAfter("نص ساعه")
            return ReminderSpec(30, null, 0, cleanText(after))
        }

        // الساعة H[:MM] [ونص|وربع] [الصبح|بالليل...]
        val clock = Regex("الساعه\\s+(\\d{1,2})(?::(\\d{1,2}))?\\s*(ونص|وربع|الا ربع)?\\s*(الصبح|الضهر|العصر|المغرب|بالليل|مساء|بليل)?").find(n)
        if (clock != null) {
            var hour = clock.groupValues[1].toIntOrNull() ?: return null
            var minute = clock.groupValues[2].toIntOrNull() ?: 0
            when (clock.groupValues[3]) {
                "ونص" -> minute = 30
                "وربع" -> minute = 15
                "الا ربع" -> { minute = 45; hour -= 1 }
            }
            val period = clock.groupValues[4]
            if (period in listOf("بالليل", "مساء", "بليل", "المغرب", "العصر") && hour < 12) hour += 12
            if (period == "الضهر" && hour < 12) hour += 12
            if (hour !in 0..23 || minute !in 0..59) return null
            val after = n.substring(clock.range.last + 1)
            return ReminderSpec(null, hour, minute, cleanText(after))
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

    val jokes = listOf(
        "مرة واحد اشترى ساعة ضد الميه، حطها في الحوض وفضل مستنيها تعوم.",
        "مرة نملة اتجوزت فيل، وبعد سنة جابوا نملة شايلة الفيل وبتقول ده ابني بس واخد من ابوه.",
        "مرة واحد راح للدكتور قاله كل ما اشرب شاي عيني بتوجعني، قاله شيل المعلقة من الكوباية.",
        "مرة سمكة راحت للدكتور، قالها عندك ايه؟ قالتله مش عارفة، انا حاسة اني غرقانة في الشغل."
    )
}
