package com.krishna.ai

import com.krishna.ai.firebase.AuthUserSession
import com.krishna.ai.ai.MaxBrainReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthSessionAndMaxBrainTest {

    @Test
    fun authSessionExtractsFirstNameAndFallback() {
        val full = AuthUserSession(
            uid = "u123",
            email = "krishna@example.com",
            displayName = "Krishna Jagwani",
            photoUrl = "",
            idToken = "tok",
            refreshToken = "ref",
            expiresAtMs = System.currentTimeMillis() + 3_600_000L
        )
        assertEquals("Krishna", full.firstName)
        assertFalse(full.isExpired)

        val blankName = full.copy(displayName = "   ")
        assertEquals("Krishna", blankName.firstName)
    }

    @Test
    fun authSessionDetectsExpirationWithSafetyMargin() {
        val soonExpiring = AuthUserSession(
            uid = "u123",
            email = "k@example.com",
            displayName = "Aarav",
            photoUrl = "",
            idToken = "tok",
            refreshToken = "ref",
            expiresAtMs = System.currentTimeMillis() + 30_000L
        )
        assertTrue(soonExpiring.isExpired)
        assertEquals("Aarav", soonExpiring.firstName)
    }

    @Test
    fun maxBrainReplyHoldsEngineMetadata() {
        val reply = MaxBrainReply(reply = "Hey Krishna!", engine = "groq-backup")
        assertEquals("Hey Krishna!", reply.reply)
        assertEquals("groq-backup", reply.engine)
    }
}
