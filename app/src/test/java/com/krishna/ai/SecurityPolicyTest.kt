package com.krishna.ai

import com.krishna.ai.core.AgentActionType
import com.krishna.ai.core.AgentStep
import com.krishna.ai.core.PolicyDecision
import com.krishna.ai.core.SafetyMode
import com.krishna.ai.core.SecurityPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityPolicyTest {

    @Test
    fun hardBlocksUpiAndBankingInAllModes() {
        val step = AgentStep(AgentActionType.CLICK_TEXT, "com.google.android.apps.nbu.paisa.user", "Pay")
        SafetyMode.entries.forEach { mode ->
            assertEquals(
                PolicyDecision.BLOCK,
                SecurityPolicy.evaluate(step, "com.google.android.apps.nbu.paisa.user", mode, setOf("com.google.android.apps.nbu.paisa.user"))
            )
        }
    }

    @Test
    fun allowsPlayStoreIntentButBlocksPlayStoreAutoClick() {
        val openStore = AgentStep(AgentActionType.OPEN_PLAY_STORE, targetText = "whatsapp")
        val autoClickBuy = AgentStep(AgentActionType.CLICK_TEXT, targetApp = "com.android.vending", targetText = "Buy")

        assertEquals(
            PolicyDecision.ALLOW,
            SecurityPolicy.evaluate(openStore, "", SafetyMode.SAFE_STEP_BY_STEP, emptySet())
        )
        assertEquals(
            PolicyDecision.BLOCK,
            SecurityPolicy.evaluate(autoClickBuy, "com.android.vending", SafetyMode.AUTO_EXECUTE, setOf("com.android.vending"))
        )
    }

    @Test
    fun allowsWebAndSearchIntentsAndSanitizesUrls() {
        val openWeb = AgentStep(AgentActionType.OPEN_WEBSITE, targetText = "youtube.com")
        val search = AgentStep(AgentActionType.WEB_SEARCH, targetText = "weather today")
        assertEquals(PolicyDecision.ALLOW, SecurityPolicy.evaluate(openWeb, "", SafetyMode.SMART_CONFIRM, emptySet()))
        assertEquals(PolicyDecision.ALLOW, SecurityPolicy.evaluate(search, "", SafetyMode.SAFE_STEP_BY_STEP, emptySet()))
        assertEquals("https://youtube.com", SecurityPolicy.sanitizeWebUrl("youtube.com"))
        assertEquals("http://example.com", SecurityPolicy.sanitizeWebUrl("http://example.com"))
        assertNull(SecurityPolicy.sanitizeWebUrl("javascript:alert(1)"))
        assertNull(SecurityPolicy.sanitizeWebUrl("file:///etc/passwd"))
    }

    @Test
    fun hardBlocksPasswordFields() {
        val step = AgentStep(AgentActionType.TYPE_TEXT, targetApp = "com.whatsapp", textInput = "secret")
        assertEquals(
            PolicyDecision.BLOCK,
            SecurityPolicy.evaluate(step, "com.whatsapp", SafetyMode.AUTO_EXECUTE, SecurityPolicy.DEFAULT_TRUSTED_APPS, targetIsPasswordField = true)
        )
    }

    @Test
    fun smartConfirmAndAutoExecuteAndSafeStep() {
        val sendWa = AgentStep(AgentActionType.CLICK_TEXT, targetApp = "com.whatsapp", targetText = "Send")
        val openWa = AgentStep(AgentActionType.OPEN_APP, targetApp = "com.whatsapp")
        assertEquals(PolicyDecision.ALLOW, SecurityPolicy.evaluate(openWa, "", SafetyMode.SMART_CONFIRM, SecurityPolicy.DEFAULT_TRUSTED_APPS))
        assertEquals(PolicyDecision.REQUIRE_APPROVAL, SecurityPolicy.evaluate(sendWa, "com.whatsapp", SafetyMode.SMART_CONFIRM, SecurityPolicy.DEFAULT_TRUSTED_APPS))
        assertEquals(PolicyDecision.ALLOW, SecurityPolicy.evaluate(sendWa, "com.whatsapp", SafetyMode.AUTO_EXECUTE, SecurityPolicy.DEFAULT_TRUSTED_APPS))
        assertEquals(PolicyDecision.REQUIRE_APPROVAL, SecurityPolicy.evaluate(openWa, "", SafetyMode.SAFE_STEP_BY_STEP, SecurityPolicy.DEFAULT_TRUSTED_APPS))
    }

    @Test
    fun redactsOtpCodesCleanly() {
        val redacted = SecurityPolicy.redactOtpAndSecrets("Your OTP is 982341 for login.")
        assertFalse(redacted.contains("982341"))
        assertTrue(redacted.contains("REDACTED_OTP"))
    }
}
