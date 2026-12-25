package com.krishna.ai

import com.krishna.ai.core.AgentStatus
import com.krishna.ai.live.LiveConnState
import com.krishna.ai.ui.OrbVisualState
import com.krishna.ai.ui.toOrbVisualState
import org.junit.Assert.assertEquals
import org.junit.Test

class OrbVisualStateTest {

    @Test
    fun mapsAgentAndLiveStatesToExpectedOrbVisuals() {
        assertEquals(OrbVisualState.IDLE, AgentStatus.IDLE.toOrbVisualState())
        assertEquals(OrbVisualState.LISTENING, AgentStatus.LISTENING.toOrbVisualState())
        assertEquals(OrbVisualState.THINKING, AgentStatus.THINKING.toOrbVisualState())
        assertEquals(OrbVisualState.EXECUTING, AgentStatus.ACTING.toOrbVisualState())
        assertEquals(OrbVisualState.SPEAKING, AgentStatus.SPEAKING.toOrbVisualState())
        assertEquals(OrbVisualState.ATTENTION, AgentStatus.WAITING_APPROVAL.toOrbVisualState())
        assertEquals(OrbVisualState.ERROR, AgentStatus.BLOCKED.toOrbVisualState())
        assertEquals(OrbVisualState.ERROR, AgentStatus.ERROR.toOrbVisualState())

        assertEquals(OrbVisualState.IDLE, LiveConnState.IDLE.toOrbVisualState())
        assertEquals(OrbVisualState.THINKING, LiveConnState.CONNECTING.toOrbVisualState())
        assertEquals(OrbVisualState.LISTENING, LiveConnState.LIVE.toOrbVisualState())
        assertEquals(OrbVisualState.SPEAKING, LiveConnState.SPEAKING.toOrbVisualState())
        assertEquals(OrbVisualState.ERROR, LiveConnState.ERROR.toOrbVisualState())
    }
}
