package launcher.backend

import launcher.contracts.Domain
import launcher.contracts.Tool
import launcher.contracts.ToolCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneWordsTest {
    private val call = """PHONE send_message {"person":"Dad","message":"I'm {late}"}"""
    private val domains = listOf(Domain.CALLS, Domain.CLOCK)

    @Test fun `tells an agent what the phone can do`() {
        val briefing = phoneBriefing(domains, "Be brief.")
        assertTrue("Areas: calls (also who called), clock (alarms, timers, reminders)." in briefing)
        assertTrue("How the user wants you to be: Be brief.\n" in briefing && briefing.endsWith("User: "))
        assertTrue("How the user" !in phoneBriefing(domains, ""))
    }

    @Test fun `reminds an agent of the phone, and how to end a conversation`() {
        assertTrue("PHONE and one of: calls, clock)" in phoneReminder(domains))
        listOf("Goodbye! PHONE end_conversation", "Bye!\nPHONE end_conversation {}").forEach { assertEquals(it, "end_conversation", phoneCall(it)?.tool) }
        assertEquals("Goodbye!", withoutPhoneCall("Goodbye! PHONE end_conversation"))
        assertTrue("PHONE end_conversation" in endingInWords())
    }

    @Test fun `tells the tools of a domain, and the choices on this phone`() {
        val call = Tool("call", "Call someone.", mapOf("person" to "", "why" to "a reason"), setOf("why"))
        val lines = "PHONE call {person, why?: a reason} Call someone."
        val last = "Now answer with the one line that does what the user asked, filled in like PHONE call {\"person\":\"…\"}"
        assertEquals("$lines\nSIM cards: Work, Home\n$last", toolsInWords(listOf(call), "SIM cards: Work, Home"))
        assertEquals("$lines\n$last", toolsInWords(listOf(call), ""))
        assertTrue("person is missing.\nThe tool is: $lines\n" in phoneRefusal("person is missing.", call))
        assertEquals("Phone's result: not done. There is no tool x.", phoneRefusal("There is no tool x.", null))
    }

    @Test fun `finds what an agent wants from the phone`() {
        val wanted = ToolCall("PHONE", "send_message", mapOf("person" to "Dad", "message" to "I'm {late}"))
        val old = """PHONE {"tool":"send_message","values":{"person":"Dad","message":"I'm {late}"}}"""
        listOf(call, "Sure.\n$call", "```\n$call\n```", "**$call", "PHONE messages\n$call", call.replace("PHONE", "PHONE messages"), call.replace("person", "person?"), old).forEach { assertEquals(it, wanted, phoneCall(it)) }
        listOf("PHONE calendar", "PHONE: calendar", "`PHONE calendar`", "PHONE calendar friday").forEach { assertEquals(it, ToolCall("PHONE", "calendar", emptyMap()), phoneCall(it)) }
        listOf("Your PHONE is fine.", "PHONE is on", "PHONE {broken", "").forEach { assertNull(it, phoneCall(it)) }
    }

    @Test fun `notices an agent that wants the phone but asks in another way`() {
        listOf("PHONE {broken", "PHONE call {broken", "I tried to use a tool that is not available (read_mail). Please try again.", "The model called a tool that is not available (search_phone_tools).").forEach { assertTrue(it, askedWrongly(it)) }
        listOf(call, "Your PHONE is fine.", "It rains.", "").forEach { assertTrue(it, !askedWrongly(it)) }
        assertTrue("PHONE email" in phoneCorrection())
    }

    @Test fun `never shows such a line, also while it is written`() {
        val answer = "Sure.\n$call"
        (6..answer.length).forEach { assertEquals("Sure.", withoutPhoneCall(answer.take(it))) }
        assertEquals("Your PHONE is on", withoutPhoneCall("Your PHONE is on"))
    }
}
