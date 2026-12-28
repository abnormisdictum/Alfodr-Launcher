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
import launcher.contracts.MailSearch
import launcher.contracts.Messenger
import launcher.contracts.Person
import launcher.contracts.Problem
import launcher.contracts.SettingsPage
import launcher.contracts.Shortcut
import launcher.contracts.Theme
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
    private val catalogue = Catalogue({ apps }, { LocalDate.of(2026, 12, 24) }, { lent }, { listOf(Shortcut(notes, "new", "New note"), Shortcut(spotify, "find", "Search")) })

    private var lent = emptyList<AppTool>()

    private val all = Access.entries.toSet()

    private fun said(expected: Action?, vararg words: String) = words.forEach { assertEquals(it, expected, catalogue.command(it)) }

    @Test fun `a tool of another app takes the place of its own, and others come along`() {
        val phone = App("org.phone", "FreeWill Phone")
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

    @Test fun `understands timers`() {
        said(Action.Timer(540), "Set a timer for nine minutes", "set a 9 minute timer", "Timer for 9 minutes.")
        said(Action.Timer(540, "Pasta"), "Set a timer for the pasta, nine minutes")
        said(Action.Timer(5400), "set a timer for an hour and a half", "set a timer for 1 hour 30 minutes")
        said(Action.Timer(1800), "set a timer for half an hour")
        said(Action.Timer(1500), "Set a twenty-five minute timer")
        said(null, "set a timer")
    }

    @Test fun `understands which timer to stop`() {
        said(Action.StopTimer(), "stop the timer", "Cancel my timer.", "Please turn off the timer")
        said(Action.StopTimer("pasta"), "Stop the pasta timer", "cancel the timer called pasta")
        said(Action.StopTimer("5 minutes"), "stop the five minute timer", "cancel the timer for 5 minutes")
        said(Action.StopTimer("1 minute"), "stop the one minute timer")
        said(Action.StopTimer(all = true), "stop all timers", "cancel my timers")
        said(null, "stop the timer and set one for 5 minutes", "stop the alarm")
        fun action(tool: String, vararg values: Pair<String, String>) = catalogue.action(ToolCall("1", tool, mapOf(*values)))
        assertEquals(Action.StopTimer("12 minutes"), action("stop_timer", "timer" to "12 minutes"))
        assertEquals(Action.StopTimer(all = true), action("stop_timer", "timer" to "all"))
        assertEquals(Action.StopTimer(), action("stop_timer"))
    }

    @Test fun `understands the end of a conversation`() {
        said(Action.EndConversation, "That's all.", "No, that’s all, thanks", "Okay, thank you, goodbye!", "stop listening", "End the conversation", "I'm done for now")
        said(null, "No", "Thanks", "That's all wrong", "Is that all?", "How do I say goodbye politely?")
        assertEquals(Action.EndConversation, catalogue.action(ToolCall("1", "end_conversation", emptyMap())))
        assertTrue(catalogue.tools(small = false, all).none { it.name == catalogue.endingTool().name })
    }

    @Test fun `understands questions about what is set`() {
        said(Action.SeeTimers, "What timer did I set?", "what timers did I just set", "How long is left on my timer?", "How much time is left on the pasta timer?", "is there a timer running", "Do I have any timers?", "What timer did I set for 5 minutes?")
        said(Action.SeeTimers, "What did I just set?", "What reminders did I just set?", "how much time is left", "When is my next alarm?", "What alarms are set?", "Did you set the timer?", "Show my timers", "check my timer")
        said(null, "How do I set a timer?", "What is a good timer app?", "What reminders do I have about the dentist?")
        said(Action.Timer(300), "Set my timer for 5 minutes")
    }

    @Test fun `understands alarms`() {
        said(Action.Alarm(7, 30), "Set an alarm for 7:30", "wake me up at seven thirty", "set an alarm for 7.30 am")
        said(Action.Alarm(18, 0), "set an alarm for 6 pm")
        said(null, "wake me up at 7 tomorrow", "set an alarm for 7 on Monday")
    }

    @Test fun `understands messages`() {
        said(Action.SendText(Person("Sam"), "I'm running ten minutes late"), "Text Sam that I’m running ten minutes late", "send a text to Sam saying I'm running ten minutes late.")
        said(Action.SendText(Person("Lucía"), "I'm late", "Spanish"), "Text Lucía in Spanish that I'm late")
        said(Action.WriteInApp(Person("Sam Okafor"), Messenger.WHATSAPP, "On my way"), "WhatsApp Sam Okafor: on my way")
        said(null, "text Sam")
    }

    @Test fun `understands calls, apps, places and music`() {
        said(Action.Call(Person("Dad")), "Call Dad", "ring Dad!")
        said(null, "Call her again.", "call Dad again", "Text him that I am late")
        said(Action.OpenApp(notes), "open simple notes", "Open the notes app", "launch simplenotes")
        said(Action.Navigate("home"), "take me home")
        said(Action.Navigate("Kings Cross"), "Navigate to Kings Cross")
        said(Action.Play("something calm"), "Play something calm")
        said(Action.Play("Nina Simone", spotify), "play Nina Simone on Spotify")
        said(null, "open the thing I used yesterday", "take me home, and play something calm")
    }

    @Test fun `understands the phone's settings`() {
        said(Action.OpenSettings(SettingsPage.WIFI), "turn off the wifi", "Turn Wi-Fi off", "open wifi settings")
        said(Action.Torch(true), "torch on", "turn on the flashlight")
        said(Action.Torch(false), "turn the torch off")
        said(Action.Volume(40), "set the volume to forty percent", "volume 40")
        said(Action.UseTheme(Theme.DARK), "switch to dark", "Switch to dark mode")
    }

    @Test fun `understands questions about the calendar`() {
        val today = LocalDate.of(2026, 12, 24)
        said(Action.ReadCalendar(Days(today)), "What's on my calendar?", "what's on today", "Read my agenda")
        said(Action.ReadCalendar(Days(today.plusDays(1))), "What's on tomorrow?", "what do I have tomorrow", "show me my calendar for tomorrow", "Am I free on Friday?")
        said(Action.ReadCalendar(Days(today, today.plusDays(3))), "What's on this week?")
        said(null, "what's on TV tonight", "what's on tomorrow and who is coming", "what do I have to pay")
    }

    @Test fun `understands notifications`() {
        said(Action.ReadNotifications(), "Read my notifications", "Do I have any new notifications?", "what are my notifications", "Any notifications?")
        said(Action.ReadNotifications("WhatsApp"), "Show me my notifications from WhatsApp")
        said(Action.ClearNotifications(), "Clear all my notifications", "dismiss notifications")
        said(Action.Reply(Alert("Anna"), "On my way"), "Reply to Anna: on my way", "reply to Anna that on my way", "Reply to Anna with on my way")
        said(Action.Reply(Alert("Anna"), "On my way", "Spanish"), "Reply to Anna in Spanish: on my way")
        said(null, "read my notifications and call Dad", "turn off notifications", "what is a notification")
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

    @Test fun `understands translations`() {
        said(Action.Translate("where is the pharmacy", "Spanish"), "How do I say ‘where is the pharmacy’ in Spanish?".replace('‘', '\'').replace('’', '\''), "translate where is the pharmacy into spanish")
    }

    @Test fun `leaves questions to the AI`() = said(null, "When is the boiler service due?", "What can I cook tonight?", "tell me a story", "Call me an optimist and explain why")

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
        assertTrue(Domain.NOTIFICATIONS !in catalogue.domains(all - Access.NOTIFICATIONS))
        assertEquals(Domain.entries, catalogue.domains(all))
        assertEquals(Domain.CALLS, catalogue.domainOf(ToolCall("1", "missed_calls", emptyMap())))
        assertEquals(Action.SearchTools(Domain.CLOCK), catalogue.action(ToolCall("1", "search_phone_tools", mapOf("domain" to "clock"))))
    }

    @Test fun `a model gets the tools of the domains it found, and no name twice`() {
        val before = catalogue.tools(small = false, all)
        assertTrue(before.none { it.name == "send_sms" })
        val after = catalogue.tools(small = false, all, setOf(Domain.CALLS, Domain.MESSAGES))
        assertEquals(after.size, after.distinctBy { it.name }.size)
        assertTrue("sim" in after.single { it.name == "call" }.inputs && after.any { it.name == "send_sms" })
        assertTrue(catalogue.tools(small = true, all).size == 12)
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
