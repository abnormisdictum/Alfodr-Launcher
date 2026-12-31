package launcher.catalogue

import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.App
import launcher.contracts.AppTool
import launcher.contracts.Domain
import launcher.contracts.PhoneTool
import launcher.contracts.Problem
import launcher.contracts.ServerTool
import launcher.contracts.ToolServer
import launcher.contracts.Tool
import launcher.contracts.ToolCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueTest {
    private val find = own("find_contact", mapOf("person" to ""), Domain.CONTACTS)
    private val add = own("add_contact", mapOf("name" to ""), Domain.CONTACTS)
    private val catalogue = Catalogue({ listOf(find, add) }, { lent }, { outside })

    private var lent = emptyList<AppTool>()
    private var outside = emptyList<ServerTool>()

    private val all = Access.entries.toSet()

    private fun own(name: String, inputs: Map<String, String>, domain: Domain) =
        PhoneTool(AppTool(App("", "The launcher"), "", Tool(name, "Its own.", inputs), name, domain, looks = false, asks = true), needs = null, basic = false, listed = true, few = false)

    @Test fun `a tool of another app takes the place of its own, and others come along`() {
        val phone = App("org.phone", "Gjallarhorn Phone")
        val theirs = AppTool(phone, "door", Tool("find_contact", "Theirs.", mapOf("who" to "")), "Find", Domain.CONTACTS, looks = true)
        val join = AppTool(phone, "door", Tool("join_contacts", "Joins.", mapOf("person" to "", "note" to ""), setOf("note")), "Join", Domain.CONTACTS, looks = false)
        lent = listOf(theirs, join)
        val contacts = catalogue.tools(Domain.CONTACTS, all)
        assertEquals("Theirs.", contacts.single { it.name == "find_contact" }.about)
        assertTrue(contacts.any { it.name == "join_contacts" } && contacts.any { it.name == "add_contact" })
        assertEquals(Action.UseAppTool(join, mapOf("person" to "Sam")), catalogue.action(ToolCall("1", "join_contacts", mapOf("person" to "Sam"))))
        assertEquals(Domain.CONTACTS, catalogue.domainOf(ToolCall("1", "join_contacts", emptyMap())))
        assertThrows(Problem::class.java) { catalogue.action(ToolCall("1", "find_contact", emptyMap())) }
        assertThrows(Problem::class.java) { catalogue.action(ToolCall("1", "find_contact", mapOf("who" to "Sam", "city" to "Oslo"))) }
        lent = emptyList()
        assertEquals(Action.UseAppTool(find.lent, mapOf("person" to "Sam")), catalogue.action(ToolCall("1", "find_contact", mapOf("person" to "Sam"))))
    }

    @Test fun `a tool server's tools stand beside the others, and only those that the agent may use`() {
        val server = ToolServer("s", "My Home")
        outside = listOf("turn_on", "remember").map { ServerTool(server, it, it, Tool("my_home__$it", "Theirs."), looks = false) }
        assertEquals(listOf("my_home__turn_on"), catalogue.outsideTools(setOf("s/turn_on", "other/remember")).map(Tool::name))
        assertEquals(Action.UseServerTool(outside[0], mapOf("name" to "Lamp")), catalogue.action(ToolCall("1", "my_home__turn_on", mapOf("name" to "Lamp"))))
        assertTrue("it can't take the place of the launcher's own", catalogue.action(ToolCall("1", "remember", mapOf("note" to "x"))) is Action.Remember)
        assertTrue(catalogue.tools(small = false, all).none { "my_home" in it.name })
    }

    @Test fun `can end a conversation`() {
        assertEquals(Action.EndConversation, catalogue.action(ToolCall("1", "end_conversation", emptyMap())))
        assertTrue(catalogue.tools(small = false, all).none { it.name == catalogue.endingTool().name })
    }

    @Test fun `what another app switched off isn't done by the launcher instead`() {
        val off = AppTool(App("org.phone", "Gjallarhorn Phone"), "door", Tool("find_contact", "Theirs."), "Find", Domain.CONTACTS, looks = true, asks = true, on = false)
        lent = listOf(off)
        assertEquals(listOf("add_contact"), catalogue.tools(Domain.CONTACTS, all).map(Tool::name))
        assertEquals(Action.UseAppTool(off, emptyMap()), catalogue.action(ToolCall("1", "find_contact", emptyMap())))
        assertEquals(listOf(off, add.lent), catalogue.onPhone(all, emptySet()))
        assertEquals("org.phone", catalogue.sourceOf("find_contact"))
    }

    @Test fun `turns calls of the launcher's own tools into actions and checks their values`() {
        assertEquals(Action.Translate("Hi", "Spanish"), catalogue.action(ToolCall("1", "translate", mapOf("text" to "Hi", "language" to "Spanish"))))
        assertEquals(Action.SearchTools(Domain.CLOCK), catalogue.action(ToolCall("1", "search_phone_tools", mapOf("domain" to "clock"))))
        listOf(ToolCall("1", "remember", emptyMap()), ToolCall("1", "search_phone_tools", mapOf("domain" to "kitchen")), ToolCall("1", "delete_everything", emptyMap())).forEach { assertThrows(it.tool, Problem::class.java) { catalogue.action(it) } }
    }
}
