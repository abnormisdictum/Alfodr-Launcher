package launcher.backend

import launcher.contracts.Domain
import launcher.contracts.Tool
import launcher.contracts.ToolCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneWordsTest {
    private val call = """PHONE {"tool":"send_message","values":{"person":"Dad","message":"I'm {late}"}}"""

    @Test fun `tells an agent what the phone can do`() {
        val briefing = phoneBriefing(listOf(Domain.PHONE, Domain.CLOCK), "Be brief.")
        assertTrue("- phone: calls\n- clock: alarms, timers and reminders" in briefing)
        assertTrue("Be brief." in briefing && briefing.endsWith("The user says:\n"))
        assertEquals("search_phone_tools", phoneCall(briefing)?.tool)
    }

    @Test fun `tells an agent how to end a conversation`() {
        assertEquals("end_conversation", phoneCall("Bye!\n" + Regex("PHONE .*}").find(endingInWords())!!.value)?.tool)
    }

    @Test fun `tells the tools of a domain, and the choices on this phone`() {
        val call = Tool("call", "Call someone.", mapOf("person" to "A name", "why" to "A reason"), setOf("why"))
        assertEquals("The tools:\n- call: Call someone. \"person\": A name. \"why\" (optional): A reason.\nOn this phone:\nSIM cards: Work, Home", toolsInWords(listOf(call), listOf("SIM cards: Work, Home")))
        assertTrue("On this phone" !in toolsInWords(listOf(call), emptyList()))
    }

    @Test fun `finds what an agent wants from the phone`() {
        val wanted = ToolCall("PHONE", "send_message", mapOf("person" to "Dad", "message" to "I'm {late}"))
        listOf(call, "Sure.\n$call", "```\n$call\n```", "**$call").forEach { assertEquals(it, wanted, phoneCall(it)) }
        listOf("Your PHONE is fine.", "PHONE {broken", "").forEach { assertNull(it, phoneCall(it)) }
    }

    @Test fun `notices an agent that wants the phone but asks in another way`() {
        listOf("PHONE {broken", "I tried to use a tool that is not available (read_mail). Please try again.", "The model called a tool that is not available (search_phone_tools).").forEach { assertTrue(it, askedWrongly(it)) }
        listOf(call, "Your PHONE is fine.", "It rains.", "").forEach { assertTrue(it, !askedWrongly(it)) }
        listOf(phoneReminder(), phoneCorrection()).forEach { assertTrue(it, """PHONE {"tool":"search_phone_tools"""" in it) }
    }

    @Test fun `never shows such a line, also while it is written`() {
        val answer = "Sure.\n$call"
        (6..answer.length).forEach { assertEquals("Sure.", withoutPhoneCall(answer.take(it))) }
        assertEquals("Your PHONE is on", withoutPhoneCall("Your PHONE is on"))
    }
}
