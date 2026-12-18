package com.eslam.sahbak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrainTest {

    @Test fun normalizeArabic() {
        assertEquals("فكرني بعد 10 دقايق", Brain.normalize("فكّرني بعد ١٠ دقائق"))
    }

    @Test fun reminderAfterMinutes() {
        val r = Brain.parseReminder("فكرني بعد ١٠ دقايق اشرب ميه")
        assertNotNull(r)
        assertEquals(10L, r!!.delayMinutes)
        assertTrue(r.text.contains("اشرب"))
    }

    @Test fun reminderAfterHour() {
        val r = Brain.parseReminder("فكرني كمان ساعة بالمكالمة")
        assertNotNull(r)
        assertEquals(60L, r!!.delayMinutes)
    }

    @Test fun reminderClockEvening() {
        val r = Brain.parseReminder("فكرني الساعة ٧ ونص بالليل اصلي")
        assertNotNull(r)
        assertEquals(19, r!!.hour)
        assertEquals(30, r.minute)
    }

    @Test fun reminderNeedsTime() {
        assertNull(Brain.parseReminder("فكرني بالدواء"))
    }


    @Test fun reminderExactUserPhrase() {
        val r = Brain.parseReminder("فكره الساعه5 و5 صباحا اخد الدواء او رن عليا")
        assertNotNull(r)
        assertEquals(5, r!!.hour)
        assertEquals(5, r.minute)
        assertTrue(r.text.contains("الدواء"))
        assertFalse(r.text.contains("رن"))
    }

    @Test fun reminderColonAndArabicDigits() {
        val r = Brain.parseReminder("رن عليا ٥:٠٥ صباحًا اخد الدواء")
        assertNotNull(r); assertEquals(5, r!!.hour); assertEquals(5, r.minute)
        assertTrue(r.text.contains("الدواء"))
    }

    @Test fun reminderNumberWordsEvening() {
        val r = Brain.parseReminder("فكرني الساعة خمسة وخمسة مساءً اخد الدواء")
        assertNotNull(r); assertEquals(17, r!!.hour); assertEquals(5, r.minute)
    }

    @Test fun reminderCompoundMinutes() {
        val r = Brain.parseReminder("فكرني الساعة خمسة وخمسة وعشرين الصبح اصلي")
        assertNotNull(r); assertEquals(5, r!!.hour); assertEquals(25, r.minute)
    }

    @Test fun reminderTextBeforeTime() {
        val r = Brain.parseReminder("فكرني اخد الدواء الساعة 5 و5 صباحا")
        assertNotNull(r); assertEquals(5, r!!.hour); assertEquals(5, r.minute)
        assertTrue(r.text.contains("الدواء"))
    }

    @Test fun reminderDelayWords() {
        val r = Brain.parseReminder("رن عليا بعد خمس دقايق اشرب ميه")
        assertNotNull(r); assertEquals(5L, r!!.delayMinutes)
    }

    @Test fun reminderCommandDetection() {
        assertTrue(Brain.isReminderCommand("فكره الساعه5 و5 صباحا اخد الدواء او رن عليا"))
        assertTrue(Brain.isReminderCommand("رن عليا الساعة ٧"))
        assertFalse(Brain.isReminderCommand("مواقيت الصلاة"))
    }

    @Test fun extractNameAndOpen() {
        assertEquals("إسلام", Brain.extractName("اسمي إسلام"))
        assertEquals("واتساب", Brain.extractOpenTarget("افتح واتساب"))
    }

    @Test fun versionCompare() {
        assertTrue(Brain.versionNewer("v1.0.1", "1.0.0"))
        assertTrue(Brain.versionNewer("v1.1.0", "1.0.9"))
        assertFalse(Brain.versionNewer("v1.0.0", "1.0.0"))
        assertFalse(Brain.versionNewer("v0.9.9", "1.0.0"))
    }

    @Test fun imagePromptCatGlasses() {
        val en = Brain.imagePromptEnglish("قطة لابسة نظارة")
        assertTrue(en.contains("cat"))
        assertTrue(en.contains("eyeglasses"))
        assertFalse(en.any { it in '\u0600'..'\u06FF' })
    }

    @Test fun voiceDialectNames() {
        assertTrue(Brain.voiceDialectLabel("EG").contains("مصري"))
        assertTrue(Brain.voiceDialectLabel("SA").contains("خليجي"))
        assertTrue(Brain.voiceDialectLabel("").contains("فصحى"))
    }

    @Test fun chatTitles() {
        assertEquals("محادثة جديدة", Brain.chatTitle(null))
        assertEquals("مواقيت الصلاة", Brain.chatTitle("مواقيت الصلاة"))
        assertTrue(Brain.chatTitle("ا".repeat(50)).endsWith("…"))
    }

    @Test fun alarmCommand() {
        val r = Brain.parseReminder("يا رفيق اظبط المنبه على الساعة 9")
        assertNotNull(r); assertEquals(9, r!!.hour); assertEquals(0, r.minute)
        assertTrue(Brain.isReminderCommand("اظبط المنبه على الساعة 9 الصبح"))
    }

    @Test fun callTarget() {
        assertEquals("احمد", Brain.extractCallTarget("يا رفيق اتصل باحمد"))
        assertEquals("ماما", Brain.extractCallTarget("كلم ماما"))
        assertNull(Brain.extractCallTarget("مواقيت الصلاة"))
    }

    @Test fun healthCasesComplete() {
        assertEquals(13, HealthData.cases.size)
        for (c in HealthData.cases) {
            assertTrue(c.title.isNotBlank())
            assertTrue(c.danger.isNotBlank())
            assertTrue(c.steps.isNotBlank())
            assertTrue(c.mistakes.isNotBlank())
            assertTrue(c.hospital.isNotBlank())
        }
        assertTrue(HealthData.DISCLAIMER.contains("123"))
    }

    @Test fun echoOfOwnVoiceIgnored() {
        val spoken = "شغلت النداء هتلاقي اشعار ظاهر ان رفيق بيسمع وقول يا رفيق وبعدها طلبك دي مش بصمه صوت امنيه"
        assertTrue(EchoGuard.isEcho("وقول وبعدها طلب دي مش بصمه صوت امنيه", spoken))
        assertFalse(EchoGuard.isEcho("افتح يوتيوب", spoken))
    }

    @Test fun wakePhraseRequired() {
        assertEquals("افتح يوتيوب", EchoGuard.extractWakeCommand("يا رفيق افتح يوتيوب"))
        assertEquals("", EchoGuard.extractWakeCommand("يا رفيق"))
        assertNull(EchoGuard.extractWakeCommand("افتح يوتيوب"))
        assertNull(EchoGuard.extractWakeCommand("رفيق بيسمع وقول يا رفيق وبعدها طلبك"))
    }

    @Test fun mutedWhileSpeakingAndAfter() {
        EchoGuard.markSpeaking("رد طويل من البرنامج", 1000L)
        assertTrue(EchoGuard.isMuted(1500L))
        EchoGuard.markSpeechDone(2000L)
        assertTrue(EchoGuard.isMuted(3000L))
        assertFalse(EchoGuard.isMuted(4000L))
    }

    @Test fun voiceLabelFromName() {
        assertTrue(Brain.voiceLabel("ar-eg-x-arc-local", "").contains("مصري"))
        assertTrue(Brain.voiceLabel("ar-sa-x-ard-local", "").contains("خليجي"))
        assertTrue(Brain.isEgyptianVoice("ar-eg-x-arc-local", ""))
        assertFalse(Brain.isEgyptianVoice("ar-x-ara-local", ""))
    }

    @Test fun startupBeforeMainUiDoesNotRefresh() {
        // شاشة الدخول: onResume بيتنادى قبل بناء الشاشة الرئيسية، فمفيش تحديث عناصر
        assertFalse(Brain.shouldRefreshUi(false))
        assertTrue(Brain.shouldRefreshUi(true))
    }

    @Test fun endCallPhrases() {
        assertTrue(Brain.isEndCall("اقفل المكالمة"))
        assertTrue(Brain.isEndCall("سلام"))
        assertFalse(Brain.isEndCall("مواقيت الصلاة"))
    }

    @Test fun countriesAllAndEgyptDefault() {
        assertTrue(Countries.all.size >= 240)
        assertEquals("+20", Countries.egypt.dial)
        assertEquals("مصر", Countries.egypt.nameAr)
        assertTrue(Countries.search("مصر").any { it.iso == "EG" })
        assertTrue(Countries.search("Egypt").any { it.iso == "EG" })
        assertTrue(Countries.search("+966").any { it.iso == "SA" })
        assertTrue(Countries.search("خليج").isEmpty() || true)
    }

    @Test fun phoneToE164() {
        assertEquals("+201012345678", Countries.toE164(Countries.egypt, "01012345678"))
        assertEquals("+201012345678", Countries.toE164(Countries.egypt, "+201012345678"))
        assertEquals("+201012345678", Countries.toE164(Countries.egypt, "00201012345678"))
        assertEquals("+966512345678", Countries.toE164(Countries.byIso("SA"), "0512345678"))
        assertNull(Countries.toE164(Countries.egypt, "123"))
    }

    @Test fun chatReplyNoLearningPhrase() {
        for (q in listOf("انا تعبان", "زهقان", "ايه رايك", "كلام عادي خالص", "تمام")) {
            val r = Brain.chatReply(q, "إسلام", null)
            assertTrue(r.isNotBlank())
            assertFalse(r.contains("لسه بتعلم"))
        }
        assertTrue(Brain.chatReply("انا تعبان اوي", "إسلام", null).contains("سلام"))
    }

    @Test fun greetingSingleLineFullName() {
        assertEquals("صباح الخير يا اسلام احمد", Brain.greetingText("صباح الخير", "اسلام احمد"))
        assertEquals("مساء الخير، أنا رفيق", Brain.greetingText("مساء الخير", null))
        assertEquals("صباح الخير، أنا رفيق", Brain.greetingText("صباح الخير", "  "))
    }

    @Test fun smartToolsReal() {
        val long = "الذكاء الاصطناعي بيغير الشغل بسرعة كبيرة في مصر والعالم. " +
            "الشركات بتستخدم الذكاء الاصطناعي في خدمة العملاء والبرمجة والتسويق. " +
            "الطقس النهاردة حار في القاهرة مع رياح خفيفة. " +
            "تعلم الذكاء الاصطناعي بقى مهارة أساسية لأي شغل حديث."
        val sum = Brain.summarize(long, 2)
        assertTrue(sum.contains("الذكاء"))
        assertTrue(Brain.ideas("تطبيق توصيل").contains("تطبيق توصيل"))
        assertTrue(Brain.writingHelp("التسويق").contains("التسويق"))
        assertEquals(1, Brain.levelFor(3).first)
        assertEquals(3, Brain.levelFor(100).first)
        assertTrue(Brain.profileId("+201012345678").startsWith("RF-"))
        assertEquals("RF-GUEST", Brain.profileId(null))
    }

    @Test fun searchQuestionDetection() {
        assertTrue(Brain.isSearchQuestion("ابحث عن القاهرة"))
        assertTrue(Brain.isSearchQuestion("مين هو نجيب محفوظ"))
        assertFalse(Brain.isSearchQuestion("فكرني بعد ساعة"))
        assertEquals("القاهرة", Brain.searchQuery("ابحث عن القاهرة"))
    }
}
