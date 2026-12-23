package com.krishna.ai

import com.krishna.ai.ai.GeminiAgentClient
import com.krishna.ai.ai.GeminiAgentException
import com.krishna.ai.core.AgentActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiAgentClientTest {

    private val client = GeminiAgentClient()

    @Test
    fun parsesModernInteractionsStepsModelOutput() {
        val payload = """
            {
              "steps": [
                {
                  "type": "model_output",
                  "content": [
                    {
                      "type": "text",
                      "text": "{\"thought\":\"Open Play Store\",\"status\":\"done\",\"spoken_reply_hinglish\":\"Ji Sir, Play Store khol diya hai!\",\"next_action\":{\"type\":\"OPEN_PLAY_STORE\",\"target_text\":\"telegram\",\"reason\":\"Find Telegram\"}}"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val plan = client.parsePlanFromResponseJson(payload)
        assertEquals("done", plan.status)
        assertEquals(AgentActionType.OPEN_PLAY_STORE, plan.nextAction.type)
        assertEquals("telegram", plan.nextAction.targetText)
        assertTrue(plan.spokenReplyHinglish.contains("Sir"))
    }

    @Test
    fun parsesOpenWebsiteWithOutputsFallback() {
        val payload = """
            {
              "outputs": [
                {
                  "text": "```json\n{\"thought\":\"Open site\",\"status\":\"done\",\"spoken_reply_hinglish\":\"Ji Sir, Chrome mein khol raha hoon.\",\"next_action\":{\"type\":\"OPEN_WEBSITE\",\"target_text\":\"https://youtube.com\",\"reason\":\"Open YouTube\"}}\n```"
                }
              ]
            }
        """.trimIndent()
        val plan = client.parsePlanFromResponseJson(payload)
        assertEquals(AgentActionType.OPEN_WEBSITE, plan.nextAction.type)
    }

    @Test(expected = GeminiAgentException::class)
    fun rejectsMalformedResponse() {
        client.parsePlanFromResponseJson("{bad json")
    }
}
