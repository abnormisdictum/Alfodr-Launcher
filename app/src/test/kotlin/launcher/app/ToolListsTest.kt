package launcher.app

import launcher.catalogue.Catalogue
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.Domain
import launcher.contracts.KNOWLEDGE
import launcher.contracts.MEMORY
import launcher.contracts.Problem
import launcher.contracts.ToolCall
import launcher.phonetools.PhoneTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** What an AI is offered on this phone: the launcher's own phone tools and the catalogue together. */
class ToolListsTest {
    private var switchedOff = emptySet<Access>()
    private val phoneTools = PhoneTools({ emptyList() }, off = { switchedOff })
    private val catalogue = Catalogue(phoneTools::all)
    private val all = Access.entries.toSet()

    @Test fun `what is switched off isn't offered`() {
        switchedOff = setOf(Access.READ_TEXTS)
        assertTrue(catalogue.tools(small = false, all, Domain.entries.toSet()).none { it.name == "read_sms" || it.name == "read_messages" })
        assertEquals(setOf("read_sms", "read_messages"), catalogue.onPhone(all, emptySet()).filter { !it.on }.map { it.tool.name }.toSet())
        assertTrue(catalogue.onPhone(all, setOf(Domain.MESSAGES.name)).all { it.on })
        assertTrue("its answer is that access is denied", catalogue.action(ToolCall("1", "read_sms", emptyMap())) is Action.UseAppTool)
    }

    @Test fun `every tool has its own name and a line for the AI`() {
        val tools = Domain.entries.flatMap { catalogue.tools(it, all) }
        assertEquals(tools.size, tools.distinctBy { it.name }.size)
        println("TOOLS ${tools.size}: " + tools.joinToString { it.name })
    }

    @Test fun `offers an AI the tools of one domain at a time`() {
        fun names(domain: Domain, allowed: Set<Access> = all) = catalogue.tools(domain, allowed).map { it.name }
        assertEquals(listOf("send_sms", "write_in_app", "read_sms", "write_group_message", "send_attachment"), names(Domain.MESSAGES))
        assertEquals(listOf("send_sms", "write_in_app", "write_group_message", "send_attachment"), names(Domain.MESSAGES, all - Access.READ_TEXTS))
        assertTrue(names(Domain.NOTIFICATIONS, all - Access.NOTIFICATIONS).isEmpty())
        assertTrue(Domain.entries.all { names(it).isNotEmpty() })
        assertEquals(Domain.CALLS, catalogue.domainOf(ToolCall("1", "missed_calls", emptyMap())))
        assertEquals(Action.SearchTools(Domain.CLOCK), catalogue.action(ToolCall("1", "search_phone_tools", mapOf("domain" to "clock"))))
        assertThrows("a part of the phone is no tool", Problem::class.java) { catalogue.action(ToolCall("1", "clock", emptyMap())) }
    }

    @Test fun `a model gets the tools of the domains it found, and no name twice`() {
        val before = catalogue.tools(small = false, all)
        assertTrue(before.none { it.name == "send_sms" })
        val after = catalogue.tools(small = false, all, setOf(Domain.CALLS, Domain.MESSAGES))
        assertEquals(after.size, after.distinctBy { it.name }.size)
        assertTrue("sim" in after.single { it.name == "call" }.inputs && after.any { it.name == "send_sms" })
        assertTrue(catalogue.tools(small = true, all).size == 14)
    }

    @Test fun `nothing comes from a source that is off`() {
        assertEquals("only what belongs to no part of the phone, the memory or Knowledge has no source", setOf("translate", "search_phone_tools"), catalogue.tools(small = false, all).map { it.name }.filter { catalogue.sourceOf(it) == null }.toSet())
        val off = setOf(Domain.CALLS.name, Domain.CLOCK.name)
        for (small in listOf(true, false)) assertTrue(catalogue.tools(small, all, Domain.entries.toSet(), off).none { catalogue.sourceOf(it.name) in off })
        assertTrue(catalogue.tools(Domain.CLOCK, all, off).isEmpty())
        for (small in listOf(true, false)) assertEquals(listOf(true, false), listOf(emptySet(), setOf(MEMORY)).map { without -> catalogue.tools(small, all, off = without).any { it.name == "remember" } })
        for (small in listOf(true, false)) assertTrue(catalogue.tools(small, all, off = setOf(KNOWLEDGE)).none { it.name == "search_knowledge" })
    }

    @Test fun `every tool names only its own inputs as optional`() = (catalogue.tools(small = false, all) + Domain.entries.flatMap { catalogue.tools(it, all) }).forEach { assertTrue(it.name, it.inputs.keys.containsAll(it.optional)) }
}
