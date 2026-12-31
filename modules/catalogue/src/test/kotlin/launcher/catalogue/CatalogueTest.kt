package launcher.catalogue

import java.time.LocalDate
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.Alert
import launcher.contracts.App
import launcher.contracts.AppTool
import launcher.contracts.Appointment
import launcher.contracts.Days
import launcher.contracts.Domain
import launcher.contracts.Habit
import launcher.contracts.KNOWLEDGE
import launcher.contracts.MEMORY
import launcher.contracts.MailSearch
import launcher.contracts.Messenger
import launcher.contracts.Person
import launcher.contracts.Problem
import launcher.contracts.SettingsPage
import launcher.contracts.Shortcut
import launcher.contracts.Theme
import launcher.contracts.ServerTool
import launcher.contracts.ToolServer
import launcher.contracts.Tool
import launcher.contracts.ToolCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueTest {
    private val maps = App("com.google.android.apps.maps", "Maps")
    private val spotify = App("com.spotify.music", "Spotify")
    private val notes = App("org.notes", "Simple Notes")
    private val apps = listOf(maps, spotify, notes, App("org.clock", "Clock"))
    private val catalogue = Catalogue({ apps }, { LocalDate.of(2026, 12, 24) }, { lent }, { outside }, { listOf(Shortcut(notes, "new", "New note"), Shortcut(spotify, "find", "Search")) })

    private var lent = emptyList<AppTool>()
    private var outside = emptyList<ServerTool>()

    private val all = Access.entries.toSet()

    @Test fun `a tool of another app takes the place of its own, and others come along`() {
        val phone = App("org.phone", "Gjallarhorn Phone")
        val find = AppTool(phone, "door", Tool("find_contact", "Theirs.", mapOf("who" to "")), "Find", Domain.CONTACTS, looks = true)
        val join = AppTool(phone, "door", Tool("join_contacts", "Joins.", mapOf("person" to "", "note" to ""), setOf("note")), "Join", Domain.CONTACTS, looks = false)
        lent = listOf(find, join)
        val contacts = catalogue.tools(Domain.CONTACTS, all)
        assertEquals("Theirs.", contacts.single { it.name == "find_contact" }.about)
        assertTrue(contacts.any { it.name == "join_contacts" } && contacts.any { it.name == "add_contact" })
        assertEquals(Action.UseAppTool(join, mapOf("person" to "Sam")), catalogue.action(ToolCall("1", "join_contacts", mapOf("person" to "Sam"))))
        assertEquals(Domain.CONTACTS, catalogue.domainOf(ToolCall("1", "join_contacts", emptyMap())))
        assertThrows(Problem::class.java) { catalogue.action(ToolCall("1", "find_contact", emptyMap())) }
        assertThrows(Problem::class.java) { catalogue.action(ToolCall("1", "find_contact", mapOf("who" to "Sam", "city" to "Oslo"))) }
        lent = emptyList()
        assertEquals(Action.FindContact("Sam"), catalogue.action(ToolCall("1", "find_contact", mapOf("person" to "Sam"))))
    }

    @Test fun `a tool server's tools stand beside the others, and only those that the agent may use`() {
        val server = ToolServer("s", "My Home")
        outside = listOf("turn_on", "remember").map { ServerTool(server, it, it, Tool("my_home__$it", "Theirs."), looks = false) }
        assertEquals(listOf("my_home__turn_on"), catalogue.outsideTools(setOf("s/turn_on", "other/remember")).map(Tool::name))
        assertEquals(Action.UseServerTool(outside[0], mapOf("name" to "Lamp")), catalogue.action(ToolCall("1", "my_home__turn_on", mapOf("name" to "Lamp"))))
        assertTrue("it can't take the place of the launcher's own", catalogue.action(ToolCall("1", "remember", mapOf("note" to "x"))) is Action.Remember)
        assertTrue(catalogue.tools(small = false, all).none { "my_home" in it.name })
    }

    @Test fun `takes which timer to stop`() {
        fun action(tool: String, vararg values: Pair<String, String>) = catalogue.action(ToolCall("1", tool, mapOf(*values)))
        assertEquals(Action.StopTimer("12 minutes"), action("stop_timer", "timer" to "12 minutes"))
        assertEquals(Action.StopTimer(all = true), action("stop_timer", "timer" to "all"))
        assertEquals(Action.StopTimer(), action("stop_timer"))
    }

    @Test fun `can end a conversation`() {
        assertEquals(Action.EndConversation, catalogue.action(ToolCall("1", "end_conversation", emptyMap())))
        assertTrue(catalogue.tools(small = false, all).none { it.name == catalogue.endingTool().name })
    }

    @Test fun `reads days as people say them`() {
        val today = LocalDate.of(2026, 12, 24)
        mapOf("Thursday" to "2026-12-24", "next Thursday" to "2026-12-31", "the day after tomorrow" to "2026-12-26", "2026-12-27" to "2026-12-27", "3 March" to "2027-03-03", "March 3rd, 2028" to "2028-03-03", "the 31st of December" to "2026-12-31")
            .forEach { (said, date) -> assertEquals(said, LocalDate.parse(date), day(said, today)) }
        listOf("someday", "31 February", "the 99th", "").forEach { assertNull(it, day(it, today)) }
        assertEquals(Days(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 3)), days("next week", today))
        assertEquals(Days(LocalDate.of(2026, 12, 26), LocalDate.of(2026, 12, 27)), days("this weekend", today))
    }

    @Test fun `makes appointments`() {
        fun add(vararg values: Pair<String, String>) = (catalogue.action(ToolCall("1", "add_to_calendar", mapOf("title" to "Dentist", *values))) as Action.AddAppointment).what
        val day = LocalDate.of(2026, 12, 25)
        assertEquals(Appointment("Dentist", day.atTime(15, 30), day.atTime(16, 30)), add("day" to "tomorrow", "time" to "3:30 pm"))
        assertEquals(Appointment("Dentist", day.atTime(23, 30), day.plusDays(1).atTime(0, 15)), add("day" to "Friday", "time" to "23:30", "length" to "45 minutes"))
        assertEquals(Appointment("Dentist", day.atStartOfDay(), day.plusDays(1).atStartOfDay(), allDay = true), add("day" to "2026-12-25"))
        assertThrows(Problem::class.java) { add("day" to "soon") }
        assertThrows(Problem::class.java) { add("day" to "tomorrow", "time" to "later") }
    }

    @Test fun `turns tool calls into actions and checks their values`() {
        fun action(tool: String, vararg values: Pair<String, String>) = catalogue.action(ToolCall("1", tool, mapOf(*values)))
        assertEquals(Action.Timer(60, "Tea"), action("set_timer", "length" to "60", "label" to "Tea"))
        assertEquals(Action.Timer(720), action("set_timer", "length" to "twelve minutes"))
        assertEquals(Action.Alarm(6, 45), action("set_alarm", "time" to "a quarter to seven"))
        assertEquals(Action.Alarm(18, 30), action("set_alarm", "time" to "half past six pm"))
        assertEquals(Action.Alarm(12, 50), action("set_alarm", "time" to "ten to one"))
        assertEquals(Action.SendText(Person("Sam"), "Hi"), action("send_message", "person" to "Sam", "message" to "Hi", "language" to "English"))
        assertEquals(Action.OpenShortcut(Shortcut(notes, "new", "New note")), action("run_app_action", "id" to "org.notes/new"))
        assertEquals(Action.OpenSettings(SettingsPage.BLUETOOTH), action("phone_setting", "setting" to "bluetooth", "value" to "on"))
        assertThrows(Problem::class.java) { action("set_timer", "length" to "-5") }
        assertEquals(Action.Volume(20), action("phone_setting", "setting" to "sound", "value" to "20"))
        assertThrows(Problem::class.java) { action("call") }
        assertThrows(Problem::class.java) { action("open_app", "app" to "Nothing like it") }
        assertThrows(Problem::class.java) { action("run_app_action", "id" to "intent://evil") }
        assertThrows(Problem::class.java) { action("delete_everything") }
    }

    @Test fun `opens only real web pages, and goes there the way that was asked for`() {
        fun action(tool: String, vararg values: Pair<String, String>) = catalogue.action(ToolCall("1", tool, mapOf(*values)))
        assertEquals("https://example.org/a", catalogue.link(action("open_link", "address" to "https://example.org/a"))!!.address)
        listOf("intent://evil", "javascript:alert(1)", "file:///data", "https://a b", "tel:112").forEach { assertThrows(it, Problem::class.java) { action("open_link", "address" to it) } }
        assertEquals("google.navigation:q=Oslo&mode=w", catalogue.link(action("navigate", "place" to "Oslo", "way" to "walk"))!!.address)
        val other = catalogue.link((action("navigate", "place" to "Oslo") as Action.Navigate).copy(app = notes))!!
        assertEquals("geo:0,0?q=Oslo org.notes", "${other.address} ${other.app}")
        assertEquals(Action.Keep(Habit("place:home", "Address of home", "Main Street 1", "Main Street 1")), action("save_place", "name" to "Home", "address" to "Main Street 1"))
        assertEquals(Action.SearchMail(MailSearch("bill", since = "2026-12-23", unread = true)), action("search_mail", "words" to "bill", "since" to "yesterday", "unread" to "yes"))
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

    @Test fun `takes SIM cards, weekdays and calendars`() {
        fun action(tool: String, vararg values: Pair<String, String>) = catalogue.action(ToolCall("1", tool, mapOf(*values)))
        assertEquals(Action.Call(Person("Anna"), "work", speaker = true), action("call", "person" to "Anna", "sim" to "work", "speaker" to "yes"))
        assertEquals(Action.Alarm(7, 0, days = listOf(1, 5)), action("set_alarm", "time" to "7:00", "days" to "Mondays and Friday"))
        assertEquals("Family", (action("add_event", "title" to "Dentist", "day" to "friday", "calendar" to "Family") as Action.AddAppointment).said)
        assertEquals(Action.WriteInApp(Person("Sam"), null, "Hi"), action("write_in_app", "person" to "Sam", "message" to "Hi"))
        assertThrows(Problem::class.java) { action("write_in_app", "person" to "Sam", "message" to "Hi", "app" to "Fax") }
        assertThrows(Problem::class.java) { action("set_alarm", "time" to "7:00", "days" to "someday") }
        assertEquals(listOf(2, 1), catalogue.link(Action.Alarm(7, 0, days = listOf(1, 7)))!!.extras["android.intent.extra.alarm.DAYS"])
    }

    @Test fun `nothing comes from a source that is off`() {
        assertEquals("only what belongs to no part of the phone, the memory or Knowledge has no source", setOf("search_web", "translate", "search_phone_tools"), catalogue.tools(small = false, all).map { it.name }.filter { catalogue.sourceOf(it) == null }.toSet())
        val off = setOf(Domain.CALLS.name, Domain.CLOCK.name)
        for (small in listOf(true, false)) assertTrue(catalogue.tools(small, all, Domain.entries.toSet(), off).none { catalogue.sourceOf(it.name) in off })
        assertTrue(catalogue.tools(Domain.CLOCK, all, off).isEmpty())
        for (small in listOf(true, false)) assertEquals(listOf(true, false), listOf(emptySet(), setOf(MEMORY)).map { without -> catalogue.tools(small, all, off = without).any { it.name == "remember" } })
        for (small in listOf(true, false)) assertTrue(catalogue.tools(small, all, off = setOf(KNOWLEDGE)).none { it.name == "search_knowledge" })
    }

    @Test fun `every tool names only its own inputs as optional`() = (catalogue.tools(small = false, all) + Domain.entries.flatMap { catalogue.tools(it, all) }).forEach { assertTrue(it.name, it.inputs.keys.containsAll(it.optional)) }

    @Test fun `finds app actions`() {
        assertEquals("org.notes/new: New note (Simple Notes)", catalogue.find("make a new note"))
        assertTrue("No app action" in catalogue.find("xyz"))
    }

    @Test fun `makes links, with what was said kept inside them`() {
        assertEquals("google.navigation:q=a%26mode%3Dw", catalogue.link(Action.Navigate("a&mode=w"))!!.address)
        val link = catalogue.link(Action.WriteInApp(Person("Sam", "+44 7700 900162"), Messenger.WHATSAPP, "Hi & bye"))!!
        assertEquals("https://wa.me/447700900162?text=Hi%20%26%20bye com.whatsapp", "${link.address} ${link.app}")
        assertThrows(Problem::class.java) { catalogue.link(Action.WriteInApp(Person("Sam", "07700 900162"), Messenger.WHATSAPP, "Hi")) }
        assertNull(catalogue.link(Action.Torch(true)))
    }
}
