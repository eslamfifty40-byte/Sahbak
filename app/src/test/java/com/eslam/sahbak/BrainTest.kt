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
}
