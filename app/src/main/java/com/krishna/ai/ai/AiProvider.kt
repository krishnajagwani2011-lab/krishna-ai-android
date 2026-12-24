package com.krishna.ai.ai

import com.krishna.ai.core.AiMode
import com.krishna.ai.core.ChatMessage
import com.krishna.ai.core.DeviceHealthSnapshot
import com.krishna.ai.core.GeminiPlanResponse
import com.krishna.ai.core.NotificationEntry

/**
 * Modular AI provider interface so KRISHNA AI can swap between Direct Gemini BYOK
 * and the secure Cloud Run / Firebase Backend Gateway without rebuilding the app.
 */
interface AiProvider {
    val providerName: String

    suspend fun planOrRespond(
        mode: AiMode,
        assistantName: String,
        personalityHint: String,
        userCommand: String,
        activePackage: String,
        screenSummary: String,
        health: DeviceHealthSnapshot,
        recentNotifications: List<NotificationEntry>,
        memoriesSummary: String,
        chatHistory: List<ChatMessage>,
        installedAppsSummary: String,
        stepHistory: List<String>,
        imageBase64: String? = null,
        imageMimeType: String? = null
    ): GeminiPlanResponse

    suspend fun testConnection(): Pair<Boolean, String>
}
