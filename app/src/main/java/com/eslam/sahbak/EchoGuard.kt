package com.eslam.sahbak

/**
 * حماية من سماع البرنامج لصوته: أثناء النطق وبعده بمهلة لا نسمع،
 * وأي نص مطابق لآخر رد منطوق يُتجاهل، ولا يُنفذ طلب إلا بعد «يا رفيق» واضحة.
 */
object EchoGuard {
    @Volatile var lastSpoken: String = ""
        private set
    @Volatile private var muteUntilMs: Long = 0L

    /** يُستدعى قبل/عند بدء النطق: كتم السمع طوال مدة النطق التقديرية + مهلة. */
    fun markSpeaking(text: String, nowMs: Long = System.currentTimeMillis()) {
        lastSpoken = text
        val estMs = (text.length * 110L).coerceIn(2000L, 30000L)
        muteUntilMs = maxOf(muteUntilMs, nowMs + estMs + 1500L)
    }

    /** يُستدعى عند انتهاء النطق فعليًا: مهلة قصيرة بعد الصوت قبل فتح السمع. */
    fun markSpeechDone(nowMs: Long = System.currentTimeMillis()) {
        muteUntilMs = maxOf(muteUntilMs, nowMs + 1500L)
        // النطق خلص فعليًا، فالكتم التقديري الطويل ما عادش لازم
        if (muteUntilMs > nowMs + 2500L) muteUntilMs = nowMs + 1500L
    }

    fun isMuted(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs < muteUntilMs
    fun muteRemainingMs(nowMs: Long = System.currentTimeMillis()): Long =
        (muteUntilMs - nowMs).coerceAtLeast(0L)

    private fun tokens(s: String): List<String> =
        Brain.normalize(s).split(' ').filter { it.length >= 2 }

    /** هل النص المسموع صدى لآخر رد منطوق؟ (تطابق أو احتواء أو أغلب الكلمات منه) */
    fun isEcho(heard: String, spoken: String = lastSpoken): Boolean {
        if (spoken.isBlank() || heard.isBlank()) return false
        val h = Brain.normalize(heard)
        val s = Brain.normalize(spoken)
        if (h.length >= 8 && (s.contains(h) || h.contains(s))) return true
        val ht = tokens(heard)
        if (ht.size < 3) return false
        val st = tokens(spoken).toSet()
        val overlap = ht.count { it in st }
        return overlap >= 3 && overlap.toDouble() / ht.size >= 0.6
    }

    /**
     * استخراج الطلب بعد «يا رفيق» الواضحة فقط.
     * يرجع null لو مفيش نداء واضح، و"" لو النداء لوحده، أو نص الطلب.
     */
    fun extractWakeCommand(heard: String): String? {
        val n = Brain.normalize(heard)
        val phrases = listOf("يا رفيق", "يارفيق", "يا رفيقي")
        for (p in phrases) {
            val idx = n.indexOf(p)
            if (idx >= 0) {
                // النداء لازم يكون في أول الكلام تقريبًا، مش وسط جملة البرنامج نفسه
                if (idx > 12) return null
                return n.substring(idx + p.length).trim()
            }
        }
        return null
    }

    fun shouldIgnore(heard: String, nowMs: Long = System.currentTimeMillis()): Boolean =
        isMuted(nowMs) || isEcho(heard)
}
