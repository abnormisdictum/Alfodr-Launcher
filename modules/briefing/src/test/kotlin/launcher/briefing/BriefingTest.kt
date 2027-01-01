package launcher.briefing

import launcher.contracts.Agent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingTest {
    private val agent = Agent("1", "Jeeves", "Be quick.")

    private fun told(atOnce: Set<String>, find: Set<String> = emptySet(), outside: Boolean = false) = Briefing().whole(agent, atOnce, find, outside, "- Likes tea", "noon")

    @Test fun `shows only examples of tools that are there`() {
        val told = told(atOnce = setOf("call", "something_else"), find = setOf("call", "phone_status"))
        assertTrue(told, "\ncalls: \"Ring my sister\": call.\ndevice: \"Is it charging?\": search_phone_tools device, then phone_status.\n" in told)
        assertFalse(told, "missed_calls" in told || "email:" in told || "something_else" in told)
        assertFalse("without any tool there is nothing to show", "Examples" in told(emptySet()))
    }

    @Test fun `tells who the agent is, and what it knows`() {
        val told = told(emptySet())
        assertTrue(told, told.endsWith("\nIt is noon.\nWhat you know about the user:\n- Likes tea"))
        assertTrue("The user calls you Jeeves." in told && "Be quick." in told)
        assertEquals(listOf(false, true), listOf(false, true).map { "servers outside this phone" in told(emptySet(), outside = it) })
    }

    @Test fun `a small model gets the short text`() {
        val short = Briefing().short(agent, outside = false, "")
        assertTrue(short.length < told(emptySet()).length / 2)
        assertTrue("Be quick." in short && "What you know" !in short && "Examples" !in short)
    }
}
