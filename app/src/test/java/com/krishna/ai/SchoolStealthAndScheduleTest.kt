package com.krishna.ai

import com.krishna.ai.agent.MessageDraftParser
import com.krishna.ai.automation.DynamicScheduleParser
import com.krishna.ai.automation.DynamicTimeParser
import com.krishna.ai.automation.ScheduledActionScheduler
import com.krishna.ai.automation.ScheduledActionType
import com.krishna.ai.automation.StealthCommandParser
import com.krishna.ai.device.HyperOsHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SchoolStealthAndScheduleTest {

    @Test
    fun parsesDynamicStealthLockAndUnlockCommands() {
        val base = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 24, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val lockTimed = StealthCommandParser.parse("Max, Instagram aur Free Fire hide kar do, main 2 baje school se wapas aaunga", base)
        assertNotNull(lockTimed)
        assertFalse(lockTimed!!.isUnlock)
        assertTrue(lockTimed.appNames.any { it.equals("Instagram", ignoreCase = true) })
        assertTrue(lockTimed.appNames.any { it.equals("Free Fire", ignoreCase = true) })
        assertNotNull(lockTimed.unlockAtMs)
        val cal = Calendar.getInstance().apply { timeInMillis = lockTimed.unlockAtMs!! }
        assertEquals(14, cal.get(Calendar.HOUR_OF_DAY))

        val lockManual = StealthCommandParser.parse("Max, YouTube aur Telegram lock kar do jab tak main wapas na aaun", base)
        assertNotNull(lockManual)
        assertNull(lockManual!!.unlockAtMs)
        assertTrue(lockManual.appNames.any { it.equals("YouTube", ignoreCase = true) })

        val unlock = StealthCommandParser.parse("Max, main wapas aa gaya, sab apps unhide kar do", base)
        assertNotNull(unlock)
        assertTrue(unlock!!.isUnlock)

        assertNull(StealthCommandParser.parse("faltu background app band kar do", base))
    }

    @Test
    fun parsesDynamicScheduledSmsCallAndWhatsApp() {
        val base = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 24, 6, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val sms = DynamicScheduleParser.parse("Max, subah 7 baje Mayank ko SMS bhej dena ki main school aa raha hu", base)
        assertNotNull(sms)
        assertEquals(ScheduledActionType.SMS, sms!!.actionType)
        assertEquals("Mayank", sms.recipientName)
        assertEquals("main school aa raha hu", sms.messageBody)
        assertEquals(7, Calendar.getInstance().apply { timeInMillis = sms.triggerAtMs }.get(Calendar.HOUR_OF_DAY))

        val call = DynamicScheduleParser.parse("Max, 8 am Papa ko call laga dena", base)
        assertNotNull(call)
        assertEquals(ScheduledActionType.CALL, call!!.actionType)
        assertEquals("Papa", call.recipientName)

        val wa = DynamicScheduleParser.parse("Max, raat 10 baje Rahul ko WhatsApp pe message bhej dena ki good night", base)
        assertNotNull(wa)
        assertEquals(ScheduledActionType.WHATSAPP, wa!!.actionType)
        assertEquals("Rahul", wa.recipientName)
        assertEquals("good night", wa.messageBody)
        assertEquals(22, Calendar.getInstance().apply { timeInMillis = wa.triggerAtMs }.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun parsesRelativeTimesAndWhatsAppUrlAndDrafts() {
        val now = 1_700_000_000_000L
        val rel = DynamicTimeParser.parseTime("30 min baad", now)
        assertNotNull(rel)
        assertEquals(now + 30 * 60_000L, rel!!.triggerAtMs)

        val url = ScheduledActionScheduler.buildWhatsAppUrl("+91 98765 43210", "hello bhai")
        assertEquals("https://api.whatsapp.com/send?phone=919876543210&text=hello+bhai", url)

        val draft = MessageDraftParser.parse("Max, Harsh ko WhatsApp pe message bhej do: hello bhai")
        assertNotNull(draft)
        assertEquals("whatsapp", draft!!.channel)
        assertEquals("Harsh", draft.recipient)
        assertEquals("hello bhai", draft.messageBody)

        assertTrue(HyperOsHelper.isXiaomiFamily("Xiaomi", "Redmi"))
        assertTrue(HyperOsHelper.isXiaomiFamily("Xiaomi", "POCO"))
        assertFalse(HyperOsHelper.isXiaomiFamily("Samsung", "samsung"))
    }
}
