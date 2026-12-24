package com.krishna.ai

import com.krishna.ai.core.AgentActionType
import com.krishna.ai.core.AgentStep
import com.krishna.ai.core.AiMode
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

    @Test
    fun protectsEssentialAndBankingPackagesFromBackgroundKill() {
        assertTrue(SecurityPolicy.isProtectedFromKill("com.krishna.ai", "com.krishna.ai"))
        assertTrue(SecurityPolicy.isProtectedFromKill("com.google.android.dialer", "com.krishna.ai"))
        assertTrue(SecurityPolicy.isProtectedFromKill("com.android.deskclock", "com.krishna.ai"))
        assertTrue(SecurityPolicy.isProtectedFromKill("com.google.android.apps.nbu.paisa.user", "com.krishna.ai"))
        assertTrue(SecurityPolicy.isProtectedFromKill("com.android.systemui", "com.krishna.ai"))
        assertFalse(SecurityPolicy.isProtectedFromKill("com.example.randomgame", "com.krishna.ai"))
    }

    @Test
    fun rejectsSensitiveSecretsInConversationalMemory() {
        assertTrue(SecurityPolicy.containsSensitiveSecret("password=mysecret"))
        assertTrue(SecurityPolicy.containsSensitiveSecret("AIzaSyDummyFakeKey123456789012345"))
        assertTrue(SecurityPolicy.containsSensitiveSecret("OTP 445566"))
        assertTrue(SecurityPolicy.containsSensitiveSecret("4111 2222 3333 4444"))
        assertFalse(SecurityPolicy.containsSensitiveSecret("Mera exam Maths ka Monday ko hai"))
    }

    @Test
    fun detectsAppropriateAiModes() {
        assertEquals(AiMode.CODING, SecurityPolicy.detectAiMode("Kotlin compile error debug karo"))
        assertEquals(AiMode.STUDY, SecurityPolicy.detectAiMode("Class 10 Maths chapter explain karo"))
        assertEquals(AiMode.WEB_SEARCH, SecurityPolicy.detectAiMode("latest Android news search"))
        assertEquals(AiMode.PRODUCTIVITY, SecurityPolicy.detectAiMode("kal subah reminder banao"))
        assertEquals(AiMode.AUTOMATION, SecurityPolicy.detectAiMode("Chrome kholo aur RAM clean karo"))
        assertEquals(AiMode.ASSISTANT, SecurityPolicy.detectAiMode("Namaste kaise ho"))
    }

    @Test
    fun allowsSafeCleanupAndNewUtilityActions() {
        listOf(
            AgentActionType.CLEAN_BACKGROUND_APPS,
            AgentActionType.CLOSE_ACTIVE_APP,
            AgentActionType.OPEN_YOUTUBE_SEARCH,
            AgentActionType.OPEN_MAPS_SEARCH,
            AgentActionType.OPEN_CALCULATOR,
            AgentActionType.OPEN_SETTINGS,
            AgentActionType.OPEN_DIAL_SCREEN,
            AgentActionType.PREPARE_EMAIL_DRAFT,
            AgentActionType.CREATE_NOTE,
            AgentActionType.CREATE_REMINDER,
            AgentActionType.SAVE_MEMORY
        ).forEach { action ->
            assertEquals(
                PolicyDecision.ALLOW,
                SecurityPolicy.evaluate(AgentStep(action), "", SafetyMode.SAFE_STEP_BY_STEP, emptySet())
            )
        }
    }

    @Test
    fun requiresApprovalForPcRunCheckInSmartConfirmAndSafeStep() {
        val step = AgentStep(AgentActionType.PC_RUN_CHECK, targetText = "gradle_test_debug")
        assertEquals(PolicyDecision.REQUIRE_APPROVAL, SecurityPolicy.evaluate(step, "", SafetyMode.SMART_CONFIRM, emptySet()))
        assertEquals(PolicyDecision.REQUIRE_APPROVAL, SecurityPolicy.evaluate(step, "", SafetyMode.SAFE_STEP_BY_STEP, emptySet()))
        assertEquals(PolicyDecision.ALLOW, SecurityPolicy.evaluate(AgentStep(AgentActionType.PC_OPEN_APP, targetApp = "android_studio"), "", SafetyMode.SMART_CONFIRM, emptySet()))
    }
}
